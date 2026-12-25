package com.example.michi.music

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Renders the selected source interval to a portable 16-bit PCM WAV file. */
object MusicAudioExporter {
    /**
     * Renders what you hear in the app: the loop with the track's pitch, speed and reverb, repeated [repeatCount]
     * times with the same equal-power crossfade between loops, and a fade in / fade out only at the very start and end.
     */
    suspend fun exportLoop(
        context: Context,
        source: Uri,
        destination: Uri,
        startMs: Long,
        endMs: Long,
        fadeInMs: Long,
        fadeOutMs: Long,
        volume: Float,
        repeatCount: Int,
        crossfadeMs: Long = 0L,
        pitch: Float = 1f,
        speed: Float = 1f,
        reverb: Float = 0f
    ) = withContext(Dispatchers.IO) {
        val repeats = repeatCount.coerceIn(1, 50)
        val interval = File.createTempFile("michi-loop-", ".pcm", context.cacheDir)
        val rendered = File.createTempFile("michi-loop-", ".out", context.cacheDir)
        try {
            val decoded = decodeInterval(context.applicationContext, source, interval, startMs, endMs)
            val rate = decoded.sampleRate
            // 1. The loop as stereo samples.
            val channels = decoded.channels
            val sourceFrames = (decoded.dataBytes / (channels * 2)).toInt()
            var loopPcm = ShortArray(sourceFrames * 2)
            interval.inputStream().buffered().use { input ->
                val frame = ByteArray(channels * 2)
                for (i in 0 until sourceFrames) {
                    if (input.read(frame) < frame.size) break
                    fun at(c: Int) = (((frame[2 * c + 1].toInt() shl 8) or (frame[2 * c].toInt() and 0xff))).toShort()
                    loopPcm[2 * i] = at(0)
                    loopPcm[2 * i + 1] = if (channels > 1) at(1) else at(0)
                }
            }
            // 2. Pitch and speed with the same engine as the player.
            if (pitch != 1f || speed != 1f) loopPcm = stretchOffline(loopPcm, sourceFrames, rate, pitch, speed)
            val loopFrames = loopPcm.size / 2
            // 3. Loops joined by the crossfade; the overlap is taken from both ends, as when playing.
            val overlap = if (repeats > 1) (crossfadeMs * rate / 1000L).toInt().coerceIn(0, loopFrames / 2) else 0
            val hop = (loopFrames - overlap).coerceAtLeast(1)
            val totalFrames = (repeats.toLong() * loopFrames - (repeats - 1).toLong() * overlap).toInt()
            val fadeInFrames = fadeInMs * rate / 1000L
            val fadeOutFrames = fadeOutMs * rate / 1000L
            val gain = volume.coerceIn(0f, MusicPreferences.MAX_TRACK_VOLUME)
            val reverbUnit = Reverb(rate).also { it.amount = reverb }
            BufferedOutputStream(FileOutputStream(rendered)).use { out ->
                val chunkFrames = 4096
                val floats = FloatArray(chunkFrames * 2)
                val bytes = ByteArray(chunkFrames * 4)
                var t = 0
                while (t < totalFrames) {
                    val n = minOf(chunkFrames, totalFrames - t)
                    for (i in 0 until n) {
                        val frame = t + i
                        val k = minOf(frame / hop, repeats - 1)
                        val off = frame - k * hop
                        for (c in 0..1) {
                            var v = loopPcm[2 * off.coerceAtMost(loopFrames - 1) + c] / 32768f
                            if (k > 0 && off < overlap) {
                                val previous = loopPcm[2 * (off + hop) + c] / 32768f
                                val w = (off + 0.5f) / overlap
                                v = previous * cos(w * Math.PI / 2).toFloat() + v * sin(w * Math.PI / 2).toFloat()
                            }
                            floats[2 * i + c] = v
                        }
                    }
                    reverbUnit.process(floats, n)
                    for (i in 0 until n) {
                        val frame = t + i
                        var g = gain
                        if (fadeInFrames > 0) g *= (frame.toFloat() / fadeInFrames).coerceIn(0f, 1f)
                        if (fadeOutFrames > 0) g *= ((totalFrames - frame).toFloat() / fadeOutFrames).coerceIn(0f, 1f)
                        for (c in 0..1) {
                            val v = floats[2 * i + c] * g
                            val clipped = if (gain > 1f || reverb > 0f) softClip(v) else v.coerceIn(-1f, 1f)
                            val s = (clipped * 32767f).toInt()
                            val o = 4 * i + 2 * c
                            bytes[o] = (s and 0xff).toByte(); bytes[o + 1] = ((s shr 8) and 0xff).toByte()
                        }
                    }
                    out.write(bytes, 0, n * 4)
                    t += n
                }
            }
            context.contentResolver.openOutputStream(destination, "w")?.use { output ->
                BufferedOutputStream(output).use { buffered ->
                    writeWavHeader(buffered, rendered.length(), rate, 2)
                    rendered.inputStream().buffered().use { it.copyTo(buffered) }
                }
            } ?: error("Could not open the destination file")
        } finally {
            interval.delete()
            rendered.delete()
        }
    }

    /** Runs the loop through the player's stretching engine once and returns the result. */
    private fun stretchOffline(pcm: ShortArray, frames: Int, rate: Int, pitch: Float, speed: Float): ShortArray {
        val direct = java.nio.ByteBuffer.allocateDirect(frames * 4).order(java.nio.ByteOrder.nativeOrder()).asShortBuffer()
        direct.put(pcm, 0, frames * 2); direct.position(0)
        val audio = DecodedAudio(direct, frames, rate).also { it.publish(0, frames); it.finish(true, frames) }
        val stretcher: TimeStretcher = timeStretcher(audio) { false }
        stretcher.pitch = pitch; stretcher.speed = speed; stretcher.seek(0)
        var out = ShortArray(((frames / speed) * 1.1 + 8192).toInt().coerceAtLeast(8192) * 2)
        var written = 0
        val chunk = ShortArray(4096 * 2)
        try {
            while (!stretcher.finished) {
                val n = stretcher.render(chunk, 4096)
                if (n == 0 && stretcher.finished) break
                if ((written + n) * 2 > out.size) out = out.copyOf(maxOf(out.size * 3 / 2, (written + n) * 2 + 8192))
                System.arraycopy(chunk, 0, out, written * 2, n * 2)
                written += n
            }
        } finally { stretcher.release() }
        return out.copyOf(written * 2)
    }

    private data class DecodeResult(val sampleRate: Int, val channels: Int, val dataBytes: Long)

    private fun decodeInterval(
        context: Context, uri: Uri, output: File, startMs: Long, endMs: Long
    ): DecodeResult {
        require(endMs > startMs) { "Loop end must be after loop start" }
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var track = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                if (format.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    track = i; inputFormat = format; break
                }
            }
            val format = inputFormat ?: error("No audio track found")
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            decoder = codec
            codec.configure(format, null, null, 0)
            codec.start()
            extractor.selectTrack(track)
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = 2
            var inputDone = false
            var outputDone = false
            var bytesWritten = 0L
            val info = MediaCodec.BufferInfo()
            FileOutputStream(output).use { stream ->
                var guard = 0
                while (!outputDone && guard++ < 500000) {
                    if (!inputDone) {
                        val inputIndex = codec.dequeueInputBuffer(10_000)
                        if (inputIndex >= 0) {
                            val input = codec.getInputBuffer(inputIndex)!!
                            val size = extractor.readSampleData(input, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime.coerceAtLeast(0L), 0)
                                extractor.advance()
                            }
                        }
                    }
                    when (val outIndex = codec.dequeueOutputBuffer(info, 10_000)) {
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val out = codec.outputFormat
                            sampleRate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            if (out.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = out.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                        MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                        else -> if (outIndex >= 0) {
                            val buffer = codec.getOutputBuffer(outIndex)
                            if (buffer != null && info.size > 0) {
                                buffer.position(info.offset); buffer.limit(info.offset + info.size)
                                val pcm = buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
                                val bytesPerSample = when (encoding) { 3 -> 1; 4, 22 -> 4; 21 -> 3; else -> 2 }
                                val frameBytes = max(1, channels) * bytesPerSample
                                val frames = info.size / frameBytes
                                val out = ByteArray(frames * channels * 2)
                                var outOffset = 0
                                for (frame in 0 until frames) {
                                    val timeMs = info.presentationTimeUs / 1000L + frame * 1000L / sampleRate
                                    if (timeMs < startMs || timeMs >= endMs) continue
                                    val samples = FloatArray(channels)
                                    for (channel in 0 until channels) {
                                        val offset = frame * frameBytes + channel * bytesPerSample
                                        samples[channel] = when (encoding) {
                                            3 -> ((pcm.get(offset).toInt() and 0xff) - 128) / 128f
                                            4 -> pcm.getFloat(offset)
                                            21 -> {
                                                val raw = (pcm.get(offset).toInt() and 0xff) or
                                                    ((pcm.get(offset + 1).toInt() and 0xff) shl 8) or
                                                    ((pcm.get(offset + 2).toInt() and 0xff) shl 16)
                                                (if (raw and 0x800000 != 0) raw or -0x1000000 else raw) / 8388608f
                                            }
                                            22 -> pcm.getInt(offset).toFloat() / 2147483648f
                                            else -> pcm.getShort(offset).toFloat() / 32768f
                                        }
                                    }
                                    for (channel in 0 until channels) {
                                        val shortValue = (samples[channel].coerceIn(-1f, 1f) * 32767f).toInt().coerceIn(-32768, 32767)
                                        out[outOffset++] = (shortValue and 0xff).toByte()
                                        out[outOffset++] = ((shortValue ushr 8) and 0xff).toByte()
                                    }
                                }
                                if (outOffset > 0) { stream.write(out, 0, outOffset); bytesWritten += outOffset }
                            }
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                            codec.releaseOutputBuffer(outIndex, false)
                        }
                    }
                }
            }
            check(bytesWritten > 0L) { "No audio samples found in the selected loop interval" }
            return DecodeResult(sampleRate, channels, bytesWritten)
        } finally {
            runCatching { decoder?.stop() }; runCatching { decoder?.release() }; runCatching { extractor.release() }
        }
    }

    private fun writeWavHeader(out: java.io.OutputStream, dataBytes: Long, sampleRate: Int, channels: Int) {
        fun ascii(value: String) = out.write(value.toByteArray(Charsets.US_ASCII))
        fun u16(value: Int) { out.write(value and 0xff); out.write((value ushr 8) and 0xff) }
        fun u32(value: Long) { repeat(4) { shift -> out.write(((value ushr (shift * 8)) and 0xff).toInt()) } }
        ascii("RIFF"); u32(dataBytes + 36); ascii("WAVE")
        ascii("fmt "); u32(16); u16(1); u16(channels); u32(sampleRate.toLong())
        u32(sampleRate.toLong() * channels * 2); u16(channels * 2); u16(16)
        ascii("data"); u32(dataBytes)
    }
}
