#!/bin/bash
# Makes SHAKE-ZERO.apk. Gradle can't make apps for Android 2.0 any more, so this uses the tools one by one.
# Needs: ANDROID_HOME (platform android-35, build-tools 35), API5 (android.jar of platform android-5), signing.properties and its key next to this file.
set -euo pipefail
cd "$(dirname "$0")"; OUT=${1:-$PWD/SHAKE-ZERO.apk}; T=$ANDROID_HOME/build-tools/35.0.0; NEW=$ANDROID_HOME/platforms/android-35/android.jar; W=$(mktemp -d); trap 'rm -r "$W"' EXIT; mkdir "$W/gen" "$W/old" "$W/new" "$W/dex"
# the update video's music isn't in the repository; without it the video is silent
if [ -f ../public/intro.mp3 ]; then mkdir -p res/raw; cp ../public/intro.mp3 res/raw/intro.mp3; fi
# the old aapt, and text as UTF-16: Android 2.0 can't read the tables the newer ones make
"$T/aapt" package -f -m --utf16 -M AndroidManifest.xml -S res -A assets -I "$NEW" -J "$W/gen" -F "$W/a.apk"
S=src/app/shake/zero; J="javac -nowarn -Xlint:-options -encoding UTF-8 -source 8 -target 8"
# only New, Call and Answer may use anything newer than 2.0
$J -bootclasspath "$API5" -d "$W/old" $S/Old.java $S/Wire.java $S/Pipe.java
$J -bootclasspath "$T/core-lambda-stubs.jar:$NEW" -cp "$W/old" -d "$W/new" $S/New.java $S/Call.java $S/Answer.java
$J -bootclasspath "$API5:$T/core-lambda-stubs.jar" -cp "$W/new" -d "$W/old" "$W"/gen/app/shake/zero/R.java $(ls $S/*.java | grep -Ev "/(New|Call|Answer).java")
"$T/d8" --release --min-api 5 --lib "$NEW" --output "$W/dex" $(find "$W/old" "$W/new" -name '*.class')
# aapt labels every picture made for a screen kind "version 4 and up", and Android 2.0 reads that as "only version 4": take the label off
mkdir "$W/t"; (cd "$W/t" && unzip -q "$W/a.apk" resources.arsc && python3 -I - <<'PY' && "$T/aapt" remove "$W/a.apk" resources.arsc >/dev/null && "$T/aapt" add -0 arsc "$W/a.apk" resources.arsc >/dev/null)
import struct
b = bytearray(open('resources.arsc', 'rb').read())
def walk(at, end):
    while at < end:
        kind, head, size = struct.unpack_from('<HHI', b, at)
        if kind in (2, 0x200): walk(at + head, at + size)
        elif kind == 0x201 and b[at + 44] == 4: b[at + 44] = 0
        at += size
walk(0, len(b)); open('resources.arsc', 'wb').write(b)
PY
(cd "$W/dex" && "$T/aapt" add "$W/a.apk" classes.dex >/dev/null)
# the video engine, if native/build.sh has made it; without it there are no filters or video editing. They need today's date: an old phone keeps the one it has when size and date are the same
if [ -d libs ]; then mkdir "$W/n"; cp -r libs "$W/n/lib"; (cd "$W/n" && find lib -name '*.so' -exec touch {} + && zip -qX "$W/a.apk" $(find lib -name '*.so')); fi
"$T/zipalign" -f 4 "$W/a.apk" "$W/b.apk"
get() { sed -n "s/^$1=//p" signing.properties; }
PASS=$(get password) "$T/apksigner" sign --ks "$(get file)" --ks-key-alias "$(get alias)" --ks-pass env:PASS --min-sdk-version 5 --v1-signing-enabled true --out "$OUT" "$W/b.apk"; rm -f "$OUT.idsig"; ls -l "$OUT"
