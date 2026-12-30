// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import java.io.File

/**
 * Keeps the app's storage from growing by itself: temporary files left behind (an interrupted voice rendering or loop export,
 * images made for sharing) are removed when the app starts. Everything here is recreated on demand.
 */
object StorageHygiene {
    private const val TEMP_MAX_AGE_MS = 10 * 60 * 1000L          // a rendering in progress is younger than this
    private const val SHARED_IMAGE_MAX_AGE_MS = 60 * 60 * 1000L   // a receiving app has long finished reading it

    fun sweep(context: Context) {
        val now = System.currentTimeMillis()
        runCatching {
            context.cacheDir.listFiles()?.forEach { file ->
                val temporary = file.isFile && (file.name.startsWith("michi_lofi_") || file.name.startsWith("michi-loop-"))
                if (temporary && now - file.lastModified() > TEMP_MAX_AGE_MS) file.delete()
            }
        }
        sweepSharedImages(context)
        // Files attached to a feedback e-mail: kept for a day, long enough for the mail app to send them.
        runCatching {
            File(context.cacheDir, "feedback_attachments").listFiles()?.forEach { file ->
                if (file.isFile && now - file.lastModified() > 24 * 60 * 60 * 1000L) file.delete()
            }
        }
    }

    /** Images made for sharing: only the recent ones are kept. */
    fun sweepSharedImages(context: Context) {
        val now = System.currentTimeMillis()
        runCatching {
            File(context.cacheDir, "shared_images").listFiles()?.forEach { file ->
                if (file.isFile && now - file.lastModified() > SHARED_IMAGE_MAX_AGE_MS) file.delete()
            }
        }
    }
}
