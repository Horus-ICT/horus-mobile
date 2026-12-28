#!/bin/bash
# Installs the APK on the CI emulator, drives the main flows and saves screenshots + logs.
set -x
mkdir -p shots
P=com.horusict.shield
A=$P/.MainActivity
shot() { sleep "$2"; adb exec-out screencap -p > "shots/$1.png"; }
# tap the first on-screen element whose text contains $1 (robust to layout changes)
tapt() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  xy=$(python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as E
t=sys.argv[1]
ns=list(E.parse('/tmp/ui.xml').iter('node'))
# the exact words first: a sentence that mentions a button is not the button
hit=[n for n in ns if t==(n.get('text') or '')] or [n for n in ns if t in (n.get('text') or '') or t in (n.get('content-desc') or '') or (n.get('resource-id') or '').endswith('/' + t)]
if hit:
    a,b,c,d=map(int,re.findall(r'\d+',hit[0].get('bounds'))); print((a+c)//2,(b+d)//2)
PY
)
  if [ -n "$xy" ]; then adb shell input tap $xy; else echo "tapt: '$1' not found"; return 1; fi
}
adb wait-for-device
adb shell settings put global window_animation_scale 0
adb install -r app-debug.apk
adb logcat -c
adb shell am start -n $A
shot 0-splash 1
# first start: the welcome screen (language, what the app does), then Start
shot 1-welcome 7
tapt "Next" || tapt "التالي"
shot 1b-permissions 2
# only notifications here: the rest would change what the later steps test (all of them are asked in release_opens)
tapt "Notifications" || tapt "الإشعارات"; sleep 1
tapt "Agree" || tapt "موافق"
# Android's own dialog; the app opens after the answer
sleep 2
tapt "permission_allow_button" && sleep 1
shot 1-home 2
# kept now: the log is cleared again later, before the feature checks
adb logcat -d -s HorusTest > shots/welcome.txt || true
adb shell am start -n $A --ez horus_autoscan true
shot 2-scanning 2
shot 3-result 25
adb shell input swipe 160 560 160 120 400
shot 4-result-2 2
adb shell input swipe 160 560 160 120 400
shot 5-result-3 2
adb shell input swipe 160 560 160 120 400
shot 6-result-4 2
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'عرض خاص http://nbe-eg.verify-account.top/login'" -n $A
sleep 4
tapt "Check" || tapt "افحص"
shot 7-link-danger 18
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "https://www.google.com" -n $A
sleep 4
tapt "Check" || tapt "افحص"
shot 8-link-ok 18
adb shell am start -n $A --es horus_lang en --es horus_screen home
shot 9-home-en 3
adb shell am start -n $A --ez horus_autoscan true
shot 10-result-en 15
adb shell am start -n $A --es horus_screen about
shot 11-about-en 3
adb shell am start -n $A --es horus_lang ar --es horus_screen about
shot 11b-about-ar 3
adb shell input swipe 160 560 160 260 500
shot 11f-about-dev 2
adb shell am start -n $A --es horus_screen legal
shot 11c-legal-ar 3
adb shell am start -n $A --es horus_lang eg --es horus_screen home
shot 11d-home-eg 3
adb shell am start -n $A --es horus_screen tools
shot 11e-tools-eg 3
adb shell am start -n $A --es horus_lang ar --es horus_screen settings
shot 12b-settings 3
adb shell input swipe 160 560 160 80 300
adb shell input swipe 160 560 160 80 300
shot 12c-settings-2 2
adb shell am start -n $A --es horus_screen tools
shot 12d-tools 3
adb shell am start -n $A --es horus_screen reports
shot 12e-reports 3
adb shell am start -n $A --es horus_lang ar --es horus_screen home --ez horus_fakeupdate true
shot 12-home-update 3
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell am start -n $A --ez horus_testnotify true
sleep 2
adb shell am start -n $A --ez horus_testupdnotify true
sleep 3
adb shell cmd statusbar expand-notifications
shot 13-notification 3
adb shell cmd statusbar collapse
adb shell am start -n $A --ez horus_autoscan true --ez horus_deep false
shot 14-quick-result 12
adb shell am start -n $A --ez horus_rootmode true --es horus_screen settings
sleep 25
adb shell input swipe 160 560 160 80 300
adb shell input swipe 160 560 160 80 300
shot 16-rootcard 3
adb shell am start -n $A --ei horus_auto 3 --ez horus_runworker true --es horus_screen home
sleep 40
adb shell am force-stop $P
adb shell am start -n $A
shot 15-home-history 6
adb shell am start -n $A --es horus_screen settings
shot 15b-autoscan 3
adb shell am start -n $A --es horus_theme light --es horus_screen home
shot 18-home-light 3
adb shell am start -n $A --ez horus_autoscan true
shot 19-result-light 20
adb shell am start -n $A --es horus_screen settings
shot 19b-settings-light 3
adb shell am start -n $A --es horus_theme dark --es horus_screen link
shot 20-link-tab 3
adb shell am start -n $A --es horus_lang en --es horus_theme dark --es horus_screen ask
shot 22-ask-en 3
adb shell am start -n $A --es horus_ask "'my whatsapp got hacked'"
shot 22b-ask-en-answer 3
adb shell am start -n $A --es horus_lang eg --es horus_ask "'حد كلمني من البنك وطلب الكود'"
shot 22c-ask-eg 3
adb shell am start -n $A --es horus_lang ar --es horus_asktopic spyware-found
shot 22d-ask-ar-topic 3
# ---- user journey video for the website (English, dark) ----
adb shell am force-stop $P
adb shell am start -n $A --es horus_lang en --es horus_theme dark --es horus_screen home
sleep 4
adb shell screenrecord --bit-rate 6000000 --time-limit 150 /sdcard/journey.mp4 &
REC=$!
sleep 3
tapt "Scan my phone" || tapt "افحص موبايلي" || true
sleep 10
adb shell input swipe 160 500 160 260 900
sleep 3
adb shell input swipe 160 500 160 260 900
sleep 3
adb shell input swipe 160 500 160 260 900
sleep 3
adb shell input tap 30 52            # back to Home
sleep 3
tapt "Services"
sleep 3
tapt "Send Horus something" || tapt "أرسل إلى حورس" || true
sleep 3
tapt "Paste here"
sleep 1
adb shell input text "http://nbe-eg.verify-account.top/login"
sleep 2
adb shell input keyevent 111
sleep 1
tapt "Check"
sleep 12
adb shell input tap 30 52            # back to Tools
sleep 3
tapt "Settings"
sleep 4
adb shell input swipe 160 500 160 200 700
sleep 3
tapt "Home"
sleep 4
tapt "View report" || true
sleep 4
adb shell input tap 30 52            # back to Home
sleep 3
adb shell pkill -INT screenrecord || true
wait $REC || true
sleep 2
adb pull /sdcard/journey.mp4 shots/journey.mp4 || true
# ---- user journey video for the website (Arabic, dark) ----
adb shell am force-stop $P
adb shell am start -n $A --es horus_lang ar --es horus_theme dark --es horus_screen home
sleep 4
adb shell screenrecord --bit-rate 6000000 --time-limit 150 /sdcard/journey-ar.mp4 &
REC=$!
sleep 3
tapt "Scan my phone" || tapt "افحص موبايلي" || true
sleep 10
adb shell input swipe 160 500 160 260 900
sleep 3
adb shell input swipe 160 500 160 260 900
sleep 3
adb shell input swipe 160 500 160 260 900
sleep 3
adb shell input tap 290 52            # back to Home
sleep 3
tapt "الخدمات"
sleep 3
tapt "Send Horus something" || tapt "أرسل إلى حورس" || true
sleep 3
tapt "الصق هنا"
sleep 1
adb shell input text "http://nbe-eg.verify-account.top/login"
sleep 2
adb shell input keyevent 111
sleep 1
tapt "افحص"
sleep 12
adb shell input tap 290 52            # back to Tools
sleep 3
tapt "الحماية"
sleep 4
tapt "الإعدادات"
sleep 4
adb shell input swipe 160 500 160 200 700
sleep 3
tapt "الرئيسية"
sleep 4
adb shell pkill -INT screenrecord || true
wait $REC || true
sleep 2
adb pull /sdcard/journey-ar.mp4 shots/journey-ar.mp4 || true
# ---- detection test: an app installed over adb that claims to come from Google Play ----
BT=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)
PLAT=$(ls -d "$ANDROID_HOME"/platforms/android-*/ | sort -V | tail -1)
mkdir -p /tmp/spoof
cat > /tmp/spoof/AndroidManifest.xml <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.spooftest"><uses-permission android:name="android.permission.READ_SMS"/><application android:hasCode="false" android:label="Spoof Test"/></manifest>
XML
"${BT}aapt2" link -o /tmp/spoof/u.apk -I "${PLAT}android.jar" --manifest /tmp/spoof/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 && \
"${BT}apksigner" sign --ks app/horus-test.keystore --ks-pass pass:android --out /tmp/spoof/spoof.apk /tmp/spoof/u.apk && \
adb install -i com.android.vending /tmp/spoof/spoof.apk
adb shell dumpsys package com.example.spooftest | grep -iE "installerPackageName|initiatingPackageName" > shots/spoof-install.txt || true
adb shell am start -n $A --es horus_lang en --ez horus_autoscan true
shot 23-spoof-result 20
adb shell input swipe 160 560 160 120 400
shot 23b-spoof-result 2
adb uninstall com.example.spooftest || true
# ---- new features: Egyptian fake apps, modified WhatsApp, before/after repair ----
adb shell am start -n $A --es horus_lang eg --es horus_screen home
shot 29-home-eg 4
adb shell input swipe 160 560 160 160 500
shot 29b-home-eg 2
adb shell am start -n $A --es horus_lang en --es horus_screen home
shot 29c-home-en 4
adb shell input swipe 160 560 160 160 500
shot 29d-home-en 2
adb shell am start -n $A --es horus_lang eg --ez horus_repairsave true --es horus_screen tools
shot 30-tools-eg 6
adb shell input swipe 160 560 160 160 500
shot 30b-tools-eg 2
mkapk() {  # $1 package  $2 label  $3 extra permission (optional)
  d=/tmp/t-$1; mkdir -p $d
  perm=""; [ -n "$3" ] && perm="<uses-permission android:name=\"$3\"/>"
  printf '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="%s">%s<application android:hasCode="false" android:label="%s"/></manifest>' "$1" "$perm" "$2" > $d/AndroidManifest.xml
  "${BT}aapt2" link -o $d/u.apk -I "${PLAT}android.jar" --manifest $d/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 && \
  "${BT}apksigner" sign --ks app/horus-test.keystore --ks-pass pass:android --out $d/s.apk $d/u.apk && adb install $d/s.apk
}
# Horus Guard on first, so it sees the test apps being installed from outside a store
adb shell am start -n $A --es horus_lang en --ez horus_guard true
sleep 4
mkapk com.example.fakepay "انستاباي" android.permission.READ_SMS
mkapk com.egyptianbanks.instapay "InstaPay Egypt"
mkapk com.gbwhatsapp "GBWhatsApp"
# a loan app from outside a store that was allowed to read the contacts
mkapk com.example.sulfa "سلفة كاش" android.permission.READ_CONTACTS
adb shell pm grant com.example.sulfa android.permission.READ_CONTACTS
# an app that declares itself a monitoring tool, as Google Play requires
mkdir -p /tmp/mon
printf '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.kidwatch"><application android:hasCode="false" android:label="Kid Watch"><meta-data android:name="isMonitoringTool" android:value="child_monitoring"/></application></manifest>' > /tmp/mon/AndroidManifest.xml
"${BT}aapt2" link -o /tmp/mon/u.apk -I "${PLAT}android.jar" --manifest /tmp/mon/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 && \
"${BT}apksigner" sign --ks app/horus-test.keystore --ks-pass pass:android --out /tmp/mon/s.apk /tmp/mon/u.apk && adb install /tmp/mon/s.apk
# one that calls itself company management but came from outside a store: the claim must not lower the finding
mkdir -p /tmp/work
printf '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.workwatch"><application android:hasCode="false" android:label="Work Watch"><meta-data android:name="isMonitoringTool" android:value="enterprise_management"/></application></manifest>' > /tmp/work/AndroidManifest.xml
"${BT}aapt2" link -o /tmp/work/u.apk -I "${PLAT}android.jar" --manifest /tmp/work/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 && \
"${BT}apksigner" sign --ks app/horus-test.keystore --ks-pass pass:android --out /tmp/work/s.apk /tmp/work/u.apk && adb install /tmp/work/s.apk
# an outside-store app that can act as a bank card (no code, only what the manifest declares)
mkdir -p /tmp/nfc/res/xml
printf '<host-apdu-service xmlns:android="http://schemas.android.com/apk/res/android" android:requireDeviceUnlock="false"><aid-group android:category="payment"><aid-filter android:name="325041592E5359532E4444463031"/></aid-group></host-apdu-service>' > /tmp/nfc/res/xml/apdu.xml
printf '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.cardrelay"><uses-permission android:name="android.permission.NFC"/><uses-permission android:name="android.permission.INTERNET"/><application android:hasCode="false" android:label="Card Check"><service android:name=".S" android:exported="true" android:permission="android.permission.BIND_NFC_SERVICE"><intent-filter><action android:name="android.nfc.cardemulation.action.HOST_APDU_SERVICE"/></intent-filter><meta-data android:name="android.nfc.cardemulation.host_apdu_service" android:resource="@xml/apdu"/></service></application></manifest>' > /tmp/nfc/AndroidManifest.xml
"${BT}aapt2" compile --dir /tmp/nfc/res -o /tmp/nfc/r.zip && \
"${BT}aapt2" link -o /tmp/nfc/u.apk -I "${PLAT}android.jar" --manifest /tmp/nfc/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 /tmp/nfc/r.zip && \
"${BT}apksigner" sign --ks app/horus-test.keystore --ks-pass pass:android --out /tmp/nfc/s.apk /tmp/nfc/u.apk && adb install /tmp/nfc/s.apk
adb logcat -c
adb shell am start -n $A --es horus_lang en --ez horus_dump true
sleep 15
# the outside-store installs above reached the notification shade by name, and a tap opens that alert's details
adb shell dumpsys notification --noredact | grep -o "android.title=String (.*)" | sort -u | sed 's/^/notification /' > shots/notifications.txt || true
adb shell am start -n $A --es horus_lang en --ez horus_lastalert true
shot 46-alert-details 3
adb shell am start -n $A --es horus_lang en --ez horus_studio true
sleep 3
# QR check: a PNG with a scam link is read like a shared picture (the link fills the field, nothing is opened)
adb shell am start -n $A --es horus_lang eg --ez horus_qrfile true
shot 44-qr-eg 4
# app check before installing: the test apps' own APK files are read like shared files
adb shell am start -n $A --es horus_lang eg --es horus_apkof com.example.fakepay
shot 45-apk-eg 5
adb shell am start -n $A --es horus_apkof com.gbwhatsapp
sleep 4
# a harmless app built like a dropper: its screens have no code in the file, and another app is hidden under an ordinary name
mkdir -p /tmp/pack/assets /tmp/pack/dex && cp app-debug.apk /tmp/pack/assets/theme.bin
printf 'package com.example.packed; public class Loader {}' > /tmp/pack/Loader.java
printf '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.packed"><uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES"/><application android:label="Free Player"><activity android:name=".Main" android:exported="false"/><service android:name=".Work" android:exported="false"/></application></manifest>' > /tmp/pack/AndroidManifest.xml
javac --release 11 -d /tmp/pack /tmp/pack/Loader.java && "${BT}d8" --min-api 26 --output /tmp/pack/dex /tmp/pack/com/example/packed/Loader.class && \
"${BT}aapt2" link -o /tmp/pack/u.apk -I "${PLAT}android.jar" -A /tmp/pack/assets --manifest /tmp/pack/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 && \
(cd /tmp/pack/dex && zip -q ../u.apk classes.dex) && "${BT}zipalign" -f 4 /tmp/pack/u.apk /tmp/pack/z.apk && \
"${BT}apksigner" sign --ks app/horus-test.keystore --ks-pass pass:android --out /tmp/pack/s.apk /tmp/pack/z.apk && adb install /tmp/pack/s.apk
adb shell am start -n $A --es horus_lang eg --es horus_apkof com.example.packed
shot 47-apk-packed-eg 6
adb uninstall com.example.packed || true
# links tapped in other apps (Horus Shield chosen as the browser): instant check for fake bank and wallet sites
adb shell am start -n $A --es horus_lang en --ez horus_lookalike true
sleep 3
adb shell am start -a android.intent.action.VIEW -d "https://c1beg-online.com/login" -n $A --es horus_lang eg
shot 40-tapped-fake-eg 4
adb shell am start -a android.intent.action.VIEW -d "https://www.google.com/" -n $A --es horus_lang eg
shot 41-tapped-ok-eg 4
adb shell input swipe 160 560 160 120 400
shot 41b-link-guard-eg 2
adb shell am start -a android.intent.action.VIEW -d "https://banquemlsr.com/" -n $A --es horus_lang en
shot 42-tapped-fake-en 4
adb shell am start -a android.intent.action.VIEW -d "https://banquemlsr.com/" -n $A --es horus_lang ar
shot 42b-tapped-fake-ar 4
# a shared message (after logcat -c, so the asserts below see it): its words are read on the phone; a scam asks for the code, a real bank SMS is not flagged
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'أنا من خدمة عملاء واتساب، حسابك هيتقفل. ابعتلي الكود اللي وصلك في رسالة'" -n $A --es horus_lang eg
shot 43-message-scam-eg 4
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'تم خصم 350.00 جنيه من بطاقتك المنتهية بـ 4417 لدى كارفور. للاستفسار 19623'" -n $A --es horus_lang en
shot 43b-message-ok-en 4
# a link shared alone is not a message: no verdict about "the message" shows before the link is checked
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "https://c1beg-online.com/login" -n $A --es horus_lang eg
shot 43c-link-alone-eg 3
adb shell am start -n $A --es horus_lang eg --es horus_screen scammed
sleep 3
tapt "حوّلت فلوس"
shot 51-scammed-eg 2
# the monthly account review, and its reminder reaches the notification shade
adb shell am start -n $A --es horus_lang eg --es horus_screen accounts
shot 50-accounts-eg 3
adb shell am start -n $A --es horus_lang en --ez horus_acctremind true
sleep 2
adb shell dumpsys notification --noredact | grep -o "android.title=String (Time to review.*)" | sed 's/^/notification /' >> shots/notifications.txt || true
# the map of eyes: the outside-store loan app that may read the contacts is on it
adb shell am start -n $A --es horus_lang eg --es horus_screen eyes
shot 49-eyes-eg 6
# the report opens each of its three questions, and the list of every step
adb shell am start -n $A --es horus_lang eg --ez horus_autoscan true
shot 53-report-eg 25
q() { adb shell am start -n $A --es horus_question $1; shot 53-$1-eg 5; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  if grep -q "$2" /tmp/ui.xml; then echo "report-question $1 shown" >> shots/notifications.txt; fi; adb shell input swipe 160 560 160 120 400; shot 53-$1-eg-2 2; }
# one field: what is pasted is told apart, and "I need help" lists its four pages
adb shell am start -n $A --es horus_screen helpme; shot 54-helpme-eg 3
adb shell am start -n $A --es horus_lang en --es horus_screen send; shot 54-send-en 3
tapt "Paste here"; sleep 1; adb shell input text "send%sme%sthe%scode%sfrom%syour%sbank"; sleep 1; adb shell input keyevent 111; tapt "Check"; shot 54-send-words 4
adb shell am start -n $A --es horus_lang eg --es horus_screen home; sleep 2
q spy "حد بيتجسس عليك"; q money "فلوسك في أمان"; q doors "الغريب يقدر يدخل منين"; q all "كل الخطوات بالترتيب"
# Horus Pause: a real (emulated) call is answered, then a wallet app is opened. No code in the test app: its screen is
# Android's own empty Activity. Without the call the same app must not warn.
mkdir -p /tmp/pause
printf '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="io.telda.app"><application android:hasCode="false" android:label="Telda"><activity android:name="android.app.Activity" android:exported="true"/></application></manifest>' > /tmp/pause/AndroidManifest.xml
"${BT}aapt2" link -o /tmp/pause/u.apk -I "${PLAT}android.jar" --manifest /tmp/pause/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 && \
"${BT}apksigner" sign --ks app/horus-test.keystore --ks-pass pass:android --out /tmp/pause/s.apk /tmp/pause/u.apk && adb install /tmp/pause/s.apk
adb shell appops set $P GET_USAGE_STATS allow
adb shell am start -n io.telda.app/android.app.Activity
sleep 8
adb shell log -t HorusTest "pause-call-starts"
adb shell input keyevent KEYCODE_HOME
adb emu gsm call 01000000000
sleep 5
adb shell input keyevent KEYCODE_CALL
sleep 5
adb shell dumpsys audio | grep -m1 -i "mode" || true
adb shell am start -n io.telda.app/android.app.Activity
shot 47-pause-call 3
sleep 4
adb emu gsm cancel 01000000000
sleep 3
# the repair witness reads the same log: the wallet app opened a moment ago must be in it
adb shell am start -n $A --es horus_lang eg --ez horus_repairwatch true --es horus_screen repair
shot 48-repair-witness-eg 4
adb shell appops set $P GET_USAGE_STATS default
adb uninstall io.telda.app || true
adb uninstall com.example.cardrelay || true
adb uninstall com.example.sulfa || true
adb uninstall com.example.kidwatch || true
adb uninstall com.example.workwatch || true
# network watch: allow the VPN as the person would, start it, look up a name it treats as a control server, stop it
adb shell appops set $P ACTIVATE_VPN allow
adb shell am start -n $A --es horus_lang en --ez horus_netwatch true
sleep 5
adb shell ping -c 1 -W 2 c2-test.horusict.com || true
sleep 4
# blocking on: the same name is answered "no such name" on the phone, so the ping cannot even resolve it
adb shell am start -n $A --ez horus_netblock true
sleep 2
adb shell ping -c 1 -W 2 c2-block.c2-test.horusict.com || true
sleep 3
adb shell am start -n $A --ez horus_netblock false
adb shell am start -n $A --es horus_lang en --ez horus_netwatch_off true
sleep 2
# bank and wallet apps go around the VPN, a fake does not: the InstaPay installed above came over USB, so it was inside.
# Now it is treated as genuine, and Android's own record of who the VPN applies to must leave its uid out.
bankuid=$(adb shell pm list packages -U com.egyptianbanks.instapay | tr -d '\r' | sed -n 's/.*uid:\([0-9]*\).*/\1/p' | head -1)
adb shell am start -n $A --es horus_lang en --ez horus_netwatch true --es horus_around com.egyptianbanks.instapay
sleep 5
adb shell dumpsys connectivity | tr -d '\r' > shots/vpn-uids.txt || true
python3 tools/vpn_uids.py shots/vpn-uids.txt "$bankuid" 2000 > shots/vpn-around.txt 2>&1 || true
adb shell am start -n $A --es horus_lang en --ez horus_netwatch_off true
sleep 2
adb logcat -d -s HorusTest > shots/features.txt || true
cat shots/welcome.txt shots/notifications.txt shots/vpn-around.txt >> shots/features.txt 2>/dev/null || true
cat shots/features.txt
adb shell am start -n $A --es horus_lang eg --es horus_screen bankapps
shot 31-bankapps-eg 6
adb shell am start -n $A --es horus_lang eg --ez horus_repaircompare true
shot 32-repair-eg 8
adb shell input swipe 160 560 160 160 500
shot 32b-repair-eg 2
adb shell am start -n $A --es horus_lang eg --es horus_screen whatsapp
shot 33-whatsapp-eg 3
adb shell input swipe 160 560 160 160 500
shot 33b-whatsapp-eg 2
# automatic tracker watch: starts as a location service from the open app, and stops when switched off
for x in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION BLUETOOTH_SCAN; do adb shell pm grant $P android.permission.$x || true; done
adb shell am start -n $A --es horus_lang eg --es horus_screen trackers --ez horus_trackerwatch true
shot 34d-trackerwatch-eg 5
adb shell dumpsys activity services $P > shots/trackerwatch.txt || true
if grep -A25 "TrackerWatchService" shots/trackerwatch.txt | grep -q "isForeground=true"; then TW=on; else TW=off; fi
adb shell am start -n $A --ez horus_trackerwatch_off true; sleep 3
if adb shell dumpsys activity services $P | grep -q "TrackerWatchService"; then TW="$TW still-running"; else TW="$TW stopped"; fi
adb shell am start -n $A --es horus_lang ar --es horus_screen trackers
shot 34-trackers-ar 3
adb shell am start -n $A --es horus_lang eg --es horus_screen radar
shot 34b-radar-eg 3
adb shell input swipe 160 560 160 200 500
shot 34c-radar-list-eg 2
adb shell input swipe 160 560 160 100 500
adb shell input swipe 160 560 160 100 500
shot 34e-radar-cards-eg 2
adb shell am start -n $A --es horus_lang eg --es horus_screen help
shot 35-help-eg 3
adb shell input swipe 160 560 160 160 500
shot 35b-help-eg 2
adb shell am start -n $A --es horus_lang en --es horus_screen help
shot 35c-help-en 3
adb shell am start -n $A --es horus_lang eg --es horus_screen scamreport
shot 36-report-eg 3
adb shell am start -n $A --es horus_lang en --ez horus_autoscan true
shot 37-result-fakes 20
adb shell input swipe 160 560 160 120 400
shot 37b-result-fakes 2
# the app is closed for good: the last report is still there when it opens again
adb shell am force-stop $P; adb shell am start -n $A --es horus_lang en --es horus_screen home; sleep 6
tapt "See what to do" || tapt "View report" || true
shot 37c-report-kept 3
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
if grep -q "Scan report" /tmp/ui.xml; then echo "report-kept after restart" >> shots/features.txt; fi
adb uninstall com.example.fakepay || true
adb uninstall com.egyptianbanks.instapay || true
adb uninstall com.gbwhatsapp || true
ALERT='{"active":true,"id":"smoke","level":"danger","text":{"msa":"تنبيه: رسائل مزيفة باسم البنك الأهلي تطلب كود التفعيل. لا تشاركه مع أحد.","eg":"تنبيه: رسايل مزيفة باسم البنك الأهلي بتطلب كود التفعيل. متقولوش لحد.","en":"Alert: fake messages in the name of NBE ask for your activation code. Never share it."}}'
adb shell am start -n $A --es horus_lang eg --es horus_screen home --es horus_alert "'$ALERT'"
shot 38-alert-eg 4
adb shell am start -n $A --es horus_lang eg --es horus_screen help
adb shell input swipe 160 560 160 120 400
shot 39-help-studio-eg 3
# Horus review's consent screen opens with every switch off, as the privacy policy says (read from the real screen)
adb shell am start -n $A --es horus_lang en --es horus_screen review
shot 52-review-consent 4
review_off() {
  for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/r.xml >/dev/null 2>&1; adb pull /sdcard/r.xml /tmp/r$i.xml >/dev/null 2>&1
    adb shell input swipe 160 520 160 260 600; sleep 1
  done
  python3 - <<'PY'
import xml.etree.ElementTree as E
on, off = 0, 0
for i in (1, 2, 3):
    nodes = [n for n in E.parse(f'/tmp/r{i}.xml').iter('node') if n.get('checkable') == 'true']
    on += sum(n.get('checked') == 'true' for n in nodes); off = max(off, len(nodes))
print("HorusTest review switches on=%d most-on-screen=%d" % (on, off))
PY
}
review_off >> shots/review.txt
adb shell am start -n $A --es horus_lang eg --es horus_screen review
shot 52b-review-consent-eg 4
# assertions: the build fails if a detection is missing
FAIL=0
need() { if grep -q "$1" shots/features.txt; then echo "PASS $1" >> shots/assert.txt; else echo "FAIL $1" >> shots/assert.txt; FAIL=1; fi; }
need "fake-finance:com.example.fakepay"
need "eg-official-outside:com.egyptianbanks.instapay"
need "finding HIGH nfc-relay:com.example.cardrelay"
need "finding HIGH loan-data:com.example.sulfa"
need "finding HIGH monitoring-tool:com.example.kidwatch"
need "finding HIGH monitoring-tool:com.example.workwatch"
need "eyes SCREEN=.* CONTACTS=[^ ]*com.example.sulfa"
need "whatsapp-mod:com.gbwhatsapp"
need "bankapp com.egyptianbanks.instapay OUTSIDE"
need "repair HIGH com.example.fakepay"
need "repair .* com.gbwhatsapp"
need "phone=01012345678"
need "bad=null"
need "dump-done"
if grep -qE "on=0 most-on-screen=[1-3]$" shots/review.txt; then echo "PASS review switches off" >> shots/assert.txt; else echo "FAIL review switches off: $(cat shots/review.txt)" >> shots/assert.txt; FAIL=1; fi
# the first-start screen showed once and Start left it, keeping the language
need "welcome shown lang="
need "welcome done lang="
# Horus Guard was running and caught the outside-store install the moment it happened
need "guard SIDELOAD alert=true com.example.fakepay"
# that alert was a phone notification that says what happened, and tapping it opened its details
need "notification .*outside"
need "alert opened SIDELOAD"
need "notification .*Time to review your accounts"
# Horus Pause: the wallet app opened during a call warned, and opened before the call it did not
need "guard-event CALL_BANK alert=true io.telda.app"
if sed '/pause-call-starts/,$d' shots/features.txt | grep -q "guard-event CALL_BANK"; then echo "FAIL pause warned without a call" >> shots/assert.txt; FAIL=1; fi
need "repairwatch private=.*io.telda.app:MONEY"
# network watch was up and saw which name was asked for (the shell asked, through the VPN's DNS)
need "netwatch on c2="
need "netwatch on c2=[0-9]* around=\[\]"
need "netwatch on c2=[0-9]* around=\[com.egyptianbanks.instapay\]"
need "vpn bank=outside other=inside"
need "netwatch hit c2-test.horusict.com"
need "netwatch blocked c2-block.c2-test.horusict.com"
# the security chip check ran; an emulator has no Google hardware root, so it must not be reported as confirmed
need "attest status=\(SOFTWARE\|UNTRUSTED\|UNSUPPORTED\) verdict="
need "studio override=Edited services keep=Reports"
# what the app loaded must match the Studio files, whatever the owner set in them
STUDIO_EXPECT=$(python3 - <<'PY'
import json, os, re
d = "app/src/main/assets/studio/"
f = json.load(open(d + "features.json"))
order = [x for x in f.get("homeOrder", []) if x]
h = [x for x in json.load(open(d + "helplines.json")) if re.fullmatch(r"[0-9+]{3,15}", str(x.get("number", "")))]
b = 14
if os.path.exists(d + "egapps.json"):
    b = len([x for x in json.load(open(d + "egapps.json")) if x.get("name", "").strip() and x.get("packages")]) or 14
bank = "true" if f.get("features", {}).get("bank", True) is not False else "false"
print(f"studio features={len(order)} helplines={len(h)} brands={b} bank={bank}")
PY
)
echo "expect: $STUDIO_EXPECT"
need "$STUDIO_EXPECT"
need "studio alert-parse=t1 inactive=null"
need "trackers cats=1,3,0,null,null,null moving=true still=false quick=false"
need "radar checks=15/15"
if [ "$TW" = "on stopped" ]; then echo "PASS tracker watch starts and stops" >> shots/assert.txt; else echo "FAIL tracker watch: $TW" >> shots/assert.txt; FAIL=1; fi
need "bank checks=15/15"
need "intel bloom=5/5"
need "link page=4/4"
need "qr checks=4/4"
need "qr LINK"
need "apk danger com.example.fakepay brand=InstaPay"
need "apk danger com.gbwhatsapp"
need "apk suspicious com.example.packed .*hidden=true carried=1 tampered=0"
need "apk danger com.example.fakepay .*hidden=false carried=0 tampered=0"
need "lookalike c1beg-online.com=cibeg.com banquemlsr.com=banquemisr.com instapay-eg.net=instapay.eg nbe-eg.verify-account.top=nbe.com.eg xn--nb-olc.com=nbe.com.eg xn--fwry-53d.com=fawry.com cibeg.com=none www.nbe.com.eg=none google.com=none orange-range.com=none www.facebook.com=none"
need "tapped lookalike c1beg-online.com as cibeg.com"
need "tapped clean"
need "shared danger secret"
# where a stranger could get in: the system's line is always there, and the SMS app and WebView were read with a version
need "sent link=false words=true"
need "shared null null link=true"
need "report-kept after restart"
need "door [A-Z]* Android"
for x in spy money doors all; do need "report-question $x shown"; done
need "question SPY [A-Z]* [0-9]"
need "question MONEY FAIL [1-9]"
need "door-app .* code=[1-9]"
need "shared none .*link=false"
cat shots/assert.txt
# Play screenshots at 1080x1920 (after the checks, so they cannot change a result)
bash tools/store-shots.sh || echo "store shots failed"
adb shell am start -n $A --ez horus_selftest true
sleep 6
adb logcat -d -s HorusSelfTest > shots/selftest.txt || true
adb shell dumpsys jobscheduler | grep -A3 "horusict" | head -20 > shots/jobs.txt
adb shell dumpsys package $P | grep -E "versionName|versionCode|targetSdk" > shots/package.txt
adb logcat -d -b crash | grep -iE "horusict|FATAL EXCEPTION" -A20 > shots/crash.txt || true
adb logcat -d | grep -iE "horusict|AndroidRuntime|FATAL" > shots/logcat.txt || true
pidof_out=$(adb shell pidof $P); echo "pid: $pidof_out" >> shots/package.txt
if grep -q "FATAL EXCEPTION" shots/crash.txt; then echo "FAIL crash" >> shots/assert.txt; FAIL=1; fi
# The build people get is optimised further than the debug build tested above (Android does not optimise a debuggable
# app), so it is opened here too before it can be published. On a pull request it has no signature: a copy is signed with
# the public test key, for this emulator only. On main the officially signed file is used as it is.
# Answers Android's own dialogs and settings pages, whichever is on the screen, until Horus Shield is back.
allow_all() {
  for i in $(seq 1 26); do
    sleep 2; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
    adb exec-out screencap -p > "shots/90c-step-$(printf %02d $i).png"
    if grep -q "permission_allow_foreground_only_button" /tmp/ui.xml; then tapt "permission_allow_foreground_only_button"
    elif grep -q "permission_allow_button" /tmp/ui.xml; then tapt "permission_allow_button"
    elif grep -q "Connection request" /tmp/ui.xml; then tapt "OK"
    elif grep -q "Set as default" /tmp/ui.xml; then tapt "Horus Shield"; sleep 1; tapt "Set as default"
    elif grep -q "Permit usage access" /tmp/ui.xml; then tapt "Permit usage access"; sleep 1; adb shell input keyevent BACK
    elif grep -q "Allow from this source" /tmp/ui.xml; then tapt "Allow from this source"; sleep 1; adb shell input keyevent BACK
    elif grep -q "Scan my phone\|Run a first scan" /tmp/ui.xml; then return 0
    elif grep -q "Try again" /tmp/ui.xml; then return 1
    elif grep -q 'text="Usage access"' /tmp/ui.xml; then
      # the list of every app: once ours is allowed, leave it; else open ours, scrolling to it
      if adb shell appops get $P GET_USAGE_STATS | grep -q "allow"; then adb shell input keyevent BACK; else tapt "Horus Shield" || adb shell input swipe 160 500 160 200 400; fi
    fi
  done; return 1
}
release_opens() {
  local f=app-release.apk
  [ -f $f ] || { echo "no app-release.apk"; return 1; }
  if ! "${BT}apksigner" verify $f >/dev/null 2>&1; then
    "${BT}zipalign" -f 4 $f /tmp/rel-z.apk && "${BT}apksigner" sign --ks app/horus-test.keystore --ks-pass pass:android --out /tmp/rel-s.apk /tmp/rel-z.apk || return 1
    f=/tmp/rel-s.apk
  fi
  adb uninstall $P; adb logcat -b crash -c
  adb install $f || return 1
  adb shell am start -n $A; shot 90-release-welcome 8
  tapt "Next" || return 1
  sleep 2; tapt "Select all" || return 1
  shot 90b-release-permissions 1
  tapt "Agree" || return 1
  allow_all
  shot 91-release-home 4
  # what Android itself says it allowed after "Select all" and "Agree"
  adb shell dumpsys package $P > /tmp/pk.txt
  for x in POST_NOTIFICATIONS ACCESS_FINE_LOCATION BLUETOOTH_SCAN; do
    if grep -q "$x: granted=true" /tmp/pk.txt; then echo "PASS first start $x" >> shots/assert.txt; else echo "FAIL first start $x" >> shots/assert.txt; FAIL=1; fi
  done
  for x in GET_USAGE_STATS REQUEST_INSTALL_PACKAGES ACTIVATE_VPN; do
    if adb shell appops get $P $x | grep -q "allow"; then echo "PASS first start $x" >> shots/assert.txt; else echo "FAIL first start $x" >> shots/assert.txt; FAIL=1; fi
  done
  if adb shell cmd role get-role-holders android.app.role.BROWSER | grep -q "$P"; then echo "PASS first start browser" >> shots/assert.txt; else echo "FAIL first start browser" >> shots/assert.txt; FAIL=1; fi
  # what other apps hand to it: a message, a web link and an app file each open a different part of the code
  adb shell "am start -n $A -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Your parcel is waiting, pay at https://egyptpost-pay.top/x'"; shot 92-release-message 5
  # then 600 random taps and swipes inside the app, the same ones every time
  adb shell monkey -p $P -s 7 --throttle 80 --pct-syskeys 0 --pct-appswitch 0 --ignore-security-exceptions 600 > shots/release-monkey.txt 2>&1
  adb shell am start -n $A; shot 93-release-end 4
  adb logcat -d -b crash | grep -iE "horusict|FATAL EXCEPTION" -A20 > shots/release-crash.txt || true
  ! grep -q "$P" shots/release-crash.txt && [ -n "$(adb shell pidof $P)" ]
}
if release_opens; then echo "PASS release build opens" >> shots/assert.txt; else echo "FAIL release build opens" >> shots/assert.txt; FAIL=1; cat shots/release-crash.txt; fi
exit $FAIL
