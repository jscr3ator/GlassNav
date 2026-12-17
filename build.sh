#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Set ANDROID_HOME to your SDK}}"
bt="$sdk/build-tools/${BUILD_TOOLS:-35.0.0}"
android="$sdk/platforms/android-35/android.jar"
[[ -z "${JAVA_HOME:-}" ]] || export PATH="$JAVA_HOME/bin:$PATH"
mode=${1:-debug}
lineage=()
case "$mode" in
    debug)
        ks=build/debug.p12
        export GLASSNAV_PASS=android
        out=build/GlassNav-debug.apk
        ;;
    release)
        ks=${GLASSNAV_KEYSTORE:?Set GLASSNAV_KEYSTORE to the release keystore}
        : "${GLASSNAV_PASS:?Set GLASSNAV_PASS for release signing}"
        [[ -f "$ks" && ! "$ks" -ef build/debug.p12 && ! "$ks" -ef build/local.p12 ]] || {
            echo 'Use a dedicated release keystore.' >&2
            exit 1
        }
        if [[ -n "${GLASSNAV_LINEAGE:-}" ]]; then
            lineage=(--lineage "$GLASSNAV_LINEAGE" --rotation-min-sdk-version 28)
        fi
        out=build/GlassNav-release.apk
        ;;
    *) echo 'Usage: bash build.sh [debug|release]' >&2; exit 2 ;;
esac
mkdir -p build
api=build/api-82.jar
if [[ ! -f "$api" ]]; then
    curl -fsSL --max-time 60 https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar -o "$api.tmp"
    mv "$api.tmp" "$api"
fi
echo "f48c635f1c7469fdec0e00ad2ea0b7a6b2f5b55065784a35b7ca3a84615e8e25  $api" | sha256sum -c -
tmp=$(mktemp -d "$PWD/build/compile.XXXXXX")
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/classes"
javac --release 17 -XDstringConcat=inline -cp "$android:$api" -d "$tmp/classes" src/dev/glassnav/*.java
javac --release 17 -cp "$tmp/classes" -d "$tmp" tests/RulesTest.java tests/PillMotionTest.java tests/TapStress.java tests/FitTest.java
java -ea -cp "$tmp:$tmp/classes" dev.glassnav.RulesTest
java -ea -cp "$tmp:$tmp/classes" dev.glassnav.PillMotionTest
java -ea -cp "$tmp:$tmp/classes" dev.glassnav.TapStress
java -ea -cp "$tmp:$tmp/classes" dev.glassnav.FitTest
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$bt/d8" --min-api 33 --lib "$android" --classpath "$api" --output "$tmp" "$tmp/classes.jar"
"$bt/aapt2" compile --dir res -o "$tmp/resources.zip"
"$bt/aapt2" link -I "$android" --manifest AndroidManifest.xml -A assets -o "$tmp/package.apk" "$tmp/resources.zip"
(cd "$tmp" && TZ=UTC touch -t 198001010000 classes.dex && TZ=UTC zip -Xq -0 package.apk classes.dex)
"$bt/zipalign" -f -p 4 "$tmp/package.apk" "$tmp/aligned.apk"
if [[ "$mode" = debug && ! -f "$ks" ]]; then
    (umask 077; keytool -genkeypair -keystore "$ks" -storepass:env GLASSNAV_PASS -alias glassnav -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=GlassNav local test')
fi
"$bt/apksigner" sign --ks "$ks" --ks-pass env:GLASSNAV_PASS "${lineage[@]}" \
    --v1-signing-enabled false --v2-signing-enabled false --v4-signing-enabled false \
    --debuggable-apk-permitted false --out "$tmp/signed.apk" "$tmp/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "$tmp/signed.apk"
"$bt/zipalign" -c -p 4 "$tmp/signed.apk"
mv "$tmp/signed.apk" "$out"
sha256sum "$out"
