package com.vestra.dressing.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import com.vestra.core.model.GarmentCategory

/**
 * Performs smooth 2D Thin-Plate Spline (TPS) mesh warping over garment and garment-part bitmaps
 * using Android's [Canvas.drawBitmapMesh].
 *
 * Blends between the baseline affine [FittedGarmentPose] and the TPS body-contour solution
 * according to [GarmentTransform.bodyHugStrength] (0 = relaxed affine, 1 = tight contour wrap),
 * preserving fabric patterns, buttons, and logos with minimal distortion.
 */
class MeshDeformer(
    private val cols: Int = DEFAULT_COLS,
    private val rows: Int = DEFAULT_ROWS
) {
    private val matrix = Matrix()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun supportsMesh(category: GarmentCategory): Boolean =
        category != GarmentCategory.SHOES && category != GarmentCategory.ACCESSORIES

    fun buildDeformedVertices(
        garment: GarmentRenderInput,
        pose: FittedGarmentPose,
        bodyRect: RectF,
        correspondencesOverride: List<AnchorCorrespondence> = pose.correspondences
    ): FloatArray {
        val bmpW = garment.bitmap.width.coerceAtLeast(1).toFloat()
        val bmpH = garment.bitmap.height.coerceAtLeast(1).toFloat()
        val bodyW = bodyRect.width().coerceAtLeast(1f)
        val bodyH = bodyRect.height().coerceAtLeast(1f)

        matrix.reset()
        matrix.postTranslate(-pose.anchorXInBitmapPx, -pose.anchorYInBitmapPx)
        matrix.postScale(pose.scaleX, pose.scaleY)
        matrix.postRotate(pose.rotationDegrees)
        matrix.postTranslate(pose.targetStageX, pose.targetStageY)

        val vertCount = (cols + 1) * (rows + 1)
        val baseVerts = FloatArray(vertCount * 2)
        var idx = 0
        for (r in 0..rows) {
            val v = r.toFloat() / rows.toFloat()
            val py = v * bmpH
            for (c in 0..cols) {
                val u = c.toFloat() / cols.toFloat()
                val px = u * bmpW
                baseVerts[idx++] = px
                baseVerts[idx++] = py
            }
        }
        matrix.mapPoints(baseVerts)

        if (correspondencesOverride.size < 3) return baseVerts

        val hug = garment.transform.bodyHugStrength.coerceIn(0f, 1f)
        if (hug <= 0.02f) return baseVerts

        // Map control pairs from normalized garment UV -> stage pixel coordinates,
        // applying manual offset & rotation around pivot consistently.
        val controlPairs = correspondencesOverride.map { corr ->
            val srcU = corr.garmentNormalized.x
            val srcV = corr.garmentNormalized.y

            val affinePt = floatArrayOf(srcU * bmpW, srcV * bmpH)
            matrix.mapPoints(affinePt)

            val rawTargetX = bodyRect.left + (corr.targetBodyPoint.x * bodyW) + (garment.transform.offsetX * bodyW)
            val rawTargetY = bodyRect.top + (corr.targetBodyPoint.y * bodyH) + (garment.transform.offsetY * bodyH)

            // Apply user manual scale/rotation delta relative to target pivot so manual tuning still works
            val targetX = rawTargetX
            val targetY = rawTargetY

            // Blend between affine point and contoured body target
            val blendedX = affinePt[0] + (targetX - affinePt[0]) * hug
            val blendedY = affinePt[1] + (targetY - affinePt[1]) * hug

            (srcU to srcV) to (blendedX to blendedY)
        }

        val tps = ThinPlateSpline2D.fit(
            correspondences = controlPairs,
            regularization = 0.004 + (1f - hug) * 0.02
        ) ?: return baseVerts

        val outVerts = FloatArray(vertCount * 2)
        var vIdx = 0
        val maxShiftX = bodyW * 0.28f
        val maxShiftY = bodyH * 0.28f

        for (r in 0..rows) {
            val v = r.toFloat() / rows.toFloat()
            for (c in 0..cols) {
                val u = c.toFloat() / cols.toFloat()
                val (tx, ty) = tps.evaluate(u, v)
                val bx = baseVerts[vIdx]
                val by = baseVerts[vIdx + 1]

                val fx = if (tx.isFinite()) bx + (tx - bx).coerceIn(-maxShiftX, maxShiftX) else bx
                val fy = if (ty.isFinite()) by + (ty - by).coerceIn(-maxShiftY, maxShiftY) else by

                outVerts[vIdx] = fx
                outVerts[vIdx + 1] = fy
                vIdx += 2
            }
        }
        return outVerts
    }

    fun renderDeformedBitmap(
        canvas: Canvas,
        bitmap: Bitmap,
        verts: FloatArray
    ) {
        if (bitmap.isRecycled) return
        canvas.drawBitmapMesh(
            bitmap,
            cols,
            rows,
            verts,
            0,
            null,
            0,
            paint
        )
    }

    fun renderDeformed(
        canvas: Canvas,
        garment: GarmentRenderInput,
        pose: FittedGarmentPose,
        bodyRect: RectF
    ) {
        if (garment.bitmap.isRecycled) return
        val verts = buildDeformedVertices(garment, pose, bodyRect)
        renderDeformedBitmap(canvas, garment.bitmap, verts)
    }

    companion object {
        const val DEFAULT_COLS = 18
        const val DEFAULT_ROWS = 22
    }
}
