package com.vestra.dressing.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import com.vestra.core.model.BodyLandmarkType
import com.vestra.core.model.BodyLandmarks
import com.vestra.core.model.FrontOpeningType
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.LayerClassification

/**
 * Applies layer-aware clipping, open-front jacket parting, opaque-border feathering,
 * and subtle cylindrical 3D contour shading masked strictly to the garment alpha channel.
 */
class OcclusionMasker {
    private val dstOutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }
    private val edgeFeatherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val shadingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    }

    fun renderWithMasks(
        canvas: Canvas,
        stageWidth: Float,
        stageHeight: Float,
        garment: GarmentRenderInput,
        bodyLandmarks: BodyLandmarks,
        bodyRect: RectF,
        hasBottomLayer: Boolean,
        hasTopUnderneath: Boolean = false,
        applyShading: Boolean = true,
        drawContent: (Canvas) -> Unit
    ) {
        val isTop = garment.metadata.layerClassification == LayerClassification.BASE_TOP ||
            garment.metadata.layerClassification == LayerClassification.MID_TOP
        val needsTuckClip = garment.transform.isTuckedIn && garment.metadata.isTuckable && isTop && hasBottomLayer
        val needsSoftBorder = !garment.metadata.hasTransparentBackground
        val openRatio = garment.transform.frontOpeningOverrideRatio ?: garment.metadata.frontOpening.openingWidthRatio
        val needsOpenFrontSplit = (garment.category == GarmentCategory.JACKETS || garment.category == GarmentCategory.COATS) &&
            garment.metadata.frontOpening.type == FrontOpeningType.OPEN_FRONT &&
            hasTopUnderneath &&
            openRatio > 0.02f
        val shadingAlpha = if (applyShading) (garment.transform.shadingIntensity.coerceIn(0f, 1f) * 65f).toInt() else 0

        if (!needsTuckClip && !needsSoftBorder && !needsOpenFrontSplit && shadingAlpha <= 2) {
            drawContent(canvas)
            return
        }

        val saveCount = canvas.saveLayer(0f, 0f, stageWidth, stageHeight, null)
        try {
            drawContent(canvas)

            // Subtle 3D cylindrical wrap shading strictly onto garment pixels (SRC_ATOP)
            if (shadingAlpha > 2) {
                shadingPaint.shader = LinearGradient(
                    bodyRect.left + bodyRect.width() * 0.20f,
                    0f,
                    bodyRect.right - bodyRect.width() * 0.20f,
                    0f,
                    intArrayOf(
                        Color.argb(shadingAlpha, 18, 14, 12),
                        Color.argb(0, 0, 0, 0),
                        Color.argb(0, 0, 0, 0),
                        Color.argb(shadingAlpha, 18, 14, 12)
                    ),
                    floatArrayOf(0f, 0.24f, 0.76f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, stageWidth, stageHeight, shadingPaint)
                shadingPaint.shader = null
            }

            // Open-front jacket / coat reveal so underlying shirt collar & placket stay visible
            if (needsOpenFrontSplit) {
                val centerX = bodyRect.left +
                    bodyLandmarks.pointOrDefault(BodyLandmarkType.CHEST_CENTER).x * bodyRect.width() +
                    garment.transform.offsetX * bodyRect.width()
                val neckY = bodyRect.top +
                    bodyLandmarks.pointOrDefault(BodyLandmarkType.NECK_CENTER).y * bodyRect.height()
                val halfOpenPx = (bodyRect.width() * openRatio * 0.42f).coerceAtLeast(4f)
                dstOutPaint.shader = LinearGradient(
                    centerX - halfOpenPx * 1.4f,
                    0f,
                    centerX + halfOpenPx * 1.4f,
                    0f,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.BLACK,
                        Color.BLACK,
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.22f, 0.78f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(
                    centerX - halfOpenPx * 1.4f,
                    neckY,
                    centerX + halfOpenPx * 1.4f,
                    bodyRect.bottom,
                    dstOutPaint
                )
                dstOutPaint.shader = null
            }

            if (needsTuckClip) {
                val waistY = bodyRect.top +
                    bodyLandmarks.pointOrDefault(BodyLandmarkType.WAIST_CENTER).y * bodyRect.height()
                val clipStartY = (waistY - bodyRect.height() * 0.01f).coerceAtLeast(0f)
                val fadeHeight = (bodyRect.height() * 0.025f).coerceAtLeast(4f)
                dstOutPaint.shader = LinearGradient(
                    0f,
                    clipStartY,
                    0f,
                    clipStartY + fadeHeight,
                    intArrayOf(Color.TRANSPARENT, Color.BLACK),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, clipStartY, stageWidth, stageHeight, dstOutPaint)
                dstOutPaint.shader = null
            }

            if (needsSoftBorder) {
                val padX = bodyRect.width() * 0.04f
                val padY = bodyRect.height() * 0.02f
                edgeFeatherPaint.shader = LinearGradient(
                    bodyRect.left,
                    0f,
                    bodyRect.right,
                    0f,
                    intArrayOf(
                        Color.argb(60, 0, 0, 0),
                        Color.BLACK,
                        Color.BLACK,
                        Color.argb(60, 0, 0, 0)
                    ),
                    floatArrayOf(0f, 0.08f, 0.92f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(
                    bodyRect.left - padX,
                    bodyRect.top - padY,
                    bodyRect.right + padX,
                    bodyRect.bottom + padY,
                    edgeFeatherPaint
                )
                edgeFeatherPaint.shader = null
            }
        } finally {
            canvas.restoreToCount(saveCount)
        }
    }
}
