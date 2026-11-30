package com.exemple.lecteuraudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

private val EQ_BLUE = Color(0xFF2F8CFF)
private val EQ_CYAN = Color(0xFF22D3EE)
private val EQ_GREEN = Color(0xFF2EF24A)
private val EQ_YELLOW = Color(0xFFF2F21F)
private val EQ_RED = Color(0xFFFF2A1A)

/**
 * Couleur d'un gain, comme sur Poweramp : vert autour de 0 dB, jaune puis rouge quand on monte,
 * cyan puis bleu quand on baisse. [t] = gain / gain maximal (−1 à +1).
 */
fun eqColor(t: Float): Color {
    val v = t.coerceIn(-1f, 1f)
    return when {
        v >= 0.5f -> lerp(EQ_YELLOW, EQ_RED, (v - 0.5f) / 0.5f)
        v >= 0f -> lerp(EQ_GREEN, EQ_YELLOW, v / 0.5f)
        v >= -0.5f -> lerp(EQ_GREEN, EQ_CYAN, -v / 0.5f)
        else -> lerp(EQ_CYAN, EQ_BLUE, (-v - 0.5f) / 0.5f)
    }
}

/**
 * Barre d'égaliseur verticale à la manière de Poweramp : fine piste, remplissage lumineux
 * depuis le bas jusqu'au curseur, couleur selon la valeur. Glisser pour régler, double appui = 0.
 */
@Composable
fun EqBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    resetValue: Float = 0f,
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValueChange)
    val min = valueRange.start
    val max = valueRange.endInclusive
    val span = max - min

    Canvas(
        modifier
            .alpha(if (enabled) 1f else 0.35f)
            .pointerInput(enabled, min, max) {
                if (!enabled) return@pointerInput
                val thumbH = 44.dp.toPx()
                val usable = (size.height - thumbH).coerceAtLeast(1f)
                var acc = 0f
                detectVerticalDragGestures(onDragStart = { acc = current }) { c, dy ->
                    c.consume()
                    acc = (acc - dy / usable * span).coerceIn(min, max)
                    change(acc)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onDoubleTap = { change(resetValue) })
            }
    ) {
        val thumbH = 44.dp.toPx()
        val thumbW = minOf(30.dp.toPx(), size.width * 0.9f)
        val top = thumbH / 2
        val bottom = size.height - thumbH / 2
        val cx = size.width / 2
        val frac = ((value - min) / span).coerceIn(0f, 1f)
        val y = bottom - frac * (bottom - top)
        val color = eqColor(value / maxOf(kotlin.math.abs(min), max))

        // Repères : haut, zéro, bas
        val dash = 4.dp.toPx()
        val gap = 6.dp.toPx()
        val zeroY = bottom - ((0f - min) / span).coerceIn(0f, 1f) * (bottom - top)
        for (ty in listOf(top, zeroY, bottom)) {
            val c = Color.White.copy(alpha = 0.25f)
            drawLine(c, Offset(cx - gap - dash, ty), Offset(cx - gap, ty), 1.dp.toPx())
            drawLine(c, Offset(cx + gap, ty), Offset(cx + gap + dash, ty), 1.dp.toPx())
        }
        // Piste au-dessus du curseur (gris clair)
        drawLine(Color.White.copy(alpha = 0.55f), Offset(cx, top), Offset(cx, y), 2.dp.toPx(), StrokeCap.Round)
        // Remplissage lumineux sous le curseur : halo puis trait
        drawLine(color.copy(alpha = 0.22f), Offset(cx, y), Offset(cx, bottom), 9.dp.toPx(), StrokeCap.Round)
        drawLine(color.copy(alpha = 0.35f), Offset(cx, y), Offset(cx, bottom), 5.dp.toPx(), StrokeCap.Round)
        drawLine(color, Offset(cx, y), Offset(cx, bottom), 2.5.dp.toPx(), StrokeCap.Round)

        // Curseur
        val tl = Offset(cx - thumbW / 2, y - thumbH / 2)
        val r = CornerRadius(thumbW / 2, thumbW / 2)
        drawRoundRect(Color(0xFF1B1E24), tl, Size(thumbW, thumbH), r)
        drawRoundRect(Color(0xFF3A3F48), tl, Size(thumbW, thumbH), r, style = Stroke(1.5.dp.toPx()))
        drawLine(Color.White, Offset(cx - thumbW * 0.25f, y), Offset(cx + thumbW * 0.25f, y), 3.dp.toPx(), StrokeCap.Round)
    }
}
