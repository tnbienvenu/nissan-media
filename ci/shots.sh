#!/bin/bash
PKG=com.exemple.lecteuraudio
mkdir -p shots
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell mkdir -p /sdcard/Music/Test
adb push media/. /sdcard/Music/Test/
adb shell content call --uri content://media/ --method scan_volume --arg external_primary
sleep 8
for p in READ_MEDIA_AUDIO READ_MEDIA_VIDEO POST_NOTIFICATIONS ACCESS_FINE_LOCATION; do adb shell pm grant $PKG android.permission.$p; done
adb shell wm size 1280x600; adb shell wm density 200
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1
sleep 3

setmode() { # JOUR | NUIT
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs; echo \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\" standalone=\\\"yes\\\" ?><map><string name=\\\"skin3\\\">VINYL</string><string name=\\\"mode\\\">$1</string></map>\" > shared_prefs/theme.xml'"
}
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  python3 - "$1" <<'PY'
import re,sys,subprocess
x=open('/tmp/ui.xml',encoding='utf8').read()
for m in re.finditer(r'<node[^>]*>',x):
    n=m.group(0)
    t=re.search(r' text="([^"]*)"',n); d=re.search(r'content-desc="([^"]*)"',n)
    if (t and sys.argv[1] in t.group(1)) or (d and sys.argv[1] in d.group(1)):
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
        a=list(map(int,b.groups())); subprocess.run(['adb','shell','input','tap',str((a[0]+a[2])//2),str((a[1]+a[3])//2)]); print('tap',sys.argv[1]); break
else: print('introuvable',sys.argv[1])
PY
}

adb shell am force-stop $PKG; setmode NUIT
adb shell am start -n $PKG/.MainActivity; sleep 12
adb exec-out screencap -p > shots/01_demarrage_bibliotheque.png
tap_text "Tu es le Dieu"; sleep 5
adb exec-out screencap -p > shots/02_lecteur_nuit.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml shots/ui_lecteur.xml >/dev/null 2>&1
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am force-stop $PKG; setmode JOUR
adb shell am start -n $PKG/.MainActivity; sleep 12
adb exec-out screencap -p > shots/03_redemarrage_jour.png
adb logcat -d -s AndroidRuntime:E > shots/crash.txt || true
[ -s shots/crash.txt ] || rm -f shots/crash.txt
adb shell dumpsys media.audio_flinger >/dev/null 2>&1
