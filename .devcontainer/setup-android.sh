#!/usr/bin/env bash
# Installs the Android SDK pieces the app needs (same versions as CI), once, when the codespace is created.
# The download is pinned to one version and checked against its SHA-256, so a changed file stops the setup.
set -euo pipefail

SDK="${ANDROID_HOME:-$HOME/android-sdk}"
TOOLS_ZIP="commandlinetools-linux-11076708_latest.zip"
TOOLS_SHA256="2d2d50857e4eb553af5a6dc3ad507a17adf43d115264b1afc116f95c92e5e258"

if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  tmp="$(mktemp -d)"
  curl -fsSL "https://dl.google.com/android/repository/$TOOLS_ZIP" -o "$tmp/tools.zip"
  echo "$TOOLS_SHA256  $tmp/tools.zip" | sha256sum -c - || {
    echo "Android command-line tools checksum mismatch: stopping. Check the file on developer.android.com." >&2
    exit 1
  }
  mkdir -p "$SDK/cmdline-tools"
  unzip -q "$tmp/tools.zip" -d "$tmp"
  mv "$tmp/cmdline-tools" "$SDK/cmdline-tools/latest"
  rm -rf "$tmp"
fi

SDKM="$SDK/cmdline-tools/latest/bin/sdkmanager"
# Opening a codespace for this repository means you accept the Android SDK licence, as Android Studio asks.
yes | "$SDKM" --sdk_root="$SDK" --licenses > /dev/null
"$SDKM" --sdk_root="$SDK" "platform-tools" "platforms;android-37.1" "build-tools;36.0.0"

echo "sdk.dir=$SDK" > local.properties
echo
echo "Ready. Try:  gradle testDirectDebugUnitTest   then   gradle assembleDirectDebug"
