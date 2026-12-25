#!/usr/bin/env bash
# Exercise the real runner with simulated ADB and Gradle on Linux.
set -euo pipefail
runner="$(cd "$(dirname "$0")" && pwd)/android-ui-screenshots.sh"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
export PATH="$tmp:$PATH"
mkdir -p app/build/{reports/androidTests,outputs/androidTest-results}

cat > adb <<'ADB'
#!/usr/bin/env bash
set -eu
case "$*" in
    devices) printf 'List of devices attached\nemulator-5554\tdevice\n' ;;
    'shell getprop ro.build.version.sdk') echo 34 ;;
    'shell wm density') echo 'Physical density: 440' ;;
    'shell wm size')
        echo 'Physical size: 1080x2340'
        if [[ $(<size) != reset ]]; then echo "Override size: $(<size)"; fi ;;
    'shell wm size '*) echo "$4" > size ;;
    'shell settings --user current get system font_scale') cat font ;;
    'shell settings --user current put system font_scale '*)
        if [[ $8 == 1.45 ]]; then echo "$8" > font; else echo "$observed" > font; fi ;;
    'shell settings --user current delete system font_scale') echo "$observed" > font ;;
    pull*|logcat*) ;;
    *) echo "Unexpected adb command: $*" >&2; exit 2 ;;
esac
ADB
chmod +x adb
cat > gradlew <<'GRADLE'
set -eu
if [[ $* == *verifyNarrowDisplay=true* ]]; then
    [[ $(<size) == 880x2340 && $(<font) == 1.45 ]]
    echo narrow >> calls
    exit "$test_exit"
fi
echo standard >> calls
GRADLE

check_restore() {
    local original=$1 override=$2 expected=$5 actual=0
    export observed=$3 test_exit=$4
    echo "$original" > font
    echo "$override" > size
    : > calls
    bash "$runner" > log 2>&1 || actual=$?
    if [[ $actual != "$expected" || $(<size) != "$override" || $(<font) != "$observed" ||
          $(<calls) != $'standard\nnarrow' ]]; then
        cat log >&2
        echo "Failed: $* (exit $actual)" >&2
        exit 1
    fi
    echo "PASS: $*"
}

# Original font, size override, font readback, narrow test exit, expected runner exit.
check_restore null reset null 0 0
check_restore null reset 1.0 0 0
check_restore 1.2 960x2340 1.2 0 0
check_restore 1.2 960x2340 1.2 1 1
check_restore 1.2 reset 1.0 0 1
grep -q 'Font scale restoration mismatch' log
check_restore null reset 1.45 0 1
grep -q 'Font scale restoration mismatch' log
