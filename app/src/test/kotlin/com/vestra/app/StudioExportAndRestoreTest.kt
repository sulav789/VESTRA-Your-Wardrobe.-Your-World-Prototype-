package com.vestra.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.vestra.app.export.ExportResult
import com.vestra.app.export.OutfitExportService
import com.vestra.app.ui.studio.StudioViewModel
import com.vestra.core.data.VestraDataStore
import com.vestra.core.imaging.AssetFileStore
import com.vestra.core.imaging.ImageImportProcessor
import com.vestra.core.imaging.StageBitmapCache
import com.vestra.core.model.BodyLandmarks
import com.vestra.core.model.BodyModel
import com.vestra.core.model.ClothingItem
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GarmentMetadata
import com.vestra.core.model.GarmentTransform
import com.vestra.core.model.UserProfile
import com.vestra.dressing.engine.DressingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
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
import java.util.concurrent.Executors

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioExportAndRestoreTest {

    private val mainExecutor = Executors.newSingleThreadExecutor()
    private val mainDispatcher = mainExecutor.asCoroutineDispatcher()
    private lateinit var context: Context
    private lateinit var dataStore: VestraDataStore
    private lateinit var fileStore: AssetFileStore
    private lateinit var imageImportProcessor: ImageImportProcessor
    private lateinit var bitmapCache: StageBitmapCache
    private lateinit var exportService: OutfitExportService
    private lateinit var dressingEngine: DressingEngine

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        context = ApplicationProvider.getApplicationContext()
        dataStore = VestraDataStore(context)
        fileStore = AssetFileStore(context)
        imageImportProcessor = ImageImportProcessor(context, fileStore)
        bitmapCache = StageBitmapCache(context, fileStore)
        dressingEngine = DressingEngine()
        exportService = OutfitExportService(context, fileStore, bitmapCache, dressingEngine)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        mainExecutor.shutdownNow()
    }

    private fun createLocalPng(file: File, w: Int, h: Int, color: Int): String {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { this.color = color })
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return fileStore.toLocalUriString(file)
    }

    @Test
    fun `apply save restore and offline export preserve exact outfit transforms`() = runBlocking {
        val now = 10_000L
        dataStore.profileRepository.saveProfile(
            UserProfile(
                displayName = "TestUser",
                heightCm = 172.0,
                weightKg = 64.0,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        )
        val bodyUri = createLocalPng(fileStore.newBodyAssetFile(), 400, 800, Color.LTGRAY)
        val body = BodyModel(
            id = "body-test",
            imageUri = bodyUri,
            imageWidth = 400,
            imageHeight = 800,
            hasTransparentBackground = false,
            landmarks = BodyLandmarks(),
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        dataStore.profileRepository.saveBodyModel(body)

        val shirtUri = createLocalPng(fileStore.newGarmentAssetFile(), 300, 350, Color.BLUE)
        val shirt = ClothingItem(
            id = "shirt-test",
            name = "Oxford Blue",
            category = GarmentCategory.SHIRTS,
            imageUri = shirtUri,
            imageWidth = 300,
            imageHeight = 350,
            primaryColorName = "Blue",
            metadata = GarmentMetadata.defaultForCategory(GarmentCategory.SHIRTS),
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        dataStore.wardrobeRepository.saveItem(shirt)

        val studioVm = StudioViewModel(
            profileRepository = dataStore.profileRepository,
            wardrobeRepository = dataStore.wardrobeRepository,
            outfitRepository = dataStore.outfitRepository,
            preferencesRepository = dataStore.preferencesRepository,
            bitmapCache = bitmapCache,
            assetFileStore = fileStore,
            imageImportProcessor = imageImportProcessor,
            outfitExportService = exportService,
            dressingEngine = dressingEngine
        )
        val collectJob = launch { studioVm.uiState.collect {} }

        withTimeout(5_000) {
            studioVm.uiState.first { it.bodyBitmap != null && it.wardrobeItems.isNotEmpty() }
        }

        studioVm.onHangerGarmentClicked(shirt)
        withTimeout(5_000) {
            studioVm.uiState.first { "shirt-test" in it.queuedItemIds }
        }

        studioVm.applyQueuedOutfit()
        withTimeout(5_000) {
            studioVm.uiState.first { it.appliedItemIds == listOf("shirt-test") }
        }

        // Manual adjustment + Undo/Redo
        studioVm.selectAppliedGarment("shirt-test")
        studioVm.updateSelectedTransform { it.copy(offsetX = 0.08f, rotationDegrees = 6f, isTuckedIn = true) }
        withTimeout(5_000) {
            studioVm.uiState.first { (it.transforms["shirt-test"]?.offsetX ?: 0f) > 0.05f }
        }

        studioVm.undo()
        withTimeout(5_000) {
            studioVm.uiState.first { (it.transforms["shirt-test"]?.offsetX ?: -1f) == 0f }
        }

        studioVm.redo()
        withTimeout(5_000) {
            studioVm.uiState.first { (it.transforms["shirt-test"]?.offsetX ?: 0f) > 0.05f }
        }

        // Save outfit locally
        studioVm.saveOutfit("Studio Look 1")
        val saved = withTimeout(5_000) {
            dataStore.outfitRepository.observeAllOutfits().first { it.isNotEmpty() }
        }
        assertEquals(1, saved.size)
        val outfitId = saved.first().id
        assertTrue(saved.first().previewImageUri != null)
        assertTrue(fileStore.assetExists(saved.first().previewImageUri))

        // Restore into a fresh StudioViewModel and confirm exact transforms are preserved
        val freshStudioVm = StudioViewModel(
            profileRepository = dataStore.profileRepository,
            wardrobeRepository = dataStore.wardrobeRepository,
            outfitRepository = dataStore.outfitRepository,
            preferencesRepository = dataStore.preferencesRepository,
            bitmapCache = bitmapCache,
            assetFileStore = fileStore,
            imageImportProcessor = imageImportProcessor,
            outfitExportService = exportService,
            dressingEngine = dressingEngine
        )
        val collectJob2 = launch { freshStudioVm.uiState.collect {} }
        withTimeout(5_000) {
            freshStudioVm.uiState.first { it.bodyBitmap != null && it.wardrobeItems.isNotEmpty() }
        }

        freshStudioVm.restoreSavedOutfit(outfitId)
        val restoredState = withTimeout(5_000) {
            freshStudioVm.uiState.first { it.appliedItemIds == listOf("shirt-test") }
        }
        val restoredTx = restoredState.transforms["shirt-test"]
        assertEquals(0.08f, restoredTx?.offsetX ?: 0f, 0.001f)
        assertEquals(6f, restoredTx?.rotationDegrees ?: 0f, 0.001f)
        assertTrue(restoredTx?.isTuckedIn == true)

        // Offline export to destination file URI
        val exportFile = File(context.cacheDir, "exported_look.png")
        val exportRes = exportService.exportToDestinationUri(
            destinationUri = Uri.fromFile(exportFile),
            bodyModel = body,
            garments = listOf(shirt to (restoredTx ?: GarmentTransform())),
            useMeshDeformation = true
        )
        assertTrue(exportRes is ExportResult.Success)
        assertTrue(exportFile.exists() && exportFile.length() > 100L)
        assertFalse(studioVm.uiState.value.isBodyMissing)

        collectJob.cancel()
        collectJob2.cancel()
    }
}
