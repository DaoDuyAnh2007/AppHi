package com.hifami.autoharvest

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.random.Random

class AutoHarvestService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val workerExecutor = Executors.newSingleThreadExecutor()

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var tvToggle: TextView? = null
    private var tvCount: TextView? = null

    private var isRunning = false
    private var isScanning = false
    private var tapCount = 0

    // Tracks recent tapped coordinates to avoid spamming the same plot during animations.
    private val recentTaps = mutableListOf<RecentTap>()

    private val scanRunnable = object : Runnable {
        override fun run() {
            if (!isRunning) return
            if (!isScanning) {
                captureAndMatch()
            }
            val interval = BotConfig.getScanIntervalMs(this@AutoHarvestService)
            mainHandler.postDelayed(this, interval)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not needed for pure image-based scanning.
    }

    override fun onInterrupt() {
        stopBot()
    }

    override fun onDestroy() {
        stopBot()
        hideOverlay()
        workerExecutor.shutdownNow()
        instance = null
        super.onDestroy()
    }

    fun showOverlay() {
        if (overlayView != null) return
        val wm = windowManager ?: return

        val view = LayoutInflater.from(this).inflate(R.layout.overlay_controls, null)
        tvToggle = view.findViewById(R.id.btnOverlayToggle)
        tvCount = view.findViewById(R.id.tvOverlayCount)
        val btnClose = view.findViewById<TextView>(R.id.btnOverlayClose)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 220
        }

        tvToggle?.setOnClickListener {
            if (isRunning) stopBot() else startBot()
        }

        btnClose.setOnClickListener {
            stopBot()
            hideOverlay()
        }

        setupDragging(view, params, wm)
        wm.addView(view, params)
        overlayView = view
        updateOverlayUi()
    }

    fun hideOverlay() {
        val view = overlayView ?: return
        try {
            windowManager?.removeView(view)
        } catch (_: Exception) {
        }
        overlayView = null
        tvToggle = null
        tvCount = null
    }

    fun isOverlayVisible(): Boolean = overlayView != null

    fun startBot() {
        val enabledTemplates = TemplateStore.list(this).filter { it.enabled }
        if (enabledTemplates.isEmpty()) {
            Toast.makeText(
                this,
                "Hãy thêm và bật ít nhất 1 ảnh mẫu icon thu hoạch trước!",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        isRunning = true
        mainHandler.removeCallbacks(scanRunnable)
        mainHandler.post(scanRunnable)
        updateOverlayUi()
    }

    fun stopBot() {
        isRunning = false
        mainHandler.removeCallbacks(scanRunnable)
        updateOverlayUi()
    }

    private fun updateOverlayUi() {
        mainHandler.post {
            tvToggle?.text = if (isRunning) "⏸ Dừng" else "▶ Chạy"
            tvCount?.text = tapCount.toString()
        }
    }

    private fun captureAndMatch() {
        isScanning = true
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val hardwareBuffer = screenshot.hardwareBuffer
                    val colorSpace = screenshot.colorSpace
                    val rawBitmap = Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                    if (rawBitmap == null) {
                        hardwareBuffer.close()
                        isScanning = false
                        return
                    }

                    // Copy to software ARGB_8888 so getPixels() works and release hardware buffer promptly.
                    val softwareBitmap = rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
                    rawBitmap.recycle()
                    hardwareBuffer.close()

                    if (softwareBitmap == null) {
                        isScanning = false
                        return
                    }

                    workerExecutor.execute {
                        try {
                            processFrame(softwareBitmap)
                        } finally {
                            softwareBitmap.recycle()
                            isScanning = false
                        }
                    }
                }

                override fun onFailure(errorCode: Int) {
                    isScanning = false
                }
            }
        )
    }

    private fun processFrame(screenBitmap: Bitmap) {
        val templates = TemplateStore.list(this).filter { it.enabled }
        if (templates.isEmpty() || !isRunning) return

        val threshold = BotConfig.getThreshold(this)
        val cooldownMs = BotConfig.getTapCooldownMs(this)
        val now = System.currentTimeMillis()

        synchronized(recentTaps) {
            recentTaps.removeAll { now - it.timestampMs > cooldownMs }
        }

        val tapTargets = mutableListOf<MatchResult>()

        for (item in templates) {
            val tplBitmap = TemplateStore.loadBitmap(this, item) ?: continue
            try {
                val matches = ImageMatcher.findAllMatches(
                    screen = screenBitmap,
                    template = tplBitmap,
                    sourceWidth = item.sourceWidth,
                    sourceHeight = item.sourceHeight,
                    threshold = threshold
                )
                for (match in matches) {
                    val onCooldown = synchronized(recentTaps) {
                        recentTaps.any {
                            abs(it.x - match.centerX) < 55f && abs(it.y - match.centerY) < 55f
                        }
                    }
                    if (!onCooldown) {
                        tapTargets.add(match)
                        synchronized(recentTaps) {
                            recentTaps.add(RecentTap(match.centerX, match.centerY, now))
                        }
                    }
                }
            } finally {
                tplBitmap.recycle()
            }
        }

        if (tapTargets.isEmpty() || !isRunning) return

        // Dispatch taps sequentially with slight human-like spacing.
        tapTargets.forEachIndexed { index, target ->
            val delayMs = index * Random.nextLong(220L, 380L)
            mainHandler.postDelayed({
                if (!isRunning) return@postDelayed
                val jitterX = target.centerX + Random.nextInt(-6, 7)
                val jitterY = target.centerY + Random.nextInt(-6, 7)
                performTap(jitterX, jitterY)
            }, delayMs)
        }
    }

    private fun performTap(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        val durationMs = Random.nextLong(45L, 95L)
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()

        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                tapCount++
                updateOverlayUi()
            }
        }, null)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDragging(view: View, params: WindowManager.LayoutParams, wm: WindowManager) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - touchX).toInt()
                    params.y = initialY + (event.rawY - touchY).toInt()
                    wm.updateViewLayout(view, params)
                    true
                }
                else -> false
            }
        }
    }

    private data class RecentTap(val x: Float, val y: Float, val timestampMs: Long)

    companion object {
        @Volatile
        var instance: AutoHarvestService? = null
            private set
    }
}
