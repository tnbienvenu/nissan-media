package com.exemple.lecteuraudio.video

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Couche qui entoure le lecteur et capte les glissements verticaux :
 * moitié gauche = luminosité, moitié droite = volume.
 * Les simples appuis et les glissements horizontaux (barre de progression)
 * continuent d'aller au lecteur.
 */
@SuppressLint("ViewConstructor")
class GestureLayer(
    context: Context,
    private val onBrightness: (Float) -> Unit,
    private val onVolume: (Float) -> Unit,
    private val onEnd: () -> Unit,
) : FrameLayout(context) {

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var zone = ZONE_NONE
    private var dragging = false

    var gesturesEnabled = true

    private fun start(ev: MotionEvent) {
        downX = ev.x
        downY = ev.y
        lastY = ev.y
        dragging = false
        // On évite le haut (volet des notifications) et le bas (commandes du lecteur)
        val inBand = ev.y > height * 0.12f && ev.y < height * 0.82f
        zone = when {
            !inBand -> ZONE_NONE
            ev.x < width * 0.45f -> ZONE_LEFT
            ev.x > width * 0.55f -> ZONE_RIGHT
            else -> ZONE_NONE
        }
    }

    private fun detect(ev: MotionEvent): Boolean {
        if (zone == ZONE_NONE || dragging) return dragging
        val dy = ev.y - downY
        val dx = ev.x - downX
        if (abs(dy) > slop && abs(dy) > abs(dx) * 1.5f) {
            dragging = true
            lastY = ev.y
        }
        return dragging
    }

    private fun finish() {
        if (dragging) onEnd()
        dragging = false
        zone = ZONE_NONE
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!gesturesEnabled) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> start(ev)
            MotionEvent.ACTION_MOVE -> if (detect(ev)) return true
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> zone = ZONE_NONE
            MotionEvent.ACTION_POINTER_DOWN -> zone = ZONE_NONE
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!gesturesEnabled) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> start(ev)
            MotionEvent.ACTION_MOVE -> if (detect(ev)) {
                // Glisser sur ~70 % de la hauteur = de 0 à 100 %
                val delta = (lastY - ev.y) / (height * 0.7f)
                lastY = ev.y
                if (zone == ZONE_LEFT) onBrightness(delta) else if (zone == ZONE_RIGHT) onVolume(delta)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> finish()
        }
        return true
    }

    private companion object {
        const val ZONE_NONE = 0
        const val ZONE_LEFT = 1
        const val ZONE_RIGHT = 2
    }
}

/** Jauge verticale affichée pendant le réglage (luminosité ou volume). */
@SuppressLint("ViewConstructor")
class LevelIndicator(context: Context, private val label: String) : View(context) {

    private val d = context.resources.displayMetrics.density
    private var level = 0f

    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB3000000.toInt() }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40FFFFFF }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2F8CFF.toInt() }
    private val value = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = 15 * d
        isFakeBoldText = true
    }
    private val caption = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFC9CED6.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 9 * d
        letterSpacing = 0.15f
    }
    private val hide = Runnable { visibility = GONE }

    init {
        visibility = GONE
    }

    fun show(v: Float) {
        level = v.coerceIn(0f, 1f)
        removeCallbacks(hide)
        visibility = VISIBLE
        invalidate()
    }

    fun hideSoon() {
        removeCallbacks(hide)
        postDelayed(hide, 900)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 14 * d
        canvas.drawRoundRect(0f, 0f, w, h, r, r, bg)
        val top = 36 * d
        val bottom = h - 30 * d
        val bw = 8 * d
        val left = (w - bw) / 2
        canvas.drawRoundRect(left, top, left + bw, bottom, bw / 2, bw / 2, track)
        val fy = bottom - (bottom - top) * level
        canvas.drawRoundRect(left, fy, left + bw, bottom, bw / 2, bw / 2, fill)
        canvas.drawText("${(level * 100).roundToInt()} %", w / 2, 24 * d, value)
        canvas.drawText(label, w / 2, h - 12 * d, caption)
    }
}
