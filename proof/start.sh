#!/bin/bash
# Which way of starting shows the camera soonest? All builds on the same emulator, in turns, so a slow computer is slow for all of them.
set -e
SDK=$ANDROID_HOME; export PATH="$SDK/platform-tools:$SDK/emulator:$SDK/cmdline-tools/latest/bin:$PATH"
IMG="system-images;android-34;google_apis;x86_64"; APP=in.codersnextdoor.drugsafe; mkdir -p shots
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"; sudo chmod 666 /dev/kvm; nproc; grep -m1 'model name' /proc/cpuinfo
yes | sdkmanager --install "$IMG" emulator > /dev/null 2>&1 || true
echo no | avdmanager create avd -n t -k "$IMG" -d pixel_6 --force > /dev/null
emulator -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -camera-back virtualscene > shots/emulator.log 2>&1 &
timeout 240 adb wait-for-device shell 'while [ -z "$(getprop sys.boot_completed)" ]; do sleep 2; done'; sleep 30
once() { adb shell am force-stop $APP; sleep 2; adb logcat -c; adb shell am start -W -n $APP/.MainActivity > /dev/null; for i in $(seq 1 20); do sleep 1; adb logcat -d -s DrugSafe:I > shots/l.txt; grep -q "first reading" shots/l.txt && break; done; }
for round in 1 2 3 4 5; do for b in $BUILDS; do for how in installed compiled; do
  adb install -r -g builds/$b.apk > /dev/null; once # the first start after an install also unpacks things
  [ $how = compiled ] && { sleep 3; adb shell cmd package compile -m speed-profile -f $APP > /dev/null; }
  once; grep -oE "DrugSafe: .* [0-9]+ ms" shots/l.txt | sed -E "s/DrugSafe: (.*) ([0-9]+) ms/$b,$how,$round,\1,\2/" >> shots/start.csv
done; done; done
python3 proof/start.py shots/start.csv
