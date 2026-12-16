package com.vestra.core.imaging

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class AlphaAndBoundsAnalysis(
    val hasTransparentBackground: Boolean,
    val alphaCoverageRatio: Float,
    val contentBoundsLeft: Float,
    val contentBoundsTop: Float,
    val contentBoundsRight: Float,
    val contentBoundsBottom: Float
)

data class ColorAnalysisResult(
    val colorName: String,
    val colorHex: Long
)

object LocalImageAnalyzer {

    /**
     * Inspects pixel alpha and non-transparent bounding box in [0..1] normalized coordinates.
     * Downsamples iteration stride on large bitmaps so analysis stays sub-20ms on mobile CPUs.
     */
    fun analyzeAlphaAndBounds(bitmap: Bitmap): AlphaAndBoundsAnalysis {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) {
            return AlphaAndBoundsAnalysis(false, 1f, 0f, 0f, 1f, 1f)
        }

        val strideX = max(1, w / 256)
        val strideY = max(1, h / 256)
        val pixels = IntArray(w)

        var sampled = 0
        var transparentCount = 0
        var opaqueCount = 0
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1

        var y = 0
        while (y < h) {
            bitmap.getPixels(pixels, 0, w, 0, y, w, 1)
            var x = 0
            while (x < w) {
                val alpha = (pixels[x] ushr 24) and 0xFF
                sampled++
                if (alpha < 24) {
                    transparentCount++
                } else {
                    opaqueCount++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
                x += strideX
            }
            y += strideY
        }

        val hasTransparency = bitmap.hasAlpha() && transparentCount > max(4, sampled / 40)
        val coverage = if (sampled > 0) opaqueCount.toFloat() / sampled.toFloat() else 1f

        val bounds = if (maxX >= minX && maxY >= minY) {
            listOf(
                (minX.toFloat() / w).coerceIn(0f, 0.9f),
                (minY.toFloat() / h).coerceIn(0f, 0.9f),
                ((maxX + 1).toFloat() / w).coerceIn(0.1f, 1f),
                ((maxY + 1).toFloat() / h).coerceIn(0.1f, 1f)
            )
        } else {
            listOf(0f, 0f, 1f, 1f)
        }

        return AlphaAndBoundsAnalysis(
            hasTransparentBackground = hasTransparency,
            alphaCoverageRatio = coverage.coerceIn(0f, 1f),
            contentBoundsLeft = bounds[0],
            contentBoundsTop = bounds[1],
            contentBoundsRight = bounds[2],
            contentBoundsBottom = bounds[3]
        )
    }

    /**
     * Heuristic local edge-connected background remover for flat/studio-background assets
     * (for example, opaque white/cream/grey PNGs or JPEGs when true alpha is absent).
     * Never uses AI; uses a seeded flood-fill from image borders against corner reference colors
     * with soft edge alpha feathering.
     */
    fun removeUniformBorderBackground(
        source: Bitmap,
        colorTolerance: Int = 34
    ): Bitmap {
        val w = source.width
        val h = source.height
        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        if (w < 4 || h < 4) return result

        val pixels = IntArray(w * h)
        result.getPixels(pixels, 0, w, 0, 0, w, h)

        val cornerSamples = intArrayOf(
            pixels[0],
            pixels[w - 1],
            pixels[(h - 1) * w],
            pixels[(h - 1) * w + (w - 1)]
        )
        val bgR = cornerSamples.map { Color.red(it) }.average().toInt()
        val bgG = cornerSamples.map { Color.green(it) }.average().toInt()
        val bgB = cornerSamples.map { Color.blue(it) }.average().toInt()

        val visited = BooleanArray(w * h)
        val isBg = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun colorDist(pixel: Int): Int {
            val a = (pixel ushr 24) and 0xFF
            if (a < 20) return 0
            val dr = abs(Color.red(pixel) - bgR)
            val dg = abs(Color.green(pixel) - bgG)
            val db = abs(Color.blue(pixel) - bgB)
            return max(dr, max(dg, db))
        }

        fun tryEnqueue(idx: Int) {
            if (!visited[idx]) {
                visited[idx] = true
                if (colorDist(pixels[idx]) <= colorTolerance) {
                    isBg[idx] = true
                    queue[tail++] = idx
                }
            }
        }

        for (x in 0 until w) {
            tryEnqueue(x)
            tryEnqueue((h - 1) * w + x)
        }
        for (y in 0 until h) {
            tryEnqueue(y * w)
            tryEnqueue(y * w + (w - 1))
        }

        while (head < tail) {
            val idx = queue[head++]
            val x = idx % w
            val y = idx / w
            if (x > 0) tryEnqueue(idx - 1)
            if (x < w - 1) tryEnqueue(idx + 1)
            if (y > 0) tryEnqueue(idx - w)
            if (y < h - 1) tryEnqueue(idx + w)
        }

        // Clear background and feather 1px border
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                if (isBg[idx]) {
                    pixels[idx] = pixels[idx] and 0x00FFFFFF
                } else {
                    val touchesBg = (x > 0 && isBg[idx - 1]) ||
                        (x < w - 1 && isBg[idx + 1]) ||
                        (y > 0 && isBg[idx - w]) ||
                        (y < h - 1 && isBg[idx + w])
                    if (touchesBg) {
                        val dist = colorDist(pixels[idx])
                        if (dist < colorTolerance * 2) {
                            val alpha = (((dist - colorTolerance * 0.5f) / (colorTolerance * 1.5f)) * 255f)
                                .toInt()
                                .coerceIn(40, 220)
                            pixels[idx] = (pixels[idx] and 0x00FFFFFF) or (alpha shl 24)
                        }
                    }
                }
            }
        }

        result.setPixels(pixels, 0, w, 0, 0, w, h)
        return result
    }

    /**
     * Estimates the garment's primary color from opaque foreground pixels in the central region.
     */
    fun detectPrimaryColor(bitmap: Bitmap): ColorAnalysisResult {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return ColorAnalysisResult("Neutral", 0xFF8C857BL)

        val startX = (w * 0.15f).toInt()
        val endX = max(startX + 1, (w * 0.85f).toInt())
        val startY = (h * 0.15f).toInt()
        val endY = max(startY + 1, (h * 0.85f).toInt())
        val strideX = max(1, (endX - startX) / 40)
        val strideY = max(1, (endY - startY) / 40)

        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0L

        var y = startY
        while (y < endY) {
            var x = startX
            while (x < endX) {
                val pixel = bitmap.getPixel(x, y)
                val alpha = (pixel ushr 24) and 0xFF
                if (alpha >= 180) {
                    sumR += Color.red(pixel)
                    sumG += Color.green(pixel)
                    sumB += Color.blue(pixel)
                    count++
                }
                x += strideX
            }
            y += strideY
        }

        if (count == 0L) return ColorAnalysisResult("Neutral", 0xFF8C857BL)

        val r = (sumR / count).toInt().coerceIn(0, 255)
        val g = (sumG / count).toInt().coerceIn(0, 255)
        val b = (sumB / count).toInt().coerceIn(0, 255)
        val argb = (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()

        return ColorAnalysisResult(
            colorName = classifyFashionColorName(r, g, b),
            colorHex = argb
        )
    }

    private fun classifyFashionColorName(r: Int, g: Int, b: Int): String {
        val hsv = FloatArray(3)
        Color.RGBToHSV(r, g, b, hsv)
        val hue = hsv[0]
        val sat = hsv[1]
        val value = hsv[2]

        if (value < 0.16f) return "Black"
        if (sat < 0.14f) {
            return when {
                value > 0.88f -> "Ivory"
                value > 0.68f -> "Stone"
                value > 0.35f -> "Slate Grey"
                else -> "Charcoal"
            }
        }
        if (sat < 0.30f && hue in 20f..55f && value > 0.62f) return "Beige"
        if (sat < 0.45f && hue in 20f..48f && value in 0.25f..0.62f) return "Camel"

        return when {
            hue < 15f || hue >= 340f -> if (value < 0.45f) "Burgundy" else "Crimson"
            hue < 38f -> if (value < 0.48f) "Brown" else "Terracotta"
            hue < 62f -> if (sat < 0.5f) "Mustard" else "Gold"
            hue < 155f -> if (value < 0.42f) "Forest Green" else "Olive"
            hue < 200f -> "Teal"
            hue < 245f -> if (value < 0.40f) "Navy" else "Denim Blue"
            hue < 290f -> "Plum"
            else -> "Rose"
        }
    }
}
