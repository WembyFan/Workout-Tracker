package com.trainlog.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.roundToLong

/** Simple line chart: one point per label, oldest first. */
@Composable
fun LineChart(points: List<Pair<String, Float>>, color: Color, modifier: Modifier = Modifier.fillMaxWidth().height(200.dp)) {
    if (points.isEmpty()) {
        Text("No data yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val tm = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val left = 44.dp.toPx()
        val right = size.width - 8.dp.toPx()
        val top = 8.dp.toPx()
        val bottom = size.height - 22.dp.toPx()
        val maxV = points.maxOf { it.second }
        val minV = points.minOf { it.second }
        val span = if (maxV > minV) maxV - minV else maxOf(maxV, 1f) * 0.2f
        val lo = (minV - span * 0.15f).coerceAtLeast(0f)
        val hi = maxV + span * 0.15f
        fun y(v: Float) = bottom - (v - lo) / (hi - lo) * (bottom - top)
        fun x(i: Int) = if (points.size == 1) (left + right) / 2 else left + i * (right - left) / (points.size - 1)

        for (k in 0..2) {
            val v = lo + (hi - lo) * k / 2
            val yy = y(v)
            drawLine(grid, Offset(left, yy), Offset(right, yy), strokeWidth = 1f)
            drawText(tm, fmtNum(v.toDouble().roundToLong().toDouble()), topLeft = Offset(0f, yy - 8.dp.toPx()), style = labelStyle)
        }
        val path = Path()
        points.forEachIndexed { i, p ->
            if (i == 0) path.moveTo(x(i), y(p.second)) else path.lineTo(x(i), y(p.second))
        }
        drawPath(path, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        points.forEachIndexed { i, p -> drawCircle(color, 4.dp.toPx(), Offset(x(i), y(p.second))) }

        drawText(tm, points.first().first, topLeft = Offset(left, bottom + 4.dp.toPx()), style = labelStyle)
        if (points.size > 1) {
            val last = tm.measure(points.last().first, labelStyle)
            drawText(last, topLeft = Offset(right - last.size.width, bottom + 4.dp.toPx()))
        }
    }
}

data class Bar(val label: String, val segments: List<Pair<Float, Color>>)

/** Stacked bar chart, one bar per label. Total is printed above each bar. */
@Composable
fun StackedBarChart(
    bars: List<Bar>,
    valueFmt: (Float) -> String,
    modifier: Modifier = Modifier.fillMaxWidth().height(170.dp),
) {
    val tm = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val valueStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    val base = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        if (bars.isEmpty()) return@Canvas
        val top = 16.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        val maxV = bars.maxOf { b -> b.segments.sumOf { it.first.toDouble() } }.toFloat().coerceAtLeast(1f)
        val slot = size.width / bars.size
        val barW = slot * 0.6f
        drawLine(base, Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 1f)
        bars.forEachIndexed { i, b ->
            val x = i * slot + (slot - barW) / 2
            var yTop = bottom
            b.segments.forEach { (v, c) ->
                if (v > 0) {
                    val h = v / maxV * (bottom - top)
                    drawRect(c, Offset(x, yTop - h), Size(barW, h))
                    yTop -= h
                }
            }
            val total = b.segments.sumOf { it.first.toDouble() }.toFloat()
            if (total > 0) {
                val t = tm.measure(valueFmt(total), valueStyle)
                drawText(t, topLeft = Offset(x + (barW - t.size.width) / 2, yTop - t.size.height))
            }
            if (i % 2 == bars.size % 2 || bars.size <= 6) {
                val l = tm.measure(b.label, labelStyle)
                drawText(l, topLeft = Offset(x + (barW - l.size.width) / 2, bottom + 2.dp.toPx()))
            }
        }
    }
}
