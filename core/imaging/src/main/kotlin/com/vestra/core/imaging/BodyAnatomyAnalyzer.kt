package com.vestra.core.imaging

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.vestra.core.model.BodyAnatomyProfile
import com.vestra.core.model.BodyContourSlice
import com.vestra.core.model.BodyLandmarkType
import com.vestra.core.model.BodyLandmarks
import com.vestra.core.model.NormalizedPoint
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.FloatBuffer
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class BodyAnalysisResult(
    val landmarks: BodyLandmarks,
    val anatomyProfile: BodyAnatomyProfile
)

/**
 * Analyzes an imported digital body image using on-device ML Kit Pose + Selfie Segmentation
 * (offline bundled models) combined with local silhouette contour scanning.
 *
 * Falls back cleanly to pure local alpha/background contour analysis if ML Kit native libs
 * are unavailable on the host runtime (e.g., JVM unit tests or low-end devices).
 */
class BodyAnatomyAnalyzer {

    suspend fun analyze(bitmap: Bitmap): BodyAnalysisResult {
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)

        val alphaAnalysis = LocalImageAnalyzer.analyzeAlphaAndBounds(bitmap)
        val mlPose = runCatching { detectPoseOffline(bitmap) }.getOrNull()
        val mlMask = runCatching { detectSegmentationMaskOffline(bitmap) }.getOrNull()

        val foregroundMask = buildBinaryForegroundMask(
            bitmap = bitmap,
            hasTransparentBackground = alphaAnalysis.hasTransparentBackground,
            mlMask = mlMask
        )

        val baseLandmarks = extractLandmarksFromPoseOrBounds(
            mlPose = mlPose,
            w = w,
            h = h,
            bounds = alphaAnalysis
        )

        val anatomy = buildAnatomyProfile(
            mask = foregroundMask,
            w = w,
            h = h,
            landmarks = baseLandmarks,
            bounds = alphaAnalysis,
            detectedByMlKit = mlPose != null && mlPose.allPoseLandmarks.isNotEmpty()
        )

        return BodyAnalysisResult(
            landmarks = baseLandmarks,
            anatomyProfile = anatomy
        )
    }

    private suspend fun detectPoseOffline(bitmap: Bitmap): Pose? {
        val options = PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.SINGLE_IMAGE_MODE)
            .build()
        val detector = PoseDetection.getClient(options)
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            detector.process(image).awaitOrNull()
        } finally {
            runCatching { detector.close() }
        }
    }

    private suspend fun detectSegmentationMaskOffline(bitmap: Bitmap): SegmentationMask? {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        val segmenter = Segmentation.getClient(options)
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            segmenter.process(image).awaitOrNull()
        } finally {
            runCatching { segmenter.close() }
        }
    }

    private suspend fun <T> Task<T>.awaitOrNull(): T? = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener {
            if (cont.isActive) cont.resume(null)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.resume(null)
        }
    }

    private fun extractLandmarksFromPoseOrBounds(
        mlPose: Pose?,
        w: Int,
        h: Int,
        bounds: AlphaAndBoundsAnalysis
    ): BodyLandmarks {
        val defaults = BodyLandmarks.defaultProportions()
        if (mlPose == null || mlPose.allPoseLandmarks.isEmpty()) {
            // Map default template inside detected foreground bounding box
            val spanX = (bounds.contentBoundsRight - bounds.contentBoundsLeft).coerceAtLeast(0.25f)
            val spanY = (bounds.contentBoundsBottom - bounds.contentBoundsTop).coerceAtLeast(0.35f)
            val mapped = defaults.mapValues { (_, p) ->
                NormalizedPoint(
                    x = bounds.contentBoundsLeft + p.x * spanX,
                    y = bounds.contentBoundsTop + p.y * spanY
                ).clamped()
            }
            return BodyLandmarks(points = mapped, isUserCalibrated = false)
        }

        fun pt(type: Int): NormalizedPoint? {
            val lm = mlPose.getPoseLandmark(type) ?: return null
            if (lm.inFrameLikelihood < 0.3f) return null
            return NormalizedPoint(lm.position.x / w.toFloat(), lm.position.y / h.toFloat()).clamped()
        }

        val lShoulder = pt(PoseLandmark.LEFT_SHOULDER) ?: pt(PoseLandmark.RIGHT_SHOULDER)
        val rShoulder = pt(PoseLandmark.RIGHT_SHOULDER) ?: pt(PoseLandmark.LEFT_SHOULDER)
        // Note: ML Kit LEFT_SHOULDER is anatomical left (viewer's right); normalize viewer left vs right
        val shoulderPair = if (lShoulder != null && rShoulder != null) {
            if (lShoulder.x <= rShoulder.x) lShoulder to rShoulder else rShoulder to lShoulder
        } else {
            defaults.getValue(BodyLandmarkType.LEFT_SHOULDER) to defaults.getValue(BodyLandmarkType.RIGHT_SHOULDER)
        }

        val elbowA = pt(PoseLandmark.LEFT_ELBOW)
        val elbowB = pt(PoseLandmark.RIGHT_ELBOW)
        val elbowPair = if (elbowA != null && elbowB != null) {
            if (elbowA.x <= elbowB.x) elbowA to elbowB else elbowB to elbowA
        } else {
            defaults.getValue(BodyLandmarkType.LEFT_ELBOW) to defaults.getValue(BodyLandmarkType.RIGHT_ELBOW)
        }

        val wristA = pt(PoseLandmark.LEFT_WRIST)
        val wristB = pt(PoseLandmark.RIGHT_WRIST)
        val wristPair = if (wristA != null && wristB != null) {
            if (wristA.x <= wristB.x) wristA to wristB else wristB to wristA
        } else {
            defaults.getValue(BodyLandmarkType.LEFT_WRIST) to defaults.getValue(BodyLandmarkType.RIGHT_WRIST)
        }

        val hipA = pt(PoseLandmark.LEFT_HIP)
        val hipB = pt(PoseLandmark.RIGHT_HIP)
        val hipPair = if (hipA != null && hipB != null) {
            if (hipA.x <= hipB.x) hipA to hipB else hipB to hipA
        } else {
            defaults.getValue(BodyLandmarkType.LEFT_HIP) to defaults.getValue(BodyLandmarkType.RIGHT_HIP)
        }

        val kneeA = pt(PoseLandmark.LEFT_KNEE)
        val kneeB = pt(PoseLandmark.RIGHT_KNEE)
        val kneePair = if (kneeA != null && kneeB != null) {
            if (kneeA.x <= kneeB.x) kneeA to kneeB else kneeB to kneeA
        } else {
            defaults.getValue(BodyLandmarkType.LEFT_KNEE) to defaults.getValue(BodyLandmarkType.RIGHT_KNEE)
        }

        val ankleA = pt(PoseLandmark.LEFT_ANKLE)
        val ankleB = pt(PoseLandmark.RIGHT_ANKLE)
        val anklePair = if (ankleA != null && ankleB != null) {
            if (ankleA.x <= ankleB.x) ankleA to ankleB else ankleB to ankleA
        } else {
            defaults.getValue(BodyLandmarkType.LEFT_ANKLE) to defaults.getValue(BodyLandmarkType.RIGHT_ANKLE)
        }

        val mouthL = pt(PoseLandmark.LEFT_MOUTH)
        val mouthR = pt(PoseLandmark.RIGHT_MOUTH)
        val shoulderMidX = (shoulderPair.first.x + shoulderPair.second.x) / 2f
        val shoulderMidY = (shoulderPair.first.y + shoulderPair.second.y) / 2f
        val chinY = if (mouthL != null && mouthR != null) {
            ((mouthL.y + mouthR.y) / 2f + 0.025f).coerceAtMost(shoulderMidY - 0.025f)
        } else {
            (shoulderMidY - 0.06f).coerceAtLeast(bounds.contentBoundsTop)
        }
        val neckCenter = NormalizedPoint(
            x = shoulderMidX,
            y = (chinY * 0.35f + shoulderMidY * 0.65f).coerceIn(0.05f, 0.45f)
        )

        val hipMidX = (hipPair.first.x + hipPair.second.x) / 2f
        val hipMidY = (hipPair.first.y + hipPair.second.y) / 2f
        val chestCenter = NormalizedPoint(
            x = (shoulderMidX * 0.7f + hipMidX * 0.3f),
            y = shoulderMidY * 0.72f + hipMidY * 0.28f
        )
        val waistCenter = NormalizedPoint(
            x = (shoulderMidX * 0.3f + hipMidX * 0.7f),
            y = shoulderMidY * 0.30f + hipMidY * 0.70f
        )
        val crotchCenter = NormalizedPoint(
            x = hipMidX,
            y = (hipMidY + 0.03f).coerceAtMost((hipMidY + (kneePair.first.y + kneePair.second.y) / 2f) / 2f)
        )

        val points = mapOf(
            BodyLandmarkType.NECK_CENTER to neckCenter,
            BodyLandmarkType.LEFT_SHOULDER to shoulderPair.first,
            BodyLandmarkType.RIGHT_SHOULDER to shoulderPair.second,
            BodyLandmarkType.LEFT_ELBOW to elbowPair.first,
            BodyLandmarkType.RIGHT_ELBOW to elbowPair.second,
            BodyLandmarkType.LEFT_WRIST to wristPair.first,
            BodyLandmarkType.RIGHT_WRIST to wristPair.second,
            BodyLandmarkType.CHEST_CENTER to chestCenter,
            BodyLandmarkType.WAIST_CENTER to waistCenter,
            BodyLandmarkType.LEFT_HIP to hipPair.first,
            BodyLandmarkType.RIGHT_HIP to hipPair.second,
            BodyLandmarkType.CROTCH_CENTER to crotchCenter,
            BodyLandmarkType.LEFT_KNEE to kneePair.first,
            BodyLandmarkType.RIGHT_KNEE to kneePair.second,
            BodyLandmarkType.LEFT_ANKLE to anklePair.first,
            BodyLandmarkType.RIGHT_ANKLE to anklePair.second
        )
        return BodyLandmarks(points = points, isUserCalibrated = true)
    }

    private fun buildBinaryForegroundMask(
        bitmap: Bitmap,
        hasTransparentBackground: Boolean,
        mlMask: SegmentationMask?
    ): BooleanArray {
        val w = bitmap.width
        val h = bitmap.height
        val result = BooleanArray(w * h)

        if (mlMask != null) {
            val mw = mlMask.width
            val mh = mlMask.height
            val buf: FloatBuffer = mlMask.buffer
            buf.rewind()
            val maskFloats = FloatArray(buf.remaining())
            buf.get(maskFloats)
            for (y in 0 until h) {
                val my = ((y.toFloat() / h) * mh).toInt().coerceIn(0, mh - 1)
                for (x in 0 until w) {
                    val mx = ((x.toFloat() / w) * mw).toInt().coerceIn(0, mw - 1)
                    val confidence = maskFloats[my * mw + mx]
                    result[y * w + x] = confidence > 0.45f
                }
            }
            return result
        }

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        if (hasTransparentBackground) {
            for (i in pixels.indices) {
                result[i] = ((pixels[i] ushr 24) and 0xFF) > 32
            }
            return result
        }

        // Pure local corner-color fallback for solid-studio-background bodies
        val corners = intArrayOf(pixels[0], pixels[w - 1], pixels[(h - 1) * w], pixels[w * h - 1])
        val bgR = corners.map { android.graphics.Color.red(it) }.average().toInt()
        val bgG = corners.map { android.graphics.Color.green(it) }.average().toInt()
        val bgB = corners.map { android.graphics.Color.blue(it) }.average().toInt()

        for (i in pixels.indices) {
            val p = pixels[i]
            val dist = max(
                abs(android.graphics.Color.red(p) - bgR),
                max(
                    abs(android.graphics.Color.green(p) - bgG),
                    abs(android.graphics.Color.blue(p) - bgB)
                )
            )
            result[i] = dist > 26
        }
        return result
    }

    private fun buildAnatomyProfile(
        mask: BooleanArray,
        w: Int,
        h: Int,
        landmarks: BodyLandmarks,
        bounds: AlphaAndBoundsAnalysis,
        detectedByMlKit: Boolean
    ): BodyAnatomyProfile {
        val neckPt = landmarks.pointOrDefault(BodyLandmarkType.NECK_CENTER)
        val lSh = landmarks.pointOrDefault(BodyLandmarkType.LEFT_SHOULDER)
        val rSh = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_SHOULDER)
        val lHip = landmarks.pointOrDefault(BodyLandmarkType.LEFT_HIP)
        val rHip = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_HIP)
        val lAnkle = landmarks.pointOrDefault(BodyLandmarkType.LEFT_ANKLE)

        val centerX = ((lSh.x + rSh.x) / 2f).coerceIn(0.25f, 0.75f)
        val neckY = neckPt.y.coerceIn(0.08f, 0.35f)
        val neckSlice = traceInnerSpanAtY(mask, w, h, neckY, centerX, maxHalfSpan = 0.12f)
        val neckLeftX = neckSlice?.leftX ?: (centerX - 0.045f)
        val neckRightX = neckSlice?.rightX ?: (centerX + 0.045f)

        val shoulderY = ((lSh.y + rSh.y) / 2f).coerceIn(neckY + 0.015f, 0.45f)
        val shoulderSpan = traceOuterSpanAtY(mask, w, h, shoulderY)
        val leftShoulderOuter = NormalizedPoint(
            x = min(lSh.x, shoulderSpan?.leftX ?: (lSh.x - 0.03f)).coerceIn(0.05f, lSh.x),
            y = shoulderY
        )
        val rightShoulderOuter = NormalizedPoint(
            x = max(rSh.x, shoulderSpan?.rightX ?: (rSh.x + 0.03f)).coerceIn(rSh.x, 0.95f),
            y = shoulderY
        )

        val armpitY = (shoulderY + 0.065f).coerceAtMost(landmarks.pointOrDefault(BodyLandmarkType.WAIST_CENTER).y - 0.04f)
        val armpitSpan = traceInnerSpanAtY(mask, w, h, armpitY, centerX, maxHalfSpan = 0.22f)
        val leftArmpit = NormalizedPoint(
            x = (armpitSpan?.leftX ?: (lSh.x + 0.02f)).coerceIn(leftShoulderOuter.x + 0.02f, centerX - 0.04f),
            y = armpitY
        )
        val rightArmpit = NormalizedPoint(
            x = (armpitSpan?.rightX ?: (rSh.x - 0.02f)).coerceIn(centerX + 0.04f, rightShoulderOuter.x - 0.02f),
            y = armpitY
        )

        val startY = shoulderY.coerceAtLeast(bounds.contentBoundsTop + 0.05f)
        val endY = max(lAnkle.y, bounds.contentBoundsBottom - 0.03f).coerceIn(startY + 0.25f, 0.96f)
        val sliceCount = 18
        val slices = (0 until sliceCount).map { idx ->
            val t = idx.toFloat() / (sliceCount - 1).toFloat()
            val y = startY + t * (endY - startY)
            val defaultHalf = if (y < lHip.y) {
                (rightArmpit.x - leftArmpit.x) * 0.5f
            } else {
                ((rHip.x - lHip.x) * 0.65f).coerceAtLeast(0.06f)
            }
            val inner = traceInnerSpanAtY(mask, w, h, y, centerX, maxHalfSpan = 0.26f)
            if (inner != null && inner.width >= 0.05f) {
                inner
            } else {
                BodyContourSlice(y, (centerX - defaultHalf).coerceIn(0.1f, 0.48f), (centerX + defaultHalf).coerceIn(0.52f, 0.9f))
            }
        }

        val headTopY = bounds.contentBoundsTop.coerceIn(0.01f, (neckY - 0.06f).coerceAtLeast(0.02f))
        val chinY = (neckY - 0.025f).coerceAtLeast(headTopY + 0.04f)

        return BodyAnatomyProfile(
            headTopY = headTopY,
            chinY = chinY,
            neckLeftX = neckLeftX,
            neckRightX = neckRightX,
            neckBaseY = (shoulderY - 0.012f).coerceAtLeast(neckY),
            leftShoulderOuter = leftShoulderOuter,
            rightShoulderOuter = rightShoulderOuter,
            leftArmpit = leftArmpit,
            rightArmpit = rightArmpit,
            armThicknessRatio = ((lSh.x - leftShoulderOuter.x) * 1.4f).coerceIn(0.038f, 0.085f),
            legThicknessRatio = ((rHip.x - lHip.x) * 0.48f).coerceIn(0.05f, 0.12f),
            torsoSlices = slices,
            detectedByMlKit = detectedByMlKit
        )
    }

    /**
     * Walks outward from [centerX] on row [yNorm] until hitting the first background gap
     * (separating the torso/neck from hanging arms) so torso slices capture body contour,
     * not arm air gaps.
     */
    private fun traceInnerSpanAtY(
        mask: BooleanArray,
        w: Int,
        h: Int,
        yNorm: Float,
        centerX: Float,
        maxHalfSpan: Float
    ): BodyContourSlice? {
        val y = (yNorm * h).toInt().coerceIn(0, h - 1)
        val cx = (centerX * w).toInt().coerceIn(1, w - 2)
        val maxPx = (maxHalfSpan * w).toInt().coerceAtLeast(4)
        val rowOffset = y * w

        // Find seed inside body near centerX (in case slight gap at exact center between legs)
        var seedX = cx
        if (!mask[rowOffset + seedX]) {
            var found = -1
            for (d in 1..(w / 8)) {
                if (cx - d >= 0 && mask[rowOffset + cx - d]) {
                    found = cx - d
                    break
                }
                if (cx + d < w && mask[rowOffset + cx + d]) {
                    found = cx + d
                    break
                }
            }
            if (found < 0) return null
            seedX = found
        }

        var left = seedX
        var bgStreak = 0
        while (left > 0 && (cx - left) < maxPx) {
            if (mask[rowOffset + left - 1]) {
                left--
                bgStreak = 0
            } else {
                bgStreak++
                if (bgStreak >= 3) break
                left--
            }
        }

        var right = seedX
        bgStreak = 0
        while (right < w - 1 && (right - cx) < maxPx) {
            if (mask[rowOffset + right + 1]) {
                right++
                bgStreak = 0
            } else {
                bgStreak++
                if (bgStreak >= 3) break
                right++
            }
        }

        val lx = (left.toFloat() / w).coerceIn(0.02f, 0.95f)
        val rx = (right.toFloat() / w).coerceIn(lx + 0.02f, 0.98f)
        return BodyContourSlice(yNorm, lx, rx)
    }

    private fun traceOuterSpanAtY(
        mask: BooleanArray,
        w: Int,
        h: Int,
        yNorm: Float
    ): BodyContourSlice? {
        val y = (yNorm * h).toInt().coerceIn(0, h - 1)
        val rowOffset = y * w
        var minX = -1
        var maxX = -1
        for (x in 0 until w) {
            if (mask[rowOffset + x]) {
                if (minX < 0) minX = x
                maxX = x
            }
        }
        if (minX < 0 || maxX <= minX) return null
        return BodyContourSlice(yNorm, minX.toFloat() / w, maxX.toFloat() / w)
    }
}
