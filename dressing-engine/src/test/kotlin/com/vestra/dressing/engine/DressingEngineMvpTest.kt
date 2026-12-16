package com.vestra.dressing.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
class DressingEngineMvpTest {

    private fun solidBitmap(w: Int, h: Int, color: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { this.color = color })
        return bmp
    }

    @Test
    fun `anchor matcher places shirt neck on body neck and scales proportionally`() {
        val bodyBmp = solidBitmap(600, 1000, Color.LTGRAY)
        val shirtBmp = solidBitmap(400, 500, Color.BLUE)
        val engine = DressingEngine()
        val viewport = StageViewport(1080, 1920)
        val landmarks = BodyLandmarks()

        val shirt = GarmentRenderInput(
            itemId = "shirt-1",
            category = GarmentCategory.SHIRTS,
            bitmap = shirtBmp,
            metadata = GarmentMetadata.defaultForCategory(GarmentCategory.SHIRTS),
            transform = GarmentTransform(zOrder = GarmentCategory.SHIRTS.defaultZOrder)
        )

        val (bodyRect, slots) = engine.buildRenderPlan(
            body = BodyRenderInput(bodyBmp, landmarks),
            garments = listOf(shirt),
            viewport = viewport
        )

        val garmentSlot = slots.first { it.kind == DressingLayerKind.GARMENT }
        val pose = garmentSlot.pose!!
        val expectedNeckX = bodyRect.left + landmarks.pointOrDefault(BodyLandmarkType.NECK_CENTER).x * bodyRect.width()
        val expectedNeckY = bodyRect.top + landmarks.pointOrDefault(BodyLandmarkType.NECK_CENTER).y * bodyRect.height()

        assertEquals(expectedNeckX, pose.targetStageX, 1.5f)
        assertEquals(expectedNeckY, pose.targetStageY, 1.5f)
        assertTrue(pose.scaleX > 0.2f && pose.scaleY > 0.2f)
    }

    @Test
    fun `layer ordering places tucked shirt beneath trousers and jacket on top`() {
        val bodyBmp = solidBitmap(600, 1000, Color.LTGRAY)
        val shirtBmp = solidBitmap(300, 400, Color.WHITE)
        val trousersBmp = solidBitmap(300, 600, Color.DKGRAY)
        val jacketBmp = solidBitmap(350, 450, Color.BLACK)

        val engine = DressingEngine()
        val viewport = StageViewport(800, 1200)

        val shirt = GarmentRenderInput(
            itemId = "shirt",
            category = GarmentCategory.SHIRTS,
            bitmap = shirtBmp,
            metadata = GarmentMetadata.defaultForCategory(GarmentCategory.SHIRTS),
            transform = GarmentTransform(zOrder = 22, isTuckedIn = true)
        )
        val trousers = GarmentRenderInput(
            itemId = "trousers",
            category = GarmentCategory.TROUSERS,
            bitmap = trousersBmp,
            metadata = GarmentMetadata.defaultForCategory(GarmentCategory.TROUSERS),
            transform = GarmentTransform(zOrder = 35)
        )
        val jacket = GarmentRenderInput(
            itemId = "jacket",
            category = GarmentCategory.JACKETS,
            bitmap = jacketBmp,
            metadata = GarmentMetadata.defaultForCategory(GarmentCategory.JACKETS),
            transform = GarmentTransform(zOrder = 50)
        )

        val (_, slots) = engine.buildRenderPlan(
            body = BodyRenderInput(bodyBmp, BodyLandmarks()),
            garments = listOf(jacket, trousers, shirt),
            viewport = viewport
        )

        val order = slots.map { it.garment?.itemId ?: "body" }
        assertEquals(listOf("body", "shirt", "trousers", "jacket"), order)
    }

    @Test
    fun `offscreen render produces valid non-transparent outfit bitmap`() {
        val bodyBmp = solidBitmap(400, 800, Color.rgb(210, 180, 150))
        val teeBmp = solidBitmap(300, 350, Color.rgb(40, 80, 130))
        val engine = DressingEngine()

        val rendered = engine.renderOffscreenBitmap(
            body = BodyRenderInput(bodyBmp, BodyLandmarks()),
            garments = listOf(
                GarmentRenderInput(
                    itemId = "tee",
                    category = GarmentCategory.T_SHIRTS,
                    bitmap = teeBmp,
                    metadata = GarmentMetadata.defaultForCategory(GarmentCategory.T_SHIRTS),
                    transform = GarmentTransform(zOrder = 20)
                )
            ),
            widthPx = 600,
            heightPx = 1000,
            backgroundColor = Color.WHITE
        )

        assertNotNull(rendered)
        assertEquals(600, rendered!!.width)
        assertEquals(1000, rendered.height)
        val centerPixel = rendered.getPixel(300, 300)
        assertEquals(255, Color.alpha(centerPixel))
    }

    @Test
    fun `tilted body shoulders produce bounded non-zero rotation`() {
        val bodyBmp = solidBitmap(500, 900, Color.LTGRAY)
        val shirtBmp = solidBitmap(400, 500, Color.RED)
        val engine = DressingEngine()
        val tilted = BodyLandmarks(
            points = BodyLandmarks.defaultProportions() + mapOf(
                BodyLandmarkType.LEFT_SHOULDER to NormalizedPoint(0.39f, 0.21f),
                BodyLandmarkType.RIGHT_SHOULDER to NormalizedPoint(0.61f, 0.25f)
            )
        )
        val (_, slots) = engine.buildRenderPlan(
            body = BodyRenderInput(bodyBmp, tilted),
            garments = listOf(
                GarmentRenderInput(
                    itemId = "shirt",
                    category = GarmentCategory.SHIRTS,
                    bitmap = shirtBmp,
                    metadata = GarmentMetadata.defaultForCategory(GarmentCategory.SHIRTS),
                    transform = GarmentTransform()
                )
            ),
            viewport = StageViewport(800, 1200)
        )
        val pose = slots.first { it.kind == DressingLayerKind.GARMENT }.pose!!
        assertTrue(pose.rotationDegrees > 1f)
    }
}
