package com.exemple.lecteuraudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Bouton rotatif. [value] est normalisé entre 0 et 1.
 * Glisser vers le haut ou la droite pour augmenter ; double appui pour revenir à [defaultValue].
 * Bipolaire : l'arc part du milieu (balance, basses, aigus…).
 */
@Composable
fun RotaryKnob(
    label: String,
    valueText: String,
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 96.dp,
    bipolar: Boolean = false,
    defaultValue: Float = if (bipolar) 0.5f else 0f,
    enabled: Boolean = true,
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val track = MaterialTheme.colorScheme.outline
    val face = MaterialTheme.colorScheme.surfaceContainerHigh
    val marker = MaterialTheme.colorScheme.onSurface

    Column(modifier.alpha(if (enabled) 1f else 0.4f), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(size)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures { c, drag ->
                        c.consume()
                        change((current + (drag.x - drag.y) / 400f).coerceIn(0f, 1f))
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(onDoubleTap = { change(defaultValue) })
                }
        ) {
            val stroke = 5.dp.toPx()
            val r = this.size.minDimension / 2 - stroke
            val c = Offset(this.size.width / 2, this.size.height / 2)
            val topLeft = Offset(c.x - r, c.y - r)
            val arcSize = Size(r * 2, r * 2)
            // Piste (270°, de 135° à 405°)
            drawArc(track, 135f, 270f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            // Valeur
            val v = value.coerceIn(0f, 1f)
            if (bipolar) {
                val sweep = (v - 0.5f) * 270f
                if (kotlin.math.abs(sweep) > 0.5f) drawArc(color, 270f, sweep, false, topLeft, arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round))
            } else if (v > 0.002f) {
                drawArc(color, 135f, 270f * v, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            // Corps du bouton et repère
            drawCircle(face, r - stroke * 1.8f, c)
            val angle = Math.toRadians((135.0 + 270.0 * v))
            val inner = r - stroke * 4.2f
            val outer = r - stroke * 2.6f
            drawLine(
                marker,
                Offset(c.x + (cos(angle) * inner).toFloat(), c.y + (sin(angle) * inner).toFloat()),
                Offset(c.x + (cos(angle) * outer).toFloat(), c.y + (sin(angle) * outer).toFloat()),
                strokeWidth = stroke * 0.9f, cap = StrokeCap.Round,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface)
        Text(valueText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
