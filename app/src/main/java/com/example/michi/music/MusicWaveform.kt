// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.music

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.max

data class MusicWaveformState(
    val peaks: List<Float> = emptyList(),
    val progress: Float = 0f,
    val isLoading: Boolean = false,
    val isComplete: Boolean = false
)

/**
 * Incremental waveform decoder with persistent per-track checkpoints.
 * Only tracks explicitly activated by the user are decoded. Partial progress
 * survives track changes and process restarts.
 */
object MusicWaveform {
    private const val BUCKET_COUNT = 6000      // fine enough to zoom into a few seconds
    private const val CACHE_LIMIT_BYTES = 50L * 1024L * 1024L
    private const val CACHE_MAGIC = 0x4D574632 // MWF2

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activationMutex = Mutex()
    private val states = mutableMapOf<String, MutableStateFlow<MusicWaveformState>>()
    private var activeJob: kotlinx.coroutines.Job? = null
    private var activeKey: String? = null
    private var appContext: Context? = null

    @Synchronized
    fun state(context: Context, uri: Uri?): StateFlow<MusicWaveformState> {
        appContext = context.applicationContext
        val key = uri?.toString() ?: ""
        return states.getOrPut(key) { MutableStateFlow(readCachedState(uri)) }.asStateFlow()
    }

    fun activate(context: Context, uri: Uri?) {
        val app = context.applicationContext
        appContext = app
        scope.launch {
            activationMutex.withLock {
                val key = uri?.toString()
                if (key == activeKey && activeJob?.isActive == true) return@withLock
                activeJob?.cancelAndJoin()
                activeJob = null
                activeKey = key
                if (uri == null) return@withLock

                val flow = mutableState(uri)
                val cached = readCache(cacheFile(app, uri))
                if (cached.complete) {
                    flow.value = MusicWaveformState(cached.peaks.toList(), 1f, false, true)
                    return@withLock
                }
                flow.value = MusicWaveformState(cached.peaks.toList(), cached.completed.toFloat() / BUCKET_COUNT, true, false)
                activeJob = scope.launch {
                    try {
                        val decoded = decodeIncremental(app, uri, cached) { peaks, completed ->
                            flow.value = MusicWaveformState(peaks.toList(), completed.toFloat() / BUCKET_COUNT, true, false)
                        }
                        val finished = readCache(cacheFile(app, uri))
                        flow.value = MusicWaveformState(
                            finished.peaks.toList(),
                            finished.completed.toFloat() / BUCKET_COUNT,
                            false,
                            decoded && finished.complete
                        )
                    } catch (cancelled: CancellationException) {
                        val partial = readCache(cacheFile(app, uri))
                        flow.value = MusicWaveformState(partial.peaks.toList(), partial.completed.toFloat() / BUCKET_COUNT, false, false)
                        throw cancelled
                    } catch (_: Throwable) {
                        val partial = readCache(cacheFile(app, uri))
                        flow.value = MusicWaveformState(partial.peaks.toList(), partial.completed.toFloat() / BUCKET_COUNT, false, false)
                    }
                }
            }
        }
    }

    @Synchronized
    private fun mutableState(uri: Uri): MutableStateFlow<MusicWaveformState> {
        val key = uri.toString()
        return states.getOrPut(key) { MutableStateFlow(readCachedState(uri)) }
    }

    private fun readCachedState(uri: Uri?): MusicWaveformState {
        if (uri == null) return MusicWaveformState()
        val context = appContext ?: return MusicWaveformState()
        val cache = readCache(cacheFile(context, uri))
        return MusicWaveformState(cache.peaks.toList(), cache.completed.toFloat() / BUCKET_COUNT, false, cache.complete)
    }

    private data class CacheData(
        val peaks: FloatArray = FloatArray(BUCKET_COUNT),
        val completed: Int = 0,
        val complete: Boolean = false
    )

    private fun cacheDirectory(context: Context): File =
        File(context.filesDir, "music_waveforms").apply { mkdirs() }

    private fun cacheFile(context: Context, uri: Uri): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(uri.toString().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(cacheDirectory(context), "$digest.mwf")
    }

    private fun readCache(file: File): CacheData {
        if (!file.exists()) return CacheData()
        return runCatching {
            DataInputStream(FileInputStream(file)).use { input ->
                require(input.readInt() == CACHE_MAGIC)
                val count = input.readInt()
                val completed = input.readInt().coerceIn(0, BUCKET_COUNT)
                val complete = input.readBoolean()
                require(count == BUCKET_COUNT)
                val peaks = FloatArray(BUCKET_COUNT) { input.readFloat().coerceIn(0f, 1f) }
                file.setLastModified(System.currentTimeMillis())
                CacheData(peaks, completed, complete)
            }
        }.getOrElse {
            runCatching { file.delete() }
            CacheData()
        }
    }

    private fun writeCache(context: Context, uri: Uri, data: CacheData) {
        val target = cacheFile(context, uri)
        val temp = File(target.parentFile, target.name + ".tmp")
        runCatching {
            DataOutputStream(FileOutputStream(temp)).use { output ->
                output.writeInt(CACHE_MAGIC)
                output.writeInt(BUCKET_COUNT)
                output.writeInt(data.completed.coerceIn(0, BUCKET_COUNT))
                output.writeBoolean(data.complete)
                data.peaks.forEach(output::writeFloat)
                output.flush()
            }
            if (!temp.renameTo(target)) {
                target.delete()
                temp.renameTo(target)
            }
            target.setLastModified(System.currentTimeMillis())
            trimCache(context, target)
        }.also { if (it.isFailure) temp.delete() }
    }

    private fun trimCache(context: Context, keep: File) {
        val files = cacheDirectory(context).listFiles()
            ?.filter { it.isFile && it.extension == "mwf" }
            ?.sortedBy { it.lastModified() }
            ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= CACHE_LIMIT_BYTES) break
            if (file == keep) continue
            val size = file.length()
            if (file.delete()) total -= size
        }
    }

    private suspend fun decodeIncremental(
        context: Context,
        uri: Uri,
        initial: CacheData,
        onProgress: (FloatArray, Int) -> Unit
    ) : Boolean = withContext(Dispatchers.IO) {
        val peaks = initial.peaks.copyOf()
        var completed = initial.completed.coerceIn(0, BUCKET_COUNT)
        val resumeBoundary = completed
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var lastSaved = completed
        var outputDone = false
        try {
            extractor.setDataSource(context, uri, null)
            var trackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    inputFormat = format
                    break
                }
            }
            val format = inputFormat ?: return@withContext false
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext false
            val durationUs = format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            if (completed >= BUCKET_COUNT) return@withContext initial.complete
            val resumeUs = (durationUs * completed / BUCKET_COUNT).coerceAtLeast(0L)
            extractor.selectTrack(trackIndex)
            if (resumeUs > 0L) extractor.seekTo(resumeUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val codec = MediaCodec.createDecoderByType(mime)
            decoder = codec
            codec.configure(format, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var outputChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var pcmEncoding = 2
            var guard = 0

            while (!outputDone && guard++ < 200000) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)!!
                        inputBuffer.clear()
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime.coerceAtLeast(0L), 0)
                            extractor.advance()
                        }
                    }
                }

                when (val outputIndex = codec.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val out = codec.outputFormat
                        outputSampleRate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        outputChannels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        pcmEncoding = if (out.containsKey(MediaFormat.KEY_PCM_ENCODING)) out.getInteger(MediaFormat.KEY_PCM_ENCODING) else 2
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outputIndex >= 0) {
                        val buffer = codec.getOutputBuffer(outputIndex)
                        if (buffer != null && info.size > 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val pcm = buffer.slice().order(ByteOrder.LITTLE_ENDIAN)
                            val bytesPerSample = if (pcmEncoding == 4) 4 else 2
                            val frameBytes = max(1, outputChannels) * bytesPerSample
                            val frameCount = info.size / frameBytes
                            for (frame in 0 until frameCount) {
                                val timeUs = info.presentationTimeUs + frame * 1_000_000L / max(1, outputSampleRate)
                                val bucket = ((timeUs.toDouble() / durationUs) * BUCKET_COUNT)
                                    .toInt().coerceIn(0, BUCKET_COUNT - 1)
                                if (bucket < resumeBoundary) continue
                                var peak = 0f
                                repeat(max(1, outputChannels)) { channel ->
                                    val offset = frame * frameBytes + channel * bytesPerSample
                                    val sample = if (bytesPerSample == 4) pcm.getFloat(offset)
                                        else pcm.getShort(offset).toFloat() / 32768f
                                    peak = max(peak, abs(sample).coerceIn(0f, 1f))
                                }
                                peaks[bucket] = max(peaks[bucket], peak)
                                if (bucket >= completed) completed = bucket + 1
                            }
                        }
                        if (completed - lastSaved >= 32) {
                            val snapshot = CacheData(peaks.copyOf(), completed, false)
                            writeCache(context, uri, snapshot)
                            lastSaved = completed
                            onProgress(peaks, completed)
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
            if (outputDone) {
                completed = BUCKET_COUNT
                val finalPeaks = peaks.map { it.coerceAtLeast(0.015f) }.toFloatArray()
                writeCache(context, uri, CacheData(finalPeaks, BUCKET_COUNT, true))
                onProgress(finalPeaks, BUCKET_COUNT)
            } else {
                writeCache(context, uri, CacheData(peaks, completed, false))
                onProgress(peaks, completed)
            }
        } finally {
            if (completed < BUCKET_COUNT) writeCache(context, uri, CacheData(peaks, completed, false))
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
        outputDone
    }
}
