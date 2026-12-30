// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.sharing

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

class AndroidShareCardManager : ShareCardManager {

    override fun shareProfileCard(
        context: Context,
        bitmap: Bitmap
    ) {
        val uri = createTemporaryShareUri(context, bitmap) ?: return

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("Michi profile card", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        context.startActivity(
            Intent.createChooser(shareIntent, "Share Michi profile card").apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        )
    }

    private fun createTemporaryShareUri(
        context: Context,
        bitmap: Bitmap
    ): android.net.Uri? {
        return runCatching {
            val directory = File(context.cacheDir, "shared_images").apply {
                if (!exists()) mkdirs()
            }

            com.example.michi.data.repository.StorageHygiene.sweepSharedImages(context)   // older shared images are not kept
            // Give every share a distinct URI. Receiving apps can cache previews/content
            // by URI; reusing a fixed filename can therefore display an older image.
            // Keep previous files available while a receiving app may still be reading them.
            val imageFile = File(
                directory,
                "michi_profile_share_${UUID.randomUUID()}.png"
            )
            imageFile.outputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            }

            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                imageFile
            )
        }.getOrNull()
    }
}
