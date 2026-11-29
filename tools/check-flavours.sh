#!/bin/bash
# Checks the merged manifests of the two builds after gradle has run:
#   play   must NOT ask to install packages and must NOT have the FileProvider (Google Play policy:
#          REQUEST_INSTALL_PACKAGES is not allowed for self-updating).
#   direct must still have both (self-update keeps working for people on the GitHub APK).
# Run from the repo root, after any task that builds a play and a direct variant.
set -u
FAIL=0
manifest() {  # $1 = variant name, e.g. playDebug
  find app/build/intermediates -path "*merged_manifest*" -path "*$1*" -name AndroidManifest.xml 2>/dev/null | head -1
}
check() {  # $1 = flavour, $2 = should the permission be there (yes/no)
  local m=""
  for bt in Release Debug; do m=$(manifest "$1$bt"); [ -n "$m" ] && break; done
  if [ -z "$m" ]; then echo "check-flavours: no merged manifest for $1 (was it built?)"; FAIL=1; return; fi
  for what in android.permission.REQUEST_INSTALL_PACKAGES androidx.core.content.FileProvider; do
    if grep -q "$what" "$m"; then has=yes; else has=no; fi
    if [ "$has" != "$2" ]; then echo "check-flavours: FAIL $1 has $what = $has, expected $2 ($m)"; FAIL=1
    else echo "check-flavours: ok   $1 $what = $has"; fi
  done
}
check play no
check direct yes
exit $FAIL
