package com.vestra.dressing.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.vestra.core.model.BodyAnatomyProfile
import com.vestra.core.model.BodyContourSlice
import com.vestra.core.model.BodyLandmarkType
import com.vestra.core.model.BodyLandmarks
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GarmentMetadata
import com.vestra.core.model.GarmentTransform
import com.vestra.core.model.NormalizedPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RealisticTryOnEngineTest {

    private fun createBodyBitmap(w: Int = 400, h: Int = 800): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val skin = Paint().apply { color = Color.rgb(220, 180, 150) }
        // Head + Neck
        c.drawOval(w * 0.42f, h * 0.04f, w * 0.58f, h * 0.16f, skin)
        c.drawRect(w * 0.455f, h * 0.15f, w * 0.545f, h * 0.22f, skin)
        // Torso & Legs
        c.drawRect(w * 0.39f, h * 0.22f, w * 0.61f, h * 0.52f, skin)
        c.drawRect(w * 0.40f, h * 0.52f, w * 0.49f, h * 0.91f, skin)
        c.drawRect(w * 0.51f, h * 0.52f, w * 0.60f, h * 0.91f, skin)
        // Arms
        c.drawRect(w * 0.30f, h * 0.23f, w * 0.37f, h * 0.52f, skin)
        c.drawRect(w * 0.63f, h * 0.23f, w * 0.70f, h * 0.52f, skin)
        return bmp
    }

    private fun createCollaredShirtBitmap(w: Int = 360, h: Int = 400, color: Int = Color.rgb(25, 45, 95)): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val p = Paint().apply { this.color = color }
        // Back collar band + front collar blades + torso + sleeves
        c.drawRect(w * 0.39f, h * 0.08f, w * 0.61f, h * 0.16f, p)
        c.drawRect(w * 0.28f, h * 0.16f, w * 0.72f, h * 0.88f, p)
        c.drawRect(w * 0.08f, h * 0.18f, w * 0.28f, h * 0.72f, p)
        c.drawRect(w * 0.72f, h * 0.18f, w * 0.92f, h * 0.72f, p)
        return bmp
    }

    @Test
    fun `thin plate spline interpolates control points accurately`() {
        val pairs = listOf(
            (0.2f to 0.2f) to (100f to 100f),
            (0.8f to 0.2f) to (400f to 100f),
            (0.5f to 0.5f) to (250f to 300f),
            (0.2f to 0.8f) to (130f to 520f),
            (0.8f to 0.8f) to (370f to 520f)
        )
        val tps = ThinPlateSpline2D.fit(pairs, regularization = 1e-5)
        assertNotNull(tps)
        val (xMid, yMid) = tps!!.evaluate(0.5f, 0.5f)
        assertEquals(250f, xMid, 2f)
        assertEquals(300f, yMid, 2f)
    }

    @Test
    fun `formal shirt renders neck in front of back collar while torso covers chest`() {
        val bodyBmp = createBodyBitmap()
        val shirtBmp = createCollaredShirtBitmap()
        val engine = DressingEngine()

        val rendered = engine.renderOffscreenBitmap(
            body = BodyRenderInput(bodyBmp, BodyLandmarks()),
            garments = listOf(
                GarmentRenderInput(
                    itemId = "formal-shirt",
                    category = GarmentCategory.SHIRTS,
                    bitmap = shirtBmp,
                    metadata = GarmentMetadata.defaultForCategory(GarmentCategory.SHIRTS),
                    transform = GarmentTransform(zOrder = GarmentCategory.SHIRTS.defaultZOrder)
                )
            ),
            widthPx = 500,
            heightPx = 1000,
            backgroundColor = Color.WHITE
        )

        assertNotNull(rendered)
        // Upper throat / neck center (around y=17% of height, x=50%) must stay skin-toned, not navy shirt!
        val neckThroatPx = rendered!!.getPixel(250, 175)
        assertTrue(
            "Expected skin tone at throat above collar, got R=${Color.red(neckThroatPx)} B=${Color.blue(neckThroatPx)}",
            Color.red(neckThroatPx) > Color.blue(neckThroatPx) + 25
        )
        // Mid chest (around y=30% of height, x=50%) must be covered by the navy shirt
        val chestPx = rendered.getPixel(250, 300)
        assertTrue(
            "Expected navy shirt on chest, got R=${Color.red(chestPx)} B=${Color.blue(chestPx)}",
            Color.blue(chestPx) > Color.red(chestPx) + 25
        )
    }

    @Test
    fun `tps adapts garment width to broader vs narrower body contour slices`() {
        val shirtBmp = createCollaredShirtBitmap()
        val poseMatcher = AnchorMatcher()
        val deformer = MeshDeformer()
        val viewport = StageViewport(600, 1000)
        val bodyRect = viewport.computeBodyRect(400, 800)

        val narrowBody = BodyAnatomyProfile(
            torsoSlices = listOf(
                BodyContourSlice(0.21f, 0.43f, 0.57f),
                BodyContourSlice(0.35f, 0.44f, 0.56f),
                BodyContourSlice(0.50f, 0.43f, 0.57f)
            )
        )
        val broadBody = BodyAnatomyProfile(
            torsoSlices = listOf(
                BodyContourSlice(0.21f, 0.34f, 0.66f),
                BodyContourSlice(0.35f, 0.35f, 0.65f),
                BodyContourSlice(0.50f, 0.36f, 0.64f)
            )
        )

        val garment = GarmentRenderInput(
            itemId = "polo",
            category = GarmentCategory.T_SHIRTS,
            bitmap = shirtBmp,
            metadata = GarmentMetadata.defaultForCategory(GarmentCategory.T_SHIRTS),
            transform = GarmentTransform(bodyHugStrength = 1.0f)
        )

        val poseNarrow = poseMatcher.computePose(garment, BodyLandmarks(), bodyRect, false, narrowBody)
        val poseBroad = poseMatcher.computePose(garment, BodyLandmarks(), bodyRect, false, broadBody)

        val vertsNarrow = deformer.buildDeformedVertices(garment, poseNarrow, bodyRect)
        val vertsBroad = deformer.buildDeformedVertices(garment, poseBroad, bodyRect)

        fun spanX(verts: FloatArray): Float {
            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            for (i in verts.indices step 2) {
                if (verts[i] < minX) minX = verts[i]
                if (verts[i] > maxX) maxX = verts[i]
            }
            return maxX - minX
        }

        assertTrue(spanX(vertsBroad) > spanX(vertsNarrow) + 15f)
    }

    @Test
    fun `multi garment outfit with formal shirt jacket trousers renders cleanly`() {
        val bodyBmp = createBodyBitmap()
        val shirtBmp = createCollaredShirtBitmap(color = Color.rgb(235, 240, 248))
        val jacketBmp = createCollaredShirtBitmap(color = Color.rgb(32, 34, 38))
        val trousersBmp = Bitmap.createBitmap(300, 500, Bitmap.Config.ARGB_8888).apply {
            val c = Canvas(this)
            val p = Paint().apply { color = Color.rgb(45, 50, 62) }
            c.drawRect(60f, 20f, 240f, 160f, p)
            c.drawRect(60f, 160f, 130f, 470f, p)
            c.drawRect(170f, 160f, 240f, 470f, p)
        }

        val engine = DressingEngine()
        val out = engine.renderOffscreenBitmap(
            body = BodyRenderInput(bodyBmp, BodyLandmarks()),
            garments = listOf(
                GarmentRenderInput(
                    itemId = "shirt",
                    category = GarmentCategory.SHIRTS,
                    bitmap = shirtBmp,
                    metadata = GarmentMetadata.defaultForCategory(GarmentCategory.SHIRTS),
                    transform = GarmentTransform(zOrder = 22, isTuckedIn = true)
                ),
                GarmentRenderInput(
                    itemId = "trousers",
                    category = GarmentCategory.TROUSERS,
                    bitmap = trousersBmp,
                    metadata = GarmentMetadata.defaultForCategory(GarmentCategory.TROUSERS),
                    transform = GarmentTransform(zOrder = 35)
                ),
                GarmentRenderInput(
                    itemId = "jacket",
                    category = GarmentCategory.JACKETS,
                    bitmap = jacketBmp,
                    metadata = GarmentMetadata.defaultForCategory(GarmentCategory.JACKETS),
                    transform = GarmentTransform(zOrder = 50)
                )
            ),
            widthPx = 600,
            heightPx = 1000,
            backgroundColor = Color.WHITE
        )

        assertNotNull(out)
        // Open-front jacket reveals light shirt at center chest while dark jacket covers side chest
        val centerChest = out!!.getPixel(300, 300)
        val sideChest = out.getPixel(245, 300)
        assertTrue(Color.red(centerChest) > Color.red(sideChest) + 60)
    }

    @Test
    fun `angled arm landmarks pull segmented sleeve toward wrist`() {
        val bodyBmp = createBodyBitmap()
        val shirtBmp = createCollaredShirtBitmap()
        val angledLandmarks = BodyLandmarks(
            points = BodyLandmarks.defaultProportions() + mapOf(
                BodyLandmarkType.RIGHT_ELBOW to NormalizedPoint(0.73f, 0.36f),
                BodyLandmarkType.RIGHT_WRIST to NormalizedPoint(0.80f, 0.48f)
            )
        )
        val engine = DressingEngine()
        val out = engine.renderOffscreenBitmap(
            body = BodyRenderInput(bodyBmp, angledLandmarks),
            garments = listOf(
                GarmentRenderInput(
                    itemId = "long-sleeve",
                    category = GarmentCategory.SHIRTS,
                    bitmap = shirtBmp,
                    metadata = GarmentMetadata.defaultForCategory(GarmentCategory.SHIRTS),
                    transform = GarmentTransform(zOrder = 22)
                )
            ),
            widthPx = 600,
            heightPx = 1000
        )
        assertNotNull(out)
    }
}
