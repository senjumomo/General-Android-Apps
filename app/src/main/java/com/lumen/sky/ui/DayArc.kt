package com.lumen.sky.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.lumen.sky.astro.Astro
import com.lumen.sky.model.Place
import com.lumen.sky.sky.Oklab
import com.lumen.sky.sky.SkyPalette
import java.time.LocalDate
import kotlin.math.max

private class DayCurve(val altitudes: FloatArray, val ribbon: List<Color>, val maxAlt: Float, val minAlt: Float)

/**
 * The day at a glance: the sun's altitude through 24 hours above a ribbon painted with
 * the actual colours of this place's sky. Drag or tap to travel to any moment.
 */
@Composable
fun DayArc(
    place: Place,
    date: LocalDate,
    dayStartMs: Long,
    dayEndMs: Long,
    currentMs: Long,
    onScrub: (Long) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val curve = remember(place, date) {
        val n = 145
        val span = dayEndMs - dayStartMs
        val alts = FloatArray(n) { i ->
            Astro.sunPosition(dayStartMs + span * i / (n - 1), place.lat, place.lon).altitudeDeg.toFloat()
        }
        val ribbon = List(49) { i ->
            val a = Astro.sunPosition(dayStartMs + span * i / 48, place.lat, place.lon).altitudeDeg
            val c = SkyPalette.forAltitude(a)
            Oklab.mix(c.mid, c.horizon, 0.35f)
        }
        DayCurve(alts, ribbon, alts.max(), alts.min())
    }
    val span = (dayEndMs - dayStartMs).toFloat()
    fun msAt(x: Float, width: Float) = dayStartMs + (span * (x / width).coerceIn(0f, 0.9999f)).toLong()

    Canvas(
        modifier
            .pointerInput(place, date) {
                detectTapGestures { onScrub(msAt(it.x, size.width.toFloat())); onScrubEnd() }
            }
            .pointerInput(place, date) {
                detectHorizontalDragGestures(
                    onDragStart = { onScrub(msAt(it.x, size.width.toFloat())) },
                    onDragEnd = onScrubEnd,
                    onDragCancel = onScrubEnd,
                ) { change, _ ->
                    change.consume()
                    onScrub(msAt(change.position.x, size.width.toFloat()))
                }
            }
    ) {
        val w = size.width
        val ribbonH = 6.dp.toPx()
        val chartBottom = size.height - ribbonH - 12.dp.toPx()
        val chartTop = 14.dp.toPx()
        // Scale so the curve fills the space whether the sun climbs to 80° or barely clears the horizon.
        val up = max(curve.maxAlt, 10f)
        val down = max(-curve.minAlt, 10f)
        val horizonY = chartTop + (chartBottom - chartTop) * (up / (up + down * 0.55f))
        fun yOf(a: Float) = if (a >= 0) horizonY - a / up * (horizonY - chartTop)
        else horizonY - a / down * (chartBottom - horizonY)

        val path = Path()
        curve.altitudes.forEachIndexed { i, a ->
            val x = w * i / (curve.altitudes.size - 1)
            if (i == 0) path.moveTo(x, yOf(a)) else path.lineTo(x, yOf(a))
        }
        val fill = Path().apply {
            addPath(path)
            lineTo(w, horizonY); lineTo(0f, horizonY); close()
        }

        // Daylight: a warm wash under the arc, clipped above the horizon.
        clipRect(bottom = horizonY) {
            drawPath(
                fill,
                Brush.verticalGradient(
                    listOf(Color(0xFFFFD39A).copy(alpha = 0.42f), Color(0xFFFFB48A).copy(alpha = 0.04f)),
                    startY = chartTop,
                    endY = horizonY,
                ),
            )
            drawPath(path, Color.White.copy(alpha = 0.9f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
        // Night: the same arc, but hushed and dotted.
        clipRect(top = horizonY) {
            drawPath(
                fill,
                Brush.verticalGradient(
                    listOf(Color(0xFF8EA2FF).copy(alpha = 0.03f), Color(0xFF8EA2FF).copy(alpha = 0.16f)),
                    startY = horizonY,
                    endY = chartBottom,
                ),
            )
            drawPath(
                path,
                Color.White.copy(alpha = 0.35f),
                style = Stroke(
                    1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx())),
                ),
            )
        }
        drawLine(Color.White.copy(alpha = 0.22f), Offset(0f, horizonY), Offset(w, horizonY), 1.dp.toPx())

        // Hour ticks every 6 hours.
        for (h in 0..4) {
            val x = w * h / 4f
            drawLine(
                Color.White.copy(alpha = 0.18f),
                Offset(x.coerceIn(0.5f, w - 0.5f), size.height - ribbonH - 7.dp.toPx()),
                Offset(x.coerceIn(0.5f, w - 0.5f), size.height - ribbonH - 3.dp.toPx()),
                1.dp.toPx(),
            )
        }

        // The ribbon of the day's sky colours.
        drawRoundRect(
            Brush.horizontalGradient(curve.ribbon),
            topLeft = Offset(0f, size.height - ribbonH),
            size = Size(w, ribbonH),
            cornerRadius = CornerRadius(ribbonH / 2),
        )

        // Where we are.
        val f = ((currentMs - dayStartMs) / span).coerceIn(0f, 1f)
        val idx = f * (curve.altitudes.size - 1)
        val i0 = idx.toInt().coerceAtMost(curve.altitudes.size - 2)
        val a = curve.altitudes[i0] + (curve.altitudes[i0 + 1] - curve.altitudes[i0]) * (idx - i0)
        val cx = w * f
        val cy = yOf(a)
        drawLine(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = 0.5f)),
                startY = chartTop, endY = size.height,
            ),
            Offset(cx, chartTop), Offset(cx, size.height - ribbonH / 2), 1.dp.toPx(),
        )
        val glowColor = if (a >= 0) Color(0xFFFFD9A0) else Color(0xFFB8C4FF)
        drawCircle(
            Brush.radialGradient(listOf(glowColor.copy(alpha = 0.55f), Color.Transparent), center = Offset(cx, cy), radius = 18.dp.toPx()),
            radius = 18.dp.toPx(), center = Offset(cx, cy),
        )
        drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(cx, cy))
        drawCircle(glowColor, radius = 3.dp.toPx(), center = Offset(cx, cy))
        drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(cx, size.height - ribbonH / 2))
    }
}

