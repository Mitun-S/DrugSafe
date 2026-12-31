#!/bin/bash
# Starts an Android emulator on GitHub, opens the app, runs the phone test and takes pictures of the screen.
set -e
SDK=$ANDROID_HOME; export PATH="$SDK/platform-tools:$SDK/emulator:$SDK/cmdline-tools/latest/bin:$PATH"
IMG="system-images;android-34;google_apis;x86_64"; APP=in.codersnextdoor.drugsafe; mkdir -p shots
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"
sudo chmod 666 /dev/kvm
yes | sdkmanager --install "$IMG" emulator > /dev/null 2>&1 || true
echo no | avdmanager create avd -n t -k "$IMG" -d pixel_6 --force > /dev/null
emulator -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -camera-back virtualscene > shots/emulator.log 2>&1 &
sleep 8; kill -0 $! 2>/dev/null || { cat shots/emulator.log; exit 1; }
timeout 240 adb wait-for-device shell 'while [ -z "$(getprop sys.boot_completed)" ]; do sleep 2; done'
adb install -g app/build/outputs/apk/release/app-release.apk
adb shell cmd connectivity airplane-mode enable
adb logcat -c
adb shell am start -W -n $APP/.MainActivity | tee shots/start.txt
sleep 15; adb exec-out screencap -p > shots/1_scan.png
adb shell input tap 160 200; sleep 5; adb exec-out screencap -p > shots/2_test.png
size=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); w=${size%x*}; h=${size#*x}
adb shell uiautomator dump /sdcard/u.xml > /dev/null; adb pull /sdcard/u.xml shots/u.xml > /dev/null
xy=$(python3 - <<'P'
import re
t = open("shots/u.xml", encoding="utf8").read()
m = re.search(r'text="Start"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
print((int(m[1]) + int(m[3])) // 2, (int(m[2]) + int(m[4])) // 2) if m else print("")
P
)
[ -n "$xy" ] && adb shell input tap $xy
for i in $(seq 1 14); do sleep 10; adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; adb pull /sdcard/u.xml shots/u.xml > /dev/null 2>&1; grep -q 'text="Finished"' shots/u.xml && break; done
adb exec-out screencap -p > shots/3_result.png
grep -oE 'text="DrugSafe [^"]*"' shots/u.xml | sed 's/&#10;/\n/g' || echo "THE PHONE TEST DID NOT FINISH"
adb logcat -d > shots/log.txt; grep -E "FATAL EXCEPTION|AndroidRuntime" -A12 shots/log.txt | head -40 || true
adb shell pidof $APP > /dev/null && ! grep -q "FATAL EXCEPTION" shots/log.txt && grep -q 'text="Finished"' shots/u.xml
