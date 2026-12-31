#!/bin/sh
# Renders the creepy test pattern. sh creepy.sh model.onnx voices.bin creepy.mp4 (needs the same things as make.sh)
set -e
cd "$(dirname "$0")"; T=$(mktemp -d)
PAGE=creepy.html node render.cjs "$T" & ${PYTHON:-python3} creepy.py "$1" "$2" "$T/sound.wav"; wait $!
ffmpeg -y -loglevel error -framerate 30 -i "$T/f%04d.jpg" -i "$T/sound.wav" -c:v libx264 -crf 29 -pix_fmt yuv420p -c:a aac -b:a 192k -shortest -movflags +faststart "$3"
rm -r "$T"
