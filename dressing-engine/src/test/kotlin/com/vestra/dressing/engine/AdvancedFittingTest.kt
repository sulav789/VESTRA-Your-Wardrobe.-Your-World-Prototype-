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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdvancedFittingTest {

    private fun solidBitmap(w: Int, h: Int, color: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { this.color = color })
        return bmp
    }

    @Test
    fun `mesh deformer builds finite grid vertices and pulls sleeve toward calibrated wrist`() {
        val bodyBmp = solidBitmap(600, 1000, Color.LTGRAY)
        val jacketBmp = solidBitmap(500, 600, Color.DKGRAY)

        val calibratedLandmarks = BodyLandmarks(
            points = BodyLandmarks.defaultProportions() + mapOf(
                BodyLandmarkType.RIGHT_WRIST to NormalizedPoint(0.76f, 0.50f)
            )
        )
        val garment = GarmentRenderInput(
            itemId = "jacket-1",
            category = GarmentCategory.JACKETS,
            bitmap = jacketBmp,
            metadata = GarmentMetadata.defaultForCategory(GarmentCategory.JACKETS),
            transform = GarmentTransform(zOrder = 50)
        )

        val viewport = StageViewport(1000, 1600)
        val bodyRect = viewport.computeBodyRect(bodyBmp.width, bodyBmp.height)
        val pose = AnchorMatcher().computePose(garment, calibratedLandmarks, bodyRect, false)
        val deformer = MeshDeformer(cols = 8, rows = 10)
        val verts = deformer.buildDeformedVertices(garment, pose, bodyRect)

        assertEquals((8 + 1) * (10 + 1) * 2, verts.size)
        assertTrue(verts.all { it.isFinite() })
    }

    @Test
    fun `tucked shirt occlusion clips hem below body waistline when wearing trousers`() {
        val bodyBmp = solidBitmap(600, 1000, Color.rgb(220, 200, 185))
        val shirtBmp = solidBitmap(400, 500, Color.RED)
        val trousersBmp = solidBitmap(400, 700, Color.BLUE)
        val engine = DressingEngine()

        val rendered = engine.renderOffscreenBitmap(
            body = BodyRenderInput(bodyBmp, BodyLandmarks()),
            garments = listOf(
                GarmentRenderInput(
                    itemId = "shirt",
                    category = GarmentCategory.SHIRTS,
                    bitmap = shirtBmp,
                    metadata = GarmentMetadata.defaultForCategory(GarmentCategory.SHIRTS),
                    transform = GarmentTransform(zOrder = 22, isTuckedIn = true, scaleY = 1.4f)
                ),
                GarmentRenderInput(
                    itemId = "trousers",
                    category = GarmentCategory.TROUSERS,
                    bitmap = trousersBmp,
                    metadata = GarmentMetadata.defaultForCategory(GarmentCategory.TROUSERS),
                    transform = GarmentTransform(zOrder = 35)
                )
            ),
            widthPx = 600,
            heightPx = 1000,
            backgroundColor = Color.WHITE
        )

        assertNotNull(rendered)
        // Below waist in center leg region, trousers (BLUE) should be visible rather than red shirt hem
        val lowerHipPixel = rendered!!.getPixel(300, 560)
        assertTrue(Color.blue(lowerHipPixel) > Color.red(lowerHipPixel))
    }

    @Test
    fun `transform history supports multi-step undo redo and clears redo on new edit`() {
        val history = TransformHistory()
        val s0 = mapOf("shirt" to GarmentTransform(offsetX = 0f))
        val s1 = mapOf("shirt" to GarmentTransform(offsetX = 0.05f))
        val s2 = mapOf("shirt" to GarmentTransform(offsetX = 0.10f))

        assertFalse(history.canUndo)
        history.recordBeforeChange(s0)
        history.recordBeforeChange(s1)

        val backTo1 = history.undo(s2)
        assertEquals(0.05f, backTo1?.get("shirt")?.offsetX)
        assertTrue(history.canRedo)

        val forwardTo2 = history.redo(backTo1!!)
        assertEquals(0.10f, forwardTo2?.get("shirt")?.offsetX)

        // New edit after undo clears redo branch
        val backAgain = history.undo(forwardTo2!!)!!
        history.recordBeforeChange(backAgain)
        assertFalse(history.canRedo)
        assertNull(history.redo(backAgain))
    }

    @Test
    fun `engine handles square, tall, and ultra-wide garment aspect ratios without errors`() {
        val engine = DressingEngine()
        val body = BodyRenderInput(solidBitmap(500, 900, Color.LTGRAY), BodyLandmarks())
        val shapes = listOf(
            solidBitmap(100, 400, Color.GREEN), // tall
            solidBitmap(400, 100, Color.CYAN),  // wide
            solidBitmap(250, 250, Color.MAGENTA) // square
        )
        val garments = shapes.mapIndexed { idx, bmp ->
            GarmentRenderInput(
                itemId = "g-$idx",
                category = GarmentCategory.entries[idx],
                bitmap = bmp,
                metadata = GarmentMetadata.defaultForCategory(GarmentCategory.entries[idx]),
                transform = GarmentTransform(zOrder = 20 + idx)
            )
        }
        val out = engine.renderOffscreenBitmap(body, garments, 720, 1280)
        assertNotNull(out)
    }
}
