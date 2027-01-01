#!/usr/bin/env bash
# Fails if an APK asks to read shared storage, or for more of the location than
# the approximate one the user grants from a button. A plugin's manifest merges
# such permissions in unless the app's manifest removes them.
#
# Usage: verify-apk-permissions.sh <apk>...
# Needs ANDROID_HOME, for aapt2.
set -euo pipefail

[ $# -ge 1 ] || { echo "usage: $0 <apk>..." >&2; exit 2; }
aapt2=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
forbidden='android\.permission\.(READ_EXTERNAL_STORAGE|READ_MEDIA_[A-Z_]+|ACCESS_FINE_LOCATION|ACCESS_BACKGROUND_LOCATION)'
failed=0

for apk in "$@"; do
  permissions=$("$aapt2" dump permissions "$apk")
  echo "== $apk"
  echo "$permissions"
  if grep -qE "name='$forbidden'" <<<"$permissions"; then
    echo "::error::$apk asks for shared storage or a finer or background location"
    failed=1
  fi
done
exit "$failed"
