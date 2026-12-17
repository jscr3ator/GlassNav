#!/usr/bin/env bash
# Verify a real Compose row with three destinations and a separate Create button.
set -euo pipefail
[[ ${ANDROID_SERIAL:-} =~ ^emulator-[0-9]+$ ]] || { echo 'Select the test emulator with ANDROID_SERIAL.' >&2; exit 1; }
function device { adb -s "$ANDROID_SERIAL" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
device shell wm size | tail -1 | grep -q 1080x2340
device shell wm density | tail -1 | grep -q 450
function focus {
    device shell dumpsys window | grep 'mCurrentFocus=' | grep -q 'dev.fixture/dev.fixture.Declarative'
}
function expect {
    focus
    local screen
    screen=$(device shell uiautomator dump /dev/tty)
    if [[ "$screen" != *"Chosen $1 "*"Actions $2\""* ]]; then
        echo "Expected tab $1 and action count $2" >&2
        exit 1
    fi
    focus
}
device shell am start -W -S -n dev.fixture/.Declarative --es kind player >/dev/null
sleep 2
expect 0 0
pid=$(device shell pidof -s dev.fixture | tr -d '\r')
[[ $pid =~ ^[0-9]+$ ]]
log=$(device logcat -d --pid="$pid" -s GlassNav:I)
[[ $log == *"virtual / edge"* ]]
device shell input swipe 135 2190 675 2190 750
expect 2 0
device shell input swipe 675 2190 945 2190 650
expect 2 0
device shell input tap 945 2190
expect 2 1
device shell input tap 405 2190
expect 1 1
[[ $(device shell pidof -s dev.fixture | tr -d '\r') == "$pid" ]]
echo 'Drag, action exclusion and direct taps passed'
