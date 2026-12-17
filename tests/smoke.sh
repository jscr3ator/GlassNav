#!/usr/bin/env bash
# Run only on the independent GlassNav fixture, scoped in a test emulator.
set -euo pipefail
[[ ${ANDROID_SERIAL:-} =~ ^emulator-[0-9]+$ ]] || { echo 'Set ANDROID_SERIAL to your emulator serial.' >&2; exit 1; }
function device {
    adb -s "$ANDROID_SERIAL" "$@"
}
[[ $(device shell getprop ro.kernel.qemu |tr -d '\r') == 1 ]]
device shell wm size |tail -1|grep -q '1080x2340'
device shell wm density |tail -1|grep -q '450'
function focus {
    device shell dumpsys window |grep 'mCurrentFocus=' |grep -q 'dev.fixture/'
}
for scene in turn islands roles recycled choices carousel canvas canvasChoices canvasAction player mutedPlayer video videoLate musicTabs playerOnly indicator rebuild social overlay clear covered layers page late caption painted pager secure inbox shade nativeShade tile grayDark compactShift; do
    activity=Native
    kind="$scene"
    case $scene in
        indicator|rebuild|social|caption|playerOnly|inbox|shade) activity=Declarative;;
        painted|pager|player|mutedPlayer|video|videoLate) activity=Journal;;
        musicTabs) activity=Declarative; kind=player;;
        nativeShade) activity=Journal; kind=shade;;
    esac
    device shell am start -W -S -n dev.fixture/."$activity" --es kind "$kind" >/dev/null
    if [[ $scene == rebuild ]]; then sleep 5.6; else sleep 1.5; fi
    focus
    pid=$(device shell pidof -s dev.fixture |tr -d '\r')
    [[ $pid =~ ^[0-9]+$ ]]
    if [[ $scene == layers ]]; then
        # Catch a late match while both 60-node overlays still cover the host.
        device logcat -d --pid="$pid" -s GlassNav:I |grep -q 'virtual / backdrop'
        sleep 3.4
    fi
    expected=1
    if [[ $scene == late ]]; then
        expected=2
        sleep 2
    fi
    if [[ $scene == canvas ]]; then
        # A translucent activity pauses the host without stopping it.
        # Dismissing it must reuse the same watcher and accept a new press.
        device shell am start -W -n dev.fixture/android.app.Activity >/dev/null
        sleep .7
        device shell dumpsys window | grep 'mCurrentFocus=' | grep -q 'dev.fixture/android.app.Activity'
        device shell input keyevent KEYCODE_BACK
        sleep .7
        device shell dumpsys window | grep 'mCurrentFocus=' | grep -q 'dev.fixture/dev.fixture.Native'
    fi
    if [[ $scene == pager ]]; then
        # The horizontal drag belongs to the icon strip. A second swipe
        # above the strip must still be handled by the test page.
        device shell input swipe 350 2215 915 2215 930
        before=$(device logcat -d --pid="$pid" -s GlassPager:I)
        [[ $before != *"Page intercepted"* ]]
        focus
        device shell input swipe 250 1150 880 1150 400
        after=$(device logcat -d --pid="$pid" -s GlassPager:I)
        [[ $after == *"Page intercepted"* ]]
        focus
        device shell input tap 918 2215
        sleep .85
    elif [[ $scene == choices || $scene == carousel || $scene == canvasChoices || $scene == secure || $scene == playerOnly ]]; then
        expected=0
    else
        x=410
        if [[ $scene == social ]]; then x=540; fi
        y=2155
        if [[ $scene == inbox || $scene == shade || $scene == nativeShade || $scene == tile || $scene == compactShift || $scene == grayDark ]]; then
            y=2210
            device shell input swipe 520 1620 520 1140 660
            focus
        fi
        device shell input swipe "$x" "$y" "$x" "$y" 1550
        for x in 690 955; do
            sleep .6
            focus
            device shell input tap "$x" "$y"
        done
        sleep 1
    fi
    [[ $(device shell pidof -s dev.fixture |tr -d '\r') == "$pid" ]]
    log=$(device logcat -d --pid="$pid" -s GlassNav:I AndroidRuntime:E)
    case $scene in
        video) [[ $log == *"native / video"* ]];;
        player|mutedPlayer|nativeShade) [[ $log == *"native / backdrop"* ]];;
        musicTabs|inbox|shade) [[ $log == *"virtual / edge"* ]];;
        tile|compactShift) [[ $log == *"native / edge"* ]];;
        overlay|clear|covered|layers|canvas|canvasAction) [[ $log == *"virtual / backdrop"* ]];;
        page) [[ $log == *"virtual / edge"* ]];;
        late) [[ $log == *"virtual / edge"*"virtual / backdrop"* ]];;
    esac
    count=$(grep -Ec '(native|virtual) / ' <<< "$log" || true)
    if [[ $log != *"Active in dev.fixture"* || $log == *"Skipped effect"* || $log == *"FATAL EXCEPTION"* || $count != "$expected" ]]; then
        printf '%s failed\n%s\n' "$scene" "$log" >&2
        exit 1
    fi
    printf '%s passed (%s attachments)\n' "$scene" "$count"
done
