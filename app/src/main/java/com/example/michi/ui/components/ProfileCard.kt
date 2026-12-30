// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import com.example.michi.ui.theme.AppColors
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.example.michi.translate.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.michi.data.model.UserProfile
import java.io.File

@Composable
fun ProfileCard(
    profile: UserProfile,
    hoursStudied: Long = 0L,
    onShareClick: () -> Unit,
    showShareButton: Boolean = true,
    /** The card's own drawing is recorded here, so that the shared picture is exactly what is on screen. */
    captureLayer: androidx.compose.ui.graphics.layer.GraphicsLayer? = null,
    hideShareIcon: Boolean = false,         // while the picture is taken: the button keeps its room, unseen
    onStatsClick: (() -> Unit)? = null
) = com.example.michi.translate.Squeezing {
    // Text on the card can be selected and copied with the phone's own selection handles.
    androidx.compose.foundation.text.selection.SelectionContainer {
        ProfileCardBody(profile, hoursStudied, onShareClick, showShareButton, captureLayer, hideShareIcon, onStatsClick)
    }
}

@Composable
private fun ProfileCardBody(
    profile: UserProfile,
    hoursStudied: Long = 0L,
    onShareClick: () -> Unit,
    showShareButton: Boolean = true,
    captureLayer: androidx.compose.ui.graphics.layer.GraphicsLayer?,
    hideShareIcon: Boolean,
    onStatsClick: (() -> Unit)?
) {
    val backgroundColor = AppColors.CardBackground
    val textColor = MaterialTheme.colorScheme.onSurface
    val secondaryTextColor =
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
    val progressColor = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (captureLayer == null) Modifier else Modifier.drawWithContent {
                captureLayer.record { this@drawWithContent.drawContent() }
                drawLayer(captureLayer)
            })
            .background(
                color = backgroundColor,
                shape = RoundedCornerShape(14.dp)
            )
            .border(
                width = 1.dp,
                color = secondaryTextColor.copy(alpha = 0.25f),
                shape = RoundedCornerShape(14.dp)
            )
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.width(105.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(CircleShape)
                        .border(
                            width = 1.dp,
                            color = secondaryTextColor,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    ProfileImage(
                        uriString = profile.profileImageUri,
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                    )

                }

                Spacer(modifier = Modifier.height(4.dp))

                androidx.compose.material3.Text(
                    text = profile.username,
                    maxLines = 1,
                    softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                XpBar(
                    level = profile.level,
                    currentXp = profile.currentXp,
                    xpForNextLevel = profile.xpForNextLevel,
                    totalXp = profile.totalXp,
                    textColor = textColor,
                    secondaryTextColor = secondaryTextColor,
                    progressColor = progressColor,
                    progressBackgroundColor =
                        secondaryTextColor.copy(alpha = 0.22f)
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        // Full size whenever it fits; a little smaller instead of "…" on narrow cards or wide fonts.
                        val started = remember(profile.started) { com.example.michi.data.repository.Stats.startDay() ?: profile.started }
                        CardFitText("Started: ${
                            started.dayOfMonth.toString().padStart(2, '0')
                        }-${
                            started.monthValue.toString().padStart(2, '0')
                        }-${
                            started.year
                        }", textColor)
                        CardFitText("Hours studied: $hoursStudied", textColor)

                    }

                    if (onStatsClick != null) {
                        IconButton(onClick = onStatsClick, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = Icons.Default.BarChart,
                                contentDescription = com.example.michi.translate.UiText.of("Statistics"),
                                tint = if (hideShareIcon) Color.Transparent else textColor
                            )
                        }
                    }
                    if (showShareButton) {
                        IconButton(
                            onClick = onShareClick,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = com.example.michi.translate.UiText.of("Share profile card"),
                                tint = if (hideShareIcon) Color.Transparent else textColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileImage(
    uriString: String?,
    modifier: Modifier
) {
    if (uriString == null) return

    val context = LocalContext.current

    // Decoded once and kept for the whole process, so coming back to the menu shows the
    // picture on the very first frame instead of decoding it again.
    val key = remember(uriString) {
        val path = Uri.parse(uriString).takeIf { it.scheme != "content" }?.path
        uriString + (path?.let { File(it).lastModified() } ?: 0L)
    }
    val bitmap by produceState<android.graphics.Bitmap?>(
        ProfileImageCache.get(key) ?: ProfileImageCache.readThumbnail(context, key), key
    ) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)

                val stream =
                    if (uri.scheme == "content") {
                        context.contentResolver.openInputStream(uri)
                    } else {
                        File(uri.path ?: uriString).inputStream()
                    }

                stream?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()?.let { ProfileImageCache.shrinkAndStore(context, key, it) }
        }
    }

    bitmap?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = com.example.michi.translate.UiText.of("Profile picture"),
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    }
}



private object ProfileImageCache {
    private const val MAX_SIDE = 400
    private var key: String? = null
    private var bitmap: android.graphics.Bitmap? = null
    @Synchronized fun get(k: String): android.graphics.Bitmap? = if (key == k) bitmap else null
    @Synchronized private fun put(k: String, b: android.graphics.Bitmap) { key = k; bitmap = b }

    private fun thumbnailFile(context: android.content.Context, k: String) =
        File(context.cacheDir, "profile_thumb_${k.hashCode()}.png")

    /** A small copy of the picture on disk: decoding it takes a few milliseconds, so the
     *  very first frame after a cold start can already show it. */
    fun readThumbnail(context: android.content.Context, k: String): android.graphics.Bitmap? {
        val file = thumbnailFile(context, k)
        if (!file.isFile) return null
        return BitmapFactory.decodeFile(file.absolutePath)?.also { put(k, it) }
    }

    fun shrinkAndStore(context: android.content.Context, k: String, full: android.graphics.Bitmap): android.graphics.Bitmap {
        val scale = MAX_SIDE.toFloat() / maxOf(full.width, full.height)
        val small = if (scale < 1f) {
            android.graphics.Bitmap.createScaledBitmap(
                full, (full.width * scale).toInt().coerceAtLeast(1), (full.height * scale).toInt().coerceAtLeast(1), true
            )
        } else full
        runCatching {
            context.cacheDir.listFiles { f -> f.name.startsWith("profile_thumb_") }?.forEach { it.delete() }
            thumbnailFile(context, k).outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        put(k, small)
        return small
    }
}

/** One line at 14 sp, stepping down to 11 sp only if it does not fit; translated like every interface text. */
@Composable
private fun CardFitText(text: String, color: Color) {
    val shown = if (com.example.michi.translate.TranslationService.isTranslating) com.example.michi.translate.translated(text) else text
    androidx.compose.foundation.text.BasicText(
        text = shown,
        style = androidx.compose.material3.LocalTextStyle.current.merge(androidx.compose.ui.text.TextStyle(color = color, fontSize = 14.sp)),
        maxLines = 1,
        softWrap = false,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 14.sp, stepSize = 0.5.sp)
    )
}
