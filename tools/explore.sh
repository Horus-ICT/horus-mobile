#!/bin/bash
# Independent review walk (not part of the release pipeline): opens every screen of the debug APK on the CI
# emulator, taps every clickable element one level deep on each screen, and saves a screenshot, the UI tree and
# what happened for each tap. Crashes, ANRs and app errors from logcat are collected. Output: out/ (zipped by CI).
set -u
P=com.horusict.shield; A=$P/.MainActivity
mkdir -p out/s out/x
N=0; LOG=out/walk.tsv; : > $LOG
fg() { adb shell </dev/null dumpsys activity activities 2>/dev/null | grep -m1 -E "topResumedActivity|mResumedActivity" | grep -o "[a-z0-9_.]*/[A-Za-z0-9_.$]*" | head -1; }
dump() { adb shell uiautomator dump /sdcard/ui.xml </dev/null >/dev/null 2>&1; adb pull /sdcard/ui.xml "$1" </dev/null >/dev/null 2>&1; }
snap() { N=$((N+1)); LAST=$(printf "%03d" $N)-$1; adb exec-out screencap -p > "out/s/$LAST.png" </dev/null; dump "out/x/$LAST.xml"; }
sig() { python3 - "$1" <<'PY'
import sys,xml.etree.ElementTree as E,hashlib
try: t=[(n.get('text') or n.get('content-desc') or '') for n in E.parse(sys.argv[1]).iter('node') if n.get('package')=='com.horusict.shield']
except Exception: t=[]
print(hashlib.md5('|'.join(t[:25]).encode()).hexdigest()[:8])
PY
}
# clickable elements of the app on screen: "x y label" per line, top to bottom, skipping the bottom tab bar's duplicates
clickables() { python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as E
seen=set()
for n in E.parse(sys.argv[1]).iter('node'):
    if n.get('package')!='com.horusict.shield' or n.get('clickable')!='true' or n.get('enabled')!='true': continue
    a,b,c,d=map(int,re.findall(r'-?\d+',n.get('bounds')))
    if c-a<8 or d-b<8: continue
    lab=(n.get('text') or n.get('content-desc') or '')
    if not lab:
        lab=' '.join([(k.get('text') or k.get('content-desc') or '') for k in n.iter('node') if (k.get('text') or k.get('content-desc'))][:2])
    lab=re.sub(r'\s+',' ',lab).strip()[:40] or ('@%d,%d'%((a+c)//2,(b+d)//2))
    key=(lab,(a+c)//20,(b+d)//20)
    if key in seen: continue
    seen.add(key); print((a+c)//2,(b+d)//2,lab)
PY
}
# close a system dialog the app opened (VPN consent, permission prompt): tap its cancel button, else go back
dismiss() {
  dump /tmp/d.xml
  xy=$(python3 - <<'PY'
import re,xml.etree.ElementTree as E
try:
    for n in E.parse('/tmp/d.xml').iter('node'):
        t=(n.get('text') or '').strip().lower()
        if t in ('cancel','deny',"don't allow","don\u2019t allow",'not now','إلغاء','رفض','عدم السماح'):
            a,b,c,d=map(int,re.findall(r'-?\d+',n.get('bounds'))); print((a+c)//2,(b+d)//2); break
except Exception: pass
PY
)
  if [ -n "$xy" ]; then adb shell input tap $xy </dev/null; else adb shell input keyevent 4 </dev/null; fi; sleep 1
}
open() { adb shell </dev/null am start -n $A --es horus_lang "$LANGX" --es horus_screen "$1" >/dev/null; sleep 3; }
scrolls() { for i in 1 2 3; do adb shell input swipe 540 1700 540 500 350 </dev/null; sleep 1; snap "$1-scroll$i"; done; adb shell input swipe 540 500 540 1700 200 </dev/null; adb shell input swipe 540 500 540 1700 200 </dev/null; sleep 1; }
walk() { # $1 screen extra
  local scr=$1
  open "$scr"; snap "$scr"; local base=$LAST; local bsig; bsig=$(sig "out/x/$base.xml")
  scrolls "$scr"
  clickables "out/x/$base.xml" > /tmp/cl.txt
  echo -e "$base\tSCREEN\t$scr\t$(wc -l < /tmp/cl.txt) clickables" >> $LOG
  local i=0
  exec 3< /tmp/cl.txt
  while read -r -u 3 x y lab; do
    i=$((i+1)); [ $i -gt 25 ] && break
    case "$lab" in *"امسح بياناتي"*|*"Delete my data"*|*"احذف بياناتي"*) echo -e "-\tSKIP\t$scr\t$lab" >> $LOG; continue;; esac
    open "$scr"
    adb shell input tap $x $y </dev/null; sleep 3
    local f; f=$(fg)
    snap "$scr-tap$i"; local id=$LAST
    local now; now=$(sig "out/x/$id.xml")
    local what="same-screen"; [ "$now" != "$bsig" ] && what="changed"
    case "$f" in $P/*) ;; *) what="left-app:$f";; esac
    echo -e "$id\tTAP\t$scr\t$lab\t$what" >> $LOG
    # leave dialogs, system screens and pickers
    case "$(fg)" in $P/*) adb shell input keyevent 4 </dev/null; sleep 1;; *) dismiss; case "$(fg)" in $P/*) ;; *) dismiss; case "$(fg)" in $P/*) ;; *) adb shell am start -n $A </dev/null >/dev/null; sleep 2;; esac;; esac;; esac
  done
  exec 3<&-
}
adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell wm size 1080x2400; adb shell wm density 420
adb install -r app-debug.apk
adb logcat -c
# first launch exactly as a new user sees it
adb shell am start -n $A; sleep 2; snap first-launch; sleep 6; snap first-launch-2
adb shell pm grant $P android.permission.POST_NOTIFICATIONS </dev/null
LANGX=eg
for s in home tools settings reports about legal link ask bankapps repair whatsapp trackers help scamreport; do walk $s; done
# a full scan, then the result screen walked too
adb shell am start -n $A --ez horus_autoscan true >/dev/null; sleep 3; snap scanning; sleep 60; snap result
for i in 1 2 3 4 5 6; do adb shell input swipe 540 1700 540 500 350; sleep 1; snap result-scroll$i; done
# shared message and tapped link
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'مبروك كسبت 50000 جنيه من فودافون كاش ادخل على http://vodafone-cash-gift.top/claim واكتب الرقم السري'" -n $A >/dev/null; sleep 4; snap shared-scam
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'تم خصم 150.00 جم من حسابك. الرصيد المتاح 2,340.55 جم. البنك الأهلي المصري'" -n $A >/dev/null; sleep 4; snap shared-bank-sms
adb shell am start -a android.intent.action.VIEW -d "http://nbe-eg.verify-account.top/login" -n $A >/dev/null; sleep 15; snap tapped-lookalike
adb shell am start -a android.intent.action.VIEW -d "https://www.nbe.com.eg" -n $A >/dev/null; sleep 15; snap tapped-real-bank
# English pass of the main screens
LANGX=en
for s in home tools settings; do open $s; snap "en-$s"; scrolls "en-$s"; done
# dark/light and font scale
adb shell settings put system font_scale 1.3; LANGX=eg; open home; snap "font130-home"; open tools; snap "font130-tools"; adb shell settings put system font_scale 1.0
# logs
adb logcat -d > out/logcat.txt
grep -E "FATAL EXCEPTION|ANR in|AndroidRuntime" -A15 out/logcat.txt > out/crash.txt || true
grep -E " E (Horus|AndroidRuntime|System.err)| W Horus" out/logcat.txt | head -400 > out/errors.txt || true
adb shell dumpsys package $P | grep -E "permission|granted=" | head -120 > out/permissions.txt
adb shell dumpsys meminfo $P | head -40 > out/meminfo.txt
echo "steps: $N" >> $LOG
