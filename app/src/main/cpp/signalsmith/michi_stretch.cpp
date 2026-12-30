// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
#include <jni.h>
#include "engine.h"

namespace { michi::Engine *engine(jlong h) { return reinterpret_cast<michi::Engine *>(h); } }

extern "C" {
JNIEXPORT jlong JNICALL Java_com_example_michi_music_StretchNative_create(JNIEnv *, jclass, jint rate, jint channels) {
    return reinterpret_cast<jlong>(new michi::Engine(rate, channels));
}
JNIEXPORT void JNICALL Java_com_example_michi_music_StretchNative_destroy(JNIEnv *, jclass, jlong h) { delete engine(h); }
JNIEXPORT jint JNICALL Java_com_example_michi_music_StretchNative_startLength(JNIEnv *, jclass, jlong h, jdouble speed) { return engine(h)->startLength(speed); }

JNIEXPORT void JNICALL Java_com_example_michi_music_StretchNative_start(JNIEnv *env, jclass, jlong h, jfloatArray in, jint frames, jdouble pitch) {
    if (frames * engine(h)->channels > env->GetArrayLength(in)) return;
    jfloat *p = env->GetFloatArrayElements(in, nullptr);
    if (!p) return;
    engine(h)->start(p, frames, pitch);
    env->ReleaseFloatArrayElements(in, p, JNI_ABORT);
}

JNIEXPORT void JNICALL Java_com_example_michi_music_StretchNative_process(JNIEnv *env, jclass, jlong h, jfloatArray in, jint inFrames, jfloatArray out, jint outFrames, jdouble pitch) {
    auto *e = engine(h);
    if (inFrames * e->channels > env->GetArrayLength(in) || outFrames * e->channels > env->GetArrayLength(out)) return;
    jfloat *p = env->GetFloatArrayElements(in, nullptr);
    if (!p) return;
    jfloat *q = env->GetFloatArrayElements(out, nullptr);
    if (q) { e->process(p, inFrames, q, outFrames, pitch); env->ReleaseFloatArrayElements(out, q, 0); }
    env->ReleaseFloatArrayElements(in, p, JNI_ABORT);
}
}
