package com.vestra.dressing.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import com.vestra.core.model.BodyAnatomyProfile
import com.vestra.core.model.BodyLandmarkType
import com.vestra.core.model.BodyLandmarks

/**
 * Renders the digital body model into the computed stage rectangle and optional landmark overlay.
 */
class BodyRenderer {
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val guideStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 166, 124, 82)
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    private val guideFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 255, 255, 255)
        style = Paint.Style.FILL
    }
    private val guideCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 166, 124, 82)
        style = Paint.Style.FILL
    }

    fun render(
        canvas: Canvas,
        body: BodyRenderInput,
        bodyRect: RectF,
        showLandmarks: Boolean
    ) {
        if (body.bitmap.isRecycled) return
        canvas.drawBitmap(body.bitmap, null, bodyRect, bitmapPaint)

        if (showLandmarks) {
            drawLandmarkGuides(canvas, body.landmarks, body.anatomyProfile, bodyRect)
        }
    }

    private fun drawLandmarkGuides(
        canvas: Canvas,
        landmarks: BodyLandmarks,
        anatomy: BodyAnatomyProfile,
        bodyRect: RectF
    ) {
        // Draw torso contour profile slices
        val contourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(130, 62, 107, 72)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        for (i in 0 until (anatomy.torsoSlices.size - 1)) {
            val a = anatomy.torsoSlices[i]
            val b = anatomy.torsoSlices[i + 1]
            canvas.drawLine(
                bodyRect.left + a.leftX * bodyRect.width(),
                bodyRect.top + a.y * bodyRect.height(),
                bodyRect.left + b.leftX * bodyRect.width(),
                bodyRect.top + b.y * bodyRect.height(),
                contourPaint
            )
            canvas.drawLine(
                bodyRect.left + a.rightX * bodyRect.width(),
                bodyRect.top + a.y * bodyRect.height(),
                bodyRect.left + b.rightX * bodyRect.width(),
                bodyRect.top + b.y * bodyRect.height(),
                contourPaint
            )
        }
        val pairs = listOf(
            BodyLandmarkType.LEFT_SHOULDER to BodyLandmarkType.RIGHT_SHOULDER,
            BodyLandmarkType.NECK_CENTER to BodyLandmarkType.WAIST_CENTER,
            BodyLandmarkType.LEFT_HIP to BodyLandmarkType.RIGHT_HIP
        )
        pairs.forEach { (aType, bType) ->
            val a = landmarks.pointOrDefault(aType)
            val b = landmarks.pointOrDefault(bType)
            canvas.drawLine(
                bodyRect.left + a.x * bodyRect.width(),
                bodyRect.top + a.y * bodyRect.height(),
                bodyRect.left + b.x * bodyRect.width(),
                bodyRect.top + b.y * bodyRect.height(),
                guideStrokePaint
            )
        }
        BodyLandmarkType.entries.forEach { type ->
            val p = landmarks.pointOrDefault(type)
            val cx = bodyRect.left + p.x * bodyRect.width()
            val cy = bodyRect.top + p.y * bodyRect.height()
            canvas.drawCircle(cx, cy, 7f, guideFillPaint)
            canvas.drawCircle(cx, cy, 4.5f, guideCorePaint)
        }
    }
}

/**
 * Renders individual garments using either affine matrix transforms (Phase 3 MVP)
 * or 2D mesh-warped vertex grids (wired in Phase 4).
 */
class GarmentRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val selectionStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(210, 166, 124, 82)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val matrix = Matrix()

    fun renderAffine(
        canvas: Canvas,
        garment: GarmentRenderInput,
        pose: FittedGarmentPose,
        isSelected: Boolean
    ) {
        if (garment.bitmap.isRecycled) return

        matrix.reset()
        matrix.postTranslate(-pose.anchorXInBitmapPx, -pose.anchorYInBitmapPx)
        matrix.postScale(pose.scaleX, pose.scaleY)
        matrix.postRotate(pose.rotationDegrees)
        matrix.postTranslate(pose.targetStageX, pose.targetStageY)

        canvas.drawBitmap(garment.bitmap, matrix, paint)

        if (isSelected) {
            val bounds = RectF(
                0f,
                0f,
                garment.bitmap.width.toFloat(),
                garment.bitmap.height.toFloat()
            )
            matrix.mapRect(bounds)
            canvas.drawRect(bounds, selectionStrokePaint)
        }
    }
}
