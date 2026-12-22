package com.example.airfinger.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import com.example.airfinger.model.LandmarkPoint
import com.example.airfinger.model.TrackingState
import kotlin.math.abs

/**
 * Dynamic Island-style draggable floating camera preview window displayed above other apps.
 * Includes:
 * - Mini live front-camera feed
 * - Visual index finger bone highlight (5->6->7->8) & glowing fingertip dot (#8)
 * - Thumb anchor dot (#4) & pinch connection line
 * - Live tracking status badge
 * - Pause/Resume & Close buttons
 * - Drag-to-reposition clamped to screen bounds
 */
class FloatingIslandOverlay(
    private val context: Context,
    private val onPauseToggle: () -> Unit,
    private val onCloseClicked: () -> Unit,
    private val onPositionChanged: (x: Int, y: Int) -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var previewCanvasView: IslandPreviewView? = null
    private var statusDotView: View? = null
    private var statusLabelView: TextView? = null
    private var pauseButton: ImageButton? = null
    private var isAttached = false

    private var currentScale = 1.0f
    private var currentOpacity = 0.94f
    private var showSkeleton = true

    private fun dp(value: Float): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value,
        context.resources.displayMetrics
    ).toInt()

    @SuppressLint("ClickableViewAccessibility")
    fun show(initialX: Int, initialY: Int, scale: Float, opacity: Float, showSkeletonInIsland: Boolean) {
        if (isAttached || !Settings.canDrawOverlays(context)) return

        currentScale = scale.coerceIn(0.8f, 1.35f)
        currentOpacity = opacity.coerceIn(0.55f, 1.0f)
        showSkeleton = showSkeletonInIsland

        val widthPx = dp(178f * currentScale)
        val heightPx = dp(204f * currentScale)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val metrics = context.resources.displayMetrics
        val clampedX = initialX.coerceIn(0, (metrics.widthPixels - widthPx).coerceAtLeast(0))
        val clampedY = initialY.coerceIn(0, (metrics.heightPixels - heightPx).coerceAtLeast(0))

        val params = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = clampedX
            y = clampedY
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            alpha = currentOpacity
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24f).toFloat()
                setColor(Color.parseColor("#E60D1219"))
                setStroke(dp(1.2f), Color.parseColor("#3300E5FF"))
            }
            elevation = dp(12f).toFloat()
            setPadding(dp(8f), dp(8f), dp(8f), dp(6f))
        }

        // Top drag bar + status indicator pill
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6f)
            }
        }

        val dot = View(context).apply {
            val size = dp(8f)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = dp(6f)
                marginStart = dp(4f)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#00E5FF"))
            }
        }

        val statusText = TextView(context).apply {
            text = "SEARCHING"
            setTextColor(Color.parseColor("#F0F4F8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        headerRow.addView(dot)
        headerRow.addView(statusText)

        // Mini camera preview + live finger skeleton canvas
        val previewContainer = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16f).toFloat()
                setColor(Color.parseColor("#090C10"))
            }
        }

        val previewView = IslandPreviewView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        previewContainer.addView(previewView)

        // Bottom control row: Pause/Resume & Close
        val controlsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(36f)
            ).apply {
                topMargin = dp(4f)
            }
        }

        val pauseBtn = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_media_pause)
            setColorFilter(Color.parseColor("#00E5FF"))
            contentDescription = "Pause or resume tracking"
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12f).toFloat()
                setColor(Color.parseColor("#1A212C"))
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(32f), 1f).apply {
                marginEnd = dp(4f)
            }
            setOnClickListener { onPauseToggle() }
        }

        val closeBtn = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.parseColor("#FF5252"))
            contentDescription = "Close AIRFINGER overlay"
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12f).toFloat()
                setColor(Color.parseColor("#2A1619"))
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(32f), 1f).apply {
                marginStart = dp(4f)
            }
            setOnClickListener { onCloseClicked() }
        }

        controlsRow.addView(pauseBtn)
        controlsRow.addView(closeBtn)

        container.addView(headerRow)
        container.addView(previewContainer)
        container.addView(controlsRow)

        // Drag-to-reposition listener on container (doesn't swallow button clicks)
        var initialTouchX = 0f
        var initialTouchY = 0f
        var startParamX = 0
        var startParamY = 0
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    startParamX = params.x
                    startParamY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 4 || abs(dy) > 4) moved = true
                    val maxW = (metrics.widthPixels - params.width).coerceAtLeast(0)
                    val maxH = (metrics.heightPixels - params.height).coerceAtLeast(0)
                    params.x = (startParamX + dx).coerceIn(0, maxW)
                    params.y = (startParamY + dy).coerceIn(0, maxH)
                    runCatching { windowManager.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moved) {
                        onPositionChanged(params.x, params.y)
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager.addView(container, params)
            rootView = container
            layoutParams = params
            previewCanvasView = previewView
            statusDotView = dot
            statusLabelView = statusText
            pauseButton = pauseBtn
            isAttached = true
        }
    }

    fun updateFrame(
        bitmap: Bitmap?,
        landmarks: List<LandmarkPoint>,
        state: TrackingState,
        isPaused: Boolean
    ) {
        if (!isAttached) return
        val accentHex = when (state) {
            TrackingState.TRACKING -> "#00E5FF"
            TrackingState.PINCH_SCROLL -> "#FFB300"
            TrackingState.LOW_LIGHT -> "#FF5252"
            TrackingState.PAUSED -> "#64748B"
            TrackingState.ERROR -> "#FF5252"
            else -> "#94A3B8"
        }
        val colorInt = Color.parseColor(accentHex)

        statusDotView?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(colorInt)
        }
        statusLabelView?.text = when (state) {
            TrackingState.TRACKING -> "TRACKING"
            TrackingState.PINCH_SCROLL -> "SCROLL"
            TrackingState.LOW_LIGHT -> "LOW LIGHT"
            TrackingState.PAUSED -> "PAUSED"
            TrackingState.SEARCHING -> "SEARCHING"
            TrackingState.ERROR -> "ERROR"
            TrackingState.IDLE -> "IDLE"
        }
        pauseButton?.setImageResource(
            if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause
        )
        previewCanvasView?.update(bitmap, landmarks, showSkeleton, colorInt)
    }

    fun applyAppearance(scale: Float, opacity: Float, showSkeletonInIsland: Boolean) {
        currentScale = scale.coerceIn(0.8f, 1.35f)
        currentOpacity = opacity.coerceIn(0.55f, 1.0f)
        showSkeleton = showSkeletonInIsland
        val root = rootView ?: return
        val params = layoutParams ?: return
        root.alpha = currentOpacity
        val newW = dp(178f * currentScale)
        val newH = dp(204f * currentScale)
        if (params.width != newW || params.height != newH) {
            params.width = newW
            params.height = newH
            runCatching { windowManager.updateViewLayout(root, params) }
        }
    }

    fun hide() {
        if (!isAttached) return
        runCatching {
            rootView?.let { windowManager.removeView(it) }
        }
        rootView = null
        layoutParams = null
        previewCanvasView = null
        statusDotView = null
        statusLabelView = null
        pauseButton = null
        isAttached = false
    }

    private class IslandPreviewView(context: Context) : View(context) {
        private var currentBitmap: Bitmap? = null
        private var landmarks: List<LandmarkPoint> = emptyList()
        private var drawSkeleton = true
        private var accentColor = Color.parseColor("#00E5FF")

        private val clipPath = Path()
        private val rectF = RectF()
        private val destRect = RectF()
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val indexBonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#00E5FF")
        }
        private val pinchLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.parseColor("#FFB300")
        }
        private val tipGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(95, 0, 229, 255)
        }
        private val tipDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        private val thumbDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#FFB300")
        }

        fun update(bmp: Bitmap?, lms: List<LandmarkPoint>, skeleton: Boolean, accent: Int) {
            currentBitmap = bmp
            landmarks = lms
            drawSkeleton = skeleton
            accentColor = accent
            postInvalidateOnAnimation()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            rectF.set(0f, 0f, w, h)
            clipPath.reset()
            clipPath.addRoundRect(rectF, 34f, 34f, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)

            val bmp = currentBitmap
            if (bmp != null && !bmp.isRecycled) {
                destRect.set(0f, 0f, w, h)
                canvas.drawBitmap(bmp, null, destRect, bitmapPaint)
            } else {
                canvas.drawColor(Color.parseColor("#090C10"))
            }

            if (drawSkeleton && landmarks.size >= 21) {
                val mcp = landmarks[5]
                val pip = landmarks[6]
                val dip = landmarks[7]
                val tip = landmarks[8]
                val thumb = landmarks[4]

                // Highlight index finger bone path
                indexBonePaint.color = accentColor
                val bonePath = Path().apply {
                    moveTo(mcp.x * w, mcp.y * h)
                    lineTo(pip.x * w, pip.y * h)
                    lineTo(dip.x * w, dip.y * h)
                    lineTo(tip.x * w, tip.y * h)
                }
                canvas.drawPath(bonePath, indexBonePaint)

                // Draw thumb-to-index vector line
                canvas.drawLine(thumb.x * w, thumb.y * h, tip.x * w, tip.y * h, pinchLinePaint)

                // Thumb anchor dot
                canvas.drawCircle(thumb.x * w, thumb.y * h, 7f, thumbDotPaint)

                // Glowing index fingertip tracking dot
                tipGlowPaint.color = Color.argb(
                    115,
                    Color.red(accentColor),
                    Color.green(accentColor),
                    Color.blue(accentColor)
                )
                canvas.drawCircle(tip.x * w, tip.y * h, 16f, tipGlowPaint)
                canvas.drawCircle(tip.x * w, tip.y * h, 6.5f, tipDotPaint)
            }

            canvas.restore()
        }
    }
}
