package com.vestra.dressing.engine

import android.graphics.Bitmap
import android.util.LruCache
import com.vestra.core.model.BodyAnatomyProfile
import com.vestra.core.model.BodyLandmarkType
import com.vestra.core.model.BodyLandmarks
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class BodyDepthPlanes(
    val neckAndHeadBitmap: Bitmap,
    val handsForegroundBitmap: Bitmap
)

/**
 * Generates depth-ordered foreground occlusion planes from the body bitmap:
 * 1. [neckAndHeadBitmap]: Head, jaw, and neck column down to the collarbone notch,
 *    rendered IN FRONT of back collars and BEHIND front collar lapels / chest panels.
 * 2. [handsForegroundBitmap]: Wrist & hand foreground regions so hands can sit naturally
 *    in front of long sleeve cuffs or trouser pockets.
 */
class BodyDepthDecomposer {

    private val cache = object : LruCache<String, BodyDepthPlanes>(6) {}

    fun decompose(body: BodyRenderInput): BodyDepthPlanes {
        val src = body.bitmap
        val landmarks = body.landmarks
        val anatomy = body.anatomyProfile
        val key = "${src.width}x${src.height}_${anatomy.neckLeftX}_${anatomy.neckBaseY}_${landmarks.isUserCalibrated}"
        cache.get(key)?.let { cached ->
            if (!cached.neckAndHeadBitmap.isRecycled) return cached
        }

        val w = src.width.coerceAtLeast(1)
        val h = src.height.coerceAtLeast(1)
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val neckCenter = landmarks.pointOrDefault(BodyLandmarkType.NECK_CENTER)
        val lShoulder = landmarks.pointOrDefault(BodyLandmarkType.LEFT_SHOULDER)
        val rShoulder = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_SHOULDER)
        val lWrist = landmarks.pointOrDefault(BodyLandmarkType.LEFT_WRIST)
        val rWrist = landmarks.pointOrDefault(BodyLandmarkType.RIGHT_WRIST)

        val neckLeft = min(anatomy.neckLeftX, neckCenter.x - 0.045f)
        val neckRight = max(anatomy.neckRightX, neckCenter.x + 0.045f)
        val neckWidth = (neckRight - neckLeft).coerceAtLeast(0.07f)
        val neckMidX = (neckLeft + neckRight) / 2f
        val chinY = anatomy.chinY.coerceIn(0.05f, neckCenter.y)
        val collarBottomY = max(anatomy.neckBaseY, (lShoulder.y + rShoulder.y) * 0.5f + 0.015f)
            .coerceIn(neckCenter.y, 0.42f)

        val neckHeadPx = IntArray(w * h)
        val handsPx = IntArray(w * h)

        val handRadiusX = max(0.055f, anatomy.armThicknessRatio * 1.15f)
        val handRadiusY = 0.065f

        for (y in 0 until h) {
            val ny = y.toFloat() / h.toFloat()
            for (x in 0 until w) {
                val idx = y * w + x
                val px = pixels[idx]
                val a = (px ushr 24) and 0xFF
                if (a == 0) continue
                val nx = x.toFloat() / w.toFloat()

                // 1. Head & Neck Foreground Cutout
                if (ny <= collarBottomY + 0.03f) {
                    val allowedHalfW = if (ny <= chinY) {
                        neckWidth * 1.95f
                    } else {
                        neckWidth * 0.62f
                    }
                    val dx = kotlin.math.abs(nx - neckMidX)
                    if (dx <= allowedHalfW + 0.025f) {
                        val horizWeight = (1f - ((dx - allowedHalfW * 0.85f) / 0.028f)).coerceIn(0f, 1f)
                        val vertWeight = if (ny > collarBottomY - 0.02f) {
                            (1f - ((ny - (collarBottomY - 0.02f)) / 0.05f)).coerceIn(0f, 1f)
                        } else 1f
                        val wFinal = horizWeight * vertWeight
                        if (wFinal > 0.02f) {
                            val newA = (a * wFinal).toInt().coerceIn(0, 255)
                            neckHeadPx[idx] = (px and 0x00FFFFFF) or (newA shl 24)
                        }
                    }
                }

                // 2. Left / Right Wrist & Hand Foreground Cutout
                val dLeft = hypot((nx - lWrist.x) / handRadiusX, (ny - (lWrist.y + 0.025f)) / handRadiusY)
                val dRight = hypot((nx - rWrist.x) / handRadiusX, (ny - (rWrist.y + 0.025f)) / handRadiusY)
                val dHand = min(dLeft, dRight)
                if (dHand < 1.15f) {
                    val handWeight = (1f - ((dHand - 0.65f) / 0.50f)).coerceIn(0f, 1f)
                    if (handWeight > 0.02f) {
                        val newA = (a * handWeight).toInt().coerceIn(0, 255)
                        handsPx[idx] = (px and 0x00FFFFFF) or (newA shl 24)
                    }
                }
            }
        }

        val planes = BodyDepthPlanes(
            neckAndHeadBitmap = Bitmap.createBitmap(neckHeadPx, w, h, Bitmap.Config.ARGB_8888),
            handsForegroundBitmap = Bitmap.createBitmap(handsPx, w, h, Bitmap.Config.ARGB_8888)
        )
        cache.put(key, planes)
        return planes
    }
}
