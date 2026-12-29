#!/usr/bin/env bash
set -euo pipefail
image='system-images;android-35;google_apis;x86_64'
sdkmanager emulator "$image"
echo no | avdmanager create avd -n ff_smoke -k "$image" --force
sudo chgrp "$(id -gn)" /dev/kvm
sudo chmod g+rw /dev/kvm
"$ANDROID_HOME/emulator/emulator" -avd ff_smoke -no-window -no-audio -no-snapshot -gpu swiftshader_indirect -no-boot-anim &
pid=$!
trap 'kill "$pid" || true' EXIT
timeout 240 adb wait-for-device
timeout 300 bash -c 'until adb shell getprop sys.boot_completed | grep -q 1; do sleep 2; done'
adb shell input keyevent 82
adb shell svc wifi disable
adb shell svc data disable
adb install "$APK_PATH"
package=com.jonathha.ffgameoptimizer
adb shell am start -W -n "$package/com.example.MainActivity" | grep 'Status: ok'
sleep 8
adb shell pidof "$package"
adb shell dumpsys activity activities | grep -E "(topResumedActivity|mResumedActivity).*com[.]jonathha[.]ffgameoptimizer/"
