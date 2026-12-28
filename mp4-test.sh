#!/bin/sh
# Writes a test recording, cuts it at random places and plays every result with ffmpeg.
set -e
W=$(mktemp -d)
ffmpeg -v error -f lavfi -i testsrc2=s=640x360:r=30 -t 30 -c:v libx264 -bf 0 -g 60 -pix_fmt yuv420p "$W/v.h264"
ffmpeg -v error -f lavfi -i sine=r=44100 -t 30 -ac 1 -c:a aac -f adts "$W/a.aac"
javac -d "$W/c" app/src/main/java/id/enggar/hcam/Mp4.java Mp4Test.java
java -cp "$W/c" id.enggar.hcam.Mp4Test "$W/v.h264" "$W/a.aac" "$W"
length() { ffprobe -v error -show_entries format=duration -of csv=p=0 "$1"; }
for f in "$W"/full.mp4 "$W"/fixed*.mp4; do
  problem=$(ffmpeg -v warning -xerror -i "$f" -f null - 2>&1)
  if [ -n "$problem" ]; then echo "$f: $problem"; exit 1; fi
done
# Every recovered file must play. A raw file cut inside a fragment index (1% of the bytes) may not.
direct=0
for i in $(seq 0 39); do
  if ffmpeg -v error -i "$W/cut$i.mp4" -f null - 2>/dev/null; then direct=$((direct + 1)); fi
  size=$(stat -c %s "$W/cut$i.mp4")
  [ $((i % 13)) -eq 0 ] && echo "terpotong di $size byte: dipulihkan $(length "$W/fixed$i.mp4") detik"
done
echo "$direct dari 40 dapat diputar sebelum dipulihkan"
[ $direct -ge 36 ]
echo "utuh: $(length "$W/full.mp4") detik"
[ -n "$KEEP" ] && echo "$W" || rm -r "$W"
