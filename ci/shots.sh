#!/bin/bash
PKG=com.exemple.lecteuraudio
mkdir -p shots
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell mkdir -p /sdcard/Music/Test
adb push media/. /sdcard/Music/Test/
adb shell content call --uri content://media/ --method scan_volume --arg external_primary
sleep 25
for p in READ_MEDIA_AUDIO READ_MEDIA_VIDEO POST_NOTIFICATIONS ACCESS_FINE_LOCATION; do adb shell pm grant $PKG android.permission.$p; done
adb shell wm size 1280x600; adb shell wm density 200
ensure_landscape() {
  for r in 0 1 2 3; do
    adb shell wm user-rotation lock $r; sleep 3
    adb exec-out screencap -p > /tmp/probe.png
    if python3 -c "import struct,sys;d=open('/tmp/probe.png','rb').read(32);w,h=struct.unpack('>II',d[16:24]);sys.exit(0 if w>h else 1)"; then echo "paysage avec rotation $r"; return; fi
  done
}
ensure_landscape
sleep 3

setmode() { # JOUR | NUIT
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs; echo \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\" standalone=\\\"yes\\\" ?><map><string name=\\\"skin3\\\">VINYL</string><string name=\\\"mode2\\\">$1</string></map>\" > shared_prefs/theme.xml'"
}
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  python3 - "$1" <<'PY'
import re,sys,subprocess
x=open('/tmp/ui.xml',encoding='utf8').read()
found=None
for m in re.finditer(r'<node[^>]*>',x):
    n=m.group(0)
    t=re.search(r' text="([^"]*)"',n); d=re.search(r'content-desc="([^"]*)"',n)
    if (t and sys.argv[1] in t.group(1)) or (d and sys.argv[1] in d.group(1)):
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
        found=list(map(int,b.groups()))
if found: subprocess.run(['adb','shell','input','tap',str((found[0]+found[2])//2),str((found[1]+found[3])//2)]); print('tap',sys.argv[1],found)
else: print('introuvable',sys.argv[1])
PY
}

adb shell am force-stop $PKG; setmode NUIT
adb shell am start -n $PKG/.MainActivity; sleep 12
adb exec-out screencap -p > shots/01_demarrage_bibliotheque.png
ensure_landscape
tap_text "01"; sleep 4
adb shell input tap 600 525; sleep 5
adb exec-out screencap -p > shots/02_lecteur_nuit.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml shots/ui_lecteur.xml >/dev/null 2>&1
adb shell am force-stop $PKG; setmode JOUR
adb shell am start -n $PKG/.MainActivity; sleep 12
ensure_landscape
adb exec-out screencap -p > shots/03_redemarrage_jour.png
adb shell wm density 260
adb shell am force-stop $PKG; setmode NUIT
adb shell am start -n $PKG/.MainActivity; sleep 12
ensure_landscape
adb exec-out screencap -p > shots/04_ecran_voiture_nuit.png
adb shell wm density 200
home_library() { # l'appli rouvre sur le dernier lecteur : on remonte jusqu'à la bibliothèque
  adb shell am force-stop $PKG; setmode NUIT
  adb shell am start -n $PKG/.MainActivity; sleep 12
  ensure_landscape
  tap_text "Replier"; sleep 2
  adb shell input keyevent 4; sleep 3
}
home_library
adb exec-out screencap -p > shots/07_navigation.png
tap_text "Dossiers"; sleep 3
tap_text "Rechercher un dossier"; sleep 2
adb shell input text "01"; sleep 2
adb exec-out screencap -p > shots/05_dossiers_recherche.png
home_library
tap_text "Listes"; sleep 3
tap_text "Rechercher une liste"; sleep 2
adb exec-out screencap -p > shots/06_listes_recherche.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml shots/ui_listes.xml >/dev/null 2>&1
adb logcat -d -s AndroidRuntime:E > shots/crash.txt || true
[ -s shots/crash.txt ] || rm -f shots/crash.txt
adb shell dumpsys media.audio_flinger >/dev/null 2>&1
