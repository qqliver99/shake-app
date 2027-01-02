#!/bin/bash
# Makes libfilm.so, which puts text, drawings, filters and the watermark on videos, for every kind of phone.
# Needs, as folders: NDK (android-ndk-r10e, the last good one for Android 2.0), FFMPEG (source, n4.4.5), H264 (openh264 source, v2.3.1). WORK keeps the slow parts between builds.
# build.sh [abi...]   Output: zero/libs/<abi>/libfilm.so, which isn't in the repository.
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd); WORK=${WORK:-$HERE/work}; mkdir -p "$WORK"; J=${J:-$(nproc)}; HOST=linux-x86_64
one() {
  ABI=$1; X=(); ASM=Yes; OFLAGS=
  case $ABI in
    armeabi)     T=arm-linux-androideabi; D=$T; A=arm; ARCH=arm; API=5; F="-march=armv5te -msoft-float -mthumb-interwork -marm"; X=(--cpu=armv5te --disable-neon --disable-vfp --disable-armv6 --disable-armv6t2); ASM=No;;
    armeabi-v7a) T=arm-linux-androideabi; D=$T; A=arm; ARCH=arm; API=9; F="-march=armv7-a -mfloat-abi=softfp -mfpu=neon -marm"; X=(--cpu=armv7-a --enable-neon);;
    arm64-v8a)   T=aarch64-linux-android; D=$T; A=arm64; ARCH=aarch64; API=21; F=;;
    x86)         T=i686-linux-android; D=x86; A=x86; ARCH=x86; API=9; F="-march=i686 -mstackrealign"; X=(--disable-asm); ASM=No;;
    x86_64)      T=x86_64-linux-android; D=x86_64; A=x86_64; ARCH=x86_64; API=21; F=; X=(--disable-x86asm); ASM=No;;
  esac
  B=$NDK/toolchains/$D-4.9/prebuilt/$HOST/bin/$T-; R=$NDK/platforms/android-$API/arch-$A; W=$WORK/$ABI; mkdir -p "$W/ff" "$W/oh"; G="--sysroot=$R -fPIC -DANDROID -D__ANDROID_API__=$API -ffunction-sections -fdata-sections $F"
  if [ ! -f "$W/ff/libavcodec/libavcodec.a" ]; then (cd "$W/ff" && "$FFMPEG/configure" --target-os=android --arch=$ARCH --enable-cross-compile --cross-prefix="$B" --cc="${B}gcc" --sysroot="$R" --extra-cflags="$G" --enable-pic --enable-small --enable-static --disable-shared \
    --disable-everything --disable-autodetect --disable-programs --disable-doc --disable-debug --disable-network --disable-avdevice --disable-avfilter --disable-postproc --disable-runtime-cpudetect --enable-pthreads \
    --enable-protocol=file --enable-demuxer=mov,matroska,avi,mpegts --enable-muxer=mp4 --enable-decoder=h264,hevc,h263,mpeg4,vp8,vp9,mjpeg,aac,mp3,amrnb,amrwb,opus,vorbis,pcm_s16le --enable-encoder=aac --enable-parser=h264,hevc,h263,mpeg4video,vp8,vp9,aac,mpegaudio,opus,vorbis --enable-bsf=aac_adtstoasc,h264_mp4toannexb,vp9_superframe_split,extract_extradata "${X[@]}" && make -j"$J") > "$W/ff.log" 2>&1; fi
  if [ ! -f "$W/oh/libopenh264.a" ]; then (cd "$W/oh" && make -f "$H264/Makefile" SRC_PATH="$H264/" OS=linux ARCH=$([ $A = arm64 ] && echo arm64 || echo $A) USE_ASM=$ASM CC="${B}gcc" CXX="${B}g++" AR="${B}ar" CFLAGS="-Os -DNDEBUG -DANDROID_NDK $([ $ASM = Yes ] && [ $A = arm ] && echo -DHAVE_NEON; [ $ASM = Yes ] && [ $A = arm64 ] && echo -DHAVE_NEON_AARCH64) -I$NDK/sources/android/cpufeatures $G" CXXFLAGS="-fno-rtti -fno-exceptions" -j"$J" libopenh264.a) > "$W/oh.log" 2>&1; fi
  I="-I$FFMPEG -I$W/ff -I$H264/codec/api/svc -I$H264/codec/api/wels -I$NDK/sources/android/cpufeatures"; mkdir -p "$HERE/../libs/$ABI"
  for f in film fx; do "${B}gcc" $G -O2 -std=c99 -Wall -Wno-unused-function $I -c "$HERE/$f.c" -o "$W/$f.o"; done; "${B}gcc" $G -O2 -c "$NDK/sources/android/cpufeatures/cpu-features.c" -o "$W/cpu.o"
  "${B}g++" $G -shared -Wl,-soname,libfilm.so -Wl,--gc-sections -Wl,--no-undefined -Wl,-z,max-page-size=$([ $API = 21 ] && echo 16384 || echo 4096) -Wl,--version-script="$HERE/film.map" -Wl,-Bsymbolic -o "$HERE/../libs/$ABI/libfilm.so" "$W/film.o" "$W/fx.o" "$W/cpu.o" -L"$W/ff/libavformat" -L"$W/ff/libavcodec" -L"$W/ff/libswscale" -L"$W/ff/libswresample" -L"$W/ff/libavutil" -L"$W/oh" -lavformat -lavcodec -lswscale -lswresample -lavutil -lopenh264 -lm -llog -lgcc
  "${B}strip" --strip-unneeded "$HERE/../libs/$ABI/libfilm.so"; if "${B}readelf" -d "$HERE/../libs/$ABI/libfilm.so" | grep TEXTREL; then echo "$ABI: bad for newer Androids"; exit 1; fi; ls -l "$HERE/../libs/$ABI/libfilm.so"
}
for a in ${@:-armeabi armeabi-v7a arm64-v8a x86 x86_64}; do one "$a"; done
