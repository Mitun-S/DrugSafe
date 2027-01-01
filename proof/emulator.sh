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
# The emulator has a room with a picture on the wall. Hang a demo pack there and walk to it.
(ls "$SDK/emulator/resources/macros"; adb emu virtualscene-image wall "$PWD/demo/3_not_listed.jpg"; adb emu automation play "$SDK/emulator/resources/macros/Walk_to_image_room") 2>&1 | tee shots/room.txt || true
look() { adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; adb pull /sdcard/u.xml shots/scan.xml > /dev/null 2>&1; grep -oE 'text="[^"]+"' shots/scan.xml | tr '\n' ' '; echo; }
for i in 1 2; do sleep 8; adb exec-out screencap -p > shots/1_other_$i.png; done; echo "unlisted pack: $(look)"
# Keep it, close the app, open it again: is it still there, and is the file unreadable?
tap() { adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; adb pull /sdcard/u.xml shots/u.xml > /dev/null 2>&1; xy=$(python3 proof/where.py "$1" shots/u.xml); [ -n "$xy" ] && adb shell input tap $xy || { echo "NOT ON THE SCREEN: $1"; return 1; }; sleep 2; }
good=1; tap "Keep in My medicines" || good=0; adb exec-out screencap -p > shots/4_keep.png; tap "Name of the medicine" || true; adb shell input text Homepack; adb shell input keyevent 66; sleep 3; adb exec-out screencap -p > shots/4_mine.png
echo "kept: $(look)"; adb shell am force-stop $APP; adb shell am start -W -n $APP/.MainActivity > /dev/null; sleep 9; tap "My medicines" || good=0; adb exec-out screencap -p > shots/4_mine_again.png; again=$(look); echo "after a restart: $again"
grep -q Homepack <<< "$again" || { echo "THE KEPT MEDICINE IS GONE"; good=0; }
tap Recalls || good=0; adb exec-out screencap -p > shots/5_recalls.png; echo "recalls: $(look | cut -c1-300)"; tap Scan || good=0
adb emu virtualscene-image wall "$PWD/demo/1_listed_coldrif.jpg"
# The answer of the pack before stays, with its own batch and its own picture, until the person goes on. Then the listed pack is found.
sleep 8; stays=$(look); adb exec-out screencap -p > shots/1_stays.png; echo "another pack in view, nobody touched the screen: $stays"
grep -qE '"Not listed"' <<< "${stays//&#10;/ }" && ! grep -q "SR-13" <<< "$stays" || { echo "THE ANSWER DID NOT STAY"; good=0; }
tap "Scan next" || good=0
for i in 1 2; do sleep 6; adb exec-out screencap -p > shots/1_pack_$i.png; done; echo "after Scan next: $(look)"
adb shell uiautomator dump /sdcard/u.xml > /dev/null; adb pull /sdcard/u.xml shots/scan.xml > /dev/null
grep -oE 'text="[^"]+"' shots/scan.xml | tee shots/scan.txt; hidden=$(grep -cE '="Not( |&#10;)listed"' shots/scan.xml || true)
grep -qE '="(Match|Near( |&#10;)match)"' shots/scan.xml || { echo "NO WARNING FOR A LISTED PACK IN VIEW"; }
tap "I already took it" || good=0; adb exec-out screencap -p > shots/6_took.png; took=$(look); echo "took it: $took"; grep -q "Call 112" <<< "$took" || good=0
for i in 1 2; do adb shell input swipe 500 1800 500 500; sleep 1; done; tap Today || good=0; tap "Show the doctor" || good=0; adb exec-out screencap -p > shots/6_card.png; card=$(look); echo "card: $card"; grep -q "SR-13" <<< "$card" || good=0
adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1; echo "back again: $(look | cut -c1-120)"
# The ways beside the camera: type a batch, choose a photo, pass the list on.
adb emu virtualscene-image wall "$PWD/brain/build/frames/000.png" > /dev/null; sleep 1 # no medicine in view, else its answer covers the buttons
field() { tap "$1" || good=0; adb shell input text "$2"; adb shell input keyevent 111; sleep 1; }
adb shell am force-stop $APP; adb shell am start -W -n $APP/.MainActivity > /dev/null; sleep 9
tap "Type batch" || good=0; field Batch SR-13; tap Check || good=0; alone=$(look); adb exec-out screencap -p > shots/7_alone.png; echo "typed batch alone: $alone"; grep -q '"Match"' <<< "$alone" && { echo "A BATCH ALONE WAS CALLED MATCH"; good=0; }
adb shell input keyevent 4; sleep 1; field "Name of the medicine" Coldrif; field Expiry 04/2027; tap Check || good=0; adb exec-out screencap -p > shots/7_typed.png; typed=$(look); echo "typed with name and expiry: $typed"; grep -q '"Match"' <<< "$typed" || good=0
adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1
# Nothing in view is a medicine: no answer, and after eight seconds the ways out stand out. The button takes one picture of all that is in view.
sleep 9; things=$(look); adb exec-out screencap -p > shots/7_no_medicine.png; echo "no medicine in view: $things"; grep -qE '"(Match|Near( |&#10;)match|Not( |&#10;)listed)"' <<< "$things" && { echo "AN ANSWER WITHOUT A MEDICINE"; good=0; }; grep -q "Not found yet" <<< "$things" || { echo "NO WAY OUT WAS OFFERED"; good=0; }
tap "Take photo" || good=0; sleep 7; adb exec-out screencap -p > shots/7_taken.png; shot=$(look); echo "photo of no medicine: $shot"; grep -q "cannot be read" <<< "$shot" || { echo "THE PHOTO BUTTON SAID NOTHING"; good=0; }; adb shell input keyevent 4; sleep 1
# A round for the whole box: one pack after another, each counted once, and then what to do with them.
adb shell am force-stop $APP; adb emu virtualscene-image wall "$PWD/demo/3_not_listed.jpg" > /dev/null; adb shell am start -W -n $APP/.MainActivity > /dev/null; sleep 9; tap "Whole box" || good=0
count() { for i in $(seq 1 12); do sleep 2; n=$(look); grep -qE "\"$1 packs?\"" <<< "$n" && { echo "$1 in the box after $((i * 2)) s or less"; return 0; }; done; echo "THE ROUND DID NOT COUNT $1: $n"; return 1; }
count 1 || good=0; adb exec-out screencap -p > shots/10_one.png; adb emu virtualscene-image wall "$PWD/demo/1_listed_coldrif.jpg" > /dev/null; count 2 || good=0; adb exec-out screencap -p > shots/10_two.png
adb emu virtualscene-image wall "$PWD/demo/3_not_listed.jpg" > /dev/null; sleep 8; again=$(look); adb exec-out screencap -p > shots/10_again.png; grep -qE '"2 packs"' <<< "$again" || { echo "THE SAME PACK WAS COUNTED TWICE: $again"; good=0; }
tap Done || good=0; sleep 2; adb exec-out screencap -p > shots/10_box.png; all=$(look); echo "the box: $all"; grep -q "Do not take" <<< "$all" && grep -q "SR-13" <<< "$all" || { echo "THE LISTED PACK IS NOT ON TOP OF THE BOX"; good=0; }
adb push demo/1_listed_coldrif.jpg /sdcard/Pictures/pack.jpg > /dev/null; adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/pack.jpg > /dev/null; sleep 3
tap "Choose photo" || good=0; sleep 3; adb exec-out screencap -p > shots/8_picker.png; adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; adb pull /sdcard/u.xml shots/picker.xml > /dev/null 2>&1
xy=$(python3 proof/where.py "Photo taken" shots/picker.xml content-desc); [ -n "$xy" ] && adb shell input tap $xy || echo "NO PHOTO IN THE PICKER"; sleep 9; adb exec-out screencap -p > shots/8_photo.png; photo=$(look); echo "chosen photo: $photo"; grep -q '"Match"' <<< "$photo" || { echo "THE CHOSEN PHOTO GAVE NO MATCH"; good=0; }
adb shell am force-stop $APP; adb shell am start -W -n $APP/.MainActivity > /dev/null; sleep 9; tap Recalls || good=0; tap "Pass the list on" || good=0; adb exec-out screencap -p > shots/9_pass.png; tap "Show my list" || good=0
for i in 1 2 3; do sleep 1; adb exec-out screencap -p > shots/9_show_$i.png; done; [ "$(md5sum shots/9_show_*.png | cut -d' ' -f1 | sort -u | wc -l)" = 3 ] || { echo "THE CODE DOES NOT MOVE"; good=0; }
adb shell input keyevent 4; sleep 2; tap "Take a list" || good=0; sleep 3
# The codes of another phone are hung on the wall one after another. This app already has that list, so it must read all of it and then say so.
t0=$(date +%s); taken=""; for f in brain/build/frames/*.png; do adb emu virtualscene-image wall "$PWD/$f" > /dev/null; sleep 0.9; case $f in *5.png) adb exec-out screencap -p > shots/9_take.png; taken=$(look); grep -q "already has" <<< "$taken" && break;; esac; done
echo "taking a list through the camera, $(( $(date +%s) - t0 )) s: $(look)"; adb exec-out screencap -p > shots/9_taken.png
adb emu virtualscene-image wall "$PWD/demo/1_listed_coldrif.jpg"
adb shell am force-stop $APP; adb shell am start -W -n $APP/.MainActivity --ez test true --ei scans 200 > /dev/null; sleep 11; adb exec-out screencap -p > shots/2_test.png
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
for i in $(seq 1 50); do sleep 10; adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; adb pull /sdcard/u.xml shots/u.xml > /dev/null 2>&1; grep -q 'text="Finished"' shots/u.xml && break; done
adb exec-out screencap -p > shots/3_result.png
grep -oE 'text="DrugSafe [^"]*"' shots/u.xml | sed 's/&#10;/\n/g' || echo "THE PHONE TEST DID NOT FINISH"
adb logcat -d > shots/log.txt; grep -E "FATAL EXCEPTION|Fatal signal" -A12 shots/log.txt | cut -c1-200 | head -30 || true
echo "from the start to the first camera picture:"; grep -oE "first camera picture [0-9]+ ms" shots/log.txt || true
[ "$good" = 1 ] || { echo "A SCREEN DID NOT WORK"; exit 1; }
[ "$hidden" = 0 ] || { echo "A LISTED PACK WAS CALLED NOT LISTED"; exit 1; }
n=$(grep -oE "[0-9]+ x MATCH SR-13" shots/u.xml | cut -d' ' -f1 | sort -n | tail -1); [ "${n:-0}" -ge 190 ] || { echo "THE LISTED PACK WAS MATCHED ONLY ${n:-0} OF 200 TIMES"; exit 1; }
grep -q "x NOT_LISTED" shots/u.xml && { echo "A LISTED PACK WAS CALLED NOT LISTED"; exit 1; }
adb shell pidof $APP > /dev/null && ! grep -qE "FATAL EXCEPTION|Fatal signal.*drugsafe" shots/log.txt && grep -q 'text="Finished"' shots/u.xml
