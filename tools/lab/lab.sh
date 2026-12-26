#!/usr/bin/env bash
# Horus detection lab. Run inside the isolated VM only:  bash lab.sh
# Downloads samples (kept in their password-protected zips), then judges them with the app's own rules with the network cut.
# Nothing is executed or installed. Only results/results.csv leaves the VM: fingerprints and verdicts, never a sample.
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd); APP=$HERE/../../app/src/main/java/com/horusict/shield; W=${LAB_DIR:-$HOME/lab}
N=${1:-300}   # samples per malware group, and clean apps
mkdir -p "$W"/{malware,clean,results,pack,build}
if [ -z "${LAB_TEST:-}" ]; then
  systemd-detect-virt -q || { echo "This is not a virtual machine. Stop."; exit 1; }
  echo "1/5 tools"; sudo apt-get -qq update; sudo apt-get -qq install -y python3-venv openjdk-21-jre-headless unzip curl >/dev/null
  [ -d "$W/venv" ] || python3 -m venv "$W/venv"; "$W/venv/bin/pip" -q install androguard==4.1.4 pyzipper==0.3.6
  if [ ! -d "$W/kotlinc" ]; then curl -sfL -o "$W/k.zip" https://github.com/JetBrains/kotlin/releases/download/v2.0.21/kotlin-compiler-2.0.21.zip; unzip -q "$W/k.zip" -d "$W"; rm "$W/k.zip"; fi
  PY="$W/venv/bin/python"; K=$W/kotlinc; CUT="sudo unshare -n sudo -u $USER"
else PY=python3; K=/opt/kt/kotlinc; CUT="unshare -n"; fi
echo "2/5 the app's rules"
"$PY" "$HERE/cut.py" "$APP/Intel.kt" "$W/build/IntelData.kt"
"$K/bin/kotlinc" -nowarn -d "$W/build/out" "$HERE"/stubs/*.kt "$HERE/Lab.kt" "$W/build/IntelData.kt" "$APP"/{ApkCheck,ApkFile,EgApps,Doors,Model,LoanRules,UrlCheck}.kt
[ -s "$W/pack/pack.json" ] || curl -sfL "${LAB_PACK:-https://github.com/Horus-ICT/horus-intel/releases/download/intel/horus-intel-phone.json.gz}" | gunzip > "$W/pack/pack.json"
echo "3/5 clean apps (F-Droid)";      "$PY" "$HERE/get.py" clean "$W" "$N"
echo "4/5 malware (MalwareBazaar)";   "$PY" "$HERE/get.py" malware "$W" "$N"
echo "5/5 judging, network cut";      $CUT env JAVA="${JAVA:-java}" CP="$W/build/out:$K/lib/kotlin-stdlib.jar:$K/lib/kotlin-reflect.jar" "$PY" "$HERE/judge.py" "$W"
