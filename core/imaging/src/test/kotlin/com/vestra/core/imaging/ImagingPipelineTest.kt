package com.vestra.core.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.vestra.core.model.GarmentCategory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImagingPipelineTest {

    private lateinit var context: Context
    private lateinit var fileStore: AssetFileStore
    private lateinit var processor: ImageImportProcessor

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fileStore = AssetFileStore(context)
        processor = ImageImportProcessor(context, fileStore)
    }

    @Test
    fun `analyzeAlphaAndBounds detects transparent background and tight foreground box`() {
        val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)
        val paint = Paint().apply { color = Color.rgb(30, 50, 90) }
        canvas.drawRect(25f, 20f, 75f, 80f, paint)

        val analysis = LocalImageAnalyzer.analyzeAlphaAndBounds(bmp)
        assertTrue(analysis.hasTransparentBackground)
        assertEquals(0.25f, analysis.contentBoundsLeft, 0.05f)
        assertEquals(0.20f, analysis.contentBoundsTop, 0.05f)
        assertEquals(0.75f, analysis.contentBoundsRight, 0.05f)
        assertEquals(0.80f, analysis.contentBoundsBottom, 0.05f)

        val color = LocalImageAnalyzer.detectPrimaryColor(bmp)
        assertEquals("Navy", color.colorName)
    }

    @Test
    fun `removeUniformBorderBackground clears solid white border while keeping garment`() {
        val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint().apply { color = Color.rgb(180, 40, 40) }
        canvas.drawRect(30f, 25f, 70f, 75f, paint)

        val cleaned = LocalImageAnalyzer.removeUniformBorderBackground(bmp)
        assertEquals(0, Color.alpha(cleaned.getPixel(2, 2)))
        assertEquals(255, Color.alpha(cleaned.getPixel(50, 50)))
    }

    @Test
    fun `importGarmentAsset handles corrupted files cleanly`() = runTest {
        val badFile = File(context.cacheDir, "corrupted.png").apply {
            writeText("not a valid image")
        }
        val result = processor.importGarmentAsset(Uri.fromFile(badFile), GarmentCategory.SHIRTS)
        assertTrue(result is ImageImportResult.Error)
        assertEquals(
            ImportFailureReason.UNSUPPORTED_OR_CORRUPTED,
            (result as ImageImportResult.Error).reason
        )
    }

    @Test
    fun `importGarmentAsset scales, seeds anchors, writes thumbnail, and cleans up orphans`() = runTest {
        val bmp = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.drawRect(40f, 30f, 160f, 270f, Paint().apply { color = Color.rgb(60, 100, 60) })

        val srcFile = File(context.cacheDir, "shirt_src.png")
        FileOutputStream(srcFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val result = processor.importGarmentAsset(
            sourceUri = Uri.fromFile(srcFile),
            category = GarmentCategory.T_SHIRTS,
            removeSolidBackground = true
        )
        assertTrue(result is ImageImportResult.Success)
        val imported = (result as ImageImportResult.Success).data
        assertTrue(fileStore.assetExists(imported.imageUri))
        assertTrue(fileStore.assetExists(imported.thumbnailUri))
        assertTrue(imported.metadata.hasTransparentBackground)

        // Orphan pruning keeps referenced files and removes unreferenced ones
        val orphan = fileStore.newGarmentAssetFile().apply { writeText("orphan") }
        val pruned = fileStore.pruneOrphanFiles(setOf(imported.imageUri, imported.thumbnailUri))
        assertTrue(pruned >= 1)
        assertFalse(orphan.exists())
        assertTrue(fileStore.assetExists(imported.imageUri))
    }
}
