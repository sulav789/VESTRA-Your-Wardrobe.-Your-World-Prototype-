package com.vestra.app.ui.studio

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vestra.app.export.ExportResult
import com.vestra.app.export.OutfitExportService
import com.vestra.core.data.repository.OutfitRepository
import com.vestra.core.data.repository.PreferencesRepository
import com.vestra.core.data.repository.ProfileRepository
import com.vestra.core.data.repository.WardrobeRepository
import com.vestra.core.imaging.AssetFileStore
import com.vestra.core.imaging.ImageImportProcessor
import com.vestra.core.imaging.StageBitmapCache
import com.vestra.core.model.BodyModel
import com.vestra.core.model.ClothingItem
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GarmentTransform
import com.vestra.core.model.LayerClassification
import com.vestra.core.model.OutfitGarment
import com.vestra.core.model.SavedOutfit
import com.vestra.dressing.engine.DressingEngine
import com.vestra.dressing.engine.GarmentRenderInput
import com.vestra.dressing.engine.TransformHistory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class StudioPreviewMode(val label: String) {
    FITTED("TPS Fitted"),
    FLAT_COMPARE("Flat Overlay"),
    RAW_BODY("Before (Body)")
}

data class StudioUiState(
    val bodyModel: BodyModel? = null,
    val bodyBitmap: Bitmap? = null,
    val isBodyMissing: Boolean = false,
    val wardrobeItems: List<ClothingItem> = emptyList(),
    val hangerCategoryFilter: GarmentCategory? = null,
    val queuedItemIds: List<String> = emptyList(),
    val appliedItemIds: List<String> = emptyList(),
    val transforms: Map<String, GarmentTransform> = emptyMap(),
    val loadedBitmaps: Map<String, Bitmap> = emptyMap(),
    val missingItemIds: Set<String> = emptySet(),
    val selectedItemId: String? = null,
    val activeOutfitId: String? = null,
    val activeOutfitName: String = "",
    val showLandmarkGuides: Boolean = false,
    val meshDeformationEnabled: Boolean = true,
    val previewMode: StudioPreviewMode = StudioPreviewMode.FITTED,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hasPendingChangesToApply: Boolean = false,
    val showSaveDialog: Boolean = false,
    val isSavingOrExporting: Boolean = false,
    val isRecalculatingFit: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val appliedRenderInputs: List<GarmentRenderInput>
        get() = appliedItemIds.mapNotNull { id ->
            val item = wardrobeItems.firstOrNull { it.id == id } ?: return@mapNotNull null
            val bmp = loadedBitmaps[id] ?: return@mapNotNull null
            if (bmp.isRecycled) return@mapNotNull null
            val tx = transforms[id] ?: GarmentTransform(zOrder = item.metadata.defaultZOrder)
            GarmentRenderInput(
                itemId = item.id,
                category = item.category,
                bitmap = bmp,
                metadata = item.metadata,
                transform = tx
            )
        }
}

class StudioViewModel(
    private val profileRepository: ProfileRepository,
    private val wardrobeRepository: WardrobeRepository,
    private val outfitRepository: OutfitRepository,
    private val preferencesRepository: PreferencesRepository,
    private val bitmapCache: StageBitmapCache,
    private val assetFileStore: AssetFileStore,
    private val imageImportProcessor: ImageImportProcessor,
    private val outfitExportService: OutfitExportService,
    val dressingEngine: DressingEngine
) : ViewModel() {

    private data class LocalStudioState(
        val hangerCategoryFilter: GarmentCategory? = null,
        val queuedItemIds: List<String> = emptyList(),
        val appliedItemIds: List<String> = emptyList(),
        val transforms: Map<String, GarmentTransform> = emptyMap(),
        val loadedBitmaps: Map<String, Bitmap> = emptyMap(),
        val bodyBitmap: Bitmap? = null,
        val isBodyMissing: Boolean = false,
        val missingItemIds: Set<String> = emptySet(),
        val selectedItemId: String? = null,
        val activeOutfitId: String? = null,
        val activeOutfitName: String = "",
        val showLandmarkGuides: Boolean = false,
        val meshDeformationEnabled: Boolean = true,
        val previewMode: StudioPreviewMode = StudioPreviewMode.FITTED,
        val showSaveDialog: Boolean = false,
        val isSavingOrExporting: Boolean = false,
        val isRecalculatingFit: Boolean = false,
        val statusMessage: String? = null,
        val errorMessage: String? = null
    )

    private val history = TransformHistory()
    private val localState = MutableStateFlow(LocalStudioState())
    private var lastLoadedBodyUri: String? = null
    private var autoAnalyzedBodyIds = mutableSetOf<String>()

    val uiState: StateFlow<StudioUiState> = combine(
        profileRepository.observeActiveBodyModel(),
        wardrobeRepository.observeAll(),
        preferencesRepository.observePreferences(),
        localState
    ) { bodyModel, wardrobe, prefs, local ->
        if (bodyModel != null && bodyModel.imageUri != lastLoadedBodyUri) {
            lastLoadedBodyUri = bodyModel.imageUri
            loadBodyBitmap(bodyModel)
        } else if (bodyModel == null && lastLoadedBodyUri != null) {
            lastLoadedBodyUri = null
            localState.update { it.copy(bodyBitmap = null, isBodyMissing = false) }
        }

        val validWardrobeIds = wardrobe.map { it.id }.toSet()
        val cleanApplied = local.appliedItemIds.filter { it in validWardrobeIds }
        val cleanQueued = local.queuedItemIds.filter { it in validWardrobeIds }

        StudioUiState(
            bodyModel = bodyModel,
            bodyBitmap = local.bodyBitmap,
            isBodyMissing = local.isBodyMissing,
            wardrobeItems = wardrobe,
            hangerCategoryFilter = local.hangerCategoryFilter,
            queuedItemIds = cleanQueued,
            appliedItemIds = cleanApplied,
            transforms = local.transforms,
            loadedBitmaps = local.loadedBitmaps,
            missingItemIds = local.missingItemIds,
            selectedItemId = local.selectedItemId?.takeIf { it in cleanApplied },
            activeOutfitId = local.activeOutfitId,
            activeOutfitName = local.activeOutfitName,
            showLandmarkGuides = local.showLandmarkGuides,
            meshDeformationEnabled = local.meshDeformationEnabled && prefs.autoMeshDeformationEnabled,
            previewMode = local.previewMode,
            canUndo = history.canUndo,
            canRedo = history.canRedo,
            hasPendingChangesToApply = cleanQueued.toSet() != cleanApplied.toSet(),
            showSaveDialog = local.showSaveDialog,
            isSavingOrExporting = local.isSavingOrExporting,
            isRecalculatingFit = local.isRecalculatingFit,
            statusMessage = local.statusMessage,
            errorMessage = local.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudioUiState()
    )

    private fun loadBodyBitmap(bodyModel: BodyModel) {
        viewModelScope.launch {
            if (!assetFileStore.assetExists(bodyModel.imageUri)) {
                localState.update {
                    it.copy(
                        bodyBitmap = null,
                        isBodyMissing = true,
                        errorMessage = "Body model file is missing from local storage. Re-import in Profile."
                    )
                }
                return@launch
            }
            val bmp = bitmapCache.getOrLoad(bodyModel.imageUri, maxEdgePx = 1280)
            localState.update {
                it.copy(
                    bodyBitmap = bmp,
                    isBodyMissing = bmp == null,
                    errorMessage = if (bmp == null) "Failed to decode body model bitmap." else null
                )
            }

            // Upgrade v1 body models automatically if anatomy slices were never extracted
            if (bmp != null &&
                !bodyModel.anatomyProfile.detectedByMlKit &&
                bodyModel.id !in autoAnalyzedBodyIds &&
                !bodyModel.landmarks.isUserCalibrated
            ) {
                autoAnalyzedBodyIds += bodyModel.id
                imageImportProcessor.analyzeExistingBodyBitmap(Uri.parse(bodyModel.imageUri))?.let { analysis ->
                    profileRepository.saveBodyModel(
                        bodyModel.copy(
                            landmarks = analysis.landmarks,
                            anatomyProfile = analysis.anatomyProfile,
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    fun onHangerCategorySelected(category: GarmentCategory?) {
        localState.update { it.copy(hangerCategoryFilter = category) }
    }

    fun onHangerGarmentClicked(item: ClothingItem) {
        localState.update { current ->
            val queue = current.queuedItemIds.toMutableList()
            if (item.id in queue) {
                queue.remove(item.id)
            } else {
                val wardrobeById = uiState.value.wardrobeItems.associateBy { it.id }
                val layer = item.metadata.layerClassification
                if (layer == LayerClassification.BOTTOM ||
                    layer == LayerClassification.FULL_BODY ||
                    layer == LayerClassification.FOOTWEAR
                ) {
                    queue.removeAll { existingId ->
                        wardrobeById[existingId]?.metadata?.layerClassification == layer
                    }
                }
                if (layer == LayerClassification.FULL_BODY) {
                    queue.removeAll { existingId ->
                        val l = wardrobeById[existingId]?.metadata?.layerClassification
                        l == LayerClassification.BASE_TOP || l == LayerClassification.BOTTOM
                    }
                }
                queue.add(item.id)
            }
            current.copy(
                queuedItemIds = queue,
                statusMessage = null,
                errorMessage = null
            )
        }
    }

    /**
     * Executes local 2D virtual try-on composition (TPS contour fitting + collar/sleeve segmentation
     * + multi-plane body occlusion) for all queued garments. Zero cloud calls.
     */
    fun applyQueuedOutfit() {
        val currentUi = uiState.value
        if (currentUi.bodyModel == null || currentUi.bodyBitmap == null) {
            localState.update {
                it.copy(errorMessage = "Import a digital body model in Profile before pressing APPLY.")
            }
            return
        }
        val queued = localState.value.queuedItemIds
        if (queued.isEmpty()) {
            localState.update {
                it.copy(
                    appliedItemIds = emptyList(),
                    selectedItemId = null,
                    statusMessage = "Cleared outfit garments from body preview."
                )
            }
            return
        }

        viewModelScope.launch {
            val wardrobeById = currentUi.wardrobeItems.associateBy { it.id }
            val loaded = localState.value.loadedBitmaps.toMutableMap()
            val missing = mutableSetOf<String>()
            val newTransforms = localState.value.transforms.toMutableMap()

            queued.forEach { id ->
                val item = wardrobeById[id] ?: return@forEach
                if (!assetFileStore.assetExists(item.imageUri)) {
                    missing += id
                    return@forEach
                }
                val bmp = loaded[id]?.takeIf { !it.isRecycled }
                    ?: bitmapCache.getOrLoad(item.imageUri, maxEdgePx = 1280)
                if (bmp == null) {
                    missing += id
                } else {
                    loaded[id] = bmp
                    if (id !in newTransforms) {
                        newTransforms[id] = GarmentTransform(zOrder = item.metadata.defaultZOrder)
                    }
                }
            }

            val applicableIds = queued.filter { it !in missing && loaded[it] != null }
            localState.update {
                it.copy(
                    appliedItemIds = applicableIds,
                    transforms = newTransforms,
                    loadedBitmaps = loaded,
                    missingItemIds = missing,
                    previewMode = StudioPreviewMode.FITTED,
                    selectedItemId = it.selectedItemId?.takeIf { sel -> sel in applicableIds }
                        ?: applicableIds.lastOrNull(),
                    statusMessage = if (missing.isEmpty()) {
                        "Auto-fitted ${applicableIds.size} piece(s) to body contours."
                    } else {
                        "Fitted ${applicableIds.size} pieces; ${missing.size} missing file(s) skipped."
                    },
                    errorMessage = null
                )
            }
        }
    }

    /**
     * Re-analyzes body landmarks/contours and garment part segmentation, then resets
     * transforms to fresh automatic TPS fit.
     */
    fun recalculateAutoFit() {
        val currentUi = uiState.value
        val body = currentUi.bodyModel ?: return
        viewModelScope.launch {
            history.recordBeforeChange(localState.value.transforms)
            localState.update { it.copy(isRecalculatingFit = true, errorMessage = null) }

            imageImportProcessor.analyzeExistingBodyBitmap(Uri.parse(body.imageUri))?.let { analysis ->
                profileRepository.saveBodyModel(
                    body.copy(
                        landmarks = analysis.landmarks,
                        anatomyProfile = analysis.anatomyProfile,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
            }

            val wardrobeById = currentUi.wardrobeItems.associateBy { it.id }
            val resetTransforms = localState.value.transforms.toMutableMap()
            localState.value.appliedItemIds.forEach { id ->
                val item = wardrobeById[id] ?: return@forEach
                imageImportProcessor.analyzeExistingGarmentBitmap(
                    uri = Uri.parse(item.imageUri),
                    hintedCategory = item.category
                )?.let { rec ->
                    wardrobeRepository.saveItem(
                        item.copy(
                            metadata = rec.detectedMetadata,
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                    )
                }
                resetTransforms[id] = GarmentTransform(zOrder = item.metadata.defaultZOrder)
            }

            localState.update {
                it.copy(
                    isRecalculatingFit = false,
                    transforms = resetTransforms,
                    previewMode = StudioPreviewMode.FITTED,
                    statusMessage = "Recalculated body contours, garment parts, and TPS fit."
                )
            }
        }
    }

    fun setPreviewMode(mode: StudioPreviewMode) {
        localState.update { it.copy(previewMode = mode) }
    }

    fun restoreSavedOutfit(outfitId: String) {
        viewModelScope.launch {
            val saved = outfitRepository.getOutfitById(outfitId) ?: run {
                localState.update { it.copy(errorMessage = "Saved outfit could not be found.") }
                return@launch
            }
            val wardrobeById = wardrobeRepository.getByIdMapFallback(saved.garments.map { it.clothingItemId })
            val loaded = mutableMapOf<String, Bitmap>()
            val missing = mutableSetOf<String>()
            val restoredIds = mutableListOf<String>()
            val restoredTransforms = mutableMapOf<String, GarmentTransform>()

            saved.garments.forEach { og ->
                val item = wardrobeById[og.clothingItemId] ?: return@forEach
                restoredTransforms[og.clothingItemId] = og.transform
                if (!assetFileStore.assetExists(item.imageUri)) {
                    missing += og.clothingItemId
                    return@forEach
                }
                val bmp = bitmapCache.getOrLoad(item.imageUri, maxEdgePx = 1280)
                if (bmp != null) {
                    loaded[og.clothingItemId] = bmp
                    restoredIds += og.clothingItemId
                } else {
                    missing += og.clothingItemId
                }
            }

            history.clear()
            localState.update {
                it.copy(
                    queuedItemIds = restoredIds,
                    appliedItemIds = restoredIds,
                    transforms = restoredTransforms,
                    loadedBitmaps = it.loadedBitmaps + loaded,
                    missingItemIds = missing,
                    previewMode = StudioPreviewMode.FITTED,
                    selectedItemId = restoredIds.firstOrNull(),
                    activeOutfitId = saved.id,
                    activeOutfitName = saved.name,
                    statusMessage = "Restored \"${saved.name}\" with saved layer transforms.",
                    errorMessage = if (missing.isNotEmpty()) {
                        "${missing.size} garment file(s) from this outfit are missing."
                    } else null
                )
            }
        }
    }

    private suspend fun WardrobeRepository.getByIdMapFallback(ids: List<String>): Map<String, ClothingItem> {
        val map = mutableMapOf<String, ClothingItem>()
        ids.forEach { id ->
            getById(id)?.let { map[id] = it }
        }
        return map
    }

    fun selectAppliedGarment(itemId: String?) {
        localState.update { it.copy(selectedItemId = itemId) }
    }

    fun beginGestureEdit() {
        history.recordBeforeChange(localState.value.transforms)
    }

    fun applyGestureDelta(
        itemId: String,
        deltaOffsetXNorm: Float,
        deltaOffsetYNorm: Float,
        scaleFactor: Float,
        deltaRotationDeg: Float
    ) {
        val wardrobeItem = uiState.value.wardrobeItems.firstOrNull { it.id == itemId } ?: return
        localState.update { current ->
            val tx = current.transforms[itemId] ?: GarmentTransform(zOrder = wardrobeItem.metadata.defaultZOrder)
            val updated = tx.copy(
                offsetX = (tx.offsetX + deltaOffsetXNorm).coerceIn(-0.6f, 0.6f),
                offsetY = (tx.offsetY + deltaOffsetYNorm).coerceIn(-0.6f, 0.6f),
                scaleX = (tx.scaleX * scaleFactor).coerceIn(0.4f, 2.5f),
                scaleY = (tx.scaleY * scaleFactor).coerceIn(0.4f, 2.5f),
                rotationDegrees = ((tx.rotationDegrees + deltaRotationDeg) % 360f).coerceIn(-45f, 45f),
                isManuallyAdjusted = true
            )
            current.copy(transforms = current.transforms + (itemId to updated))
        }
    }

    fun updateSelectedTransform(recordHistory: Boolean = true, updater: (GarmentTransform) -> GarmentTransform) {
        val selectedId = localState.value.selectedItemId ?: return
        val item = uiState.value.wardrobeItems.firstOrNull { it.id == selectedId } ?: return
        if (recordHistory) {
            history.recordBeforeChange(localState.value.transforms)
        }
        localState.update { current ->
            val existing = current.transforms[selectedId]
                ?: GarmentTransform(zOrder = item.metadata.defaultZOrder)
            val next = updater(existing).copy(isManuallyAdjusted = true)
            current.copy(transforms = current.transforms + (selectedId to next))
        }
    }

    fun resetSelectedGarment() {
        val selectedId = localState.value.selectedItemId ?: return
        val item = uiState.value.wardrobeItems.firstOrNull { it.id == selectedId } ?: return
        history.recordBeforeChange(localState.value.transforms)
        localState.update { current ->
            current.copy(
                transforms = current.transforms + (
                    selectedId to GarmentTransform(zOrder = item.metadata.defaultZOrder)
                    ),
                statusMessage = "Reset \"${item.name}\" to automatic TPS fit."
            )
        }
    }

    fun resetAllTransforms() {
        val applied = localState.value.appliedItemIds
        if (applied.isEmpty()) return
        history.recordBeforeChange(localState.value.transforms)
        val wardrobeById = uiState.value.wardrobeItems.associateBy { it.id }
        val resetMap = localState.value.transforms.toMutableMap()
        applied.forEach { id ->
            val z = wardrobeById[id]?.metadata?.defaultZOrder ?: 20
            resetMap[id] = GarmentTransform(zOrder = z)
        }
        localState.update {
            it.copy(
                transforms = resetMap,
                previewMode = StudioPreviewMode.FITTED,
                statusMessage = "Reset all garments to automatic TPS fit."
            )
        }
    }

    fun undo() {
        val restored = history.undo(localState.value.transforms) ?: return
        localState.update { it.copy(transforms = restored, statusMessage = "Undid last adjustment.") }
    }

    fun redo() {
        val restored = history.redo(localState.value.transforms) ?: return
        localState.update { it.copy(transforms = restored, statusMessage = "Redid adjustment.") }
    }

    fun toggleLandmarkGuides() {
        localState.update { it.copy(showLandmarkGuides = !it.showLandmarkGuides) }
    }

    fun toggleMeshDeformation() {
        localState.update { it.copy(meshDeformationEnabled = !it.meshDeformationEnabled) }
    }

    fun openSaveOutfitDialog() {
        if (localState.value.appliedItemIds.isEmpty()) {
            localState.update { it.copy(errorMessage = "Apply at least one garment before saving an outfit.") }
            return
        }
        localState.update { it.copy(showSaveDialog = true) }
    }

    fun dismissSaveDialog() {
        localState.update { it.copy(showSaveDialog = false) }
    }

    fun saveOutfit(outfitName: String) {
        val cleanName = outfitName.trim()
        if (cleanName.isEmpty()) {
            localState.update { it.copy(errorMessage = "Enter a name for this outfit.") }
            return
        }
        val state = uiState.value
        val bodyModel = state.bodyModel ?: run {
            localState.update { it.copy(errorMessage = "Body model is required to save outfit.") }
            return
        }
        val wardrobeById = state.wardrobeItems.associateBy { it.id }
        val pairs = state.appliedItemIds.mapNotNull { id ->
            val item = wardrobeById[id] ?: return@mapNotNull null
            val tx = state.transforms[id] ?: GarmentTransform(zOrder = item.metadata.defaultZOrder)
            item to tx
        }
        if (pairs.isEmpty()) return

        viewModelScope.launch {
            localState.update { it.copy(isSavingOrExporting = true, showSaveDialog = false) }
            val previewResult = outfitExportService.renderAndSavePreview(
                bodyModel = bodyModel,
                garments = pairs,
                useMeshDeformation = state.meshDeformationEnabled
            )
            val previewUri = (previewResult as? ExportResult.Success)?.uriString

            val now = System.currentTimeMillis()
            val outfitId = localState.value.activeOutfitId ?: UUID.randomUUID().toString()
            val outfit = SavedOutfit(
                id = outfitId,
                name = cleanName,
                bodyModelId = bodyModel.id,
                previewImageUri = previewUri,
                garments = pairs.map { (item, tx) ->
                    OutfitGarment(
                        outfitId = outfitId,
                        clothingItemId = item.id,
                        transform = tx
                    )
                },
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
            outfitRepository.saveOutfit(outfit)
            localState.update {
                it.copy(
                    isSavingOrExporting = false,
                    activeOutfitId = outfitId,
                    activeOutfitName = cleanName,
                    statusMessage = "Saved \"$cleanName\" locally."
                )
            }
        }
    }

    fun exportOutfitToUri(destinationUri: Uri) {
        val state = uiState.value
        val bodyModel = state.bodyModel ?: run {
            localState.update { it.copy(errorMessage = "Import a body model before exporting.") }
            return
        }
        val wardrobeById = state.wardrobeItems.associateBy { it.id }
        val pairs = state.appliedItemIds.mapNotNull { id ->
            val item = wardrobeById[id] ?: return@mapNotNull null
            val tx = state.transforms[id] ?: GarmentTransform(zOrder = item.metadata.defaultZOrder)
            item to tx
        }
        if (pairs.isEmpty()) {
            localState.update { it.copy(errorMessage = "Apply at least one garment before exporting.") }
            return
        }

        viewModelScope.launch {
            localState.update { it.copy(isSavingOrExporting = true, errorMessage = null) }
            when (
                val result = outfitExportService.exportToDestinationUri(
                    destinationUri = destinationUri,
                    bodyModel = bodyModel,
                    garments = pairs,
                    useMeshDeformation = state.meshDeformationEnabled
                )
            ) {
                is ExportResult.Error -> {
                    localState.update {
                        it.copy(isSavingOrExporting = false, errorMessage = result.message)
                    }
                }
                is ExportResult.Success -> {
                    localState.update {
                        it.copy(
                            isSavingOrExporting = false,
                            statusMessage = "Exported outfit image offline."
                        )
                    }
                }
            }
        }
    }

    class Factory(
        private val profileRepository: ProfileRepository,
        private val wardrobeRepository: WardrobeRepository,
        private val outfitRepository: OutfitRepository,
        private val preferencesRepository: PreferencesRepository,
        private val bitmapCache: StageBitmapCache,
        private val assetFileStore: AssetFileStore,
        private val imageImportProcessor: ImageImportProcessor,
        private val outfitExportService: OutfitExportService,
        private val dressingEngine: DressingEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StudioViewModel(
                profileRepository = profileRepository,
                wardrobeRepository = wardrobeRepository,
                outfitRepository = outfitRepository,
                preferencesRepository = preferencesRepository,
                bitmapCache = bitmapCache,
                assetFileStore = assetFileStore,
                imageImportProcessor = imageImportProcessor,
                outfitExportService = outfitExportService,
                dressingEngine = dressingEngine
            ) as T
        }
    }
}
