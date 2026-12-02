#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
abi=${1:?Android ABI required}
case "$abi" in
arm64-v8a) arch=aarch64; target=aarch64-linux-android ;;
armeabi-v7a) arch=arm; target=armv7a-linux-androideabi ;;
x86) arch=x86; target=i686-linux-android ;;
x86_64) arch=x86_64; target=x86_64-linux-android ;;
*) exit 2 ;;
esac
asm_flags=()
if [[ "$abi" == x86 ]]; then asm_flags+=(--disable-asm); fi
bin="${ANDROID_NDK_HOME:?}/toolchains/llvm/prebuilt/linux-x86_64/bin"
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT
cd "$stage"
curl -fsSL --retry 3 https://github.com/bruncosta077-boop/Cobre/releases/download/cobre-desktop-v3.20.0/FFmpeg-n8.1.4-source.tar.gz -o source.tar.gz
echo 'accaca88bdcfa2ee534ab8fbd49c8d6ec204067f203e4113e02dc9c8cb8446b0  source.tar.gz' | sha256sum -c
tar xf source.tar.gz --strip-components=1
./configure --target-os=android --arch="$arch" --enable-cross-compile --cc="$bin/${target}29-clang" \
 --ar="$bin/llvm-ar" --ranlib="$bin/llvm-ranlib" --nm="$bin/llvm-nm" --strip="$bin/llvm-strip" \
 --enable-pic --extra-cflags=-fPIC "${asm_flags[@]}" --extra-ldexeflags="-pie -Wl,-z,max-page-size=16384" --disable-autodetect --disable-network --disable-everything --disable-ffprobe --disable-doc --disable-debug --disable-x86asm --enable-small --enable-ffmpeg --enable-protocol=file \
 --enable-demuxer=mov,aac,aiff,asf,ape,wv,dsf,iff,tta,caf,mpc,mpc8,flac,ogg,mp3,wav,ac3,eac3,dts,matroska,amr,au,tak,oma \
 '--enable-decoder=alac,aac,flac,wavpack,ape,wmav1,wmav2,wmapro,wmalossless,dsd_lsbf,dsd_msbf,dsd_lsbf_planar,dsd_msbf_planar,dst,tta,mpc7,mpc8,pcm*,adpcm*,mp3,mp2,vorbis,opus,ac3,eac3,dca,amrnb,amrwb,tak,atrac3,atrac3p' \
 --enable-parser=aac,aac_latm,flac,mpegaudio,ac3,dca,opus,vorbis --enable-encoder=flac --enable-muxer=flac --enable-filter=aformat,aresample,anull
make -j"$(nproc)" ffmpeg
install -Dm755 ffmpeg "$root/app/src/main/jniLibs/$abi/libcobrecodec.so"
