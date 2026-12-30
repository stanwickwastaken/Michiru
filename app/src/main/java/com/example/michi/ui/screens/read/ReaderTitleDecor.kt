// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.read

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.michi.ui.theme.AppColors
import com.example.michi.ui.theme.ThemeState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The box behind a story's title, drawn in the look of the reader theme with flat vector shapes:
 * a tide (underwater), flames rising from an outlined box (fire), a look into a bush (forest), a frame of four
 * flowering branches (sakura). Everything is drawn from the box's size, with fixed seeds, so it never changes
 * from one opening to the next.
 */

/** Room around the title box for what is drawn outside it (flames above it, branch ends past its corners). */
fun ReaderTheme.titleOuterPadding(): PaddingValues = when (this) {
    ReaderTheme.FIRE -> PaddingValues(top = 30.dp, bottom = 6.dp)
    ReaderTheme.SAKURA -> PaddingValues(horizontal = 16.dp, vertical = 18.dp)
    ReaderTheme.FOREST -> PaddingValues(top = 6.dp, bottom = 6.dp)
    else -> PaddingValues(0.dp)
}

/** Room inside the box around the title, so the decoration never covers it. */
fun ReaderTheme.titleInnerPadding(): PaddingValues = when (this) {
    ReaderTheme.UNDERWATER -> PaddingValues(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 14.dp)
    ReaderTheme.FIRE -> PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 12.dp)
    ReaderTheme.FOREST -> PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 20.dp)
    ReaderTheme.SAKURA -> PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)
    else -> PaddingValues(horizontal = 14.dp, vertical = 12.dp)
}

/** Colour of the title on the box, when the theme needs its own (the forest's shaded inside takes light text). */
fun ReaderTheme.titleInk(): Color? = if (this == ReaderTheme.FOREST) Color(0xFFF2F8E6) else null
fun ReaderTheme.titleHint(): Color? = if (this == ReaderTheme.FOREST) Color(0xFFDDEBCF) else null

/** A box colour: the given light colour, or in dark mode the paper tinted with [accent] so light text stays readable. */
private fun boxColor(light: Color, accent: Color, amount: Float): Color =
    if (ThemeState.isDark) lerp(AppColors.Paper, accent, amount) else light

/** Draws the theme's title box behind the content (and, for fire, its flames in front of the box's top edge). */
fun Modifier.readerTitleDecor(theme: ReaderTheme): Modifier = this.drawWithCache {
    val dp = density
    val w = size.width
    val h = size.height
    when (theme) {
        ReaderTheme.UNDERWATER -> {
            fun wave(y: Float, a: Float, ph: Float) = Path().apply {
                moveTo(0f, y + a * sin(ph))
                var x = 0f
                while (x <= w) { lineTo(x, y + a * sin(x / w * PI.toFloat() * 4f + ph)); x += 4f * dp }
                lineTo(w, y + a * sin(PI.toFloat() * 4f + ph))
            }
            val top = 6f * dp
            val body = Path().apply {
                moveTo(0f, top)
                var x = 0f
                while (x <= w) { lineTo(x, top + 5f * dp * sin(x / w * PI.toFloat() * 4f)); x += 4f * dp }
                lineTo(w, top)
                lineTo(w, h - 4f * dp)
                for (i in 0 until 8) {   // a soft swell along the bottom, right to left
                    val x0 = w - i * w / 8f; val x1 = w - (i + 1) * w / 8f
                    quadraticTo((x0 + x1) / 2f, h + (if (i % 2 == 1) 3f else -8f) * dp, x1, h - 4f * dp)
                }
                close()
            }
            val fill = Brush.verticalGradient(listOf(
                boxColor(Color(0xFFCDEFF8), Color(0xFF4FB0E0), 0.30f),
                boxColor(Color(0xFF8FD3EA), Color(0xFF2468B0), 0.45f)))
            val foam = wave(top, 5f * dp, 0f)
            val foam2 = wave(top + 7f * dp, 4f * dp, 0.8f)
            val swell = wave(h - 16f * dp, 3f * dp, 1.6f)
            onDrawBehind {
                drawPath(body, fill)
                drawPath(foam, Color.White, style = Stroke(3f * dp, cap = StrokeCap.Round))
                drawPath(foam2, Color.White.copy(alpha = 0.7f), style = Stroke(1.2f * dp))
                drawPath(swell, Color(0xFF5FB8D8).copy(alpha = 0.6f), style = Stroke(1.5f * dp))
            }
        }
        ReaderTheme.FIRE -> {
            val fill = Brush.verticalGradient(listOf(
                boxColor(Color(0xFFFFE7C4), Color(0xFFFF9A3C), 0.25f),
                boxColor(Color(0xFFFFC48C), Color(0xFFFF6A1E), 0.40f)))
            // Rows of teardrop flame tongues along the box's top edge, in front of it.
            // [valley]: how low the dips between tongues go; above the box's top edge for the back row, so the box's
            // outline never shows between two flames.
            fun tongues(base: Float, valley: Float, n: Int, hMin: Float, hMax: Float, seed: Float, lean: Float, foot: Float) = Path().apply {
                // 1 dp past each side: the box border (2 dp, half of it outside the box) is covered to its last pixel
                val e = 1f * dp
                moveTo(-e, base + foot); lineTo(-e, valley); lineTo(0f, valley)
                val step = w / n
                for (i in 0 until n) {
                    val x0 = i * step; val x1 = x0 + step
                    val r = (abs(sin(i * 12.9898f + seed) * 43758.5453f)) % 1f
                    val tip = base - (hMin + (hMax - hMin) * r) * dp
                    // the tip leans a little, but stays near the middle: a tip far to one side bends the tongue into a hook
                    val tx = x0 + step * (0.5f + (lean * (r - 0.5f)).coerceIn(-0.08f, 0.08f)); val g = valley - tip
                    cubicTo(x0 + step * 0.02f, valley - g * 0.45f, tx - step * 0.22f, tip + g * 0.35f, tx, tip)
                    cubicTo(tx + step * 0.22f, tip + g * 0.35f, x1 - step * 0.02f, valley - g * 0.45f, x1, valley)
                }
                lineTo(w + e, valley); lineTo(w + e, base + foot); close()
            }
            // The box's border: its sides start just under the flames and go round the bottom; no top edge, so the
            // border ends where it meets the fire.
            val border = Path().apply {
                val r = 6f * dp; val from = 10f * dp
                moveTo(0f, from); lineTo(0f, h - r); quadraticTo(0f, h, r, h)
                lineTo(w - r, h); quadraticTo(w, h, w, h - r); lineTo(w, from)
            }
            val red = tongues(6f * dp, -3f * dp, 9, 16f, 30f, 1f, 0.25f, 6f * dp)
            // the orange row repeats the red row's tongues (same places, same lean), 62% as tall
            val orange = tongues(8f * dp, 2f * dp, 9, 16f * 0.62f, 30f * 0.62f, 1f, 0.25f, 4f * dp)
            val yellow = tongues(10f * dp, 6f * dp, 16, 4f, 13f, 3f, 0.3f, 2f * dp)
            onDrawWithContent {
                drawRoundRect(fill, cornerRadius = CornerRadius(6f * dp))
                drawPath(border, Color(0xFFE2381A), style = Stroke(2f * dp))
                drawPath(red, Color(0xFFE2381A))
                drawPath(orange, Color(0xFFFF8A1E))
                drawPath(yellow, Color(0xFFFFC44A))
                drawContent()
            }
        }
        ReaderTheme.FOREST -> {
            val rnd = kotlin.random.Random(33)
            val r = { rnd.nextFloat() }
            // Leaves of one layer: a lighter top half, a darker bottom half and a pale midrib, each from its stem.
            class Layer(val light: Color, val dark: Color, val rib: Color)
            class Leaf(val layer: Layer, val top: Path, val bottom: Path, val rib: Path)
            val leaves = mutableListOf<Leaf>()
            fun leaf(layer: Layer, x: Float, y: Float, angleDeg: Float, l: Float, wd: Float) {
                val a = angleDeg / 180f * PI.toFloat(); val c = cos(a); val s = sin(a)
                fun p(u: Float, v: Float) = Offset(x + u * c - v * s, y + u * s + v * c)
                val (top, bottom) = listOf(-1f, 1f).map { sign ->
                    val o = p(0f, 0f); val c1 = p(l * 0.3f, sign * wd); val c2 = p(l * 0.72f, sign * wd * 0.9f); val tip = p(l, 0f)
                    Path().apply { moveTo(o.x, o.y); cubicTo(c1.x, c1.y, c2.x, c2.y, tip.x, tip.y); close() }
                }
                val r0 = p(l * 0.05f, 0f); val r1 = p(l * 0.85f, 0f)
                leaves += Leaf(layer, top, bottom, Path().apply { moveTo(r0.x, r0.y); lineTo(r1.x, r1.y) })
            }
            // A stem on the box's edge and the angle pointing into the box there, give or take [spread] degrees.
            fun edge(spread: Float): Triple<Float, Float, Float> {
                val p = r() * (2 * w + 2 * h)
                val (x, y, a) = when {
                    p < w -> Triple(p, r() * 3f * dp, 90f)
                    p < w + h -> Triple(w - r() * 3f * dp, p - w, 180f)
                    p < 2 * w + h -> Triple(2 * w + h - p, h - r() * 3f * dp, -90f)
                    else -> Triple(r() * 3f * dp, 2 * w + 2 * h - p, 0f)
                }
                // Near a corner, leaves grow diagonally into the box (straight in from one side, they would cross the
                // other side's leaves at odd angles).
                val corner = 28f * dp
                val cx = if (x < w / 2) corner else w - corner
                val cy = if (y < h / 2) corner else h - corner
                val nearCorner = (x < corner || x > w - corner) && (y < corner || y > h - corner)
                val base = if (nearCorner) Math.toDegrees(kotlin.math.atan2((cy - y).toDouble(), (cx - x).toDouble())).toFloat() else a
                return Triple(x, y, base + (r() - 0.5f) * spread)
            }
            val scale = (2 * (w + h)) / (856f * dp)   // as many leaves per length of edge as in the design (332 × 96 dp)
            val back = Layer(Color(0xFF24592A), Color(0xFF1C4A21), Color(0xFF3E7A42))
            val mid = Layer(Color(0xFF3C8E41), Color(0xFF2F7735), Color(0xFF7CC072))
            val front = Layer(Color(0xFF5DB55B), Color(0xFF47A04A), Color(0xFFB6E2A0))
            repeat((120 * scale).roundToInt()) { val (x, y, a) = edge(50f); leaf(back, x, y, a, (20 + r() * 10) * dp, (6 + r() * 3) * dp) }
            repeat((150 * scale).roundToInt()) { val (x, y, a) = edge(60f); leaf(mid, x, y, a, (15 + r() * 7) * dp, (5 + r() * 2.5f) * dp) }
            repeat((110 * scale).roundToInt()) { val (x, y, a) = edge(60f); leaf(front, x, y, a, (11 + r() * 6) * dp, (4.5f + r() * 2) * dp) }
            val clip = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, CornerRadius(14f * dp))) }
            val shade = Brush.radialGradient(listOf(Color(0xFF3A7A3E), Color(0xFF21502A)), center = Offset(w / 2, h / 2), radius = maxOf(w, h) * 0.65f)
            onDrawBehind {
                clipPath(clip) {
                    drawRect(shade)
                    for (leaf in leaves) {
                        drawPath(leaf.top, leaf.layer.light)
                        drawPath(leaf.bottom, leaf.layer.dark)
                        drawPath(leaf.rib, leaf.layer.rib.copy(alpha = 0.55f), style = Stroke(0.8f * dp))
                    }
                }
            }
        }
        ReaderTheme.SAKURA -> {
            val fill = boxColor(Color(0xFFFFE6EE), Color(0xFFF08FB0), 0.30f)
            val bark = Color(0xFF5A3626)
            data class Bloom(val x: Float, val y: Float, val r: Float, val rot: Float, val bud: Boolean)
            val blooms = mutableListOf<Bloom>()
            val strokes = mutableListOf<Pair<Path, Float>>()
            fun free(x: Float, y: Float, rr: Float) = blooms.all { hypot(it.x - x, it.y - y) > it.r + rr + 1.5f * dp }
            // A slightly messy branch from (x1,y1) to (x2,y2): wobbly, thick at the base and thinning toward the tip,
            // with flowers and buds scattered on it, never on top of one another.
            fun branch(x1: Float, y1: Float, x2: Float, y2: Float, seed: Int, many: Boolean) {
                val rnd = kotlin.random.Random(seed); val rf = { rnd.nextFloat() }
                val len = hypot(x2 - x1, y2 - y1); val ux = (x2 - x1) / len; val uy = (y2 - y1) / len; val nx = -uy; val ny = ux
                fun at(t: Float, off: Float) = Offset(x1 + ux * len * t + nx * off, y1 + uy * len * t + ny * off)
                val n = 7
                val pts = (0..n).map { i -> at(i / n.toFloat(), if (i == 0 || i == n) 0f else (rf() - 0.5f) * 5f * dp) }
                fun line(to: Int) = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 1..to) { val p = pts[i - 1]; val q = pts[i]; quadraticTo(p.x, p.y, (p.x + q.x) / 2, (p.y + q.y) / 2) }
                    lineTo(pts[to].x, pts[to].y)
                }
                strokes += line(n) to 3.5f * dp
                strokes += line((n * 0.75f).roundToInt()) to 5f * dp
                strokes += line((n * 0.45f).roundToInt()) to 6.5f * dp
                val want = if (many) 5 + (rf() * 3).toInt() else 2 + (rf() * 2).toInt()
                var made = 0; var tries = 0
                while (made < want && tries < 60) {
                    tries++
                    val t = 0.04f + rf() * 0.92f; val rr = (4 + rf() * 3.5f) * dp; val p = at(t, (rf() - 0.5f) * 4f * dp)
                    if (!free(p.x, p.y, rr)) continue
                    blooms += Bloom(p.x, p.y, rr, rf() * 72f, false); made++
                }
                var buds = 0; var k = 0
                while (k < 30 && buds < (if (many) 4 else 2)) {
                    k++
                    val p = at(rf(), (rf() - 0.5f) * 6f * dp); val rr = (1.6f + rf()) * dp
                    if (!free(p.x, p.y, rr)) continue
                    blooms += Bloom(p.x, p.y, rr, 0f, true); buds++
                }
            }
            val o = 13f * dp
            branch(-o, 2f * dp, w + o, -1f * dp, 3, true)                  // top
            branch(w + o - 4f * dp, h, -o, h + 2f * dp, 11, true)           // bottom
            branch(1f * dp, h + o, -1f * dp, -o, 7, false)                  // left
            branch(w - 1f * dp, -o, w + 1f * dp, h + o, 5, false)           // right
            val petal = Color(0xFFFFC1D6); val petalEdge = Color(0xFFE5779F); val heart = Color(0xFFF7D35C); val bud = Color(0xFFF59BBB)
            onDrawBehind {
                drawRect(fill)
                for ((path, width) in strokes) drawPath(path, bark, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
                for (b in blooms) {
                    if (b.bud) { drawCircle(bud, b.r, Offset(b.x, b.y)); continue }
                    for (i in 0 until 5) rotate(b.rot + i * 72f, Offset(b.x, b.y)) {
                        val tl = Offset(b.x - b.r * 0.42f, b.y - b.r * 0.55f - b.r * 0.6f); val sz = Size(b.r * 0.84f, b.r * 1.2f)
                        drawOval(petal, tl, sz)
                        drawOval(petalEdge, tl, sz, style = Stroke(0.6f * dp))
                    }
                    drawCircle(heart, b.r * 0.22f, Offset(b.x, b.y))
                }
            }
        }
        else -> {
            val band = theme.titleBand()
            onDrawBehind { drawRect(band) }
        }
    }
}

