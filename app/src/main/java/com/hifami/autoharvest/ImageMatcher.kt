package com.hifami.autoharvest

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class MatchResult(
    val centerX: Float,
    val centerY: Float,
    val score: Float
)

/**
 * Lightweight pure-Kotlin RGB template matcher with coarse-to-fine search
 * and non-maximum suppression (no OpenCV native binary required).
 */
object ImageMatcher {

    private const val SEARCH_TARGET_WIDTH = 360
    private const val MAX_MATCHES_PER_TEMPLATE = 8

    fun findAllMatches(
        screen: Bitmap,
        template: Bitmap,
        sourceWidth: Int,
        sourceHeight: Int,
        threshold: Float
    ): List<MatchResult> {
        if (screen.width < 16 || screen.height < 16 || template.width < 6 || template.height < 6) {
            return emptyList()
        }

        // Rescale template if it was cropped from a screenshot with a different resolution.
        val scaledTemplate = if (sourceWidth > 0 && sourceHeight > 0 && sourceWidth != screen.width) {
            val ratio = screen.width.toFloat() / sourceWidth.toFloat()
            val tw = max(8, (template.width * ratio).roundToInt())
            val th = max(8, (template.height * ratio).roundToInt())
            Bitmap.createScaledBitmap(template, tw, th, true)
        } else {
            template
        }

        val scale = if (screen.width > SEARCH_TARGET_WIDTH) {
            SEARCH_TARGET_WIDTH.toFloat() / screen.width.toFloat()
        } else {
            1.0f
        }

        val sW = max(16, (screen.width * scale).roundToInt())
        val sH = max(16, (screen.height * scale).roundToInt())
        val tW = max(6, (scaledTemplate.width * scale).roundToInt())
        val tH = max(6, (scaledTemplate.height * scale).roundToInt())

        if (tW >= sW || tH >= sH) {
            if (scaledTemplate !== template) scaledTemplate.recycle()
            return emptyList()
        }

        val smallScreen = if (scale < 1f) Bitmap.createScaledBitmap(screen, sW, sH, true) else screen
        val smallTpl = if (scale < 1f) Bitmap.createScaledBitmap(scaledTemplate, tW, tH, true) else scaledTemplate

        val screenPx = IntArray(sW * sH)
        val tplPx = IntArray(tW * tH)
        smallScreen.getPixels(screenPx, 0, sW, 0, 0, sW, sH)
        smallTpl.getPixels(tplPx, 0, tW, 0, 0, tW, tH)

        // Coarse pass with stride 2 in position and stride 2 in template pixels for speed.
        val candidates = mutableListOf<Candidate>()
        val maxX = sW - tW
        val maxY = sH - tH
        val posStep = if (sW > 240) 2 else 1
        val coarseThreshold = max(0.50f, threshold - 0.08f)

        var y = 0
        while (y <= maxY) {
            var x = 0
            while (x <= maxX) {
                val score = rgbSimilarity(screenPx, sW, tplPx, tW, tH, x, y, sampleStep = 2)
                if (score >= coarseThreshold) {
                    candidates.add(Candidate(x, y, score))
                }
                x += posStep
            }
            y += posStep
        }

        // Refine candidates at full small-scale precision.
        val refined = mutableListOf<Candidate>()
        candidates.sortByDescending { it.score }

        val minDistX = max(8, (tW * 0.65f).roundToInt())
        val minDistY = max(8, (tH * 0.65f).roundToInt())

        for (cand in candidates) {
            // Skip if already covered by an accepted refined match.
            if (refined.any { abs(it.x - cand.x) < minDistX && abs(it.y - cand.y) < minDistY }) {
                continue
            }

            var bestX = cand.x
            var bestY = cand.y
            var bestScore = -1f

            val startY = max(0, cand.y - posStep)
            val endY = min(maxY, cand.y + posStep)
            val startX = max(0, cand.x - posStep)
            val endX = min(maxX, cand.x + posStep)

            for (ry in startY..endY) {
                for (rx in startX..endX) {
                    val s = rgbSimilarity(screenPx, sW, tplPx, tW, tH, rx, ry, sampleStep = 1)
                    if (s > bestScore) {
                        bestScore = s
                        bestX = rx
                        bestY = ry
                    }
                }
            }

            if (bestScore >= threshold) {
                refined.add(Candidate(bestX, bestY, bestScore))
                if (refined.size >= MAX_MATCHES_PER_TEMPLATE) break
            }
        }

        if (smallScreen !== screen) smallScreen.recycle()
        if (smallTpl !== scaledTemplate) smallTpl.recycle()
        if (scaledTemplate !== template) scaledTemplate.recycle()

        val invScale = 1f / scale
        return refined.map { c ->
            val cx = (c.x + tW / 2f) * invScale
            val cy = (c.y + tH / 2f) * invScale
            MatchResult(cx, cy, c.score)
        }
    }

    /**
     * Computes normalized RGB similarity in [0.0, 1.0] using Mean Absolute Difference (MAD).
     */
    private fun rgbSimilarity(
        screenPx: IntArray,
        screenW: Int,
        tplPx: IntArray,
        tplW: Int,
        tplH: Int,
        offsetX: Int,
        offsetY: Int,
        sampleStep: Int
    ): Float {
        var diffSum = 0L
        var count = 0

        var ty = 0
        while (ty < tplH) {
            val sRow = (offsetY + ty) * screenW + offsetX
            val tRow = ty * tplW
            var tx = 0
            while (tx < tplW) {
                val sp = screenPx[sRow + tx]
                val tp = tplPx[tRow + tx]

                // Ignore transparent pixels so circular/masked templates match on any background.
                if (((tp ushr 24) and 0xFF) < 128) {
                    tx += sampleStep
                    continue
                }

                val sr = (sp shr 16) and 0xFF
                val sg = (sp shr 8) and 0xFF
                val sb = sp and 0xFF

                val tr = (tp shr 16) and 0xFF
                val tg = (tp shr 8) and 0xFF
                val tb = tp and 0xFF

                diffSum += abs(sr - tr) + abs(sg - tg) + abs(sb - tb)
                count++
                tx += sampleStep
            }
            ty += sampleStep
        }

        if (count == 0) return 0f
        val maxDiff = count * 255f * 3f
        return 1f - (diffSum.toFloat() / maxDiff)
    }

    private data class Candidate(val x: Int, val y: Int, val score: Float)
}
