// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb

/**
 * The picture that is shared: the card as it was drawn on screen (not a screenshot, so nothing behind it), on its
 * solid colour with rounded corners and transparent pixels outside the curves.
 */
fun solidCardPicture(card: ImageBitmap, color: Color, cornerPx: Float): Bitmap {
    val drawn = card.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)   // the captured one is in graphics memory
    val picture = Bitmap.createBitmap(drawn.width, drawn.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(picture)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.copy(alpha = 1f).toArgb() }
    canvas.drawRoundRect(RectF(0f, 0f, drawn.width.toFloat(), drawn.height.toFloat()), cornerPx, cornerPx, paint)
    canvas.drawBitmap(drawn, 0f, 0f, null)
    return picture
}
