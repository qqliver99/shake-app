#!/bin/sh
# Renders the ad. sh make.sh model.onnx voices.bin ad.mp4
# Needs Node with playwright, ffmpeg, and Python with kokoro-onnx, soundfile, scipy. The two voice files are on the kokoro-onnx releases page.
set -e
cd "$(dirname "$0")"; T=$(mktemp -d)
node render.cjs "$T"; node sounds.cjs "$T/fx.wav"; ${PYTHON:-python3} voice.py "$1" "$2" "$T"; ${PYTHON:-python3} mix.py "$T" "$T/fx.wav" "$T/sound.wav"
ffmpeg -y -loglevel error -framerate 30 -i "$T/f%04d.jpg" -i "$T/sound.wav" -c:v libx264 -crf 17 -pix_fmt yuv420p -c:a aac -b:a 192k -shortest -movflags +faststart "$3"
rm -r "$T"
