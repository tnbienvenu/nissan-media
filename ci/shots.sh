#!/bin/bash
mkdir -p shots
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell mkdir -p /sdcard/Music/Test
adb push media/. /sdcard/Music/Test/
for f in media/*.mp3; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Music/Test/$(basename $f)" >/dev/null; done
for p in READ_MEDIA_AUDIO READ_MEDIA_VIDEO POST_NOTIFICATIONS ACCESS_FINE_LOCATION; do adb shell pm grant com.exemple.lecteuraudio android.permission.$p; done
adb shell wm size 1280x600; adb shell wm density 200
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1
sleep 3
adb shell am start -n com.exemple.lecteuraudio/.MainActivity
sleep 10
adb exec-out screencap -p > shots/01_demarrage.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml shots/ui1.xml || true
adb logcat -d -s AndroidRuntime:E > shots/crash.txt || true
