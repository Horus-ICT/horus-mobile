#!/bin/bash
# Runs the link-check benchmark on the CI emulator: installs the debug APK, hands it the labelled
# links, waits for the results and copies them back. tools/link_eval.py builds and scores the set.
set -x
P=com.horusict.shield
OUT=${1:-eval}
adb wait-for-device
adb install -r app-debug.apk
adb shell am start -n $P/.MainActivity
sleep 8
adb push "$OUT/eval-in.tsv" /data/local/tmp/eval-in.tsv
adb shell "run-as $P sh -c 'cat /data/local/tmp/eval-in.tsv > files/eval-in.tsv'" \
  || adb exec-in run-as $P sh -c 'cat > files/eval-in.tsv' < "$OUT/eval-in.tsv"
adb shell run-as $P ls -l files/
adb logcat -c
adb shell am start -n $P/.MainActivity --ez horus_linkeval true
for i in $(seq 1 240); do
  st=$(adb shell run-as $P cat files/eval-done 2>/dev/null | tr -d '\r')
  [ -n "$st" ] && break
  sleep 10
done
echo "status: $st"
adb exec-out run-as $P cat files/eval-out.tsv > "$OUT/eval-out.tsv"
echo "$st" > "$OUT/eval-status.txt"
adb logcat -d | grep -E "HorusTest|AndroidRuntime" | tail -40 > "$OUT/logcat.txt" || true
wc -l "$OUT/eval-out.tsv"
[ -s "$OUT/eval-out.tsv" ]
