package com.vestra.dressing.engine

import android.graphics.Bitmap
import android.graphics.RectF
import android.util.LruCache
import com.vestra.core.model.GarmentAnchorType
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GarmentMetadata
import com.vestra.core.model.NormalizedPoint
import kotlin.math.max
import kotlin.math.min

data class SegmentedGarmentParts(
    val backCollarBitmap: Bitmap?,
    val frontCollarBitmap: Bitmap?,
    val torsoMainBitmap: Bitmap,
    val leftSleeveBitmap: Bitmap?,
    val rightSleeveBitmap: Bitmap?
)

/**
 * Decomposes tops, collared shirts, sweaters, hoodies, jackets, and coats into
 * depth-aware RGBA sub-layers:
 * - [backCollarBitmap]: Upper back inner collar crescent rendered BEHIND the body neck.
 * - [frontCollarBitmap]: Left/right collar wings & lapels rendered IN FRONT OF the neck base.
 * - [torsoMainBitmap]: Main bodice/placket warped to torso contours (shoulders, chest, waist, hips).
 * - [leftSleeveBitmap] / [rightSleeveBitmap]: Independently segmented sleeves aligned to body arms.
 */
class GarmentPartSegmenter {

    private val cache = object : LruCache<String, SegmentedGarmentParts>(16) {}

    fun segment(garment: GarmentRenderInput, useCollarSplit: Boolean, useSleeveSplit: Boolean): SegmentedGarmentParts? {
        if (!supportsSegmentation(garment.category) || !garment.metadata.partLayout.partSegmentationEnabled) {
            return null
        }
        val key = buildCacheKey(garment, useCollarSplit, useSleeveSplit)
        cache.get(key)?.let { cached ->
            if (!cached.torsoMainBitmap.isRecycled) return cached
        }

        val src = garment.bitmap
        val w = src.width
        val h = src.height
        if (w < 16 || h < 16 || src.isRecycled) return null

        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val layout = garment.metadata.partLayout
        val anchors = garment.metadata.anchors
        val centerX = anchors[GarmentAnchorType.NECK]?.x ?: 0.50f
        val leftSplitX = (anchors[GarmentAnchorType.LEFT_ARMPIT]?.x ?: layout.armholeSplitLeftX).coerceIn(0.14f, 0.44f)
        val rightSplitX = (anchors[GarmentAnchorType.RIGHT_ARMPIT]?.x ?: layout.armholeSplitRightX).coerceIn(0.56f, 0.86f)
        val leftShoulderX = (anchors[GarmentAnchorType.LEFT_SHOULDER]?.x ?: leftSplitX).coerceIn(0.14f, 0.45f)
        val rightShoulderX = (anchors[GarmentAnchorType.RIGHT_SHOULDER]?.x ?: rightSplitX).coerceIn(0.55f, 0.86f)
        val shoulderY = (anchors[GarmentAnchorType.LEFT_SHOULDER]?.y ?: 0.18f).coerceIn(0.04f, 0.40f)
        val armpitY = (anchors[GarmentAnchorType.LEFT_ARMPIT]?.y ?: layout.armholeBottomY).coerceIn(shoulderY + 0.08f, 0.60f)

        val collarBackBottomY = layout.collarBackBottomY.coerceIn(0.05f, 0.35f)
        val collarHalfW = layout.collarOpeningHalfWidth.coerceIn(0.05f, 0.22f)
        val neckDipY = layout.neckDipDepthY.coerceIn(collarBackBottomY + 0.02f, 0.42f)

        val torsoPx = IntArray(w * h)
        val backCollarPx = if (useCollarSplit) IntArray(w * h) else null
        val frontCollarPx = if (useCollarSplit && layout.hasCollaredNeckline) IntArray(w * h) else null
        val leftSleevePx = if (useSleeveSplit) IntArray(w * h) else null
        val rightSleevePx = if (useSleeveSplit) IntArray(w * h) else null

        val featherWidthNorm = 0.032f

        for (y in 0 until h) {
            val ny = y.toFloat() / h.toFloat()

            // Armhole seam curves from outer shoulder at shoulderY to armpit at armpitY
            val armT = ((ny - shoulderY) / (armpitY - shoulderY).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
            val leftSeamX = leftShoulderX + (leftSplitX - leftShoulderX) * armT
            val rightSeamX = rightShoulderX + (rightSplitX - rightShoulderX) * armT

            for (x in 0 until w) {
                val idx = y * w + x
                val px = pixels[idx]
                val a = (px ushr 24) and 0xFF
                if (a == 0) continue

                val nx = x.toFloat() / w.toFloat()

                // 1. Sleeve weight (left & right armhole soft split)
                var sleeveAlphaRatio = 0f
                var isLeftSleeve = false
                if (useSleeveSplit && ny <= armpitY + 0.32f) {
                    val belowArmpitFade = if (ny > armpitY) {
                        (1f - ((ny - armpitY) / 0.12f)).coerceIn(0f, 1f)
                    } else 1f

                    if (nx < leftSeamX + featherWidthNorm && ny >= shoulderY - 0.06f) {
                        val d = ((leftSeamX + featherWidthNorm * 0.5f) - nx) / featherWidthNorm
                        sleeveAlphaRatio = (d.coerceIn(0f, 1f)) * belowArmpitFade
                        isLeftSleeve = true
                    } else if (nx > rightSeamX - featherWidthNorm && ny >= shoulderY - 0.06f) {
                        val d = (nx - (rightSeamX - featherWidthNorm * 0.5f)) / featherWidthNorm
                        sleeveAlphaRatio = (d.coerceIn(0f, 1f)) * belowArmpitFade
                        isLeftSleeve = false
                    }
                }

                // 2. Collar & Neckline separation (back collar vs front collar/lapels)
                var backCollarWeight = 0f
                var frontCollarWeight = 0f
                if (useCollarSplit && ny <= neckDipY + 0.04f) {
                    val dxCenter = kotlin.math.abs(nx - centerX)
                    if (dxCenter <= collarHalfW * 1.35f) {
                        // Parabolic V/U neckline curve: center goes down to neckDipY, sides stay at collarBackBottomY
                        val normDx = (dxCenter / (collarHalfW * 1.1f)).coerceIn(0f, 1.3f)
                        val curveY = collarBackBottomY + (neckDipY - collarBackBottomY) * (1f - min(1f, normDx * normDx))

                        if (ny <= collarBackBottomY + 0.015f && dxCenter <= collarHalfW * 0.88f) {
                            // Inner back collar crescent behind neck
                            val fadeY = ((collarBackBottomY + 0.015f - ny) / 0.03f).coerceIn(0f, 1f)
                            backCollarWeight = fadeY
                        } else if (layout.hasCollaredNeckline &&
                            dxCenter in (collarHalfW * 0.35f)..(collarHalfW * 1.40f) &&
                            ny in (collarBackBottomY - 0.04f)..(curveY + 0.03f)
                        ) {
                            // Left/right front collar blades & lapels in front of collarbone
                            frontCollarWeight = 1f
                        }
                    }
                }

                // Assign pixels across non-overlapping depth planes with clean feathering
                if (backCollarWeight > 0.05f && backCollarPx != null) {
                    backCollarPx[idx] = scalePixelAlpha(px, backCollarWeight)
                }

                if (frontCollarWeight > 0.05f && frontCollarPx != null) {
                    frontCollarPx[idx] = scalePixelAlpha(px, frontCollarWeight)
                }

                if (sleeveAlphaRatio > 0.02f) {
                    if (isLeftSleeve && leftSleevePx != null) {
                        leftSleevePx[idx] = scalePixelAlpha(px, sleeveAlphaRatio)
                    } else if (!isLeftSleeve && rightSleevePx != null) {
                        rightSleevePx[idx] = scalePixelAlpha(px, sleeveAlphaRatio)
                    }
                }

                val torsoRatio = ((1f - sleeveAlphaRatio) * (1f - backCollarWeight) * (1f - frontCollarWeight))
                    .coerceIn(0f, 1f)
                if (torsoRatio > 0.01f) {
                    torsoPx[idx] = scalePixelAlpha(px, torsoRatio)
                }
            }
        }

        val parts = SegmentedGarmentParts(
            backCollarBitmap = backCollarPx?.let { Bitmap.createBitmap(it, w, h, Bitmap.Config.ARGB_8888) },
            frontCollarBitmap = frontCollarPx?.let { Bitmap.createBitmap(it, w, h, Bitmap.Config.ARGB_8888) },
            torsoMainBitmap = Bitmap.createBitmap(torsoPx, w, h, Bitmap.Config.ARGB_8888),
            leftSleeveBitmap = leftSleevePx?.let { Bitmap.createBitmap(it, w, h, Bitmap.Config.ARGB_8888) },
            rightSleeveBitmap = rightSleevePx?.let { Bitmap.createBitmap(it, w, h, Bitmap.Config.ARGB_8888) }
        )
        cache.put(key, parts)
        return parts
    }

    fun supportsSegmentation(category: GarmentCategory): Boolean = when (category) {
        GarmentCategory.T_SHIRTS,
        GarmentCategory.SHIRTS,
        GarmentCategory.SWEATERS,
        GarmentCategory.HOODIES,
        GarmentCategory.JACKETS,
        GarmentCategory.COATS -> true
        else -> false
    }

    private fun scalePixelAlpha(pixel: Int, weight: Float): Int {
        val a = ((pixel ushr 24) and 0xFF)
        val newA = (a * weight).toInt().coerceIn(0, 255)
        return (pixel and 0x00FFFFFF) or (newA shl 24)
    }

    private fun buildCacheKey(
        garment: GarmentRenderInput,
        useCollarSplit: Boolean,
        useSleeveSplit: Boolean
    ): String {
        val m = garment.metadata.partLayout
        return "${garment.itemId}_${garment.bitmap.width}x${garment.bitmap.height}_${useCollarSplit}_${useSleeveSplit}_${m.hasCollaredNeckline}_${m.armholeSplitLeftX}_${m.collarBackBottomY}"
    }
}
