# Building and testing GlassNav

## Local build

Use Bash, JDK 17, curl, zip, unzip, sha256sum, Android SDK Platform 35 and Build Tools 35.0.0. Set `JAVA_HOME` and `ANDROID_HOME` to your installations. From the repository root, run

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.0"
bash build.sh debug
bash tests/check-apk.sh build/GlassNav-debug.apk
```

The module uses the Xposed API 82 JAR at compile time only. The script checks its SHA-256 before compiling, runs the JVM tests with assertions enabled, then packages and signs a local APK. The debug keystore is generated under `build/`. Its key is unique to that checkout. It cannot update the official APK.

## Signing

For your own distribution, use a dedicated single-key keystore outside the checkout. Set `GLASSNAV_KEYSTORE` to its absolute path and supply `GLASSNAV_PASS` through a local secret manager. Keep the signing key and its password backed up separately. Set `GLASSNAV_LINEAGE` only if you have a signing lineage for a planned key rotation.

```sh
bash build.sh release
bash tests/check-apk.sh build/GlassNav-release.apk
```

Official builds from 0.9.24-beta.1 use the SHA-256 signing certificate fingerprint below. Compare it with the **certificate** digest from `apksigner verify --print-certs`. The file checksum in a release covers the entire individual APK and changes with each build.

```text
ddc1bce46ec96f72ff91d6e67fd83dca18ca0ce091e4c87f639c384dc0b68fd7
```

The first beta includes a signed migration from the original 0.9.23 test certificate. Android can accept that upgrade in place. A build signed with an unrelated key cannot use this migration. After upgrading, remove the module from scope to turn off the effect. Android normally rejects an old test APK over the new release.

## Emulator tests

Use a dedicated Android emulator with a working Xposed framework. The optional fixture app uses Gradle 8.11.1, Android Gradle Plugin 8.7.3 and Kotlin 2.0.21. Use a fresh emulator for a local key, or install the signed release instead of the debug APK.

```sh
export ANDROID_SERIAL=emulator-5554  # replace with the test emulator serial
gradle -p tests/Fixture assembleDebug
adb -s "$ANDROID_SERIAL" install -r build/GlassNav-debug.apk
adb -s "$ANDROID_SERIAL" install -r tests/Fixture/build/outputs/apk/debug/GlassTest-debug.apk
```

Enable GlassNav for the test app `dev.fixture` in the framework manager. Use a portrait emulator at 1080 × 2340 and 450 dpi with gesture navigation. The tests launch the fixture repeatedly and send taps and swipes. Keep it in the foreground.

```sh
bash tests/smoke.sh
bash tests/gestures.sh
```

The smoke suite checks attachment counts, rendering paths, secure windows, scrolling, layout changes and crash logs. The gesture test reads the fixture's tab index and action count from UI Automator. It covers a four-slot player with Create at the end and a five-slot social row with Create in the middle. Dragging between destinations should select a tab. Dragging onto Create should leave the action count unchanged. Tapping Create should increment it once.

For a visual check, run one of these commands at a time.

```sh
adb -s "$ANDROID_SERIAL" shell am start -W -S -n dev.fixture/.Native --es kind lmsShort
adb -s "$ANDROID_SERIAL" shell am start -W -S -n dev.fixture/.Native --es kind compactShift
adb -s "$ANDROID_SERIAL" shell am start -W -S -n dev.fixture/.Journal --es kind pager
adb -s "$ANDROID_SERIAL" shell am start -W -S -n dev.fixture/.Declarative --es kind inbox
```

Check badge digits and selection after scrolling the dashboard, clearance under the Subscriptions label, pager swipes above the tab row and text reflections around Inbox.

## Verification

The host tests cover 58 navigation checks, spring motion, 6,400 simulated gestures and 20,012 layouts. The fit test reports 4,215 overflow cases, including 1,241 of the 10,000 randomized rows with label widths capped at 85% of the tab. Overflow means the measured artwork may extend beyond the inner pill. These synthetic counts do not estimate the failure rate in apps.

The signed 0.9.24-beta.1 build passed both Compose gesture scenarios on an Android 17 emulator. The original build could trigger Create on a drag because Compose exposed a generic clickable parent and put the button role on a child. The fix checks that role when committing a drag. The test app confirms that the action still works on a direct tap.

On a Galaxy S25+ running 0.9.23, the Spotify selection pill sometimes appeared only after the first tap. Speedtest reported a fit warning despite visible labels. YouTube Studio dropped frames during some transitions. Immich's Flutter Photos screen and Canva's Lite WebView kept their original navigation. Treat these as open limitations. Battery drain over extended use has not been measured.

## Code map

- `Hook` and `Watcher` handle activity lifetime, window eligibility and touch events.
- `Detector` and `NavRules` identify the tab row. `Indicators` measures app artwork and restores modified drawables on detach.
- `Glass` records the live backdrop. `Lens` uses Android RuntimeShader and RenderEffect. `Fit`, `Highlights` and `PillMotion` handle geometry and animation.
- `Preview` and `Landscape` provide the standalone demo.

The module uses two non-SDK members, `View.mRenderNode` and `AccessibilityNodeInfo.getChildId`. Android and OEM changes may limit access or affect compatibility.
