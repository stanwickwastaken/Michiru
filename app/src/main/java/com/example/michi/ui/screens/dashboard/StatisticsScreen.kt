// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.michi.data.repository.Stats
import com.example.michi.translate.Text
import com.example.michi.ui.components.MichiCard
import com.example.michi.ui.theme.AppColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

private enum class Metric(val label: String) { TIME("Time"), LEARNED("Learned"), REVIEWS("Reviews") }
private enum class Span(val label: String) { DAY("Day"), WEEK("Week"), MONTH("Month"), YEAR("Year"), ALL("All") }

/** One point of the graph: its label under the chart, its full name when tapped, and the three values it sums. */
private class Bucket(val axis: String, val name: String, var millis: Long = 0, var learned: Int = 0, var reviews: Int = 0) {
    fun value(m: Metric): Float = when (m) {
        Metric.TIME -> millis / 60_000f
        Metric.LEARNED -> learned.coerceAtLeast(0).toFloat()
        Metric.REVIEWS -> reviews.toFloat()
    }
}

private fun minutesText(minutes: Float): String {
    val m = minutes.toInt()
    return if (m < 60) "$m min" else "${m / 60} h ${(m % 60).toString().padStart(2, '0')}"
}

private fun valueText(m: Metric, v: Float): String = when (m) {
    Metric.TIME -> minutesText(v)
    Metric.LEARNED -> "${v.toInt()} learned"
    Metric.REVIEWS -> "${v.toInt()} reviews"
}

/** Month and day names follow the language chosen in the app, not the phone's. */
private fun appLocale(): Locale = Locale.forLanguageTag(com.example.michi.translate.TranslationService.targetCode)
private fun month(d: LocalDate) = d.month.getDisplayName(TextStyle.SHORT, appLocale())
private fun weekday(d: LocalDate) = d.dayOfWeek.getDisplayName(TextStyle.SHORT, appLocale())

/** Short label of a value on the vertical axis. */
private fun axisText(m: Metric, v: Float): String = if (m != Metric.TIME) v.toInt().toString() else {
    val minutes = v.toInt()
    when {
        minutes < 60 -> "${minutes}m"
        minutes % 60 == 0 -> "${minutes / 60}h"
        else -> "${minutes / 60}h${(minutes % 60).toString().padStart(2, '0')}"
    }
}

/** A round step for the axis, so that the highest point fits under about four lines. */
private fun axisStep(m: Metric, max: Float): Float {
    val steps = if (m == Metric.TIME) listOf(1f, 2f, 5f, 10f, 15f, 30f, 60f, 120f, 180f, 240f, 360f, 600f, 1200f, 3000f, 6000f, 12000f, 30000f, 60000f)
        else generateSequence(1f) { it * 10f }.take(8).flatMap { sequenceOf(it, it * 2f, it * 5f) }.toList()
    return steps.firstOrNull { max / it <= 4f } ?: steps.last()
}

/** The points of [span], ending now, with the recorded hours summed into them. */
private fun buckets(span: Span, hours: Map<LocalDateTime, Stats.Hour>): List<Bucket> {
    val today = LocalDate.now()
    val list: List<Pair<Bucket, (LocalDateTime) -> Boolean>> = when (span) {
        Span.DAY -> (0..23).map { h ->
            Bucket(if (h % 6 == 0) "${h}h" else "", "${h}h–${h + 1}h") to { t: LocalDateTime -> t.toLocalDate() == today && t.hour == h }
        }
        Span.WEEK -> (6 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            Bucket(weekday(d), "${weekday(d)} ${d.dayOfMonth} ${month(d)}") to { t: LocalDateTime -> t.toLocalDate() == d }
        }
        Span.MONTH -> (29 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            Bucket(if (back % 7 == 0) "${d.dayOfMonth}/${d.monthValue}" else "", "${weekday(d)} ${d.dayOfMonth} ${month(d)}") to { t: LocalDateTime -> t.toLocalDate() == d }
        }
        Span.YEAR -> (11 downTo 0).map { back ->
            val d = today.withDayOfMonth(1).minusMonths(back.toLong())
            Bucket(month(d).take(3), "${month(d)} ${d.year}") to { t: LocalDateTime -> t.year == d.year && t.monthValue == d.monthValue }
        }
        Span.ALL -> {
            val first = (hours.keys.minOrNull()?.toLocalDate() ?: today).withDayOfMonth(1)
            val months = java.time.temporal.ChronoUnit.MONTHS.between(first, today.withDayOfMonth(1)).toInt().coerceAtLeast(0)   // the phone's clock was ahead at some point
            if (months < 24) (0..months).map { i ->
                val d = first.plusMonths(i.toLong())
                val label = if (months < 12 || d.monthValue == 1 || i == 0) "${month(d).take(3)}${if (d.monthValue == 1 || i == 0) " " + d.year % 100 else ""}" else ""
                Bucket(label, "${month(d)} ${d.year}") to { t: LocalDateTime -> t.year == d.year && t.monthValue == d.monthValue }
            } else (first.year..today.year).map { y ->
                Bucket("$y", "$y") to { t: LocalDateTime -> t.year == y }
            }
        }
    }
    for ((t, h) in hours) {
        list.firstOrNull { it.second(t) }?.first?.let { b -> b.millis += h.millis; b.learned += h.learned; b.reviews += h.reviews }
    }
    return list.map { it.first }
}

/** Study time, elements learned and reviews done, as a graph over a day, a week, a month, a year or since the start. */
@Composable
fun StatisticsScreen(onBack: () -> Unit, onHomeClick: () -> Unit, onSearchClick: () -> Unit) {
    // The last choice is kept for the next visit, also after the phone restarts.
    val prefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("michi_stats_view", android.content.Context.MODE_PRIVATE)
    var metric by remember { mutableStateOf(Metric.entries.firstOrNull { it.name == prefs.getString("metric", null) } ?: Metric.TIME) }
    var span by remember { mutableStateOf(Span.entries.firstOrNull { it.name == prefs.getString("span", null) } ?: Span.WEEK) }
    var selected by remember(metric, span) { mutableIntStateOf(-1) }
    var hours by remember { mutableStateOf(Stats.all()) }
    LaunchedEffect(Unit) {          // the time of the current visit keeps adding up while the page is open
        while (true) { delay(30_000); hours = Stats.all() }
    }
    val bars = remember(span, hours, com.example.michi.translate.TranslationService.targetCode) { buckets(span, hours) }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        // Same top bar as the other settings pages; its gear goes back to the settings.
        com.example.michi.ui.components.AppTopBar(onHomeClick = onHomeClick, onSettingsClick = com.example.michi.navigation.LocalTopBarActions.current?.settings ?: onBack, onSearchClick = onSearchClick)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Statistics", color = AppColors.TextPrimary, style = androidx.compose.material3.MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Choices(Metric.entries, metric, { it.label }) { metric = it; prefs.edit().putString("metric", it.name).apply() }
            Choices(Span.entries, span, { it.label }) { span = it; prefs.edit().putString("span", it.name).apply() }
            MichiCard(Modifier.fillMaxWidth()) {
                val total = bars.sumOf { it.value(metric).toDouble() }.toFloat()
                val pick = bars.getOrNull(selected)
                Text(
                    if (pick != null) "${pick.name}: ${valueText(metric, pick.value(metric))}"
                    else "Total: ${valueText(metric, total)}",
                    color = AppColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
                Spacer8()
                LineChart(bars.map { it.value(metric) }, bars.map { it.axis }, selected, metric,
                    onTap = { selected = if (selected == it) -1 else it }, onSlide = { selected = it })
            }
            AllTime(hours)
        }
    }
}

@Composable
private fun Spacer8() = Box(Modifier.height(8.dp))

@Composable
private fun <T> Choices(options: List<T>, current: T, label: (T) -> String, onPick: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            val on = option == current
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .background(if (on) AppColors.Accent else AppColors.ButtonBackground)
                    .clickable { onPick(option) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label(option), fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) androidx.compose.ui.graphics.Color.White else AppColors.TextPrimary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun LineChart(values: List<Float>, labels: List<String>, selected: Int, metric: Metric, onTap: (Int) -> Unit, onSlide: (Int) -> Unit) {
    // The axis goes up to the first round value at or above the highest point.
    val step = axisStep(metric, values.maxOrNull() ?: 0f)
    val top = (kotlin.math.ceil((values.maxOrNull() ?: 0f) / step).coerceAtLeast(1f)) * step
    val ticks = generateSequence(0f) { it + step }.takeWhile { it <= top + step / 2 }.toList()
    val accent = AppColors.Accent
    val grid = AppColors.CardBorder
    val labelColor = AppColors.TextSecondary
    val axisWidth = 38.dp
    val density = androidx.compose.ui.platform.LocalDensity.current
    val tickPaint = remember(labelColor, density) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb((labelColor.alpha * 255).toInt(), (labelColor.red * 255).toInt(), (labelColor.green * 255).toInt(), (labelColor.blue * 255).toInt())
            textSize = with(density) { 10.sp.toPx() }
            textAlign = android.graphics.Paint.Align.RIGHT
        }
    }
    Column {
        if (values.all { it == 0f }) Text("Nothing recorded yet.", fontSize = 11.sp, color = AppColors.TextSecondary)
        Canvas(
            Modifier.fillMaxWidth().height(180.dp).pointerInput(values.size) {
                detectTapGestures { p ->
                    val left = axisWidth.toPx()
                    onTap(((p.x - left) / (size.width - left) * values.size).toInt().coerceIn(0, values.size - 1))
                }
            }.pointerInput(values.size) {
                // Sliding a finger sideways moves the line from point to point; the page still scrolls up and down.
                fun at(x: Float): Int {
                    val left = axisWidth.toPx()
                    return ((x - left) / (size.width - left) * values.size).toInt().coerceIn(0, values.size - 1)
                }
                detectHorizontalDragGestures(
                    onDragStart = { onSlide(at(it.x)) },
                    onHorizontalDrag = { change, _ -> change.consume(); onSlide(at(change.position.x)) }
                )
            }
        ) {
            val left = axisWidth.toPx()
            val plotTop = 6.dp.toPx()
            fun yOf(v: Float) = size.height - v / top * (size.height - plotTop)
            // Vertical axis: round values with a faint line across the graph.
            ticks.forEach { t ->
                val y = yOf(t)
                drawLine(grid.copy(alpha = if (t == 0f) 1f else 0.5f), Offset(left, y), Offset(size.width, y), 1.dp.toPx())
                drawContext.canvas.nativeCanvas.drawText(axisText(metric, t), left - 6.dp.toPx(), y + tickPaint.textSize * 0.35f, tickPaint)
            }
            val slot = (size.width - left) / values.size
            val points = values.mapIndexed { i, v -> Offset(left + (i + 0.5f) * slot, yOf(v)) }
            if (selected in points.indices) {
                drawLine(accent.copy(alpha = 0.35f), Offset(points[selected].x, 0f), Offset(points[selected].x, size.height), 1.dp.toPx())
            }
            val line = androidx.compose.ui.graphics.Path().apply {
                // Curves between the points, flat at each point: smooth, and never dipping below zero or above a peak.
                points.forEachIndexed { i, p ->
                    if (i == 0) moveTo(p.x, p.y) else {
                        val q = points[i - 1]
                        val half = (p.x - q.x) / 2f
                        cubicTo(q.x + half, q.y, p.x - half, p.y, p.x, p.y)
                    }
                }
            }
            val area = androidx.compose.ui.graphics.Path().apply {
                addPath(line)
                lineTo(points.last().x, size.height); lineTo(points.first().x, size.height); close()
            }
            drawPath(area, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.02f))))
            drawPath(line, accent, style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            val dot = if (points.size <= 31) 3.dp.toPx() else 0f
            points.forEachIndexed { i, p ->
                if (i == selected) {
                    drawCircle(accent, 6.dp.toPx(), p)
                    drawCircle(androidx.compose.ui.graphics.Color.White, 2.5.dp.toPx(), p)
                } else if (dot > 0f) drawCircle(accent, dot, p)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = axisWidth, top = 4.dp)) {
            labels.forEach { label ->
                // Each label is centred under its bar; empty ones keep the spacing.
                androidx.compose.material3.Text(label, Modifier.weight(1f), fontSize = 10.sp, color = AppColors.TextSecondary,
                    textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible)
            }
        }
    }
}

@Composable
private fun AllTime(hours: Map<LocalDateTime, Stats.Hour>) {
    val millis = hours.values.sumOf { it.millis }
    val learned = hours.values.sumOf { it.learned }.coerceAtLeast(0)
    val reviews = hours.values.sumOf { it.reviews }
    val since = Stats.startDay()
    MichiCard(Modifier.fillMaxWidth()) {
        Text("Since the beginning", color = AppColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text("Time: ${minutesText(millis / 60_000f)}", color = AppColors.TextSecondary, fontSize = 14.sp)
        Text("Learned: $learned", color = AppColors.TextSecondary, fontSize = 14.sp)
        Text("Reviews: $reviews", color = AppColors.TextSecondary, fontSize = 14.sp)
        if (since != null) Text("Recorded since ${since.dayOfMonth} ${month(since)} ${since.year}", color = AppColors.TextSecondary, fontSize = 12.sp)
    }
}
