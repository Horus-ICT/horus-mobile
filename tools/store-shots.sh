#!/bin/bash
# Google Play screenshots: the real app at 1080x1920, English and Egyptian Arabic.
# Run by smoke.sh after its checks, so nothing here can change a test result.
# Output: shots/store-<lang>-<n>-<name>.png, uploaded with the other emulator screenshots.
P=com.horusict.shield
A=$P/.MainActivity
cap() { sleep "$2"; adb exec-out screencap -p > "shots/store-$1.png"; }
tapl() {  # tap the first element whose text contains $1 (same idea as smoke.sh's tapt)
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  xy=$(python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as E
t=sys.argv[1]
ns=list(E.parse('/tmp/ui.xml').iter('node'))
hit=[n for n in ns if t==(n.get('text') or '')] or [n for n in ns if t in (n.get('text') or '') or t in (n.get('content-desc') or '')]
if hit: a,b,c,d=map(int,re.findall(r'\d+',hit[0].get('bounds'))); print((a+c)//2,(b+d)//2)
PY
)
  [ -n "$xy" ] && adb shell input tap $xy
}
adb shell wm size 1080x1920
adb shell wm density 420
sleep 3
# the smoke test leaves a test Studio alert on Home; dismiss it so the store pictures show the real app
adb shell am start -n $A --es horus_lang en --es horus_screen home
sleep 4; tapl "Got it"; sleep 2
for lang in en eg; do
  if [ "$lang" = en ]; then CHECK="Check"; else CHECK="افحص"; fi
  adb shell am start -n $A --es horus_lang $lang --es horus_theme dark --ez horus_autoscan true
  cap "$lang-2-report" 25
  adb shell am start -n $A --es horus_lang $lang --es horus_screen home
  cap "$lang-1-home" 4
  adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'http://nbe-eg.verify-account.top/login'" -n $A --es horus_lang $lang
  sleep 4; tapl "$CHECK"
  cap "$lang-3-link" 18
  adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'أنا من خدمة عملاء واتساب، حسابك هيتقفل. ابعتلي الكود اللي وصلك في رسالة'" -n $A --es horus_lang $lang
  cap "$lang-4-message" 5
  adb shell am start -n $A --es horus_lang $lang --es horus_screen bankapps
  cap "$lang-5-bank" 6
  adb shell am start -n $A --es horus_lang $lang --es horus_screen radar
  cap "$lang-6-radar" 4
done
adb shell am start -n $A --es horus_lang en --es horus_theme light --es horus_screen home
cap "en-7-home-light" 4
adb shell am start -n $A --es horus_theme dark --es horus_screen home
sleep 2
adb shell wm size reset
adb shell wm density reset
sleep 3
