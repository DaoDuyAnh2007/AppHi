package com.hifami.autoharvest

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Simple touch-drag rectangle crop view for selecting an icon template
 * directly from a HiFami screenshot.
 */
class CropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var sourceBitmap: Bitmap? = null
    private val imageRect = RectF()
    private val selectionRect = RectF()
    private var hasSelection = false

    private var dragStartX = 0f
    private var dragStartY = 0f

    private val shadePaint = Paint().apply {
        color = Color.parseColor("#88000000")
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4ADE80")
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }

    fun setBitmap(bitmap: Bitmap) {
        sourceBitmap = bitmap
        hasSelection = false
        computeImageRect()
        invalidate()
    }

    fun getCroppedBitmap(): Bitmap? {
        val bmp = sourceBitmap ?: return null
        if (!hasSelection || imageRect.width() <= 0f || imageRect.height() <= 0f) return null

        val scaleX = bmp.width / imageRect.width()
        val scaleY = bmp.height / imageRect.height()

        val left = ((selectionRect.left - imageRect.left) * scaleX).roundToInt().coerceIn(0, bmp.width - 1)
        val top = ((selectionRect.top - imageRect.top) * scaleY).roundToInt().coerceIn(0, bmp.height - 1)
        val right = ((selectionRect.right - imageRect.left) * scaleX).roundToInt().coerceIn(left + 1, bmp.width)
        val bottom = ((selectionRect.bottom - imageRect.top) * scaleY).roundToInt().coerceIn(top + 1, bmp.height)

        val cropW = right - left
        val cropH = bottom - top
        if (cropW < 10 || cropH < 10) return null

        return Bitmap.createBitmap(bmp, left, top, cropW, cropH)
    }

    fun getSourceDimensions(): Pair<Int, Int>? {
        val bmp = sourceBitmap ?: return null
        return bmp.width to bmp.height
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeImageRect()
    }

    private fun computeImageRect() {
        val bmp = sourceBitmap ?: return
        if (width <= 0 || height <= 0) return

        val viewRatio = width.toFloat() / height.toFloat()
        val bmpRatio = bmp.width.toFloat() / bmp.height.toFloat()

        val drawW: Float
        val drawH: Float
        if (bmpRatio > viewRatio) {
            drawW = width.toFloat()
            drawH = drawW / bmpRatio
        } else {
            drawH = height.toFloat()
            drawW = drawH * bmpRatio
        }

        val left = (width - drawW) / 2f
        val top = (height - drawH) / 2f
        imageRect.set(left, top, left + drawW, top + drawH)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = sourceBitmap ?: return
        canvas.drawBitmap(bmp, null, imageRect, null)

        if (hasSelection && selectionRect.width() > 4f && selectionRect.height() > 4f) {
            // Draw dim overlay outside the selection box.
            canvas.drawRect(imageRect.left, imageRect.top, imageRect.right, selectionRect.top, shadePaint)
            canvas.drawRect(imageRect.left, selectionRect.bottom, imageRect.right, imageRect.bottom, shadePaint)
            canvas.drawRect(imageRect.left, selectionRect.top, selectionRect.left, selectionRect.bottom, shadePaint)
            canvas.drawRect(selectionRect.right, selectionRect.top, imageRect.right, selectionRect.bottom, shadePaint)
            canvas.drawRect(selectionRect, borderPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (sourceBitmap == null) return false

        val x = event.x.coerceIn(imageRect.left, imageRect.right)
        val y = event.y.coerceIn(imageRect.top, imageRect.bottom)

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                dragStartX = x
                dragStartY = y
                selectionRect.set(x, y, x, y)
                hasSelection = true
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                selectionRect.set(
                    min(dragStartX, x),
                    min(dragStartY, y),
                    max(dragStartX, x),
                    max(dragStartY, y)
                )
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
