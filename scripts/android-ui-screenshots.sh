#!/usr/bin/env bash
set -euo pipefail

# Run from the repository root with one connected test emulator.
export MSYS2_ARG_CONV_EXCL='*'
gradle=(bash ./gradlew)
if [[ "$OSTYPE" == msys* ]]; then
    gradle=(./gradlew.bat)
fi

settings_test=com.example.bamachat.ui.screen.SettingsNavigationDeviceTest
navigation_test="$settings_test#chatAndSettingsNavigationRemainsStableAcrossAllEntrypoints"
standard_tests="com.example.bamachat.AppScreenshotCaptureTest,com.example.bamachat.ui.screen.ChatProviderSwitcherTest#legacyChatProviderStatusNamesStandardExactlyOnce,com.example.bamachat.ui.component.BamaChatBottomNavTest#settingsDestinationUsesFullAccessibleNameAndRemainsSelectable,$navigation_test,com.example.bamachat.ui.screen.ChatRecapDialogTest"
narrow_tests="$settings_test#billingActionsStayReadableOnNarrowDisplay,$navigation_test,com.example.bamachat.ui.component.ChatModePickerTest"
screenshot_dir=/sdcard/Download/bamachat-screenshots

devices=$(adb devices | tr -d '\r' | awk 'NR > 1 && NF { print }')
if [[ ! "$devices" =~ ^emulator-[0-9]+[[:space:]]+device$ ||
      "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" != 34 ]]; then
    echo 'Connect exactly one Android 14 test emulator' >&2
    exit 1
fi

mkdir -p artifacts

run_tests() {
    local profile=$1 tests=$2
    shift 2
    local result=0
    mkdir -p "artifacts/$profile" || return 1
    "${gradle[@]}" :app:connectedDebugAndroidTest \
        "-Pandroid.testInstrumentationRunnerArguments.class=$tests" "$@" --stacktrace &
    gradle_pid=$!
    # A trapped signal interrupts Bash's wait immediately, unlike a foreground command.
    wait "$gradle_pid" || result=$?
    unset gradle_pid
    cp -R app/build/reports/androidTests app/build/outputs/androidTest-results "artifacts/$profile/" || result=1
    return "$result"
}

configure_narrow_display() {
    local density effective_size effective_density height width
    size=$(adb shell wm size | tr -d '\r')
    density=$(adb shell wm density | tr -d '\r')
    original_font=$(adb shell settings --user current get system font_scale | tr -d '\r')
    original_override=$(sed -n 's/^Override size: //p' <<< "$size")
    effective_size=${original_override:-$(sed -n 's/^Physical size: //p' <<< "$size")}
    effective_density=$(sed -n 's/^Override density: //p' <<< "$density")
    effective_density=${effective_density:-$(sed -n 's/^Physical density: //p' <<< "$density")}
    [[ "$effective_size" =~ ^[0-9]+x[0-9]+$ && "$effective_density" =~ ^[1-9][0-9]*$ ]]
    [[ "$original_font" == null || "$original_font" =~ ^[0-9]+([.][0-9]+)?$ ]]
    height=${effective_size#*x}
    width=$((320 * effective_density / 160))

    restore_required=true
    adb shell wm size "${width}x${height}"
    adb shell settings --user current put system font_scale 1.45
}

cleanup() {
    local result=$?
    local restored_size restored_font
    trap - EXIT
    trap '' HUP INT TERM
    if [[ -n "${gradle_pid:-}" ]]; then
        kill "$gradle_pid" 2>/dev/null || true
    fi
    if [[ "${restore_required:-false}" == true ]]; then
        adb shell wm size "${original_override:-reset}" || result=1
        if [[ "$original_font" == null ]]; then
            adb shell settings --user current delete system font_scale || result=1
        else
            adb shell settings --user current put system font_scale "$original_font" || result=1
        fi
        restored_size=$(adb shell wm size | tr -d '\r') || result=1
        restored_font=$(adb shell settings --user current get system font_scale | tr -d '\r') || result=1
        if [[ "$restored_size" != "$size" ]]; then
            printf 'Display size restoration mismatch. Expected: %s. Observed: %s\n' "$size" "$restored_size" >&2
            result=1
        fi
        # Android can persist the implicit 1.0 default after deleting font_scale.
        if [[ "$restored_font" != "$original_font" &&
              ! ( "$original_font" == null && "$restored_font" == 1.0 ) ]]; then
            printf 'Font scale restoration mismatch. Expected: %s. Observed: %s\n' "$original_font" "$restored_font" >&2
            result=1
        fi
    fi
    adb logcat -d > artifacts/logcat.txt || true
    exit "$result"
}

trap cleanup EXIT
trap 'exit 129' HUP
trap 'exit 130' INT
trap 'exit 143' TERM
result=0
run_tests standard "$standard_tests" || result=1
adb pull "$screenshot_dir" artifacts/screenshots || result=1
configure_narrow_display
run_tests narrow "$narrow_tests" '-Pandroid.testInstrumentationRunnerArguments.verifyNarrowDisplay=true' || result=1
exit "$result"
