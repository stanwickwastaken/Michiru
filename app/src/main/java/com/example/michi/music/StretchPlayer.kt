// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.music

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer

/**
 * A track being decoded into native memory (interleaved stereo 16-bit), indexed by absolute frame. It is
 * usable while it fills: [validFrom, validTo) is the part decoded so far, and [awaitRange] waits for more.
 */
internal class DecodedAudio(
    val samples: ShortBuffer, estimatedFrames: Int, val sampleRate: Int,
    /** When smaller than the track, [samples] is a ring holding only this many frames around the playback position. */
    windowFrames: Int = estimatedFrames,
) {
    private val cap = samples.capacity() / 2
    val windowed = windowFrames < estimatedFrames
    @Volatile var validFrom = Int.MAX_VALUE
    @Volatile var validTo = 0
    @Volatile var complete = false
    @Volatile var failed = false
    @Volatile var closed = false
    @Volatile var frames = estimatedFrames     // exact once decoding has finished
    @Volatile var atEnd = false                // windowed: the decoder reached the end of the track
    @Volatile private var consumer = 0         // windowed: lowest frame the player still needs
    @Volatile private var reposTarget = -1     // windowed: frame the decoder was asked to restart from
    private val monitor = Object()

    private fun index(frame: Int): Int = if (windowed) frame % cap else frame

    /** One sample of [frame] (0 = left, 1 = right); silence outside the decoded part. */
    fun sample(frame: Int, channel: Int): Short {
        if (frame < 0 || frame >= frames) return 0
        if (windowed && (frame >= validTo || frame < validFrom)) return 0
        return samples.get(index(frame) * 2 + channel)
    }

    fun put(frame: Int, channel: Int, v: Short) { samples.put(index(frame) * 2 + channel, v) }

    fun publish(from: Int, to: Int) {
        synchronized(monitor) {
            if (windowed) {
                if (validFrom == Int.MAX_VALUE || from < validFrom) validFrom = from
                validTo = to
                validFrom = maxOf(validFrom, to - cap + rateSlack())
            } else {
                if (from < validFrom) validFrom = from
                if (to > validTo) validTo = to
            }
            monitor.notifyAll()
        }
    }

    private fun rateSlack() = sampleRate / 2

    fun finish(ok: Boolean, exactFrames: Int) {
        synchronized(monitor) { if (ok) frames = minOf(frames, maxOf(exactFrames, 1)); failed = !ok; complete = true; monitor.notifyAll() }
    }

    fun close() { synchronized(monitor) { closed = true; monitor.notifyAll() } }

    // ---- windowed mode: the decoder thread's side ----

    /** The decoder starts a fresh range at [startFrame]: whatever was held no longer counts. */
    fun beginRange(startFrame: Int) = synchronized(monitor) {
        validFrom = Int.MAX_VALUE; validTo = 0; atEnd = false; reposTarget = startFrame
        if (consumer < startFrame) consumer = startFrame
        monitor.notifyAll()
    }

    /** The range was decoded to the end of the track, which is [exactFrames] long. */
    fun markEnd(exactFrames: Int) = synchronized(monitor) {
        // 0 = nothing came out (restarted past the real end): the track ends where that range began.
        frames = minOf(frames, maxOf(if (exactFrames > 0) exactFrames else reposTarget, 1)); atEnd = true; monitor.notifyAll()
    }

    /** Frame the player wants decoding to restart from, or -1. */
    @Volatile var restartAt = -1
    fun restartPending() = restartAt >= 0
    fun takeRestart(): Int = synchronized(monitor) { val r = restartAt; restartAt = -1; r }

    /** Holds the decoder back while it is a whole window ahead of the player; returns false when it must abandon the range. */
    fun throttle(cursor: Int): Boolean = synchronized(monitor) {
        while (!closed && restartAt < 0 && cursor - consumer > cap - 3 * sampleRate) monitor.wait(50)
        !closed && restartAt < 0
    }

    /** Parks the decoder after the end of the track until the player seeks elsewhere (or the entry is dropped). Returns the frame or -1. */
    fun waitForRestart(): Int = synchronized(monitor) {
        while (!closed && restartAt < 0) monitor.wait(100)
        if (closed) -1 else { val r = restartAt; restartAt = -1; r }
    }

    /** Blocks until frames [from, to) have been decoded (or decoding has ended). */
    fun awaitRange(from: Int, to: Int, cancelled: () -> Boolean) {
        val f = from.coerceAtLeast(0)
        synchronized(monitor) {
            if (!windowed) {
                val t = to.coerceAtMost(frames)
                while (!complete && !cancelled() && !(f >= validFrom && t <= validTo)) monitor.wait(50)
                return
            }
            while (!cancelled() && !failed && !closed) {
                consumer = f
                val t = to.coerceAtMost(frames)
                if (atEnd && f >= frames) return
                if (f >= validFrom && t <= validTo) return
                // The extractor can land a little after the requested time: play silence up to there rather than wait forever.
                if (validFrom != Int.MAX_VALUE && reposTarget in 0..f && validFrom - f < 5 * sampleRate && t <= validTo) return
                // Needed part is behind the window or far ahead of the decoder: ask for a restart there.
                if ((f < validFrom || f > validTo + 20 * sampleRate) && kotlin.math.abs(reposTarget - f) > sampleRate && restartAt < 0) {
                    restartAt = maxOf(0, f - sampleRate)
                    reposTarget = restartAt
                    monitor.notifyAll()
                }
                monitor.wait(50)
            }
        }
    }
}

internal object DecodedAudioCache {
    private val entries = LinkedHashMap<String, DecodedAudio>()

    fun get(key: String, create: () -> DecodedAudio): DecodedAudio = synchronized(entries) {
        entries[key]?.takeIf { !it.failed }?.let { return@synchronized it }
        val audio = create()
        // A windowed track follows one playback position, so it cannot be shared: each player has its own window.
        if (audio.windowed) return@synchronized audio
        entries[key] = audio
        while (entries.size > 2) entries.remove(entries.keys.first())?.close()   // this track and the previous one
        audio
    }
}

/**
 * Plays a track with smooth, independent pitch and speed ([Stretcher]) through an AudioTrack.
 * It offers the part of the MediaPlayer API the music engine uses, and starts at once: the track is decoded
 * in the background and playback begins as soon as it is ready.
 */
internal class StretchPlayer(private val context: Context, private val uri: Uri?, assetName: String?, startHintMs: Long = 0L) {
    private val key = uri?.toString() ?: "asset:$assetName"
    private val assetName = assetName
    private val main = Handler(Looper.getMainLooper())
    private val lock = Object()

    @Volatile private var released = false
    @Volatile var isPlaying = false
        private set
    @Volatile private var ready = false
    /** The stretcher reached the end of the track (cleared by the next seek). */
    @Volatile var ended = false
        private set
    /** The track could not be decoded or the output failed for good: the controller must not pretend it plays. */
    @Volatile var broken = false
        private set
    @Volatile private var seekRequestMs = -1L
    @Volatile private var pendingPositionMs = startHintMs
    @Volatile private var decoded: DecodedAudio? = null
    @Volatile private var stretcher: TimeStretcher? = null
    @Volatile private var track: AudioTrack? = null
    @Volatile private var volume = 1f
    @Volatile private var gainNow = 1f
    @Volatile private var reverbAmount = 0f
    private var pitch = 1f
    private var speed = 1f
    private var completion: (() -> Unit)? = null
    private var estimatedDurationMs = 0L

    /** Audio session of the output (the volume boost attaches to it); a session is reserved up front. */
    val audioSessionId: Int = (context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager).generateAudioSessionId()

    val duration: Int
        get() = (decoded?.let { it.frames * 1000L / it.sampleRate } ?: estimatedDurationMs).toInt()
    val currentPosition: Int
        get() {
            val s = stretcher; val d = decoded
            return if (ready && s != null && d != null && seekRequestMs < 0) (s.position * 1000.0 / d.sampleRate).toLong().toInt()
            else (if (seekRequestMs >= 0) seekRequestMs else pendingPositionMs).toInt()
        }

    private val thread = Thread({ run() }, "michi-stretch-player").also { it.isDaemon = true }

    init {
        estimatedDurationMs = quickDurationMs()
        thread.priority = Thread.MAX_PRIORITY
        thread.start()
    }

    fun setOnCompletionListener(listener: () -> Unit) { completion = listener }

    /** Linear gain (above 1 amplifies digitally, with a soft limiter); changes glide smoothly. */
    fun setVolume(left: Float, right: Float) { volume = left.coerceAtLeast(0f) }

    fun setReverb(amount: Float) { reverbAmount = amount.coerceIn(0f, 1f) }

    /** Takes effect immediately and smoothly on what is playing. */
    fun setPitchSpeed(newPitch: Float, newSpeed: Float) {
        pitch = newPitch; speed = newSpeed
        stretcher?.let { it.pitch = newPitch; it.speed = newSpeed }
    }

    fun seekTo(ms: Int) {
        ended = false
        pendingPositionMs = ms.toLong()
        synchronized(lock) { seekRequestMs = ms.toLong(); lock.notifyAll() }
    }

    fun start() { synchronized(lock) { isPlaying = true; lock.notifyAll() } }

    fun pause() {
        isPlaying = false
        runCatching { track?.pause() }
    }

    fun stop() = pause()

    fun release() {
        released = true
        isPlaying = false
        synchronized(lock) { lock.notifyAll() }
    }

    private fun quickDurationMs(): Long = runCatching {
        val ex = openExtractor()
        try {
            val format = ex.getTrackFormat(audioTrackIndex(ex))
            if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1000L else 0L
        } finally { ex.release() }
    }.getOrDefault(0L)

    private fun openExtractor(): MediaExtractor {
        val ex = MediaExtractor()
        if (uri != null) ex.setDataSource(context, uri, null)
        else {
            val fd = runCatching { context.assets.openFd(assetName!!) }.getOrElse { context.assets.openFd("ambient.mp3") }
            try { ex.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) } finally { fd.close() }
        }
        return ex
    }

    private fun audioTrackIndex(ex: MediaExtractor): Int {
        for (i in 0 until ex.trackCount) {
            if (ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) return i
        }
        error("No audio track")
    }

    private fun run() {
        // The real audio scheduling class (a Java MAX_PRIORITY only affects the app's own threads), so that a busy phone does not starve the player.
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO) }
        try {
            val audio = DecodedAudioCache.get(key) { startDecoding(pendingPositionMs) }
            decoded = audio            // before the check: a long track's decoder is stopped through it at the end
            if (released) return
            if (audio.failed && audio.validTo == 0) { broken = true; return }
            val s: TimeStretcher = timeStretcher(audio) { released }
            s.pitch = pitch; s.speed = speed
            val minBuffer = AudioTrack.getMinBufferSize(audio.sampleRate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            // About 120 ms, and always a whole number of frames (4 bytes): 44.1 kHz gave 22050 bytes, which Android rejects as
            // "Invalid audio buffer size" whenever the device's minimum happened to be smaller (e.g. after a Bluetooth switch).
            val wanted = maxOf(minBuffer, audio.sampleRate * 4 * 3 / 10, 4096)   // ~300 ms: rides out short CPU spikes (screen on/off, charger, radios) without a gap
            val buffer = (wanted + 3) / 4 * 4
            fun buildTrack(): AudioTrack = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(audio.sampleRate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(buffer)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setSessionId(audioSessionId)
                // deep-buffer path: bigger hardware buffers, no need for low latency
                .apply { if (android.os.Build.VERSION.SDK_INT >= 26) setPerformanceMode(AudioTrack.PERFORMANCE_MODE_POWER_SAVING) }
                .build()
            var t = buildTrack()
            t.setVolume(1f)
            val reverb = Reverb(audio.sampleRate)
            val floats = FloatArray(1024 * 2)
            gainNow = volume
            track = t
            stretcher = s
            s.seek((pendingPositionMs * audio.sampleRate / 1000L).toInt())
            ready = true
            val chunk = 1024
            val out = ShortArray(chunk * 2)
            var trackPlaying = false
            var failedWrites = 0
            while (!released) {
                synchronized(lock) {
                    while (!released && !isPlaying && seekRequestMs < 0) {
                        if (trackPlaying) { runCatching { t.pause() }; trackPlaying = false }
                        lock.wait()
                    }
                }
                if (released) break
                if (audio.failed && audio.validTo == 0) {   // nothing of the file could be decoded: say so rather than play silence
                    broken = true; isPlaying = false
                    main.post { completion?.invoke() }
                    break
                }
                val seek = seekRequestMs
                if (seek >= 0) {
                    runCatching { t.pause(); t.flush() }
                    trackPlaying = false
                    s.seek((seek * audio.sampleRate / 1000L).toInt())
                    synchronized(lock) { if (seekRequestMs == seek) seekRequestMs = -1L }
                    continue
                }
                if (!trackPlaying) { t.play(); trackPlaying = true }
                s.pitch = pitch; s.speed = speed
                val n = s.render(out, chunk)
                if (n > 0) {
                    // Reverb, then gain (gliding from the previous value across the chunk, so volume changes never click).
                    for (i in 0 until n * 2) floats[i] = out[i] / 32768f
                    reverb.amount = reverbAmount
                    reverb.process(floats, n)
                    val target = volume
                    val start = gainNow
                    for (i in 0 until n) {
                        val g = start + (target - start) * ((i + 1f) / n)
                        for (c in 0..1) {
                            val v = floats[2 * i + c] * g
                            val clipped = if (g > 1f || reverbAmount > 0f) softClip(v) else v.coerceIn(-1f, 1f)
                            out[2 * i + c] = (clipped * 32767f).toInt().toShort()
                        }
                    }
                    gainNow = target
                    val written = t.write(out, 0, n * 2)
                    if (written < 0) {
                        // The output died (Bluetooth or headset switch, audio server restart, call): build a new one and go on.
                        runCatching { t.release() }
                        t = buildTrack(); t.setVolume(1f)
                        track = t
                        trackPlaying = false
                        failedWrites++
                        if (failedWrites > 5) { broken = true; isPlaying = false; break }
                    } else failedWrites = 0
                }
                if (s.finished) {
                    // Let the last audio play out, then report completion.
                    runCatching { t.stop() }
                    trackPlaying = false
                    isPlaying = false
                    ended = true
                    main.post { completion?.invoke() }
                }
            }
            runCatching { t.pause(); t.flush() }
            runCatching { t.release() }
            runCatching { stretcher?.release() }
        } catch (e: Throwable) {
            Log.e("MichiMusic", "player thread failed", e)
            broken = true
            isPlaying = false
            runCatching { track?.release() }
            runCatching { stretcher?.release() }
        } finally {
            decoded?.takeIf { it.windowed }?.close()   // stops its decoder thread and lets the window be freed
        }
    }

    /** Opens the track, allocates its buffer and starts decoding at [startMs] on a background thread; returns at once. */
    private fun startDecoding(startMs: Long): DecodedAudio {
        val probe = openExtractor()
        val index = audioTrackIndex(probe)
        val format = probe.getTrackFormat(index)
        probe.release()
        val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        // A little headroom over the metadata's length; less for very long tracks, where 2% would be many minutes.
        val margin = if (durationUs > 480_000_000L) 1.002 else 1.02
        val estimated = ((durationUs / 1_000_000.0 * rate * margin).toLong() + rate).coerceIn(rate.toLong(), 2_000_000_000L).toInt()
        // Long tracks (a 10-hour mp3 would need ~6 GB as PCM) keep only a sliding window of 4 minutes (per player) in memory.
        val window = (rate.toLong() * 240L).coerceAtMost(Int.MAX_VALUE.toLong() / 8).toInt()
        val windowed = estimated > window
        val capacity = if (windowed) window else estimated
        Log.i("MichiMusic", "decoding $key: ~${estimated / rate} s at $rate Hz, ${if (windowed) "windowed (${capacity / rate} s in memory)" else "fully in memory"}")
        val bytes = ByteBuffer.allocateDirect(capacity * 4).order(ByteOrder.nativeOrder())
        val audio = DecodedAudio(bytes.asShortBuffer(), estimated, rate, capacity)
        val startFrame = ((startMs - 500L).coerceAtLeast(0L) * rate / 1000L).toInt()
        Thread({
            try {
                if (windowed) {
                    var target = startFrame
                    while (!audio.closed && target >= 0) {
                        audio.beginRange(target)
                        val end = decodeRange(audio, target.toLong() * 1_000_000L / rate, -1)
                        if (end >= 0) {                      // reached the end of the track: wait until the player seeks elsewhere
                            audio.markEnd(end)
                            target = audio.waitForRestart()
                        } else target = audio.takeRestart()  // abandoned because the player jumped
                    }
                } else {
                    val end = decodeRange(audio, (startMs - 500L).coerceAtLeast(0L) * 1000L, -1)
                    val head = audio.validFrom
                    if (head > 0) decodeRange(audio, 0L, head + rate / 2)   // then the part before the start
                    audio.finish(true, end)
                }
            } catch (e: Throwable) {
                Log.e("MichiMusic", "decoding failed", e)
                audio.finish(false, audio.validTo)
            }
        }, "michi-decode").also { it.priority = Thread.NORM_PRIORITY + 1 }.start()
        return audio
    }

    /** Decodes from [fromUs] to the end of the track (or until [stopAtFrame]); returns the last frame written. */
    private fun decodeRange(audio: DecodedAudio, fromUs: Long, stopAtFrame: Int): Int {
        val ex = openExtractor()
        var codec: MediaCodec? = null
        try {
            val index = audioTrackIndex(ex)
            ex.selectTrack(index)
            val format = ex.getTrackFormat(index)
            if (fromUs > 0) ex.seekTo(fromUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floatPcm = false
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            val rate = audio.sampleRate
            var cursor = -1      // next frame to write
            var firstFrame = -1
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {   // never cancelled (except when a windowed track must restart elsewhere): the result is shared through the cache, a truncated copy would silence later plays
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val size = ex.readSampleData(codec.getInputBuffer(inIdx)!!, 0)
                        if (size < 0) { codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                        else { codec.queueInputBuffer(inIdx, 0, size, ex.sampleTime, 0); ex.advance() }
                    }
                }
                if (audio.windowed && (audio.closed || audio.restartPending())) return -1
                val outIdx = codec.dequeueOutputBuffer(info, 5_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        floatPcm = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                    outIdx >= 0 -> {
                        val buf = codec.getOutputBuffer(outIdx)!!
                        buf.position(info.offset); buf.limit(info.offset + info.size)
                        buf.order(ByteOrder.nativeOrder())
                        val bytesPerSample = if (floatPcm) 4 else 2
                        val chunkFrames = info.size / (bytesPerSample * channels)
                        if (cursor < 0) {
                            cursor = (info.presentationTimeUs * rate / 1_000_000L).toInt().coerceAtLeast(0)
                            firstFrame = cursor
                        }
                        if (audio.windowed && !audio.throttle(cursor)) return -1
                        val writable = minOf(chunkFrames, (if (audio.windowed) audio.frames else audio.samples.capacity() / 2) - cursor)
                        for (f in 0 until writable) {
                            val base = buf.position() + f * bytesPerSample * channels
                            for (c in 0..1) {
                                val ch = if (channels == 1) 0 else c
                                val v: Short = if (floatPcm) (buf.getFloat(base + 4 * ch) * 32767f).coerceIn(-32768f, 32767f).toInt().toShort()
                                else buf.getShort(base + 2 * ch)
                                audio.put(cursor + f, c, v)
                            }
                        }
                        cursor += writable
                        audio.publish(firstFrame, cursor)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || writable < chunkFrames) outputDone = true
                        if (stopAtFrame in 1..cursor) outputDone = true
                        codec.releaseOutputBuffer(outIdx, false)
                    }
                }
            }
            return maxOf(cursor, 0)
        } finally {
            runCatching { codec?.stop() }; runCatching { codec?.release() }; ex.release()
        }
    }
}
