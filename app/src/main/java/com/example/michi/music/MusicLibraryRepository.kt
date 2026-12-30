// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.music

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DeviceAudioTrack(
    val uri: Uri,
    val title: String,
    val durationMs: Long,
    val dateAddedSeconds: Long,
    val mimeType: String?
)

/** The permission needed to read the user's own music files. */
internal val AUDIO_PERMISSION: String =
    if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_AUDIO
    else android.Manifest.permission.READ_EXTERNAL_STORAGE

internal fun hasAudioPermission(context: Context): Boolean =
    context.checkSelfPermission(AUDIO_PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED

object MusicLibraryRepository {
    private val mutableTracks = MutableStateFlow<List<DeviceAudioTrack>>(emptyList())
    val tracks: StateFlow<List<DeviceAudioTrack>> = mutableTracks.asStateFlow()
    @Volatile private var observer: ContentObserver? = null
    private val observerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val refreshing = java.util.concurrent.atomic.AtomicBoolean(false)

    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        if (!refreshing.compareAndSet(false, true)) return@withContext   // one scan at a time
        try { scan(context) } finally { refreshing.set(false) }
    }

    private fun scan(context: Context) {
        val resolver = context.applicationContext.contentResolver
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.MIME_TYPE
        )
        val result = mutableListOf<DeviceAudioTrack>()
        val sort = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        resolver.query(collection, projection, null, null, sort)?.use { cursor ->
            val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
            val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val dateCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
            val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                    ?: cursor.getString(nameCol)?.substringBeforeLast('.') ?: "Unknown audio"
                val duration = cursor.getLong(durationCol).coerceAtLeast(0L)
                val dateAdded = cursor.getLong(dateCol)
                val uri = ContentUris.withAppendedId(collection, id)
                result += DeviceAudioTrack(uri, title, duration, dateAdded, cursor.getString(mimeCol))
                // Publish partial results so the screen can populate while scanning.
                if (mutableTracks.value.isEmpty() && result.size % 40 == 0) mutableTracks.value = result.toList()   // a filled list is replaced only once, at the end
            }
        }
        mutableTracks.value = result.sortedByDescending { it.dateAddedSeconds }
    }

    fun registerObserver(context: Context, onChanged: suspend () -> Unit) {
        unregisterObserver(context)
        val handler = Handler(Looper.getMainLooper())
        val next = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                // Debounced by the caller's background dispatcher; MediaStore changes are infrequent.
                observerScope.launch { runCatching { onChanged() } }
            }
        }
        observer = next
        context.applicationContext.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, next
        )
    }

    fun unregisterObserver(context: Context) {
        observer?.let { runCatching { context.applicationContext.contentResolver.unregisterContentObserver(it) } }
        observer = null
    }
}
