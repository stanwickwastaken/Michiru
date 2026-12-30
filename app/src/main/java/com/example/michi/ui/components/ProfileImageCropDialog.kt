// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import com.example.michi.translate.Button
import com.example.michi.translate.TextButton
import com.example.michi.translate.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileImageCropDialog(
    bitmap: Bitmap,
    onDismiss: () -> Unit,
    onConfirm: (Bitmap) -> Unit
) {
    val density = LocalDensity.current
    val viewport = 260.dp
    val viewportPx = with(density) { viewport.toPx() }

    // This is the exact scale used by ContentScale.Crop to cover the square viewport.
    val baseScale = max(
        viewportPx / bitmap.width.toFloat(),
        viewportPx / bitmap.height.toFloat()
    )
    val renderedWidthPx = bitmap.width * baseScale
    val renderedHeightPx = bitmap.height * baseScale

    val zoomState = remember(bitmap) { mutableStateOf(1f) }
    val translationXState = remember(bitmap) { mutableStateOf(0f) }
    val translationYState = remember(bitmap) { mutableStateOf(0f) }

    var zoom by zoomState
    var translationX by translationXState
    var translationY by translationYState

    fun clampX(value: Float, currentZoom: Float): Float {
        val maxOffset = ((renderedWidthPx * currentZoom - viewportPx) / 2f)
            .coerceAtLeast(0f)
        return value.coerceIn(-maxOffset, maxOffset)
    }

    fun clampY(value: Float, currentZoom: Float): Float {
        val maxOffset = ((renderedHeightPx * currentZoom - viewportPx) / 2f)
            .coerceAtLeast(0f)
        return value.coerceIn(-maxOffset, maxOffset)
    }

    fun setZoom(value: Float) {
        val nextZoom = value.coerceIn(1f, 5f)
        zoom = nextZoom
        translationX = clampX(translationX, nextZoom)
        translationY = clampY(translationY, nextZoom)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Reframe profile picture", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Drag to reposition. Pinch or use the slider to zoom.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Box(
                    modifier = Modifier
                        .size(viewport)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(bitmap) {
                            detectTransformGestures { centroid, pan, zoomChange, _ ->
                                val previousZoom = zoom
                                val nextZoom = (previousZoom * zoomChange).coerceIn(1f, 5f)
                                val factor = nextZoom / previousZoom

                                // Translation is relative to the center of the square viewport.
                                // Scaling around the gesture centroid keeps the pinch focal point stable.
                                val centroidX = centroid.x - size.width / 2f
                                val centroidY = centroid.y - size.height / 2f
                                val nextX = centroidX +
                                    (translationX - centroidX) * factor + pan.x
                                val nextY = centroidY +
                                    (translationY - centroidY) * factor + pan.y

                                zoom = nextZoom
                                translationX = clampX(nextX, nextZoom)
                                translationY = clampY(nextY, nextZoom)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Render into the viewport itself. ContentScale.Crop and the bitmap crop
                    // below now share the same square viewport and center-based transform.
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = com.example.michi.translate.UiText.of("Profile picture crop preview"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = zoom,
                                scaleY = zoom,
                                translationX = translationX,
                                translationY = translationY
                            )
                    )
                }

                Text("Zoom", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = zoom,
                    onValueChange = ::setZoom,
                    valueRange = 1f..5f,
                    colors = SliderDefaults.colors(
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                        activeTickColor = MaterialTheme.colorScheme.primary,
                        inactiveTickColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    thumb = {},
                    track = { sliderState ->
                        SliderDefaults.Track(
                            sliderState = sliderState,
                            drawStopIndicator = null,
                            colors = SliderDefaults.colors(
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                                activeTickColor = MaterialTheme.colorScheme.primary,
                                inactiveTickColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        )
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val sourceScale = baseScale * zoom
                            val cropSide = (viewportPx / sourceScale)
                                .roundToInt()
                                .coerceIn(1, minOf(bitmap.width, bitmap.height))

                            // The screen-space translation maps back to source pixels by
                            // dividing by the exact same scale used for the preview.
                            val centerX = (
                                bitmap.width / 2f - translationX / sourceScale
                            ).coerceIn(cropSide / 2f, bitmap.width - cropSide / 2f)
                            val centerY = (
                                bitmap.height / 2f - translationY / sourceScale
                            ).coerceIn(cropSide / 2f, bitmap.height - cropSide / 2f)

                            val left = (centerX - cropSide / 2f)
                                .roundToInt()
                                .coerceIn(0, bitmap.width - cropSide)
                            val top = (centerY - cropSide / 2f)
                                .roundToInt()
                                .coerceIn(0, bitmap.height - cropSide)

                            val squareCrop = Bitmap.createBitmap(
                                bitmap,
                                left,
                                top,
                                cropSide,
                                cropSide
                            )
                            onConfirm(Bitmap.createScaledBitmap(squareCrop, 512, 512, true))
                        }
                    ) {
                        Text("Use picture")
                    }
                }
            }
        }
    }
}
