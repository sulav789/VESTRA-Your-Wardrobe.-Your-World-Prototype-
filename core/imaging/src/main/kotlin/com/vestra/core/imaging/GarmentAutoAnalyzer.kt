package com.vestra.core.imaging

import android.graphics.Bitmap
import android.graphics.Color
import com.vestra.core.model.FrontOpeningMetadata
import com.vestra.core.model.FrontOpeningType
import com.vestra.core.model.GarmentAnchorType
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GarmentMetadata
import com.vestra.core.model.GarmentPartLayout
import com.vestra.core.model.NormalizedPoint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class GarmentRecognitionResult(
    val suggestedCategory: GarmentCategory,
    val confidence: Float,
    val detectedMetadata: GarmentMetadata
)

/**
 * Deterministic on-device garment analyzer.
 * Inspects a garment image's foreground mask, silhouette topology, neckline valley/collar peaks,
 * sleeve wing protrusions, lower-body leg bifurcation, and center placket/lapel contrast to:
 * 1. Automatically classify the garment category
 * 2. Detect shoulder, neck, collar, armpit, sleeve, cuff, waist, and hem landmarks
 * 3. Compute [GarmentPartLayout] regions for front/back collar and sleeve segmentation.
 */
class GarmentAutoAnalyzer {

    fun analyze(
        bitmap: Bitmap,
        hintedCategory: GarmentCategory? = null
    ): GarmentRecognitionResult {
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val alphaBounds = LocalImageAnalyzer.analyzeAlphaAndBounds(bitmap)
        val color = LocalImageAnalyzer.detectPrimaryColor(bitmap)

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val mask = BooleanArray(w * h)
        for (i in pixels.indices) {
            mask[i] = ((pixels[i] ushr 24) and 0xFF) >= 32
        }

        val cLeft = alphaBounds.contentBoundsLeft
        val cTop = alphaBounds.contentBoundsTop
        val cRight = alphaBounds.contentBoundsRight
        val cBottom = alphaBounds.contentBoundsBottom
        val cW = (cRight - cLeft).coerceAtLeast(0.15f)
        val cH = (cBottom - cTop).coerceAtLeast(0.15f)
        val aspectRatio = (cW * w) / (cH * h) // >1 wide, <1 tall

        // Measure normalized horizontal foreground spans along content height
        fun spanAtRelY(relY: Float): Pair<Float, Float>? {
            val y = ((cTop + relY.coerceIn(0f, 1f) * cH) * h).toInt().coerceIn(0, h - 1)
            val rowOff = y * w
            var minX = -1
            var maxX = -1
            for (x in 0 until w) {
                if (mask[rowOff + x]) {
                    if (minX < 0) minX = x
                    maxX = x
                }
            }
            if (minX < 0 || maxX <= minX) return null
            return (minX.toFloat() / w) to (maxX.toFloat() / w)
        }

        val upperSpan = spanAtRelY(0.22f)
        val midSpan = spanAtRelY(0.45f)
        val waistSpan = spanAtRelY(0.65f)
        val lowerSpan = spanAtRelY(0.84f)

        val upperW = upperSpan?.let { it.second - it.first } ?: cW
        val waistW = waistSpan?.let { it.second - it.first } ?: cW
        val lowerW = lowerSpan?.let { it.second - it.first } ?: cW

        // Check central vertical bifurcation gap in lower half (distinguishes trousers/shorts from skirts/dresses/tops)
        val lowerCenterGapRatio = measureCenterGapRatio(mask, w, h, cLeft, cRight, cTop + 0.48f * cH, cTop + 0.92f * cH)
        val hasLegSplit = lowerCenterGapRatio > 0.35f

        // Measure neckline dip & collar peaks near top center
        val collarMetrics = analyzeNeckAndCollar(mask, pixels, w, h, cLeft, cTop, cW, cH)

        // Check sleeve wing protrusion relative to torso waist width
        val hasSleeveWings = upperW > waistW * 1.22f || (midSpan != null && (midSpan.second - midSpan.first) > waistW * 1.18f)
        val longSleeves = midSpan != null && (midSpan.second - midSpan.first) > waistW * 1.25f

        // Measure center front placket / lapel split contrast (buttons / zipper / open front)
        val hasCenterPlacketOrSplit = measureCenterPlacketScore(pixels, mask, w, h, cLeft + cW * 0.5f, cTop + 0.20f * cH, cTop + 0.80f * cH)

        // Category scoring
        val (detectedCat, confidence) = classifyCategory(
            aspectRatio = aspectRatio,
            hasLegSplit = hasLegSplit,
            hasSleeveWings = hasSleeveWings,
            longSleeves = longSleeves,
            collarMetrics = collarMetrics,
            hasCenterPlacket = hasCenterPlacketOrSplit,
            upperW = upperW,
            waistW = waistW,
            lowerW = lowerW,
            colorName = color.colorName
        )

        val effectiveCategory = hintedCategory ?: detectedCat
        val baseMeta = GarmentMetadata.defaultForCategory(effectiveCategory)

        // Compute precise detected anchors in full image [0..1] space
        val centerX = (cLeft + cRight) / 2f
        val detectedNeckY = collarMetrics.neckCenterY
        val shoulderY = (cTop + 0.14f * cH).coerceIn(cTop + 0.04f, cBottom - 0.15f)
        val shoulderLeftX = upperSpan?.first?.let { max(it, centerX - waistW * 0.56f) } ?: (cLeft + 0.24f * cW)
        val shoulderRightX = upperSpan?.second?.let { min(it, centerX + waistW * 0.56f) } ?: (cRight - 0.24f * cW)

        val armpitY = (cTop + 0.34f * cH).coerceIn(shoulderY + 0.05f, cBottom - 0.1f)
        val armpitSpan = spanAtRelY(0.36f)
        val torsoHalfAtWaist = (waistW * 0.48f).coerceAtLeast(cW * 0.20f)
        val armpitLeftX = (centerX - torsoHalfAtWaist).coerceIn(cLeft + 0.10f * cW, centerX - 0.08f * cW)
        val armpitRightX = (centerX + torsoHalfAtWaist).coerceIn(centerX + 0.08f * cW, cRight - 0.10f * cW)

        val sleeveEndRelY = if (longSleeves) 0.72f else 0.42f
        val sleeveSpan = spanAtRelY(sleeveEndRelY) ?: upperSpan
        val leftSleeveEnd = NormalizedPoint(
            x = (sleeveSpan?.first ?: (cLeft + 0.05f * cW)).coerceIn(cLeft, cLeft + 0.32f * cW),
            y = (cTop + sleeveEndRelY * cH).coerceIn(shoulderY + 0.05f, cBottom)
        )
        val rightSleeveEnd = NormalizedPoint(
            x = (sleeveSpan?.second ?: (cRight - 0.05f * cW)).coerceIn(cRight - 0.32f * cW, cRight),
            y = (cTop + sleeveEndRelY * cH).coerceIn(shoulderY + 0.05f, cBottom)
        )

        val detectedAnchors = buildDetectedAnchors(
            category = effectiveCategory,
            base = baseMeta.anchors,
            cLeft = cLeft,
            cTop = cTop,
            cRight = cRight,
            cBottom = cBottom,
            cW = cW,
            cH = cH,
            centerX = centerX,
            neckY = detectedNeckY,
            shoulderY = shoulderY,
            shoulderLeftX = shoulderLeftX,
            shoulderRightX = shoulderRightX,
            armpitY = armpitY,
            armpitLeftX = armpitLeftX,
            armpitRightX = armpitRightX,
            leftSleeveEnd = leftSleeveEnd,
            rightSleeveEnd = rightSleeveEnd,
            waistSpan = waistSpan,
            lowerSpan = lowerSpan,
            collarMetrics = collarMetrics
        )

        val isCollared = collarMetrics.hasCollarPeaks ||
            effectiveCategory == GarmentCategory.SHIRTS ||
            effectiveCategory == GarmentCategory.JACKETS ||
            effectiveCategory == GarmentCategory.COATS

        val partLayout = GarmentPartLayout(
            hasCollaredNeckline = isCollared,
            collarBackBottomY = (detectedNeckY + 0.03f * cH).coerceIn(cTop + 0.03f, cBottom - 0.2f),
            collarOpeningHalfWidth = collarMetrics.openingHalfWidth.coerceIn(0.045f * cW, 0.22f * cW),
            neckDipDepthY = collarMetrics.frontDipY.coerceIn(detectedNeckY + 0.02f * cH, cTop + 0.34f * cH),
            armholeSplitLeftX = armpitLeftX.coerceIn(cLeft + 0.12f * cW, centerX - 0.08f * cW),
            armholeSplitRightX = armpitRightX.coerceIn(centerX + 0.08f * cW, cRight - 0.12f * cW),
            armholeBottomY = (armpitY + 0.05f * cH).coerceIn(shoulderY + 0.08f, cBottom - 0.1f),
            autoDetectedCategory = detectedCat,
            detectionConfidence = confidence,
            partSegmentationEnabled = effectiveCategory != GarmentCategory.SHOES && effectiveCategory != GarmentCategory.ACCESSORIES
        )

        val frontOpening = when {
            effectiveCategory == GarmentCategory.JACKETS || effectiveCategory == GarmentCategory.COATS ->
                FrontOpeningMetadata(
                    type = if (hasCenterPlacketOrSplit > 0.35f) FrontOpeningType.OPEN_FRONT else FrontOpeningType.CENTER_ZIP,
                    splitCenterX = centerX,
                    openingWidthRatio = if (effectiveCategory == GarmentCategory.JACKETS) 0.14f else 0.10f
                )
            effectiveCategory == GarmentCategory.SHIRTS ->
                FrontOpeningMetadata(
                    type = FrontOpeningType.BUTTONED,
                    splitCenterX = centerX,
                    openingWidthRatio = 0.0f
                )
            else -> baseMeta.frontOpening
        }

        val updatedMeta = baseMeta.copy(
            anchors = detectedAnchors,
            hasTransparentBackground = alphaBounds.hasTransparentBackground,
            alphaCoverageRatio = alphaBounds.alphaCoverageRatio,
            contentBoundsLeft = cLeft,
            contentBoundsTop = cTop,
            contentBoundsRight = cRight,
            contentBoundsBottom = cBottom,
            frontOpening = frontOpening,
            partLayout = partLayout
        )

        return GarmentRecognitionResult(
            suggestedCategory = detectedCat,
            confidence = confidence,
            detectedMetadata = updatedMeta
        )
    }

    private data class CollarMetrics(
        val neckCenterY: Float,
        val frontDipY: Float,
        val openingHalfWidth: Float,
        val hasCollarPeaks: Boolean
    )

    private fun analyzeNeckAndCollar(
        mask: BooleanArray,
        pixels: IntArray,
        w: Int,
        h: Int,
        cLeft: Float,
        cTop: Float,
        cW: Float,
        cH: Float
    ): CollarMetrics {
        val centerX = cLeft + cW * 0.5f
        val xStart = ((centerX - cW * 0.14f) * w).toInt().coerceIn(0, w - 1)
        val xEnd = ((centerX + cW * 0.14f) * w).toInt().coerceIn(xStart + 1, w)
        val yMin = (cTop * h).toInt().coerceIn(0, h - 1)
        val yMax = ((cTop + 0.35f * cH) * h).toInt().coerceIn(yMin + 1, h)

        // Find highest opaque pixel in center column (back collar/neck rim) and shoulder-side peaks
        var centerTopY = yMax
        val cx = (centerX * w).toInt().coerceIn(0, w - 1)
        for (y in yMin until yMax) {
            if (mask[y * w + cx]) {
                centerTopY = y
                break
            }
        }

        // Check collar side peaks slightly left/right of center
        var leftPeakY = yMax
        val lx = ((centerX - cW * 0.09f) * w).toInt().coerceIn(0, w - 1)
        for (y in yMin until yMax) {
            if (mask[y * w + lx]) {
                leftPeakY = y
                break
            }
        }
        var rightPeakY = yMax
        val rx = ((centerX + cW * 0.09f) * w).toInt().coerceIn(0, w - 1)
        for (y in yMin until yMax) {
            if (mask[y * w + rx]) {
                rightPeakY = y
                break
            }
        }

        val avgPeakY = (leftPeakY + rightPeakY) / 2f
        val dipPx = centerTopY - avgPeakY
        val hasCollarPeaks = dipPx > (0.025f * cH * h)

        val neckY = ((centerTopY.toFloat() / h) + 0.02f * cH).coerceIn(cTop + 0.02f, cTop + 0.20f * cH)
        val frontDipY = (neckY + if (hasCollarPeaks) 0.11f * cH else 0.06f * cH)
        val halfOpen = ((xEnd - xStart).toFloat() / w) * 0.55f

        return CollarMetrics(
            neckCenterY = neckY,
            frontDipY = frontDipY,
            openingHalfWidth = halfOpen,
            hasCollarPeaks = hasCollarPeaks
        )
    }

    private fun measureCenterGapRatio(
        mask: BooleanArray,
        w: Int,
        h: Int,
        cLeft: Float,
        cRight: Float,
        yStartNorm: Float,
        yEndNorm: Float
    ): Float {
        val midX = (((cLeft + cRight) / 2f) * w).toInt().coerceIn(1, w - 2)
        val y0 = (yStartNorm * h).toInt().coerceIn(0, h - 1)
        val y1 = (yEndNorm * h).toInt().coerceIn(y0 + 1, h)
        var gapRows = 0
        var total = 0
        for (y in y0 until y1) {
            total++
            val rowOff = y * w
            val hasCenterOpaque = mask[rowOff + midX] || mask[rowOff + midX - 1] || mask[rowOff + midX + 1]
            if (!hasCenterOpaque) gapRows++
        }
        return if (total > 0) gapRows.toFloat() / total.toFloat() else 0f
    }

    private fun measureCenterPlacketScore(
        pixels: IntArray,
        mask: BooleanArray,
        w: Int,
        h: Int,
        centerXNorm: Float,
        yStartNorm: Float,
        yEndNorm: Float
    ): Float {
        val cx = (centerXNorm * w).toInt().coerceIn(3, w - 4)
        val y0 = (yStartNorm * h).toInt().coerceIn(0, h - 1)
        val y1 = (yEndNorm * h).toInt().coerceIn(y0 + 1, h)
        var contrastRows = 0
        var total = 0
        for (y in y0 until y1 step 2) {
            val rowOff = y * w
            if (!mask[rowOff + cx]) continue
            total++
            val cPixel = pixels[rowOff + cx]
            val lPixel = pixels[rowOff + cx - 3]
            val rPixel = pixels[rowOff + cx + 3]
            val diff = max(
                abs(Color.red(cPixel) - (Color.red(lPixel) + Color.red(rPixel)) / 2),
                abs(Color.green(cPixel) - (Color.green(lPixel) + Color.green(rPixel)) / 2)
            )
            if (diff > 18) contrastRows++
        }
        return if (total > 4) contrastRows.toFloat() / total.toFloat() else 0f
    }

    private fun classifyCategory(
        aspectRatio: Float,
        hasLegSplit: Boolean,
        hasSleeveWings: Boolean,
        longSleeves: Boolean,
        collarMetrics: CollarMetrics,
        hasCenterPlacket: Float,
        upperW: Float,
        waistW: Float,
        lowerW: Float,
        colorName: String
    ): Pair<GarmentCategory, Float> {
        if (hasLegSplit) {
            return when {
                aspectRatio > 0.85f -> GarmentCategory.SHORTS to 0.86f
                colorName == "Denim Blue" || colorName == "Navy" -> GarmentCategory.JEANS to 0.82f
                else -> GarmentCategory.TROUSERS to 0.84f
            }
        }
        if (!hasSleeveWings && lowerW > upperW * 1.15f && aspectRatio in 0.55f..1.35f) {
            return GarmentCategory.SKIRTS to 0.78f
        }
        if (aspectRatio < 0.62f && !hasLegSplit) {
            return if (longSleeves && hasCenterPlacket > 0.35f) {
                GarmentCategory.COATS to 0.76f
            } else {
                GarmentCategory.DRESSES to 0.80f
            }
        }
        if (aspectRatio > 1.38f && !hasSleeveWings) {
            return GarmentCategory.SHOES to 0.70f
        }
        if (hasSleeveWings || upperW >= waistW * 0.95f) {
            return when {
                longSleeves && hasCenterPlacket > 0.32f && collarMetrics.hasCollarPeaks ->
                    GarmentCategory.JACKETS to 0.80f
                collarMetrics.hasCollarPeaks ->
                    GarmentCategory.SHIRTS to 0.85f
                longSleeves && hasCenterPlacket > 0.28f ->
                    GarmentCategory.JACKETS to 0.75f
                longSleeves ->
                    GarmentCategory.SWEATERS to 0.74f
                else ->
                    GarmentCategory.T_SHIRTS to 0.82f
            }
        }
        return GarmentCategory.T_SHIRTS to 0.60f
    }

    private fun buildDetectedAnchors(
        category: GarmentCategory,
        base: Map<GarmentAnchorType, NormalizedPoint>,
        cLeft: Float,
        cTop: Float,
        cRight: Float,
        cBottom: Float,
        cW: Float,
        cH: Float,
        centerX: Float,
        neckY: Float,
        shoulderY: Float,
        shoulderLeftX: Float,
        shoulderRightX: Float,
        armpitY: Float,
        armpitLeftX: Float,
        armpitRightX: Float,
        leftSleeveEnd: NormalizedPoint,
        rightSleeveEnd: NormalizedPoint,
        waistSpan: Pair<Float, Float>?,
        lowerSpan: Pair<Float, Float>?,
        collarMetrics: CollarMetrics
    ): Map<GarmentAnchorType, NormalizedPoint> {
        val mapped = base.mapValues { (_, p) ->
            NormalizedPoint(cLeft + p.x * cW, cTop + p.y * cH).clamped()
        }.toMutableMap()

        when (category) {
            GarmentCategory.T_SHIRTS,
            GarmentCategory.SHIRTS,
            GarmentCategory.SWEATERS,
            GarmentCategory.HOODIES,
            GarmentCategory.JACKETS,
            GarmentCategory.COATS -> {
                mapped[GarmentAnchorType.NECK] = NormalizedPoint(centerX, neckY).clamped()
                mapped[GarmentAnchorType.COLLAR_BACK_CENTER] = NormalizedPoint(centerX, (neckY - 0.02f * cH).coerceAtLeast(cTop)).clamped()
                mapped[GarmentAnchorType.COLLAR_LEFT_PEAK] = NormalizedPoint(centerX - collarMetrics.openingHalfWidth, cTop + 0.03f * cH).clamped()
                mapped[GarmentAnchorType.COLLAR_RIGHT_PEAK] = NormalizedPoint(centerX + collarMetrics.openingHalfWidth, cTop + 0.03f * cH).clamped()
                mapped[GarmentAnchorType.LEFT_SHOULDER] = NormalizedPoint(shoulderLeftX, shoulderY).clamped()
                mapped[GarmentAnchorType.RIGHT_SHOULDER] = NormalizedPoint(shoulderRightX, shoulderY).clamped()
                mapped[GarmentAnchorType.LEFT_ARMPIT] = NormalizedPoint(armpitLeftX, armpitY).clamped()
                mapped[GarmentAnchorType.RIGHT_ARMPIT] = NormalizedPoint(armpitRightX, armpitY).clamped()
                mapped[GarmentAnchorType.LEFT_SLEEVE_END] = leftSleeveEnd
                mapped[GarmentAnchorType.RIGHT_SLEEVE_END] = rightSleeveEnd
                mapped[GarmentAnchorType.LEFT_WAIST] = NormalizedPoint(waistSpan?.first ?: armpitLeftX, cTop + 0.74f * cH).clamped()
                mapped[GarmentAnchorType.RIGHT_WAIST] = NormalizedPoint(waistSpan?.second ?: armpitRightX, cTop + 0.74f * cH).clamped()
                mapped[GarmentAnchorType.BOTTOM_HEM_CENTER] = NormalizedPoint(centerX, (cBottom - 0.03f * cH)).clamped()
            }
            GarmentCategory.TROUSERS,
            GarmentCategory.JEANS,
            GarmentCategory.SHORTS -> {
                val topSpan = waistSpan ?: (cLeft + 0.15f * cW to cRight - 0.15f * cW)
                mapped[GarmentAnchorType.WAIST_CENTER] = NormalizedPoint(centerX, cTop + 0.05f * cH).clamped()
                mapped[GarmentAnchorType.LEFT_WAIST] = NormalizedPoint(topSpan.first, cTop + 0.05f * cH).clamped()
                mapped[GarmentAnchorType.RIGHT_WAIST] = NormalizedPoint(topSpan.second, cTop + 0.05f * cH).clamped()
                mapped[GarmentAnchorType.CROTCH] = NormalizedPoint(centerX, cTop + 0.32f * cH).clamped()
                mapped[GarmentAnchorType.LEFT_LEG_END] = NormalizedPoint(lowerSpan?.first ?: (cLeft + 0.25f * cW), cBottom - 0.03f * cH).clamped()
                mapped[GarmentAnchorType.RIGHT_LEG_END] = NormalizedPoint(lowerSpan?.second ?: (cRight - 0.25f * cW), cBottom - 0.03f * cH).clamped()
            }
            else -> Unit
        }
        return mapped
    }
}
