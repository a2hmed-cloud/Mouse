package com.example.airfinger.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.example.airfinger.model.TrackingState
import kotlin.math.max

/**
 * Full-screen touch-passthrough floating cursor overlay.
 * Always uses FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE so injected Accessibility gestures
 * and real user touches pass cleanly to underlying apps.
 */
class FloatingCursorOverlay(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var cursorView: CursorCanvasView? = null
    private var isAttached = false

    fun show() {
        if (isAttached || !Settings.canDrawOverlays(context)) return

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val view = CursorCanvasView(context)
        runCatching {
            windowManager.addView(view, params)
            cursorView = view
            isAttached = true
        }
    }

    fun updateCursor(
        x: Float,
        y: Float,
        state: TrackingState,
        showTrail: Boolean
    ) {
        cursorView?.updateState(x, y, state, showTrail)
    }

    fun triggerClickFx(isDouble: Boolean) {
        cursorView?.triggerClickFx(isDouble)
    }

    fun triggerScrollFx(directionUp: Boolean) {
        cursorView?.triggerScrollFx(directionUp)
    }

    fun hide() {
        if (!isAttached) return
        runCatching {
            cursorView?.let { windowManager.removeView(it) }
        }
        cursorView = null
        isAttached = false
    }

    private class CursorCanvasView(context: Context) : View(context) {
        private var cx = 540f
        private var cy = 960f
        private var trackingState = TrackingState.IDLE
        private var showTrail = true

        private val trail = ArrayDeque<Pair<Float, Float>>()

        private var rippleStartMs = 0L
        private var rippleIsDouble = false

        private var scrollFxStartMs = 0L
        private var scrollFxUp = true

        private val cyanColor = Color.parseColor("#00E5FF")
        private val amberColor = Color.parseColor("#FFB300")
        private val emeraldColor = Color.parseColor("#00E676")
        private val coralColor = Color.parseColor("#FF5252")

        private val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = cyanColor
        }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(46, 0, 229, 255)
        }
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = amberColor
        }

        fun updateState(x: Float, y: Float, state: TrackingState, trailEnabled: Boolean) {
            cx = x
            cy = y
            trackingState = state
            showTrail = trailEnabled
            if (trailEnabled && state == TrackingState.TRACKING) {
                trail.addLast(x to y)
                while (trail.size > 10) trail.removeFirst()
            } else if (!trailEnabled) {
                trail.clear()
            }
            postInvalidateOnAnimation()
        }

        fun triggerClickFx(isDouble: Boolean) {
            rippleStartMs = SystemClock.uptimeMillis()
            rippleIsDouble = isDouble
            postInvalidateOnAnimation()
        }

        fun triggerScrollFx(directionUp: Boolean) {
            scrollFxStartMs = SystemClock.uptimeMillis()
            scrollFxUp = directionUp
            postInvalidateOnAnimation()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (trackingState == TrackingState.IDLE) return

            val accent = when (trackingState) {
                TrackingState.PINCH_SCROLL -> amberColor
                TrackingState.LOW_LIGHT -> coralColor
                TrackingState.PAUSED -> Color.parseColor("#64748B")
                TrackingState.SEARCHING -> Color.parseColor("#94A3B8")
                else -> cyanColor
            }

            // Optional motion trail
            if (showTrail && trail.size > 1) {
                var idx = 0
                val count = max(trail.size, 1)
                for ((tx, ty) in trail) {
                    val fraction = idx.toFloat() / count
                    trailPaint.color = Color.argb((fraction * 70).toInt(), 0, 229, 255)
                    canvas.drawCircle(tx, ty, 4f + fraction * 8f, trailPaint)
                    idx++
                }
            }

            val now = SystemClock.uptimeMillis()

            // Click ripple FX
            val rippleElapsed = now - rippleStartMs
            if (rippleStartMs > 0 && rippleElapsed in 0..460L) {
                val progress = rippleElapsed / 460f
                val radius = 22f + progress * 68f
                val alpha = ((1f - progress) * 230).toInt().coerceIn(0, 255)
                ripplePaint.color = if (rippleIsDouble) cyanColor else emeraldColor
                ripplePaint.alpha = alpha
                canvas.drawCircle(cx, cy, radius, ripplePaint)
                if (rippleIsDouble && rippleElapsed > 90L) {
                    val p2 = ((rippleElapsed - 90L) / 370f).coerceIn(0f, 1f)
                    ripplePaint.alpha = ((1f - p2) * 210).toInt()
                    canvas.drawCircle(cx, cy, 18f + p2 * 52f, ripplePaint)
                }
                postInvalidateOnAnimation()
            }

            // Scroll chevron indicator
            val scrollElapsed = now - scrollFxStartMs
            if (trackingState == TrackingState.PINCH_SCROLL || (scrollFxStartMs > 0 && scrollElapsed in 0..380L)) {
                val dir = if (scrollFxUp) -1f else 1f
                val arrowY = cy + dir * 36f
                val arrowPath = Path().apply {
                    moveTo(cx - 12f, arrowY - dir * 7f)
                    lineTo(cx, arrowY)
                    lineTo(cx + 12f, arrowY - dir * 7f)
                }
                canvas.drawPath(arrowPath, arrowPaint)
                if (scrollElapsed in 0..380L) postInvalidateOnAnimation()
            }

            // Precision optical reticle cursor
            glowPaint.color = Color.argb(
                if (trackingState == TrackingState.PAUSED) 24 else 58,
                Color.red(accent),
                Color.green(accent),
                Color.blue(accent)
            )
            outerRingPaint.color = accent

            val outerRadius = if (trackingState == TrackingState.PINCH_SCROLL) 28f else 22f
            canvas.drawCircle(cx, cy, outerRadius + 10f, glowPaint)
            canvas.drawCircle(cx, cy, outerRadius, outerRingPaint)

            // Crisp crosshair ticks
            val tickInner = outerRadius - 4f
            val tickOuter = outerRadius + 8f
            canvas.drawLine(cx - tickOuter, cy, cx - tickInner, cy, outerRingPaint)
            canvas.drawLine(cx + tickInner, cy, cx + tickOuter, cy, outerRingPaint)
            canvas.drawLine(cx, cy - tickOuter, cx, cy - tickInner, outerRingPaint)
            canvas.drawLine(cx, cy + tickInner, cx, cy + tickOuter, outerRingPaint)

            // Bright center dot
            canvas.drawCircle(cx, cy, 6f, corePaint)
        }
    }
}
