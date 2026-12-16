package com.vestra.dressing.engine

import android.graphics.Bitmap
import android.graphics.RectF
import com.vestra.core.model.BodyAnatomyProfile
import com.vestra.core.model.BodyLandmarkType
import com.vestra.core.model.BodyLandmarks
import com.vestra.core.model.BodyMeasurements
import com.vestra.core.model.GarmentAnchorType
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GarmentMetadata
import com.vestra.core.model.GarmentTransform
import com.vestra.core.model.NormalizedPoint
import kotlin.math.min

/**
 * Defines the pixel viewport on Canvas and maps normalized [0..1] body coordinates
 * uniformly (`fitCenter`) onto the stage while preserving the body image aspect ratio.
 */
data class StageViewport(
    val widthPx: Int,
    val heightPx: Int,
    val paddingFraction: Float = 0.04f
) {
    fun computeBodyRect(bodyWidth: Int, bodyHeight: Int): RectF {
        if (widthPx <= 0 || heightPx <= 0 || bodyWidth <= 0 || bodyHeight <= 0) {
            return RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat())
        }
        val padX = widthPx * paddingFraction
        val padY = heightPx * paddingFraction
        val availW = (widthPx - padX * 2f).coerceAtLeast(1f)
        val availH = (heightPx - padY * 2f).coerceAtLeast(1f)
        val scale = min(availW / bodyWidth.toFloat(), availH / bodyHeight.toFloat())
        val dstW = bodyWidth * scale
        val dstH = bodyHeight * scale
        val left = (widthPx - dstW) / 2f
        val top = (heightPx - dstH) / 2f
        return RectF(left, top, left + dstW, top + dstH)
    }
}

data class BodyRenderInput(
    val bitmap: Bitmap,
    val landmarks: BodyLandmarks,
    val measurements: BodyMeasurements? = null,
    val anatomyProfile: BodyAnatomyProfile = BodyAnatomyProfile()
)

data class GarmentRenderInput(
    val itemId: String,
    val category: GarmentCategory,
    val bitmap: Bitmap,
    val metadata: GarmentMetadata,
    val transform: GarmentTransform
)

enum class AnchorRegion {
    TORSO,
    COLLAR,
    LEFT_SLEEVE,
    RIGHT_SLEEVE,
    LOWER
}

data class AnchorCorrespondence(
    val garmentAnchor: GarmentAnchorType,
    val garmentNormalized: NormalizedPoint,
    val targetBodyPoint: NormalizedPoint,
    val targetBodyLandmark: BodyLandmarkType? = null,
    val region: AnchorRegion = AnchorRegion.TORSO
)

data class FittedGarmentPose(
    val itemId: String,
    val anchorXInBitmapPx: Float,
    val anchorYInBitmapPx: Float,
    val targetStageX: Float,
    val targetStageY: Float,
    val scaleX: Float,
    val scaleY: Float,
    val rotationDegrees: Float,
    val effectiveZOrder: Int,
    val correspondences: List<AnchorCorrespondence>,
    val leftSleeveCorrespondences: List<AnchorCorrespondence> = emptyList(),
    val rightSleeveCorrespondences: List<AnchorCorrespondence> = emptyList()
)

data class RenderOptions(
    val enableMeshDeformation: Boolean = true,
    val enableOcclusionMasks: Boolean = true,
    val enablePartSegmentation: Boolean = true,
    val enableCylindricalShading: Boolean = true,
    val showDebugLandmarks: Boolean = false,
    val showBeforeRawBodyOnly: Boolean = false,
    val selectedItemId: String? = null
)

data class RenderCompositionResult(
    val success: Boolean,
    val renderedLayers: Int,
    val errorMessage: String? = null
)

enum class DressingLayerKind {
    BODY_BASE,
    GARMENT
}

data class LayeredRenderSlot(
    val kind: DressingLayerKind,
    val zOrder: Int,
    val garment: GarmentRenderInput? = null,
    val pose: FittedGarmentPose? = null
)
