package com.vestra.dressing.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.vestra.core.model.LayerClassification

/**
 * Coordinates the full local 2D virtual try-on pipeline:
 * 1. Computes stage viewport and body target bounds
 * 2. Matches each garment's anchors to the body's calibrated landmarks & silhouette slices
 * 3. Segments tops/jackets into Back Collar, Front Collar/Lapels, Torso, and Left/Right Sleeves
 * 4. Renders multi-plane depth order:
 *    BODY_BASE -> BACK_COLLARS -> BODY_NECK_AND_HEAD_FOREGROUND ->
 *    SLEEVES & TPS-WARPED TORSOS -> FRONT_COLLARS_AND_LAPELS -> BODY_HANDS_FOREGROUND
 */
class DressingEngine(
    private val anchorMatcher: AnchorMatcher = AnchorMatcher(),
    private val bodyRenderer: BodyRenderer = BodyRenderer(),
    private val garmentRenderer: GarmentRenderer = GarmentRenderer(),
    private val meshDeformer: MeshDeformer = MeshDeformer(),
    private val occlusionMasker: OcclusionMasker = OcclusionMasker(),
    private val partSegmenter: GarmentPartSegmenter = GarmentPartSegmenter(),
    private val bodyDepthDecomposer: BodyDepthDecomposer = BodyDepthDecomposer()
) {
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val selectionStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(215, 166, 124, 82)
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
    }

    fun buildRenderPlan(
        body: BodyRenderInput,
        garments: List<GarmentRenderInput>,
        viewport: StageViewport
    ): Pair<RectF, List<LayeredRenderSlot>> {
        val bodyRect = viewport.computeBodyRect(body.bitmap.width, body.bitmap.height)
        val hasBottom = garments.any {
            it.metadata.layerClassification == LayerClassification.BOTTOM ||
                it.metadata.layerClassification == LayerClassification.FULL_BODY
        }
        val hasBaseTop = garments.any {
            it.metadata.layerClassification == LayerClassification.BASE_TOP ||
                it.metadata.layerClassification == LayerClassification.MID_TOP
        }

        val slots = mutableListOf<LayeredRenderSlot>()
        slots += LayeredRenderSlot(
            kind = DressingLayerKind.BODY_BASE,
            zOrder = LayerClassification.BODY_BASE.baseZOrder
        )

        garments.forEach { garment ->
            val pose = anchorMatcher.computePose(
                garment = garment,
                bodyLandmarks = body.landmarks,
                bodyRect = bodyRect,
                hasBottomLayerPresent = hasBottom,
                bodyAnatomy = body.anatomyProfile,
                hasTopUnderneath = hasBaseTop &&
                    garment.metadata.layerClassification == LayerClassification.OUTERWEAR
            )
            slots += LayeredRenderSlot(
                kind = DressingLayerKind.GARMENT,
                zOrder = pose.effectiveZOrder,
                garment = garment,
                pose = pose
            )
        }

        val sorted = slots.sortedWith(
            compareBy<LayeredRenderSlot> { it.zOrder }
                .thenBy { it.garment?.category?.ordinal ?: -1 }
                .thenBy { it.garment?.itemId ?: "" }
        )
        return bodyRect to sorted
    }

    fun hitTestGarment(
        touchX: Float,
        touchY: Float,
        body: BodyRenderInput,
        garments: List<GarmentRenderInput>,
        viewport: StageViewport
    ): String? {
        val (bodyRect, slots) = buildRenderPlan(body, garments, viewport)
        for (slot in slots.asReversed()) {
            if (slot.kind != DressingLayerKind.GARMENT) continue
            val garment = slot.garment ?: continue
            val pose = slot.pose ?: continue
            val bounds = computeGarmentStageBounds(garment, pose, bodyRect)
            if (bounds.contains(touchX, touchY)) {
                return garment.itemId
            }
        }
        return null
    }

    fun computeGarmentStageBounds(
        garment: GarmentRenderInput,
        pose: FittedGarmentPose,
        bodyRect: RectF
    ): RectF {
        val verts = meshDeformer.buildDeformedVertices(garment, pose, bodyRect)
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var i = 0
        while (i < verts.size) {
            val x = verts[i]
            val y = verts[i + 1]
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
            i += 2
        }
        return RectF(minX, minY, maxX, maxY)
    }

    fun render(
        canvas: Canvas,
        body: BodyRenderInput,
        garments: List<GarmentRenderInput>,
        viewport: StageViewport,
        options: RenderOptions = RenderOptions()
    ): RenderCompositionResult {
        if (viewport.widthPx <= 0 || viewport.heightPx <= 0) {
            return RenderCompositionResult(false, 0, "Invalid stage viewport size.")
        }
        if (body.bitmap.isRecycled) {
            return RenderCompositionResult(false, 0, "Body bitmap has been recycled.")
        }

        val (bodyRect, slots) = buildRenderPlan(body, garments, viewport)
        if (options.showBeforeRawBodyOnly) {
            bodyRenderer.render(canvas, body, bodyRect, options.showDebugLandmarks)
            return RenderCompositionResult(success = true, renderedLayers = 1)
        }

        val hasBottom = garments.any {
            it.metadata.layerClassification == LayerClassification.BOTTOM ||
                it.metadata.layerClassification == LayerClassification.FULL_BODY
        }
        val hasBaseTop = garments.any {
            it.metadata.layerClassification == LayerClassification.BASE_TOP ||
                it.metadata.layerClassification == LayerClassification.MID_TOP
        }

        val garmentSlots = slots.filter { it.kind == DressingLayerKind.GARMENT && it.garment?.bitmap?.isRecycled == false }
        val segmentedByItem = mutableMapOf<String, SegmentedGarmentParts?>()
        var needsNeckForeground = false
        var needsHandsForeground = false

        if (options.enablePartSegmentation && options.enableOcclusionMasks) {
            garmentSlots.forEach { slot ->
                val garment = slot.garment!!
                val useCollar = garment.transform.enableCollarDepth
                val useSleeves = garment.transform.enableSleeveSegmentation
                val parts = if (useCollar || useSleeves) {
                    partSegmenter.segment(garment, useCollarSplit = useCollar, useSleeveSplit = useSleeves)
                } else null
                segmentedByItem[garment.itemId] = parts
                if (parts?.backCollarBitmap != null) needsNeckForeground = true
                if (garment.transform.enableHandsOverCuffs && partSegmenter.supportsSegmentation(garment.category)) {
                    needsHandsForeground = true
                }
            }
        }

        val depthPlanes = if (needsNeckForeground || needsHandsForeground) {
            bodyDepthDecomposer.decompose(body)
        } else null

        var rendered = 0

        // 1. Render body base
        bodyRenderer.render(canvas, body, bodyRect, options.showDebugLandmarks)
        rendered++

        // 2. Render BACK COLLARS behind the neck/head foreground cutout
        if (depthPlanes != null) {
            garmentSlots.forEach { slot ->
                val garment = slot.garment!!
                val pose = slot.pose!!
                val backCollar = segmentedByItem[garment.itemId]?.backCollarBitmap ?: return@forEach
                val torsoVerts = if (options.enableMeshDeformation && meshDeformer.supportsMesh(garment.category)) {
                    meshDeformer.buildDeformedVertices(garment, pose, bodyRect)
                } else null
                if (torsoVerts != null) {
                    meshDeformer.renderDeformedBitmap(canvas, backCollar, torsoVerts)
                } else {
                    garmentRenderer.renderAffine(canvas, garment.copy(bitmap = backCollar), pose, false)
                }
            }
            // Neck & head sit IN FRONT of back collar
            if (needsNeckForeground && !depthPlanes.neckAndHeadBitmap.isRecycled) {
                canvas.drawBitmap(depthPlanes.neckAndHeadBitmap, null, bodyRect, bitmapPaint)
            }
        }

        // 3. Render garments in z-order: sleeves + torso + front collar/lapels
        garmentSlots.forEach { slot ->
            val garment = slot.garment!!
            val pose = slot.pose!!
            val parts = segmentedByItem[garment.itemId]
            val useMesh = options.enableMeshDeformation && meshDeformer.supportsMesh(garment.category)
            val isSelected = options.selectedItemId == garment.itemId
            val isOuterwearOverTop = hasBaseTop && garment.metadata.layerClassification == LayerClassification.OUTERWEAR

            val drawGarmentMain: (Canvas) -> Unit = { targetCanvas ->
                if (parts != null) {
                    // Render independently aligned sleeves first (along body arms)
                    parts.leftSleeveBitmap?.let { leftSleeve ->
                        val sleeveVerts = if (useMesh) {
                            meshDeformer.buildDeformedVertices(
                                garment = garment,
                                pose = pose,
                                bodyRect = bodyRect,
                                correspondencesOverride = pose.leftSleeveCorrespondences
                            )
                        } else null
                        if (sleeveVerts != null) {
                            meshDeformer.renderDeformedBitmap(targetCanvas, leftSleeve, sleeveVerts)
                        } else {
                            garmentRenderer.renderAffine(targetCanvas, garment.copy(bitmap = leftSleeve), pose, false)
                        }
                    }
                    parts.rightSleeveBitmap?.let { rightSleeve ->
                        val sleeveVerts = if (useMesh) {
                            meshDeformer.buildDeformedVertices(
                                garment = garment,
                                pose = pose,
                                bodyRect = bodyRect,
                                correspondencesOverride = pose.rightSleeveCorrespondences
                            )
                        } else null
                        if (sleeveVerts != null) {
                            meshDeformer.renderDeformedBitmap(targetCanvas, rightSleeve, sleeveVerts)
                        } else {
                            garmentRenderer.renderAffine(targetCanvas, garment.copy(bitmap = rightSleeve), pose, false)
                        }
                    }

                    // Render TPS-warped main torso
                    if (useMesh) {
                        val torsoVerts = meshDeformer.buildDeformedVertices(garment, pose, bodyRect)
                        meshDeformer.renderDeformedBitmap(targetCanvas, parts.torsoMainBitmap, torsoVerts)
                        parts.frontCollarBitmap?.let { frontCollar ->
                            meshDeformer.renderDeformedBitmap(targetCanvas, frontCollar, torsoVerts)
                        }
                    } else {
                        garmentRenderer.renderAffine(targetCanvas, garment.copy(bitmap = parts.torsoMainBitmap), pose, false)
                        parts.frontCollarBitmap?.let { frontCollar ->
                            garmentRenderer.renderAffine(targetCanvas, garment.copy(bitmap = frontCollar), pose, false)
                        }
                    }
                } else {
                    if (useMesh) {
                        meshDeformer.renderDeformed(targetCanvas, garment, pose, bodyRect)
                    } else {
                        garmentRenderer.renderAffine(targetCanvas, garment, pose, isSelected = false)
                    }
                }
            }

            if (options.enableOcclusionMasks) {
                occlusionMasker.renderWithMasks(
                    canvas = canvas,
                    stageWidth = viewport.widthPx.toFloat(),
                    stageHeight = viewport.heightPx.toFloat(),
                    garment = garment,
                    bodyLandmarks = body.landmarks,
                    bodyRect = bodyRect,
                    hasBottomLayer = hasBottom,
                    hasTopUnderneath = isOuterwearOverTop,
                    applyShading = options.enableCylindricalShading,
                    drawContent = drawGarmentMain
                )
            } else {
                drawGarmentMain(canvas)
            }

            if (isSelected) {
                val bounds = computeGarmentStageBounds(garment, pose, bodyRect)
                canvas.drawRect(bounds, selectionStrokePaint)
            }
            rendered++
        }

        // 4. Forearm / hand foreground overlap over long sleeve cuffs
        if (depthPlanes != null && needsHandsForeground && !depthPlanes.handsForegroundBitmap.isRecycled) {
            canvas.drawBitmap(depthPlanes.handsForegroundBitmap, null, bodyRect, bitmapPaint)
        }

        return RenderCompositionResult(success = true, renderedLayers = rendered)
    }

    fun renderOffscreenBitmap(
        body: BodyRenderInput,
        garments: List<GarmentRenderInput>,
        widthPx: Int,
        heightPx: Int,
        backgroundColor: Int = Color.TRANSPARENT,
        options: RenderOptions = RenderOptions()
    ): Bitmap? {
        if (widthPx <= 0 || heightPx <= 0 || body.bitmap.isRecycled) return null
        val out = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (backgroundColor != Color.TRANSPARENT) {
            canvas.drawColor(backgroundColor)
        }
        val result = render(
            canvas = canvas,
            body = body,
            garments = garments,
            viewport = StageViewport(widthPx, heightPx),
            options = options
        )
        if (!result.success) {
            out.recycle()
            return null
        }
        return out
    }
}
