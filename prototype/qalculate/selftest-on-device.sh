#!/bin/sh
# Installs the APK on the connected device or emulator, runs its self-test and checks the result.
#   ./selftest-on-device.sh path/to/app.apk
set -eu
adb install -r "$1"
adb logcat -c
adb shell am start -W -n com.flickcalc.qprototype/.MainActivity --ez selftest true
tries=0
until adb logcat -d -s QalcSelfTest | grep -q 'SELFTEST '; do
    tries=$((tries + 1))
    if [ "$tries" -gt 90 ]; then
        adb logcat -d | tail -200
        echo "The self-test did not finish" >&2
        exit 1
    fi
    sleep 2
done
adb logcat -d -s QalcSelfTest | tee selftest.log
grep -q 'SELFTEST passed=[0-9]* failed=0 ' selftest.log
