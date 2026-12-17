#!/usr/bin/env bash
# Verify the module as packaged, including the Xposed entry point.
set -euo pipefail
apk=${1:?Pass the path to a signed GlassNav APK}
bt="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Set ANDROID_HOME}}/build-tools/${BUILD_TOOLS:-35.0.0}"
root=$(cd "$(dirname "$0")"/.. && pwd)
"$bt/apksigner" verify --verbose --print-certs "$apk"
"$bt/zipalign" -c -p 4 "$apk"
test "$("$bt/aapt2" dump permissions "$apk")" = 'package: dev.glassnav'
badging=$("$bt/aapt2" dump badging "$apk")
grep -F "package: name='dev.glassnav'" <<<"$badging"
grep -F "minSdkVersion:'33'" <<<"$badging"
grep -F "launchable-activity: name='dev.glassnav.Preview'" <<<"$badging"
if grep -q '^application-debuggable' <<<"$badging"; then
    echo 'Unexpected debuggable APK' >&2
    exit 1
fi
for file in xposed_init NOTICE.txt Apache-2.0.txt; do
    unzip -p "$apk" "assets/$file" | cmp - "$root/assets/$file"
done
grep -Fx 'dev.glassnav.Hook' "$root/assets/xposed_init"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
unzip -p "$apk" classes.dex >"$tmp/classes.dex"
"$bt/dexdump" "$tmp/classes.dex" | grep 'Class descriptor' >"$tmp/classes"
grep -F "'Ldev/glassnav/Hook;'" "$tmp/classes"
if grep -q 'Lde/robv/android/xposed/' "$tmp/classes"; then
    echo 'The compile-only Xposed API was bundled' >&2
    exit 1
fi
