#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
# Builds libmichi_stretch.so (speed and pitch of the music player) for every processor type into jniLibs.
# Needs the Android NDK: set ANDROID_NDK, or install it in ~/Android/Sdk/ndk.
set -e
cd "$(dirname "$0")/.."
NDK=${ANDROID_NDK:-$(ls -d ~/Android/Sdk/ndk/* | sort -V | tail -1)}
BIN=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin
SRC=app/src/main/cpp/signalsmith
build() {
    mkdir -p app/src/main/jniLibs/$1
    $BIN/$2-clang++ -std=c++17 -O3 -DNDEBUG -fPIC -shared -static-libstdc++ -fvisibility=hidden -ffunction-sections \
        -Wl,--gc-sections -Wl,-z,max-page-size=16384 -Wl,-s -I$SRC $SRC/michi_stretch.cpp -o app/src/main/jniLibs/$1/libmichi_stretch.so
}
build arm64-v8a aarch64-linux-android24 & a=$!
build armeabi-v7a armv7a-linux-androideabi24 & b=$!
build x86_64 x86_64-linux-android24 & c=$!
wait $a; wait $b; wait $c
ls -la app/src/main/jniLibs/*/libmichi_stretch.so
