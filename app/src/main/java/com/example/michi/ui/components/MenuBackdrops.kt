// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** The styles offered for the main menu background (id to label). */
val MenuBackdropStyles = listOf(
    "plain" to "Plain",
    "waves" to "Waves",
    "asanoha" to "Asanoha",
    "shippo" to "Shippo",
    "mountains" to "Mountains",
    "petals" to "Petals"
)

/** Draws the chosen main-menu background (everything but the classic waves); static and very low contrast. */
fun DrawScope.drawMenuStyle(style: String, line: Color, top: Color, bottom: Color, dark: Boolean) {
    drawRect(Brush.verticalGradient(0f to top, 0.62f to bottom, 1f to bottom))
    drawCircle(
        brush = Brush.radialGradient(
            listOf(line.copy(alpha = 0.10f), Color.Transparent),
            center = Offset(size.width * 0.92f, size.height * 0.16f), radius = size.width * 0.42f
        ),
        radius = size.width * 0.42f, center = Offset(size.width * 0.92f, size.height * 0.16f)
    )
    when (style) {
        "asanoha" -> asanoha(line.copy(alpha = if (dark) 0.10f else 0.085f))
        "shippo" -> shippo(line.copy(alpha = if (dark) 0.10f else 0.085f))
        "mountains" -> mountains(line, bottom, dark)
        "petals" -> petals(dark, top, bottom)
        else -> Unit
    }
}

/** 麻の葉: hemp-leaf stars on a hexagon lattice, fading toward the bottom. */
private fun DrawScope.asanoha(color: Color) {
    val r = 34.dp.toPx()                       // hexagon radius
    val w = sqrt(3f) * r                       // hexagon width
    val stroke = Stroke(width = 0.9.dp.toPx())
    var row = 0
    var y = 0f
    while (y < size.height + r) {
        var x = if (row % 2 == 0) 0f else w / 2
        while (x < size.width + w) {
            val verts = (0 until 6).map { i ->
                val a = (PI / 3 * i + PI / 6).toFloat()
                Offset(x + r * cos(a), y + r * sin(a))
            }
            val c = Offset(x, y)
            val p = Path()
            for (i in 0 until 6) {
                val a = verts[i]; val b = verts[(i + 1) % 6]
                p.moveTo(a.x, a.y); p.lineTo(b.x, b.y)       // hexagon edge
                p.moveTo(c.x, c.y); p.lineTo(a.x, a.y)       // centre to vertex
                val mid = Offset((a.x + b.x) / 2, (a.y + b.y) / 2)
                p.moveTo(c.x, c.y); p.lineTo(mid.x, mid.y)   // centre to edge midpoint
                p.moveTo(a.x, a.y); p.lineTo(mid.x, mid.y)   // half of the edge triangle
            }
            drawPath(p, color, style = stroke)
            x += w
        }
        y += r * 1.5f
        row++
    }
}

/** 七宝: interlocking circles. */
private fun DrawScope.shippo(color: Color) {
    val s = 40.dp.toPx()
    val r = s * 0.7071f
    val stroke = Stroke(width = 0.9.dp.toPx())
    var j = 0
    var y = 0f
    while (y < size.height + s) {
        var x = if (j % 2 == 0) 0f else s / 2
        while (x < size.width + s) {
            drawCircle(color, r, Offset(x, y), style = stroke)
            x += s
        }
        y += s / 2
        j++
    }
}

private fun hash01(n: Int): Float {
    var h = n * 374761393
    h = (h xor (h ushr 13)) * 1274126177.toInt()
    h = h xor (h ushr 16)
    return (h and 0x7fffffff) / 2147483647f
}

/** Smooth 1-D value noise. */
private fun valueNoise(seed: Int, x: Float): Float {
    val i = kotlin.math.floor(x).toInt()
    val f = x - i
    val u = f * f * (3f - 2f * f)
    return hash01(i * 31 + seed) * (1f - u) + hash01((i + 1) * 31 + seed) * u
}

/** Ridged fractal noise (0..1): sharp peaks and saddles, like a real skyline. */
private fun ridged(seed: Int, x: Float): Float {
    var amp = 1f; var freq = 1f; var sum = 0f; var norm = 0f
    repeat(5) {
        val n = valueNoise(seed + it * 101, x * freq)
        val r = 1f - kotlin.math.abs(2f * n - 1f)
        sum += r * r * amp; norm += amp
        amp *= 0.5f; freq *= 2.1f
    }
    return sum / norm
}

/** Ink-wash mountain ranges: ridged skylines, paler and bluer in the distance, with mist between them. */
private fun DrawScope.mountains(line: Color, bottom: Color, dark: Boolean) {
    val w = size.width
    val h = size.height
    // base height, relief, noise frequency, strength: far to near
    val layers = listOf(
        floatArrayOf(0.60f, 0.20f, 1.7f, 0.055f), floatArrayOf(0.69f, 0.17f, 2.3f, 0.085f),
        floatArrayOf(0.79f, 0.13f, 3.1f, 0.12f), floatArrayOf(0.90f, 0.09f, 4.2f, 0.17f)
    )
    layers.forEachIndexed { index, (base, relief, freq, strength) ->
        val path = Path()
        path.moveTo(0f, h)
        var x = 0f
        val seed = 17 + index * 1013
        while (x <= w + 6f) {
            val u = x / w
            val y = h * base - h * relief * ridged(seed, u * freq + index * 0.37f)
            path.lineTo(x, y)
            x += 6f
        }
        path.lineTo(w, h)
        path.close()
        val a = strength * (if (dark) 1.35f else 1f)
        drawPath(
            path,
            Brush.verticalGradient(
                listOf(line.copy(alpha = a), line.copy(alpha = a * 0.35f)),
                startY = h * (base - relief), endY = h
            )
        )
        // Mist hanging in front of this ridge.
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, bottom.copy(alpha = 0.50f), Color.Transparent),
                startY = h * (base - 0.03f), endY = h * (base + 0.10f)
            ),
            topLeft = Offset(0f, h * (base - 0.03f)), size = androidx.compose.ui.geometry.Size(w, h * 0.13f)
        )
    }
}

/** Petal shapes, each centred on the origin (length about 17): notched, rounded and slim. */
private fun petalShapes(): List<Path> {
    fun shift(path: Path.() -> Unit) = Path().apply { path() }
    val notched = shift {
        moveTo(0f, 8.5f)
        cubicTo(-9f, 5.5f, -10f, -5.5f, -3f, -9f)
        quadraticBezierTo(-0.5f, -6f, 0f, -5.5f)
        quadraticBezierTo(0.5f, -6f, 3f, -9f)
        cubicTo(10f, -5.5f, 9f, 5.5f, 0f, 8.5f)
        close()
    }
    val rounded = shift {
        moveTo(0f, 8.5f)
        cubicTo(-10f, 4f, -9f, -9f, 0f, -9f)
        cubicTo(9f, -9f, 10f, 4f, 0f, 8.5f)
        close()
    }
    val slim = shift {
        moveTo(0f, 9f)
        cubicTo(-6f, 4f, -6.5f, -6f, 0f, -9.5f)
        cubicTo(6.5f, -6f, 6f, 4f, 0f, 9f)
        close()
    }
    return listOf(notched, notched, rounded, slim)
}

/**
 * Cherry petals spread evenly over the whole screen (a jittered grid). Every petal is one flat colour that is already
 * mixed with the background behind it, and none touches another, so nothing is ever drawn over anything else and no
 * transparencies add up. Five-petal blossoms are single flat shapes too, with a clear gap around them.
 */
private fun DrawScope.petals(dark: Boolean, top: Color, bottom: Color) {
    val unit = size.width / 360f
    val random = java.util.Random(11)
    val shapes = petalShapes()
    val deep = Color(0xFFE88BA4)
    val pale = Color(0xFFFBD3DE)
    val strength = if (dark) 1.15f else 1f
    fun background(y: Float) = lerp(top, bottom, (y / (size.height * 0.62f)).coerceIn(0f, 1f))
    fun flat(y: Float, tint: Color, alpha: Float) = lerp(background(y), tint, (alpha * strength).coerceIn(0f, 1f))

    // Blossoms first, on a coarse checkerboard of cells, so the petals can keep clear of them.
    val bCols = 3
    val bRows = (size.height / (size.width / bCols)).toInt().coerceAtLeast(4)
    val bW = size.width / bCols
    val bH = size.height / bRows
    val blossoms = ArrayList<Triple<Float, Float, Float>>()
    for (r in 0 until bRows) for (c in 0 until bCols) {
        if ((r + c) % 2 == 1) continue
        val cx = (c + 0.3f + random.nextFloat() * 0.4f) * bW
        val cy = (r + 0.3f + random.nextFloat() * 0.4f) * bH
        val rad = (0.85f + random.nextFloat() * 0.35f) * unit
        blossoms += Triple(cx, cy, rad)
    }
    for ((cx, cy, rad) in blossoms) {
        val spin = random.nextFloat() * 72f
        val colour = flat(cy, lerp(deep, pale, 0.35f), 0.26f)
        // The five petals share one colour, so where they meet they simply merge into one flower.
        for (i in 0 until 5) {
            withTransform({ translate(cx, cy); rotate(spin + i * 72f, Offset.Zero); translate(0f, -8.5f * rad); scale(rad, rad, Offset.Zero) }) {
                drawPath(shapes[0], colour)
            }
        }
    }

    // Loose petals: at most one per cell, kept well inside it so neighbours never touch, and away from every blossom.
    val cols = 6
    val rows = (size.height / (size.width / cols)).toInt().coerceAtLeast(8)
    val cellW = size.width / cols
    val cellH = size.height / rows
    for (r in 0 until rows) for (c in 0 until cols) {
        if (random.nextFloat() < 0.18f) continue
        val x = (c + 0.3f + random.nextFloat() * 0.4f) * cellW
        val y = (r + 0.3f + random.nextFloat() * 0.4f) * cellH
        val far = random.nextFloat()
        val scale = (0.7f + (1f - far) * 0.6f) * unit
        val tint = lerp(deep, pale, random.nextFloat() * 0.7f)
        val shape = shapes[random.nextInt(shapes.size)]
        val angle = random.nextFloat() * 360f
        if (blossoms.any { (bx, by, br) -> hypot(x - bx, y - by) < 34f * br + 14f * unit }) continue
        val colour = flat(y, tint, 0.16f + (1f - far) * 0.14f)
        withTransform({ translate(x, y); rotate(angle, Offset.Zero); scale(scale, scale, Offset.Zero) }) {
            drawPath(shape, colour)
        }
    }
}
