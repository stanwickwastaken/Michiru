// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
// Speed and pitch for Michiru's music player, on top of Signalsmith Stretch (MIT). Interleaved float audio.
#pragma once
#include <algorithm>
#include <vector>
#include "signalsmith-stretch.h"

namespace michi {
struct Interleaved {
    float *data; int channels;
    struct Channel { float *data; int channels, c; float &operator[](int i) const { return data[i * channels + c]; } };
    Channel operator[](int c) const { return {data, channels, c}; }
};

struct Engine {
    signalsmith::stretch::SignalsmithStretch<float> stretch{1L};
    int channels;
    Engine(int rate, int ch) : channels(ch) { stretch.presetDefault(ch, (float) rate); }
    /** Source frames wanted by start() so that the first output frame is the first source frame. */
    int startLength(double speed) const { return std::max(stretch.outputSeekLength((float) speed), stretch.inputLatency() + 1); }
    void start(float *in, int frames, double pitch) {
        stretch.setTransposeFactor((float) pitch);
        stretch.outputSeek(Interleaved{in, channels}, frames);
    }
    void process(float *in, int inFrames, float *out, int outFrames, double pitch) {
        stretch.setTransposeFactor((float) pitch);
        stretch.process(Interleaved{in, channels}, inFrames, Interleaved{out, channels}, outFrames);
    }
};
}
