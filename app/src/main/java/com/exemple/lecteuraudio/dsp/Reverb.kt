package com.exemple.lecteuraudio.dsp

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Réverbération stéréo de type « Freeverb » (8 filtres en peigne amortis + 4 passe-tout par canal),
 * avec pré-retard. Ne produit que le signal réverbéré (« humide ») : le son direct est ajouté par l'appelant.
 */
class Reverb(sampleRate: Int) {

    private class Comb(size: Int) {
        private val buf = DoubleArray(size)
        private var idx = 0
        private var store = 0.0

        fun process(x: Double, feedback: Double, damp1: Double, damp2: Double): Double {
            val out = buf[idx]
            store = out * damp2 + store * damp1
            if (abs(store) < 1e-20) store = 0.0 // évite les nombres dénormalisés (lents) dans le silence
            buf[idx] = x + store * feedback
            if (++idx >= buf.size) idx = 0
            return out
        }

        fun clear() { buf.fill(0.0); store = 0.0; idx = 0 }
    }

    private class AllPass(size: Int) {
        private val buf = DoubleArray(size)
        private var idx = 0

        fun process(x: Double): Double {
            val b = buf[idx]
            val out = -x + b
            var v = x + b * 0.5
            if (abs(v) < 1e-20) v = 0.0
            buf[idx] = v
            if (++idx >= buf.size) idx = 0
            return out
        }

        fun clear() { buf.fill(0.0); idx = 0 }
    }

    private val scale = sampleRate / 44100.0
    private fun sz(n: Int) = max(1, (n * scale).roundToInt())

    private val combL = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617).map { Comb(sz(it)) }
    private val combR = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617).map { Comb(sz(it + 23)) }
    private val apL = intArrayOf(556, 441, 341, 225).map { AllPass(sz(it)) }
    private val apR = intArrayOf(556, 441, 341, 225).map { AllPass(sz(it + 23)) }

    private val maxPre = (0.25 * sampleRate).toInt() + 1
    private val pre = DoubleArray(maxPre)
    private var preIdx = 0
    private var preDelay = 0
    private val rate = sampleRate

    private var feedback = 0.84
    private var damp1 = 0.2
    private var damp2 = 0.8
    private var wet1 = 0.0
    private var wet2 = 0.0

    var outL = 0.0
        private set
    var outR = 0.0
        private set

    /**
     * @param size taille de la pièce 0..1   @param damping amortissement des aigus 0..1
     * @param mix niveau de réverbération 0..1   @param width largeur 0..1   @param preDelayMs 0..250 ms
     */
    fun set(size: Float, damping: Float, mix: Float, width: Float, preDelayMs: Float) {
        feedback = size * 0.28 + 0.7
        damp1 = damping * 0.4
        damp2 = 1.0 - damp1
        val wet = mix * 3.0
        wet1 = wet * (width / 2.0 + 0.5)
        wet2 = wet * ((1.0 - width) / 2.0)
        preDelay = (preDelayMs / 1000.0 * rate).toInt().coerceIn(0, maxPre - 1)
    }

    fun process(inL: Double, inR: Double) {
        var input = (inL + inR) * 0.015
        if (preDelay > 0) {
            pre[preIdx] = input
            var r = preIdx - preDelay
            if (r < 0) r += maxPre
            input = pre[r]
            if (++preIdx >= maxPre) preIdx = 0
        }
        var l = 0.0
        var r = 0.0
        for (i in 0 until 8) {
            l += combL[i].process(input, feedback, damp1, damp2)
            r += combR[i].process(input, feedback, damp1, damp2)
        }
        for (i in 0 until 4) {
            l = apL[i].process(l)
            r = apR[i].process(r)
        }
        outL = l * wet1 + r * wet2
        outR = r * wet1 + l * wet2
    }

    fun clear() {
        combL.forEach { it.clear() }; combR.forEach { it.clear() }
        apL.forEach { it.clear() }; apR.forEach { it.clear() }
        pre.fill(0.0)
        preIdx = 0
    }
}
