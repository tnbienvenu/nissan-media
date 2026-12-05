#!/bin/bash
set -e
mkdir -p media
i=0
for t in "Tu es le Dieu d'Israël|Artiste B" "Naviguer le monde|Artiste A" "Jésus sauve|Artiste C" "Gloire à ton nom|Artiste D" "Béni soit l'Éternel|Artiste E" "Chant de victoire|Artiste F" "Ma force|Artiste G"; do
  i=$((i+1)); title="${t%%|*}"; artist="${t##*|}"
  ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=$((300+i*60)):duration=240" -f lavfi -i "color=c=0x$((i*2))a$((9-i))c60:s=500x500" \
    -frames:v 1 -map 0:a -map 1:v -c:a libmp3lame -c:v mjpeg -id3v2_version 3 \
    -metadata title="$title" -metadata artist="$artist" -metadata album="Album test" -metadata track=$i "media/0$i.mp3"
done
