#!/bin/bash
# Rebuild app/libs + tv/libs/media3-decoder-ffmpeg-1.11.0.aar (Media3 FFmpeg AUDIO decoder).
# Why: most 4K copies carry E-AC3 / AC-3 / TrueHD / DTS sound (94 of 98 measured 2026-10-10) and most
# phones have no decoder for it, so the picture played in silence. The players use
# EXTENSION_RENDERER_MODE_ON: the device's own decoders first, this one only as the fallback.
# Media3 version MUST match libs.versions.toml (media3 = 1.11.0). LGPL build (no --enable-gpl).
# Needs: Linux x86_64, JDK 21, Android SDK at $ANDROID_HOME, git, make. ~10 min on 8+ cores.
set -euo pipefail
: "${ANDROID_HOME:?set ANDROID_HOME}"
MEDIA3=1.11.0
NDKV=27.2.12479018
WORK=${WORK:-$HOME/ff}
NDK=$ANDROID_HOME/ndk/$NDKV
[ -d "$NDK" ] || yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --install "ndk;$NDKV" "cmake;3.22.1"
mkdir -p "$WORK" && cd "$WORK"
[ -d media ] || git clone -q --depth 1 --branch "$MEDIA3" https://github.com/androidx/media.git
MOD="$WORK/media/libraries/decoder_ffmpeg/src/main"
cd "$MOD/jni"
[ -d ffmpeg ] || git clone -q --depth 1 --branch release/6.0 https://git.ffmpeg.org/ffmpeg.git ffmpeg
DECODERS=(vorbis opus flac alac pcm_mulaw pcm_alaw mp3 amrnb amrwb aac ac3 eac3 dca mlp truehd)
./build_ffmpeg.sh "$MOD" "$NDK" "linux-x86_64" 21 "${DECODERS[@]}"
cd "$WORK/media"
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :lib-decoder-ffmpeg:assembleRelease
AAR=$(find "$WORK/media/libraries/decoder_ffmpeg" -name "lib-decoder-ffmpeg-release.aar" | head -1)
echo "built: $AAR"
echo "copy:  cp $AAR app/libs/media3-decoder-ffmpeg-$MEDIA3.aar && cp $AAR tv/libs/media3-decoder-ffmpeg-$MEDIA3.aar"
