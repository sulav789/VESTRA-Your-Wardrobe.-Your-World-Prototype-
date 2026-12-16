package com.vestra.core.imaging

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.vestra.core.model.GarmentAnchorType
import com.vestra.core.model.GarmentCategory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GarmentAndBodyAutoAnalyzerTest {

    private fun paint(): Paint = Paint().apply { isAntiAlias = false }

    @Test
    fun `garment auto analyzer recognizes collared formal shirt and sleeve wings`() {
        val bmp = Bitmap.createBitmap(300, 340, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)

        val shirtPaint = paint().apply { color = Color.rgb(220, 230, 245) }
        // Collar peaks flanking a recessed center neckline
        c.drawRect(112f, 24f, 134f, 58f, shirtPaint)
        c.drawRect(166f, 24f, 188f, 58f, shirtPaint)
        c.drawRect(134f, 44f, 166f, 65f, shirtPaint)
        // Torso
        c.drawRect(88f, 58f, 212f, 290f, shirtPaint)
        // Left & right long sleeves
        c.drawRect(22f, 62f, 88f, 210f, shirtPaint)
        c.drawRect(212f, 62f, 278f, 210f, shirtPaint)

        val result = GarmentAutoAnalyzer().analyze(bmp)
        assertEquals(GarmentCategory.SHIRTS, result.suggestedCategory)
        assertTrue(result.detectedMetadata.partLayout.hasCollaredNeckline)
        assertNotNull(result.detectedMetadata.anchors[GarmentAnchorType.NECK])
        assertNotNull(result.detectedMetadata.anchors[GarmentAnchorType.LEFT_ARMPIT])
        assertNotNull(result.detectedMetadata.anchors[GarmentAnchorType.RIGHT_SLEEVE_END])
    }

    @Test
    fun `garment auto analyzer recognizes trousers by lower leg bifurcation`() {
        val bmp = Bitmap.createBitmap(260, 360, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val denimPaint = paint().apply { color = Color.rgb(35, 55, 95) }
        // Waistband & hip block
        c.drawRect(70f, 30f, 190f, 130f, denimPaint)
        // Left & right trouser legs with central gap
        c.drawRect(70f, 130f, 118f, 330f, denimPaint)
        c.drawRect(142f, 130f, 190f, 330f, denimPaint)

        val result = GarmentAutoAnalyzer().analyze(bmp)
        assertTrue(
            result.suggestedCategory == GarmentCategory.TROUSERS ||
                result.suggestedCategory == GarmentCategory.JEANS
        )
    }

    @Test
    fun `garment auto analyzer recognizes dress silhouette`() {
        val bmp = Bitmap.createBitmap(240, 440, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val dressPaint = paint().apply { color = Color.rgb(150, 45, 65) }
        val path = Path().apply {
            moveTo(85f, 40f)
            lineTo(155f, 40f)
            lineTo(140f, 175f)
            lineTo(190f, 400f)
            lineTo(50f, 400f)
            lineTo(100f, 175f)
            close()
        }
        c.drawPath(path, dressPaint)

        val result = GarmentAutoAnalyzer().analyze(bmp)
        assertEquals(GarmentCategory.DRESSES, result.suggestedCategory)
    }

    @Test
    fun `body anatomy analyzer extracts neck width and torso contour slices from silhouette`() = runBlocking {
        val bmp = Bitmap.createBitmap(300, 600, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val skin = paint().apply { color = Color.rgb(215, 175, 145) }
        // Head & Neck
        c.drawOval(122f, 30f, 178f, 95f, skin)
        c.drawRect(136f, 92f, 164f, 130f, skin)
        // Shoulders & Torso
        c.drawRect(98f, 130f, 202f, 295f, skin)
        // Arms separated slightly from torso
        c.drawRect(65f, 145f, 88f, 300f, skin)
        c.drawRect(212f, 145f, 235f, 300f, skin)
        // Legs
        c.drawRect(108f, 295f, 142f, 550f, skin)
        c.drawRect(158f, 295f, 192f, 550f, skin)

        val analysis = BodyAnatomyAnalyzer().analyze(bmp)
        assertTrue(analysis.anatomyProfile.torsoSlices.isNotEmpty())
        assertTrue(analysis.anatomyProfile.neckRightX > analysis.anatomyProfile.neckLeftX)
        // Torso contour slice near chest should stay narrower than full outer arms (65..235 / 300)
        val midTorso = analysis.anatomyProfile.sliceAtY(0.35f)
        assertTrue(midTorso.width < 0.50f)
    }
}
