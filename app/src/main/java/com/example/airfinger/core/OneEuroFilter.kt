package com.example.airfinger.core

import kotlin.math.PI
import kotlin.math.abs

/**
 * Genuine One-Euro adaptive low-pass temporal filter.
 * Suppresses micro-jitter when the fingertip is stationary while keeping fast sweeps responsive.
 * Reference: Casiez, Roussel, Vogel (CHI 2012).
 */
class OneEuroFilter(
    private var minCutoff: Double = 1.2,
    private var beta: Double = 0.04,
    private var dCutoff: Double = 1.0
) {
    private var xPrev: Double? = null
    private var dxPrev: Double = 0.0
    private var tPrevSec: Double? = null

    fun configure(minCutoff: Double, beta: Double, dCutoff: Double = 1.0) {
        this.minCutoff = minCutoff.coerceAtLeast(0.05)
        this.beta = beta.coerceAtLeast(0.0)
        this.dCutoff = dCutoff.coerceAtLeast(0.05)
    }

    fun filter(value: Double, timestampMs: Long): Double {
        val tSec = timestampMs / 1000.0
        val prevT = tPrevSec
        val prevX = xPrev

        if (prevT == null || prevX == null) {
            tPrevSec = tSec
            xPrev = value
            dxPrev = 0.0
            return value
        }

        val dt = (tSec - prevT).coerceIn(1.0 / 240.0, 0.25)
        val aD = smoothingFactor(dt, dCutoff)
        val dx = (value - prevX) / dt
        val dxHat = exponentialSmoothing(aD, dx, dxPrev)

        val cutoff = minCutoff + beta * abs(dxHat)
        val a = smoothingFactor(dt, cutoff)
        val xHat = exponentialSmoothing(a, value, prevX)

        tPrevSec = tSec
        xPrev = xHat
        dxPrev = dxHat
        return xHat
    }

    fun reset() {
        xPrev = null
        dxPrev = 0.0
        tPrevSec = null
    }

    private fun smoothingFactor(dt: Double, cutoff: Double): Double {
        val r = 2.0 * PI * cutoff * dt
        return r / (r + 1.0)
    }

    private fun exponentialSmoothing(alpha: Double, current: Double, previous: Double): Double {
        return alpha * current + (1.0 - alpha) * previous
    }
}

class OneEuroFilter2D(
    minCutoff: Double = 1.2,
    beta: Double = 0.04
) {
    private val filterX = OneEuroFilter(minCutoff, beta)
    private val filterY = OneEuroFilter(minCutoff, beta)

    /**
     * Maps user-friendly smoothing slider [0.1 .. 0.95] into One-Euro parameters.
     * Higher smoothing -> lower minCutoff (rock-steady stationary cursor).
     */
    fun configureFromSmoothingLevel(smoothingLevel: Float) {
        val s = smoothingLevel.coerceIn(0.1f, 0.95f).toDouble()
        val minCutoff = 3.2 * (1.0 - s) + 0.35
        val beta = 0.14 * (1.0 - s) + 0.015
        filterX.configure(minCutoff, beta)
        filterY.configure(minCutoff, beta)
    }

    fun filter(x: Float, y: Float, timestampMs: Long): Pair<Float, Float> {
        val fx = filterX.filter(x.toDouble(), timestampMs).toFloat()
        val fy = filterY.filter(y.toDouble(), timestampMs).toFloat()
        return fx to fy
    }

    fun reset() {
        filterX.reset()
        filterY.reset()
    }
}
