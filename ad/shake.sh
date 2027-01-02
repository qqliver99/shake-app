#!/bin/sh
# Renders the modern SHAKE!! ad. sh shake.sh three ad.mp4 (three: where the npm package "three" is; needs Playwright, ffmpeg, the Inter font and Python with numpy, scipy and soundfile; it takes several minutes)
set -e
T=$(mktemp -d); three=$(realpath "$1"); to=$(realpath "$2"); cd "$(dirname "$0")"
ffmpeg -loglevel error -i ../zero/res/raw/end_shake.mp4 -vn "$T/jingle.wav"; node shake.cjs "$T" "$three"; ${PYTHON:-python3} shake.py "$T/jingle.wav" "$T/sound.wav"
ffmpeg -y -loglevel error -framerate 30 -i "$T/f%04d.jpg" -i "$T/sound.wav" -c:v libx264 -crf 16 -pix_fmt yuv420p -c:a aac -b:a 192k -t 32 -movflags +faststart "$to"
rm -r "$T"
