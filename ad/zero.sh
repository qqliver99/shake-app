#!/bin/sh
# Renders the SHAKE ZERO!! ad. sh zero.sh model.onnx voices.bin ad.mp4 (needs what make.sh needs; it takes a few minutes)
set -e
cd "$(dirname "$0")"; T=$(mktemp -d)
ffmpeg -loglevel error -i ../zero/res/raw/end_zero.mp4 -vn "$T/jingle.wav"; node zero.cjs "$T"; ${PYTHON:-python3} zero.py "$1" "$2" "$T/jingle.wav" "$T/sound.wav"
ffmpeg -y -loglevel error -framerate 30 -i "$T/f%04d.jpg" -i "$T/sound.wav" -c:v libx264 -crf 17 -pix_fmt yuv420p -c:a aac -b:a 192k -shortest -movflags +faststart "$3"
rm -r "$T"
