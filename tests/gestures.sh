#!/usr/bin/env bash
# Verify Compose rows with a separate Create button at the end and in the middle.
set -euo pipefail
[[ ${ANDROID_SERIAL:-} =~ ^emulator-[0-9]+$ ]] || { echo 'Select the test emulator with ANDROID_SERIAL.' >&2; exit 1; }
function device { adb -s "$ANDROID_SERIAL" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
device shell wm size | tail -1 | grep -q 1080x2340
device shell wm density | tail -1 | grep -q 450
function focus {
    device shell dumpsys window | grep 'mCurrentFocus=' | grep -q 'dev.fixture/dev.fixture.Declarative'
}
function expect_row {
    focus
    local screen
    # Non-interactive adb shells may only print a status line for /dev/tty.
    screen=$(device shell '
        file=$(mktemp /data/local/tmp/glassnav.XXXXXX) || exit 1
        trap "rm -f $file" EXIT
        uiautomator dump "$file" >/dev/null && cat "$file"
    ')
    if [[ "$screen" != *"text=\"Chosen $1 • Actions $2\""* ]]; then
        echo "Expected tab $1 and action count $2" >&2
        exit 1
    fi
    focus
}
function check_row {
    local kind=$1 home=$2 next=$3 destination=$4 action=$5 index=$6 pid log
    device shell am start -W -S -n dev.fixture/.Declarative --es kind "$kind" >/dev/null
    sleep 2
    expect_row 0 0
    pid=$(device shell pidof -s dev.fixture | tr -d '\r')
    [[ $pid =~ ^[0-9]+$ ]]
    log=$(device logcat -d --pid="$pid" -s GlassNav:I)
    [[ $log == *"virtual / "* ]]
    device shell input swipe "$home" 2190 "$destination" 2190 750
    expect_row "$index" 0
    device shell input swipe "$destination" 2190 "$action" 2190 650
    expect_row "$index" 0
    device shell input tap "$action" 2190
    expect_row "$index" 1
    device shell input tap "$next" 2190
    expect_row 1 1
    [[ $(device shell pidof -s dev.fixture | tr -d '\r') == "$pid" ]]
    echo "$kind drag, action exclusion and direct taps passed"
}
check_row player 135 405 675 945 2
check_row social 108 324 972 540 4
