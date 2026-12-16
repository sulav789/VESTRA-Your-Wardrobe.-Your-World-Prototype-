package com.vestra.dressing.engine

import android.graphics.RectF
import com.vestra.core.model.BodyAnatomyProfile
import com.vestra.core.model.BodyLandmarkType
import com.vestra.core.model.BodyLandmarks
import com.vestra.core.model.GarmentAnchorType
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.LayerClassification
import com.vestra.core.model.NormalizedPoint
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Matches garment anchors against calibrated [BodyLandmarks] and [BodyAnatomyProfile]
 * silhouette slices to compute:
 * - Baseline proportional pose (pivot, scaleX, scaleY, rotation, effectiveZOrder)
 * - Dense torso/lower-body contour correspondences for Thin-Plate Spline (TPS) fitting
 * - Independent left & right sleeve skeletal correspondences for arm alignment.
 */
class AnchorMatcher {

    fun computePose(
        garment: GarmentRenderInput,
        bodyLandmarks: BodyLandmarks,
        bodyRect: RectF,
        hasBottomLayerPresent: Boolean,
        bodyAnatomy: BodyAnatomyProfile = BodyAnatomyProfile(),
        hasTopUnderneath: Boolean = false
    ): FittedGarmentPose {
        val anchors = garment.metadata.anchors + garment.transform.anchorOverrides
        val correspondences = buildContourCorrespondences(
            garment = garment,
            anchors = anchors,
            landmarks = bodyLandmarks,
            anatomy = bodyAnatomy,
            hasTopUnderneath = hasTopUnderneath
        )
        val (leftSleeveCorrs, rightSleeveCorrs) = buildSleeveCorrespondences(
            garment = garment,
            anchors = anchors,
            landmarks = bodyLandmarks,
            anatomy = bodyAnatomy,
            hasTopUnderneath = hasTopUnderneath
        )

        val bmpW = garment.bitmap.width.coerceAtLeast(1).toFloat()
        val bmpH = garment.bitmap.height.coerceAtLeast(1).toFloat()
        val bodyW = bodyRect.width().coerceAtLeast(1f)
        val bodyH = bodyRect.height().coerceAtLeast(1f)

        val (primaryLeft, primaryRight, verticalTop, verticalBottom) = selectReferenceFrames(
            category = garment.category,
            anchors = anchors,
            landmarks = bodyLandmarks,
            anatomy = bodyAnatomy
        )

        val gSpanX = ((primaryLeft.garment.x - primaryRight.garment.x) * bmpW).let { dx ->
            val dy = (primaryLeft.garment.y - primaryRight.garment.y) * bmpH
            hypot(dx, dy).coerceAtLeast(bmpW * 0.12f)
        }
        val bSpanX = ((primaryLeft.body.x - primaryRight.body.x) * bodyW).let { dx ->
            val dy = (primaryLeft.body.y - primaryRight.body.y) * bodyH
            hypot(dx, dy).coerceAtLeast(bodyW * 0.08f)
        }
        val layerEase = if (hasTopUnderneath && (garment.category == GarmentCategory.JACKETS || garment.category == GarmentCategory.COATS)) {
            1.05f
        } else 1.0f
        val baseScaleX = (bSpanX / gSpanX) * widthMultiplierFor(garment.category) * layerEase

        val gSpanY = max(
            bmpH * 0.15f,
            ((verticalBottom.garment.y - verticalTop.garment.y) * bmpH)
        )
        val bSpanY = max(
            bodyH * 0.08f,
            ((verticalBottom.body.y - verticalTop.body.y) * bodyH)
        )
        val baseScaleY = if (garment.category == GarmentCategory.SHOES || garment.category == GarmentCategory.ACCESSORIES) {
            baseScaleX
        } else {
            (bSpanY / gSpanY) * heightMultiplierFor(garment.category)
        }

        val gAngle = atan2(
            (primaryRight.garment.y - primaryLeft.garment.y) * bmpH,
            (primaryRight.garment.x - primaryLeft.garment.x) * bmpW
        )
        val bAngle = atan2(
            (primaryRight.body.y - primaryLeft.body.y) * bodyH,
            (primaryRight.body.x - primaryLeft.body.x) * bodyW
        )
        val autoRotationDeg = ((bAngle - gAngle) * 180.0 / PI).toFloat()
            .takeIf { it.isFinite() && it in -35f..35f } ?: 0f

        val pivotGarment = verticalTop.garment
        val pivotBody = verticalTop.body

        val finalScaleX = (baseScaleX * garment.transform.scaleX).coerceIn(0.15f, 4.5f)
        val finalScaleY = (baseScaleY * garment.transform.scaleY).coerceIn(0.15f, 4.5f)
        val finalRotation = autoRotationDeg + garment.transform.rotationDegrees

        val targetStageX = bodyRect.left + (pivotBody.x * bodyW) + (garment.transform.offsetX * bodyW)
        val targetStageY = bodyRect.top + (pivotBody.y * bodyH) + (garment.transform.offsetY * bodyH)

        val effectiveZ = computeEffectiveZOrder(garment, hasBottomLayerPresent)

        return FittedGarmentPose(
            itemId = garment.itemId,
            anchorXInBitmapPx = pivotGarment.x * bmpW,
            anchorYInBitmapPx = pivotGarment.y * bmpH,
            targetStageX = targetStageX,
            targetStageY = targetStageY,
            scaleX = finalScaleX,
            scaleY = finalScaleY,
            rotationDegrees = finalRotation,
            effectiveZOrder = effectiveZ,
            correspondences = correspondences,
            leftSleeveCorrespondences = leftSleeveCorrs,
            rightSleeveCorrespondences = rightSleeveCorrs
        )
    }

    private fun computeEffectiveZOrder(
        garment: GarmentRenderInput,
        hasBottomLayerPresent: Boolean
    ): Int {
        val base = garment.transform.zOrder
        val isTop = garment.metadata.layerClassification == LayerClassification.BASE_TOP ||
            garment.metadata.layerClassification == LayerClassification.MID_TOP
        return if (garment.transform.isTuckedIn && garment.metadata.isTuckable && isTop && hasBottomLayerPresent) {
            minOf(base, LayerClassification.BOTTOM.baseZOrder - 2)
        } else {
            base
        }
    }

    private data class AnchorPair(val garment: NormalizedPoint, val body: NormalizedPoint)
    private data class ReferenceFrame(
        val left: AnchorPair,
        val right: AnchorPair,
        val top: AnchorPair,
        val bottom: AnchorPair
    )

    private fun selectReferenceFrames(
        category: GarmentCategory,
        anchors: Map<GarmentAnchorType, NormalizedPoint>,
        landmarks: BodyLandmarks,
        anatomy: BodyAnatomyProfile
    ): ReferenceFrame {
        val neckB = landmarks.pointOrDefault(BodyLandmarkType.NECK_CENTER)
        val lShoulderB = landmarks.pointOrDefault(BodyLandmarkType.LEFT_SHOULDER)
        val rShoulderB = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_SHOULDER)
        val waistB = landmarks.pointOrDefault(BodyLandmarkType.WAIST_CENTER)
        val lHipB = landmarks.pointOrDefault(BodyLandmarkType.LEFT_HIP)
        val rHipB = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_HIP)
        val lKneeB = landmarks.pointOrDefault(BodyLandmarkType.LEFT_KNEE)
        val rKneeB = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_KNEE)
        val lAnkleB = landmarks.pointOrDefault(BodyLandmarkType.LEFT_ANKLE)
        val rAnkleB = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_ANKLE)

        val shoulderWidth = (rShoulderB.x - lShoulderB.x).coerceAtLeast(0.12f)
        val hipMidY = (lHipB.y + rHipB.y) / 2f
        val kneeMidY = (lKneeB.y + rKneeB.y) / 2f
        val ankleMidY = (lAnkleB.y + rAnkleB.y) / 2f

        return when (category) {
            GarmentCategory.T_SHIRTS,
            GarmentCategory.SHIRTS,
            GarmentCategory.SWEATERS,
            GarmentCategory.HOODIES -> {
                val gLeft = anchors[GarmentAnchorType.LEFT_SHOULDER] ?: NormalizedPoint(0.28f, 0.19f)
                val gRight = anchors[GarmentAnchorType.RIGHT_SHOULDER] ?: NormalizedPoint(0.72f, 0.19f)
                val gTop = anchors[GarmentAnchorType.NECK] ?: NormalizedPoint(0.50f, 0.14f)
                val gBottom = anchors[GarmentAnchorType.BOTTOM_HEM_CENTER] ?: NormalizedPoint(0.50f, 0.90f)
                val hemTargetY = ((waistB.y + hipMidY) * 0.52f).coerceIn(waistB.y, hipMidY + 0.04f)
                val neckAnchor = NormalizedPoint(
                    x = (anatomy.neckLeftX + anatomy.neckRightX) / 2f,
                    y = anatomy.neckBaseY.coerceIn(neckB.y - 0.02f, neckB.y + 0.03f)
                )
                ReferenceFrame(
                    left = AnchorPair(gLeft, lShoulderB),
                    right = AnchorPair(gRight, rShoulderB),
                    top = AnchorPair(gTop, neckAnchor),
                    bottom = AnchorPair(gBottom, NormalizedPoint(waistB.x, hemTargetY))
                )
            }

            GarmentCategory.JACKETS,
            GarmentCategory.COATS -> {
                val gLeft = anchors[GarmentAnchorType.LEFT_SHOULDER] ?: NormalizedPoint(0.27f, 0.18f)
                val gRight = anchors[GarmentAnchorType.RIGHT_SHOULDER] ?: NormalizedPoint(0.73f, 0.18f)
                val gTop = anchors[GarmentAnchorType.NECK] ?: NormalizedPoint(0.50f, 0.12f)
                val gBottom = anchors[GarmentAnchorType.BOTTOM_HEM_CENTER] ?: NormalizedPoint(0.50f, 0.92f)
                val hemTargetY = if (category == GarmentCategory.COATS) {
                    (hipMidY + kneeMidY) * 0.52f
                } else {
                    hipMidY + 0.04f
                }
                ReferenceFrame(
                    left = AnchorPair(gLeft, lShoulderB),
                    right = AnchorPair(gRight, rShoulderB),
                    top = AnchorPair(gTop, neckB),
                    bottom = AnchorPair(gBottom, NormalizedPoint(waistB.x, hemTargetY))
                )
            }

            GarmentCategory.TROUSERS,
            GarmentCategory.JEANS,
            GarmentCategory.SHORTS -> {
                val gLeft = anchors[GarmentAnchorType.LEFT_WAIST] ?: NormalizedPoint(0.28f, 0.08f)
                val gRight = anchors[GarmentAnchorType.RIGHT_WAIST] ?: NormalizedPoint(0.72f, 0.08f)
                val gTop = anchors[GarmentAnchorType.WAIST_CENTER] ?: NormalizedPoint(0.50f, 0.08f)
                val gBottom = anchors[GarmentAnchorType.LEFT_LEG_END] ?: NormalizedPoint(0.32f, 0.94f)
                val waistSlice = anatomy.sliceAtY(waistB.y)
                val bodyWaistL = NormalizedPoint(min(lHipB.x, waistSlice.leftX), waistB.y)
                val bodyWaistR = NormalizedPoint(max(rHipB.x, waistSlice.rightX), waistB.y)
                val targetEndY = if (category == GarmentCategory.SHORTS) kneeMidY - 0.04f else ankleMidY
                ReferenceFrame(
                    left = AnchorPair(gLeft, bodyWaistL),
                    right = AnchorPair(gRight, bodyWaistR),
                    top = AnchorPair(gTop, waistB),
                    bottom = AnchorPair(gBottom, NormalizedPoint(lAnkleB.x, targetEndY))
                )
            }

            GarmentCategory.SKIRTS -> {
                val gLeft = anchors[GarmentAnchorType.LEFT_WAIST] ?: NormalizedPoint(0.30f, 0.08f)
                val gRight = anchors[GarmentAnchorType.RIGHT_WAIST] ?: NormalizedPoint(0.70f, 0.08f)
                val gTop = anchors[GarmentAnchorType.WAIST_CENTER] ?: NormalizedPoint(0.50f, 0.08f)
                val gBottom = anchors[GarmentAnchorType.BOTTOM_HEM_LEFT] ?: NormalizedPoint(0.20f, 0.92f)
                val waistSlice = anatomy.sliceAtY(waistB.y)
                ReferenceFrame(
                    left = AnchorPair(gLeft, NormalizedPoint(waistSlice.leftX, waistB.y)),
                    right = AnchorPair(gRight, NormalizedPoint(waistSlice.rightX, waistB.y)),
                    top = AnchorPair(gTop, waistB),
                    bottom = AnchorPair(gBottom, NormalizedPoint(lKneeB.x, kneeMidY))
                )
            }

            GarmentCategory.DRESSES -> {
                val gLeft = anchors[GarmentAnchorType.LEFT_SHOULDER] ?: NormalizedPoint(0.31f, 0.14f)
                val gRight = anchors[GarmentAnchorType.RIGHT_SHOULDER] ?: NormalizedPoint(0.69f, 0.14f)
                val gTop = anchors[GarmentAnchorType.NECK] ?: NormalizedPoint(0.50f, 0.10f)
                val gBottom = anchors[GarmentAnchorType.BOTTOM_HEM_LEFT] ?: NormalizedPoint(0.24f, 0.93f)
                ReferenceFrame(
                    left = AnchorPair(gLeft, lShoulderB),
                    right = AnchorPair(gRight, rShoulderB),
                    top = AnchorPair(gTop, neckB),
                    bottom = AnchorPair(gBottom, NormalizedPoint(lKneeB.x, (kneeMidY + ankleMidY) * 0.45f))
                )
            }

            GarmentCategory.SHOES -> {
                val feetMid = NormalizedPoint((lAnkleB.x + rAnkleB.x) / 2f, ankleMidY + 0.025f)
                val gCenter = anchors[GarmentAnchorType.PRIMARY_CENTER] ?: NormalizedPoint(0.50f, 0.50f)
                val gLeft = anchors[GarmentAnchorType.LEFT_LEG_END] ?: NormalizedPoint(0.32f, 0.35f)
                val gRight = anchors[GarmentAnchorType.RIGHT_LEG_END] ?: NormalizedPoint(0.68f, 0.35f)
                ReferenceFrame(
                    left = AnchorPair(gLeft, lAnkleB),
                    right = AnchorPair(gRight, rAnkleB),
                    top = AnchorPair(gCenter, feetMid),
                    bottom = AnchorPair(NormalizedPoint(0.5f, 0.95f), NormalizedPoint(feetMid.x, (feetMid.y + 0.05f).coerceAtMost(0.99f)))
                )
            }

            GarmentCategory.ACCESSORIES -> {
                val chestB = landmarks.pointOrDefault(BodyLandmarkType.CHEST_CENTER)
                val gCenter = anchors[GarmentAnchorType.PRIMARY_CENTER] ?: NormalizedPoint(0.50f, 0.50f)
                ReferenceFrame(
                    left = AnchorPair(NormalizedPoint(0.25f, 0.50f), NormalizedPoint(chestB.x - shoulderWidth * 0.28f, chestB.y)),
                    right = AnchorPair(NormalizedPoint(0.75f, 0.50f), NormalizedPoint(chestB.x + shoulderWidth * 0.28f, chestB.y)),
                    top = AnchorPair(gCenter, chestB),
                    bottom = AnchorPair(NormalizedPoint(0.50f, 0.90f), NormalizedPoint(chestB.x, (chestB.y + 0.08f).coerceAtMost(0.99f)))
                )
            }
        }
    }

    private fun buildContourCorrespondences(
        garment: GarmentRenderInput,
        anchors: Map<GarmentAnchorType, NormalizedPoint>,
        landmarks: BodyLandmarks,
        anatomy: BodyAnatomyProfile,
        hasTopUnderneath: Boolean
    ): List<AnchorCorrespondence> {
        val list = mutableListOf<AnchorCorrespondence>()
        val category = garment.category
        val layout = garment.metadata.partLayout

        val neckB = landmarks.pointOrDefault(BodyLandmarkType.NECK_CENTER)
        val lShoulderB = landmarks.pointOrDefault(BodyLandmarkType.LEFT_SHOULDER)
        val rShoulderB = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_SHOULDER)
        val chestB = landmarks.pointOrDefault(BodyLandmarkType.CHEST_CENTER)
        val waistB = landmarks.pointOrDefault(BodyLandmarkType.WAIST_CENTER)
        val lHipB = landmarks.pointOrDefault(BodyLandmarkType.LEFT_HIP)
        val rHipB = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_HIP)
        val crotchB = landmarks.pointOrDefault(BodyLandmarkType.CROTCH_CENTER)
        val lKneeB = landmarks.pointOrDefault(BodyLandmarkType.LEFT_KNEE)
        val rKneeB = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_KNEE)
        val lAnkleB = landmarks.pointOrDefault(BodyLandmarkType.LEFT_ANKLE)
        val rAnkleB = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_ANKLE)

        val easeOffset = when {
            category == GarmentCategory.JACKETS || category == GarmentCategory.COATS ->
                if (hasTopUnderneath) 0.022f else 0.015f
            category == GarmentCategory.HOODIES || category == GarmentCategory.SWEATERS -> 0.012f
            else -> 0.006f
        }

        when (category) {
            GarmentCategory.T_SHIRTS,
            GarmentCategory.SHIRTS,
            GarmentCategory.SWEATERS,
            GarmentCategory.HOODIES,
            GarmentCategory.JACKETS,
            GarmentCategory.COATS -> {
                val gNeck = anchors[GarmentAnchorType.NECK] ?: NormalizedPoint(0.50f, 0.14f)
                val gCollarL = anchors[GarmentAnchorType.COLLAR_LEFT_PEAK]
                    ?: NormalizedPoint(gNeck.x - layout.collarOpeningHalfWidth, gNeck.y - 0.02f)
                val gCollarR = anchors[GarmentAnchorType.COLLAR_RIGHT_PEAK]
                    ?: NormalizedPoint(gNeck.x + layout.collarOpeningHalfWidth, gNeck.y - 0.02f)

                val bodyNeckMidX = (anatomy.neckLeftX + anatomy.neckRightX) / 2f
                list += AnchorCorrespondence(
                    GarmentAnchorType.NECK,
                    gNeck,
                    NormalizedPoint(bodyNeckMidX, anatomy.neckBaseY),
                    BodyLandmarkType.NECK_CENTER,
                    AnchorRegion.COLLAR
                )
                list += AnchorCorrespondence(
                    GarmentAnchorType.COLLAR_LEFT_PEAK,
                    gCollarL,
                    NormalizedPoint(anatomy.neckLeftX - 0.008f, anatomy.neckBaseY - 0.018f),
                    region = AnchorRegion.COLLAR
                )
                list += AnchorCorrespondence(
                    GarmentAnchorType.COLLAR_RIGHT_PEAK,
                    gCollarR,
                    NormalizedPoint(anatomy.neckRightX + 0.008f, anatomy.neckBaseY - 0.018f),
                    region = AnchorRegion.COLLAR
                )

                val gLeftSh = anchors[GarmentAnchorType.LEFT_SHOULDER] ?: NormalizedPoint(0.28f, 0.19f)
                val gRightSh = anchors[GarmentAnchorType.RIGHT_SHOULDER] ?: NormalizedPoint(0.72f, 0.19f)
                list += AnchorCorrespondence(
                    GarmentAnchorType.LEFT_SHOULDER,
                    gLeftSh,
                    NormalizedPoint(anatomy.leftShoulderOuter.x - easeOffset * 0.5f, lShoulderB.y),
                    BodyLandmarkType.LEFT_SHOULDER
                )
                list += AnchorCorrespondence(
                    GarmentAnchorType.RIGHT_SHOULDER,
                    gRightSh,
                    NormalizedPoint(anatomy.rightShoulderOuter.x + easeOffset * 0.5f, rShoulderB.y),
                    BodyLandmarkType.RIGHT_SHOULDER
                )

                val gArmpitL = anchors[GarmentAnchorType.LEFT_ARMPIT]
                    ?: NormalizedPoint(layout.armholeSplitLeftX, layout.armholeBottomY)
                val gArmpitR = anchors[GarmentAnchorType.RIGHT_ARMPIT]
                    ?: NormalizedPoint(layout.armholeSplitRightX, layout.armholeBottomY)
                list += AnchorCorrespondence(
                    GarmentAnchorType.LEFT_ARMPIT,
                    gArmpitL,
                    NormalizedPoint(anatomy.leftArmpit.x - easeOffset, anatomy.leftArmpit.y)
                )
                list += AnchorCorrespondence(
                    GarmentAnchorType.RIGHT_ARMPIT,
                    gArmpitR,
                    NormalizedPoint(anatomy.rightArmpit.x + easeOffset, anatomy.rightArmpit.y)
                )

                // Mid-torso chest and waist contour slices
                val chestSlice = anatomy.sliceAtY(chestB.y)
                val waistSlice = anatomy.sliceAtY(waistB.y)
                val gWaistL = anchors[GarmentAnchorType.LEFT_WAIST] ?: NormalizedPoint(0.29f, 0.72f)
                val gWaistR = anchors[GarmentAnchorType.RIGHT_WAIST] ?: NormalizedPoint(0.71f, 0.72f)
                val gChestL = NormalizedPoint(
                    (gArmpitL.x + gWaistL.x) / 2f,
                    (gArmpitL.y + gWaistL.y) / 2f
                )
                val gChestR = NormalizedPoint(
                    (gArmpitR.x + gWaistR.x) / 2f,
                    (gArmpitR.y + gWaistR.y) / 2f
                )
                list += AnchorCorrespondence(
                    GarmentAnchorType.PRIMARY_CENTER,
                    NormalizedPoint(gNeck.x, (gArmpitL.y + gWaistL.y) / 2f),
                    NormalizedPoint(chestSlice.centerX, chestB.y),
                    BodyLandmarkType.CHEST_CENTER
                )
                list += AnchorCorrespondence(
                    GarmentAnchorType.LEFT_HIP,
                    gChestL,
                    NormalizedPoint(chestSlice.leftX - easeOffset, chestB.y)
                )
                list += AnchorCorrespondence(
                    GarmentAnchorType.RIGHT_HIP,
                    gChestR,
                    NormalizedPoint(chestSlice.rightX + easeOffset, chestB.y)
                )
                list += AnchorCorrespondence(
                    GarmentAnchorType.LEFT_WAIST,
                    gWaistL,
                    NormalizedPoint(waistSlice.leftX - easeOffset, waistB.y)
                )
                list += AnchorCorrespondence(
                    GarmentAnchorType.RIGHT_WAIST,
                    gWaistR,
                    NormalizedPoint(waistSlice.rightX + easeOffset, waistB.y)
                )

                val gHem = anchors[GarmentAnchorType.BOTTOM_HEM_CENTER] ?: NormalizedPoint(0.50f, 0.90f)
                val hemTargetY = when (category) {
                    GarmentCategory.COATS -> (lHipB.y + lKneeB.y) * 0.52f
                    GarmentCategory.JACKETS -> ((lHipB.y + rHipB.y) * 0.5f) + 0.04f
                    else -> ((waistB.y + (lHipB.y + rHipB.y) * 0.5f) * 0.52f)
                }
                val hemSlice = anatomy.sliceAtY(hemTargetY)
                list += AnchorCorrespondence(
                    GarmentAnchorType.BOTTOM_HEM_CENTER,
                    gHem,
                    NormalizedPoint(hemSlice.centerX, hemTargetY)
                )
                list += AnchorCorrespondence(
                    GarmentAnchorType.BOTTOM_HEM_LEFT,
                    NormalizedPoint(gWaistL.x, gHem.y),
                    NormalizedPoint(hemSlice.leftX - easeOffset, hemTargetY)
                )
                list += AnchorCorrespondence(
                    GarmentAnchorType.BOTTOM_HEM_RIGHT,
                    NormalizedPoint(gWaistR.x, gHem.y),
                    NormalizedPoint(hemSlice.rightX + easeOffset, hemTargetY)
                )

                // If sleeve segmentation is disabled, include sleeve endpoints inside main TPS too
                if (!garment.transform.enableSleeveSegmentation) {
                    val targetWristL = if (category == GarmentCategory.T_SHIRTS) {
                        landmarks.pointOrDefault(BodyLandmarkType.LEFT_ELBOW)
                    } else landmarks.pointOrDefault(BodyLandmarkType.LEFT_WRIST)
                    val targetWristR = if (category == GarmentCategory.T_SHIRTS) {
                        landmarks.pointOrDefault(BodyLandmarkType.RIGHT_ELBOW)
                    } else landmarks.pointOrDefault(BodyLandmarkType.RIGHT_WRIST)
                    anchors[GarmentAnchorType.LEFT_SLEEVE_END]?.let {
                        list += AnchorCorrespondence(GarmentAnchorType.LEFT_SLEEVE_END, it, targetWristL, region = AnchorRegion.LEFT_SLEEVE)
                    }
                    anchors[GarmentAnchorType.RIGHT_SLEEVE_END]?.let {
                        list += AnchorCorrespondence(GarmentAnchorType.RIGHT_SLEEVE_END, it, targetWristR, region = AnchorRegion.RIGHT_SLEEVE)
                    }
                }
            }

            GarmentCategory.TROUSERS,
            GarmentCategory.JEANS,
            GarmentCategory.SHORTS -> {
                val waistSlice = anatomy.sliceAtY(waistB.y)
                val hipY = (lHipB.y + rHipB.y) / 2f
                val hipSlice = anatomy.sliceAtY(hipY)
                val gWaistC = anchors[GarmentAnchorType.WAIST_CENTER] ?: NormalizedPoint(0.50f, 0.08f)
                val gWaistL = anchors[GarmentAnchorType.LEFT_WAIST] ?: NormalizedPoint(0.28f, 0.08f)
                val gWaistR = anchors[GarmentAnchorType.RIGHT_WAIST] ?: NormalizedPoint(0.72f, 0.08f)
                val gCrotch = anchors[GarmentAnchorType.CROTCH] ?: NormalizedPoint(0.50f, 0.32f)
                val gLegL = anchors[GarmentAnchorType.LEFT_LEG_END] ?: NormalizedPoint(0.32f, 0.94f)
                val gLegR = anchors[GarmentAnchorType.RIGHT_LEG_END] ?: NormalizedPoint(0.68f, 0.94f)

                list += AnchorCorrespondence(GarmentAnchorType.WAIST_CENTER, gWaistC, waistB, BodyLandmarkType.WAIST_CENTER, AnchorRegion.LOWER)
                list += AnchorCorrespondence(GarmentAnchorType.LEFT_WAIST, gWaistL, NormalizedPoint(waistSlice.leftX - 0.01f, waistB.y), region = AnchorRegion.LOWER)
                list += AnchorCorrespondence(GarmentAnchorType.RIGHT_WAIST, gWaistR, NormalizedPoint(waistSlice.rightX + 0.01f, waistB.y), region = AnchorRegion.LOWER)
                list += AnchorCorrespondence(GarmentAnchorType.LEFT_HIP, NormalizedPoint(gWaistL.x, (gWaistL.y + gCrotch.y) * 0.7f), NormalizedPoint(hipSlice.leftX - 0.015f, hipY), region = AnchorRegion.LOWER)
                list += AnchorCorrespondence(GarmentAnchorType.RIGHT_HIP, NormalizedPoint(gWaistR.x, (gWaistR.y + gCrotch.y) * 0.7f), NormalizedPoint(hipSlice.rightX + 0.015f, hipY), region = AnchorRegion.LOWER)
                list += AnchorCorrespondence(GarmentAnchorType.CROTCH, gCrotch, crotchB, BodyLandmarkType.CROTCH_CENTER, AnchorRegion.LOWER)

                val endL = if (category == GarmentCategory.SHORTS) lKneeB else lAnkleB
                val endR = if (category == GarmentCategory.SHORTS) rKneeB else rAnkleB
                list += AnchorCorrespondence(GarmentAnchorType.LEFT_LEG_END, gLegL, endL, region = AnchorRegion.LOWER)
                list += AnchorCorrespondence(GarmentAnchorType.RIGHT_LEG_END, gLegR, endR, region = AnchorRegion.LOWER)
            }

            GarmentCategory.SKIRTS -> {
                val waistSlice = anatomy.sliceAtY(waistB.y)
                val hipSlice = anatomy.sliceAtY((lHipB.y + rHipB.y) / 2f)
                anchors[GarmentAnchorType.WAIST_CENTER]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.WAIST_CENTER, it, waistB, BodyLandmarkType.WAIST_CENTER, AnchorRegion.LOWER)
                }
                anchors[GarmentAnchorType.LEFT_WAIST]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.LEFT_WAIST, it, NormalizedPoint(waistSlice.leftX - 0.01f, waistB.y), region = AnchorRegion.LOWER)
                }
                anchors[GarmentAnchorType.RIGHT_WAIST]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.RIGHT_WAIST, it, NormalizedPoint(waistSlice.rightX + 0.01f, waistB.y), region = AnchorRegion.LOWER)
                }
                anchors[GarmentAnchorType.LEFT_HIP]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.LEFT_HIP, it, NormalizedPoint(hipSlice.leftX - 0.02f, lHipB.y), region = AnchorRegion.LOWER)
                }
                anchors[GarmentAnchorType.RIGHT_HIP]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.RIGHT_HIP, it, NormalizedPoint(hipSlice.rightX + 0.02f, rHipB.y), region = AnchorRegion.LOWER)
                }
                anchors[GarmentAnchorType.BOTTOM_HEM_LEFT]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.BOTTOM_HEM_LEFT, it, NormalizedPoint(lKneeB.x - 0.05f, lKneeB.y), region = AnchorRegion.LOWER)
                }
                anchors[GarmentAnchorType.BOTTOM_HEM_RIGHT]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.BOTTOM_HEM_RIGHT, it, NormalizedPoint(rKneeB.x + 0.05f, rKneeB.y), region = AnchorRegion.LOWER)
                }
            }

            GarmentCategory.DRESSES -> {
                val chestSlice = anatomy.sliceAtY(chestB.y)
                val waistSlice = anatomy.sliceAtY(waistB.y)
                val hipSlice = anatomy.sliceAtY((lHipB.y + rHipB.y) / 2f)
                anchors[GarmentAnchorType.NECK]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.NECK, it, neckB, BodyLandmarkType.NECK_CENTER, AnchorRegion.COLLAR)
                }
                anchors[GarmentAnchorType.LEFT_SHOULDER]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.LEFT_SHOULDER, it, anatomy.leftShoulderOuter, BodyLandmarkType.LEFT_SHOULDER)
                }
                anchors[GarmentAnchorType.RIGHT_SHOULDER]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.RIGHT_SHOULDER, it, anatomy.rightShoulderOuter, BodyLandmarkType.RIGHT_SHOULDER)
                }
                anchors[GarmentAnchorType.LEFT_WAIST]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.LEFT_WAIST, it, NormalizedPoint(waistSlice.leftX - 0.01f, waistB.y))
                }
                anchors[GarmentAnchorType.RIGHT_WAIST]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.RIGHT_WAIST, it, NormalizedPoint(waistSlice.rightX + 0.01f, waistB.y))
                }
                anchors[GarmentAnchorType.LEFT_HIP]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.LEFT_HIP, it, NormalizedPoint(hipSlice.leftX - 0.02f, lHipB.y))
                }
                anchors[GarmentAnchorType.RIGHT_HIP]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.RIGHT_HIP, it, NormalizedPoint(hipSlice.rightX + 0.02f, rHipB.y))
                }
                anchors[GarmentAnchorType.BOTTOM_HEM_LEFT]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.BOTTOM_HEM_LEFT, it, NormalizedPoint(lKneeB.x - 0.06f, (lKneeB.y + lAnkleB.y) * 0.45f))
                }
                anchors[GarmentAnchorType.BOTTOM_HEM_RIGHT]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.BOTTOM_HEM_RIGHT, it, NormalizedPoint(rKneeB.x + 0.06f, (rKneeB.y + rAnkleB.y) * 0.45f))
                }
                list += AnchorCorrespondence(
                    GarmentAnchorType.PRIMARY_CENTER,
                    NormalizedPoint(0.50f, 0.28f),
                    NormalizedPoint(chestSlice.centerX, chestB.y)
                )
            }

            GarmentCategory.SHOES -> {
                anchors[GarmentAnchorType.LEFT_LEG_END]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.LEFT_LEG_END, it, lAnkleB, BodyLandmarkType.LEFT_ANKLE, AnchorRegion.LOWER)
                }
                anchors[GarmentAnchorType.RIGHT_LEG_END]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.RIGHT_LEG_END, it, rAnkleB, BodyLandmarkType.RIGHT_ANKLE, AnchorRegion.LOWER)
                }
            }

            GarmentCategory.ACCESSORIES -> {
                anchors[GarmentAnchorType.PRIMARY_CENTER]?.let {
                    list += AnchorCorrespondence(GarmentAnchorType.PRIMARY_CENTER, it, chestB, BodyLandmarkType.CHEST_CENTER)
                }
            }
        }
        return list
    }

    private fun buildSleeveCorrespondences(
        garment: GarmentRenderInput,
        anchors: Map<GarmentAnchorType, NormalizedPoint>,
        landmarks: BodyLandmarks,
        anatomy: BodyAnatomyProfile,
        hasTopUnderneath: Boolean
    ): Pair<List<AnchorCorrespondence>, List<AnchorCorrespondence>> {
        val cat = garment.category
        if (cat != GarmentCategory.T_SHIRTS &&
            cat != GarmentCategory.SHIRTS &&
            cat != GarmentCategory.SWEATERS &&
            cat != GarmentCategory.HOODIES &&
            cat != GarmentCategory.JACKETS &&
            cat != GarmentCategory.COATS
        ) {
            return emptyList<AnchorCorrespondence>() to emptyList()
        }

        val layout = garment.metadata.partLayout
        val gShL = anchors[GarmentAnchorType.LEFT_SHOULDER] ?: NormalizedPoint(0.28f, 0.19f)
        val gShR = anchors[GarmentAnchorType.RIGHT_SHOULDER] ?: NormalizedPoint(0.72f, 0.19f)
        val gPitL = anchors[GarmentAnchorType.LEFT_ARMPIT] ?: NormalizedPoint(layout.armholeSplitLeftX, layout.armholeBottomY)
        val gPitR = anchors[GarmentAnchorType.RIGHT_ARMPIT] ?: NormalizedPoint(layout.armholeSplitRightX, layout.armholeBottomY)
        val gEndL = anchors[GarmentAnchorType.LEFT_SLEEVE_END] ?: NormalizedPoint(0.11f, 0.55f)
        val gEndR = anchors[GarmentAnchorType.RIGHT_SLEEVE_END] ?: NormalizedPoint(0.89f, 0.55f)

        val lShB = landmarks.pointOrDefault(BodyLandmarkType.LEFT_SHOULDER)
        val rShB = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_SHOULDER)
        val lElbowB = landmarks.pointOrDefault(BodyLandmarkType.LEFT_ELBOW)
        val rElbowB = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_ELBOW)
        val lWristB = landmarks.pointOrDefault(BodyLandmarkType.LEFT_WRIST)
        val rWristB = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_WRIST)

        val isShortSleeve = cat == GarmentCategory.T_SHIRTS || (gEndL.y - gShL.y) < 0.34f
        val armEase = if (hasTopUnderneath && (cat == GarmentCategory.JACKETS || cat == GarmentCategory.COATS)) 0.012f else 0.004f
        val cuffOffset = (anatomy.armThicknessRatio * 0.55f) + armEase

        val bEndL = if (isShortSleeve) {
            NormalizedPoint((lShB.x + lElbowB.x) * 0.5f, (lShB.y + lElbowB.y) * 0.52f)
        } else {
            NormalizedPoint(
                x = lElbowB.x * 0.12f + lWristB.x * 0.88f,
                y = lElbowB.y * 0.12f + lWristB.y * 0.88f
            )
        }
        val bEndR = if (isShortSleeve) {
            NormalizedPoint((rShB.x + rElbowB.x) * 0.5f, (rShB.y + rElbowB.y) * 0.52f)
        } else {
            NormalizedPoint(
                x = rElbowB.x * 0.12f + rWristB.x * 0.88f,
                y = rElbowB.y * 0.12f + rWristB.y * 0.88f
            )
        }

        val gMidL = NormalizedPoint((gShL.x + gEndL.x) * 0.5f, (gShL.y + gEndL.y) * 0.5f)
        val gMidR = NormalizedPoint((gShR.x + gEndR.x) * 0.5f, (gShR.y + gEndR.y) * 0.5f)
        val bMidL = if (isShortSleeve) {
            NormalizedPoint(anatomy.leftShoulderOuter.x * 0.6f + bEndL.x * 0.4f, anatomy.leftShoulderOuter.y * 0.6f + bEndL.y * 0.4f)
        } else lElbowB
        val bMidR = if (isShortSleeve) {
            NormalizedPoint(anatomy.rightShoulderOuter.x * 0.6f + bEndR.x * 0.4f, anatomy.rightShoulderOuter.y * 0.6f + bEndR.y * 0.4f)
        } else rElbowB

        val leftList = listOf(
            AnchorCorrespondence(GarmentAnchorType.LEFT_SHOULDER, gShL, NormalizedPoint(anatomy.leftShoulderOuter.x - armEase, lShB.y), region = AnchorRegion.LEFT_SLEEVE),
            AnchorCorrespondence(GarmentAnchorType.LEFT_ARMPIT, gPitL, anatomy.leftArmpit, region = AnchorRegion.LEFT_SLEEVE),
            AnchorCorrespondence(GarmentAnchorType.PRIMARY_CENTER, gMidL, bMidL, region = AnchorRegion.LEFT_SLEEVE),
            AnchorCorrespondence(GarmentAnchorType.LEFT_SLEEVE_END, gEndL, bEndL, region = AnchorRegion.LEFT_SLEEVE),
            AnchorCorrespondence(GarmentAnchorType.LEFT_CUFF, NormalizedPoint((gEndL.x - 0.03f).coerceAtLeast(0.01f), gEndL.y), NormalizedPoint(bEndL.x - cuffOffset, bEndL.y), region = AnchorRegion.LEFT_SLEEVE),
            AnchorCorrespondence(GarmentAnchorType.LEFT_CUFF, NormalizedPoint((gEndL.x + 0.04f).coerceAtMost(gPitL.x), gEndL.y), NormalizedPoint(bEndL.x + cuffOffset, bEndL.y), region = AnchorRegion.LEFT_SLEEVE)
        )

        val rightList = listOf(
            AnchorCorrespondence(GarmentAnchorType.RIGHT_SHOULDER, gShR, NormalizedPoint(anatomy.rightShoulderOuter.x + armEase, rShB.y), region = AnchorRegion.RIGHT_SLEEVE),
            AnchorCorrespondence(GarmentAnchorType.RIGHT_ARMPIT, gPitR, anatomy.rightArmpit, region = AnchorRegion.RIGHT_SLEEVE),
            AnchorCorrespondence(GarmentAnchorType.PRIMARY_CENTER, gMidR, bMidR, region = AnchorRegion.RIGHT_SLEEVE),
            AnchorCorrespondence(GarmentAnchorType.RIGHT_SLEEVE_END, gEndR, bEndR, region = AnchorRegion.RIGHT_SLEEVE),
            AnchorCorrespondence(GarmentAnchorType.RIGHT_CUFF, NormalizedPoint((gEndR.x + 0.03f).coerceAtMost(0.99f), gEndR.y), NormalizedPoint(bEndR.x + cuffOffset, bEndR.y), region = AnchorRegion.RIGHT_SLEEVE),
            AnchorCorrespondence(GarmentAnchorType.RIGHT_CUFF, NormalizedPoint((gEndR.x - 0.04f).coerceAtLeast(gPitR.x), gEndR.y), NormalizedPoint(bEndR.x - cuffOffset, bEndR.y), region = AnchorRegion.RIGHT_SLEEVE)
        )

        return leftList to rightList
    }

    private fun widthMultiplierFor(category: GarmentCategory): Float = when (category) {
        GarmentCategory.JACKETS, GarmentCategory.COATS -> 1.10f
        GarmentCategory.HOODIES, GarmentCategory.SWEATERS -> 1.06f
        GarmentCategory.T_SHIRTS, GarmentCategory.SHIRTS -> 1.02f
        GarmentCategory.TROUSERS, GarmentCategory.JEANS, GarmentCategory.SHORTS -> 1.06f
        GarmentCategory.SKIRTS, GarmentCategory.DRESSES -> 1.04f
        GarmentCategory.SHOES -> 1.28f
        GarmentCategory.ACCESSORIES -> 0.90f
    }

    private fun heightMultiplierFor(category: GarmentCategory): Float = when (category) {
        GarmentCategory.JACKETS, GarmentCategory.COATS -> 1.04f
        else -> 1.0f
    }
}
