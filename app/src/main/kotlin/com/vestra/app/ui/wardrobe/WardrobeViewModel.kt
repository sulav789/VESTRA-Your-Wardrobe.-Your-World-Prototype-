package com.vestra.app.ui.wardrobe

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vestra.core.data.prompt.ExternalPromptBuilder
import com.vestra.core.data.repository.WardrobeRepository
import com.vestra.core.imaging.AssetFileStore
import com.vestra.core.imaging.ImageImportProcessor
import com.vestra.core.imaging.ImageImportResult
import com.vestra.core.model.ClothingItem
import com.vestra.core.model.FrontOpeningMetadata
import com.vestra.core.model.GarmentAnchorType
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GarmentMeasurements
import com.vestra.core.model.GarmentMetadata
import com.vestra.core.model.LayerClassification
import com.vestra.core.model.NormalizedPoint
import com.vestra.core.model.WardrobeSortOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class GarmentDraftState(
    val editingItemId: String? = null,
    val name: String = "",
    val category: GarmentCategory = GarmentCategory.T_SHIRTS,
    val imageUri: String? = null,
    val thumbnailUri: String? = null,
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val colorName: String = "",
    val colorHex: Long? = null,
    val sizeLabel: String = "",
    val chestCmInput: String = "",
    val shoulderCmInput: String = "",
    val waistCmInput: String = "",
    val lengthCmInput: String = "",
    val layerClassification: LayerClassification = GarmentCategory.T_SHIRTS.defaultLayer,
    val isTuckable: Boolean = GarmentCategory.T_SHIRTS.isTuckable,
    val removeSolidBgOnImport: Boolean = true,
    val autoDetectCategoryOnImport: Boolean = true,
    val detectedSummary: String? = null,
    val metadata: GarmentMetadata = GarmentMetadata.defaultForCategory(GarmentCategory.T_SHIRTS),
    val errorMessage: String? = null
)

data class WardrobeUiState(
    val allItems: List<ClothingItem> = emptyList(),
    val filteredItems: List<ClothingItem> = emptyList(),
    val missingAssetIds: Set<String> = emptySet(),
    val searchQuery: String = "",
    val selectedCategory: GarmentCategory? = null,
    val favoritesOnly: Boolean = false,
    val sortOption: WardrobeSortOption = WardrobeSortOption.NEWEST,
    val showHangerPreview: Boolean = true,
    val hangerSelectedId: String? = null,
    val isImporting: Boolean = false,
    val detailItem: ClothingItem? = null,
    val draft: GarmentDraftState? = null,
    val showAnchorEditor: Boolean = false,
    val promptDialogCategory: GarmentCategory? = null,
    val generatedPrompt: String? = null,
    val chatGptUrl: String? = null,
    val errorBanner: String? = null,
    val statusMessage: String? = null
)

class WardrobeViewModel(
    private val wardrobeRepository: WardrobeRepository,
    private val imageImportProcessor: ImageImportProcessor,
    private val assetFileStore: AssetFileStore
) : ViewModel() {

    private data class FilterState(
        val searchQuery: String = "",
        val selectedCategory: GarmentCategory? = null,
        val favoritesOnly: Boolean = false,
        val sortOption: WardrobeSortOption = WardrobeSortOption.NEWEST,
        val showHangerPreview: Boolean = true,
        val hangerSelectedId: String? = null
    )

    private val filterState = MutableStateFlow(FilterState())
    private val transientState = MutableStateFlow(WardrobeUiState())

    val uiState: StateFlow<WardrobeUiState> = combine(
        wardrobeRepository.observeAll(),
        filterState,
        transientState
    ) { items, filters, ui ->
        val missingIds = items
            .filter { !assetFileStore.assetExists(it.imageUri) }
            .map { it.id }
            .toSet()

        val filtered = items
            .asSequence()
            .filter { item ->
                filters.selectedCategory == null || item.category == filters.selectedCategory
            }
            .filter { item ->
                !filters.favoritesOnly || item.isFavorite
            }
            .filter { item ->
                val q = filters.searchQuery.trim()
                q.isEmpty() ||
                    item.name.contains(q, ignoreCase = true) ||
                    item.primaryColorName.contains(q, ignoreCase = true) ||
                    item.category.displayName.contains(q, ignoreCase = true) ||
                    (item.metadata.sizeLabel?.contains(q, ignoreCase = true) == true)
            }
            .sortedWith(
                when (filters.sortOption) {
                    WardrobeSortOption.NEWEST -> compareByDescending { it.createdAtEpochMs }
                    WardrobeSortOption.OLDEST -> compareBy { it.createdAtEpochMs }
                    WardrobeSortOption.NAME_ASC -> compareBy { it.name.lowercase() }
                    WardrobeSortOption.FAVORITES_FIRST ->
                        compareByDescending<ClothingItem> { it.isFavorite }
                            .thenByDescending { it.createdAtEpochMs }
                }
            )
            .toList()

        ui.copy(
            allItems = items,
            filteredItems = filtered,
            missingAssetIds = missingIds,
            searchQuery = filters.searchQuery,
            selectedCategory = filters.selectedCategory,
            favoritesOnly = filters.favoritesOnly,
            sortOption = filters.sortOption,
            showHangerPreview = filters.showHangerPreview,
            hangerSelectedId = filters.hangerSelectedId
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WardrobeUiState()
    )

    fun onSearchQueryChanged(query: String) = filterState.update { it.copy(searchQuery = query) }

    fun onCategorySelected(category: GarmentCategory?) =
        filterState.update { it.copy(selectedCategory = category) }

    fun onFavoritesOnlyToggled() =
        filterState.update { it.copy(favoritesOnly = !it.favoritesOnly) }

    fun onSortChanged(sort: WardrobeSortOption) =
        filterState.update { it.copy(sortOption = sort) }

    fun onToggleHangerView() =
        filterState.update { it.copy(showHangerPreview = !it.showHangerPreview) }

    fun onHangerItemSelected(item: ClothingItem) {
        filterState.update { it.copy(hangerSelectedId = item.id) }
        transientState.update { it.copy(detailItem = item) }
    }

    fun openDetails(item: ClothingItem) {
        transientState.update { it.copy(detailItem = item, statusMessage = null) }
    }

    fun closeDetails() {
        transientState.update { it.copy(detailItem = null) }
    }

    fun toggleFavorite(item: ClothingItem) {
        viewModelScope.launch {
            wardrobeRepository.toggleFavorite(
                id = item.id,
                isFavorite = !item.isFavorite,
                updatedAtMs = System.currentTimeMillis()
            )
            if (transientState.value.detailItem?.id == item.id) {
                transientState.update {
                    it.copy(detailItem = item.copy(isFavorite = !item.isFavorite))
                }
            }
        }
    }

    fun startAddNew(defaultCategory: GarmentCategory? = filterState.value.selectedCategory) {
        val cat = defaultCategory ?: GarmentCategory.T_SHIRTS
        transientState.update {
            it.copy(
                draft = GarmentDraftState(
                    category = cat,
                    layerClassification = cat.defaultLayer,
                    isTuckable = cat.isTuckable,
                    metadata = GarmentMetadata.defaultForCategory(cat)
                ),
                errorBanner = null,
                statusMessage = null
            )
        }
    }

    fun startEdit(item: ClothingItem) {
        transientState.update {
            it.copy(
                detailItem = null,
                draft = GarmentDraftState(
                    editingItemId = item.id,
                    name = item.name,
                    category = item.category,
                    imageUri = item.imageUri,
                    thumbnailUri = item.thumbnailUri,
                    imageWidth = item.imageWidth,
                    imageHeight = item.imageHeight,
                    colorName = item.primaryColorName,
                    colorHex = item.primaryColorHex,
                    sizeLabel = item.metadata.sizeLabel ?: "",
                    chestCmInput = item.metadata.measurements.chestWidthCm?.toString() ?: "",
                    shoulderCmInput = item.metadata.measurements.shoulderWidthCm?.toString() ?: "",
                    waistCmInput = item.metadata.measurements.waistWidthCm?.toString() ?: "",
                    lengthCmInput = item.metadata.measurements.lengthCm?.toString() ?: "",
                    layerClassification = item.metadata.layerClassification,
                    isTuckable = item.metadata.isTuckable,
                    metadata = item.metadata
                )
            )
        }
    }

    fun dismissDraft() {
        transientState.update { it.copy(draft = null, showAnchorEditor = false) }
    }

    fun updateDraftName(name: String) = updateDraft { it.copy(name = name, errorMessage = null) }
    fun updateDraftColor(color: String) = updateDraft { it.copy(colorName = color) }
    fun updateDraftSize(size: String) = updateDraft { it.copy(sizeLabel = size) }
    fun updateDraftChest(value: String) = updateDraft { it.copy(chestCmInput = value) }
    fun updateDraftShoulder(value: String) = updateDraft { it.copy(shoulderCmInput = value) }
    fun updateDraftWaist(value: String) = updateDraft { it.copy(waistCmInput = value) }
    fun updateDraftLength(value: String) = updateDraft { it.copy(lengthCmInput = value) }
    fun updateDraftLayer(layer: LayerClassification) = updateDraft { it.copy(layerClassification = layer) }
    fun updateDraftTuckable(tuckable: Boolean) = updateDraft { it.copy(isTuckable = tuckable) }
    fun updateDraftStripBg(strip: Boolean) = updateDraft { it.copy(removeSolidBgOnImport = strip) }
    fun updateDraftAutoDetectCategory(autoDetect: Boolean) = updateDraft {
        it.copy(autoDetectCategoryOnImport = autoDetect)
    }

    fun reanalyzeDraftParts() {
        val currentDraft = transientState.value.draft ?: return
        val uri = currentDraft.imageUri ?: return
        viewModelScope.launch {
            transientState.update { it.copy(isImporting = true) }
            val rec = imageImportProcessor.analyzeExistingGarmentBitmap(
                uri = Uri.parse(uri),
                hintedCategory = if (currentDraft.autoDetectCategoryOnImport) null else currentDraft.category
            )
            transientState.update { ui ->
                if (rec == null) {
                    ui.copy(isImporting = false)
                } else {
                    val cat = if (currentDraft.autoDetectCategoryOnImport) rec.suggestedCategory else currentDraft.category
                    val pct = (rec.confidence * 100).toInt()
                    val collarHint = if (rec.detectedMetadata.partLayout.hasCollaredNeckline) "Collar & sleeves detected" else "Contour anchors detected"
                    ui.copy(
                        isImporting = false,
                        draft = currentDraft.copy(
                            category = cat,
                            layerClassification = cat.defaultLayer,
                            isTuckable = cat.isTuckable,
                            metadata = rec.detectedMetadata,
                            detectedSummary = "Auto-detected ${cat.displayName} ($pct%) · $collarHint"
                        )
                    )
                }
            }
        }
    }

    fun updateDraftCategory(category: GarmentCategory) = updateDraft { current ->
        val freshDefaults = GarmentMetadata.defaultForCategory(category)
        current.copy(
            category = category,
            layerClassification = category.defaultLayer,
            isTuckable = category.isTuckable,
            metadata = current.metadata.copy(
                anchors = freshDefaults.anchors,
                layerClassification = category.defaultLayer,
                defaultZOrder = category.defaultZOrder,
                isTuckable = category.isTuckable,
                frontOpening = freshDefaults.frontOpening
            )
        )
    }

    fun importGarmentImageIntoDraft(uri: Uri) {
        val currentDraft = transientState.value.draft ?: return
        viewModelScope.launch {
            transientState.update { it.copy(isImporting = true) }
            when (
                val result = imageImportProcessor.importGarmentAsset(
                    sourceUri = uri,
                    category = currentDraft.category,
                    removeSolidBackground = currentDraft.removeSolidBgOnImport,
                    useAutoRecognizedCategory = currentDraft.autoDetectCategoryOnImport && currentDraft.editingItemId == null
                )
            ) {
                is ImageImportResult.Error -> {
                    transientState.update {
                        it.copy(
                            isImporting = false,
                            draft = currentDraft.copy(errorMessage = result.message)
                        )
                    }
                }
                is ImageImportResult.Success -> {
                    val imported = result.data
                    val resolvedCategory = if (currentDraft.autoDetectCategoryOnImport && currentDraft.editingItemId == null) {
                        imported.detectedCategory
                    } else {
                        currentDraft.category
                    }
                    val pct = (imported.detectionConfidence * 100).toInt()
                    val partNote = if (imported.metadata.partLayout.hasCollaredNeckline) {
                        "Collar & sleeves segmented"
                    } else if (imported.metadata.partLayout.partSegmentationEnabled) {
                        "Sleeves & torso segmented"
                    } else {
                        "Contour anchors mapped"
                    }
                    transientState.update {
                        it.copy(
                            isImporting = false,
                            draft = currentDraft.copy(
                                category = resolvedCategory,
                                layerClassification = resolvedCategory.defaultLayer,
                                isTuckable = resolvedCategory.isTuckable,
                                imageUri = imported.imageUri,
                                thumbnailUri = imported.thumbnailUri,
                                imageWidth = imported.width,
                                imageHeight = imported.height,
                                colorName = currentDraft.colorName.ifBlank { imported.colorName },
                                colorHex = imported.colorHex,
                                metadata = imported.metadata,
                                detectedSummary = "Recognized: ${resolvedCategory.displayName} ($pct%) · $partNote",
                                errorMessage = null
                            )
                        )
                    }
                }
            }
        }
    }

    fun openAnchorEditor() {
        if (transientState.value.draft?.imageUri != null) {
            transientState.update { it.copy(showAnchorEditor = true) }
        }
    }

    fun dismissAnchorEditor() {
        transientState.update { it.copy(showAnchorEditor = false) }
    }

    fun saveDraftAnchors(anchors: Map<GarmentAnchorType, NormalizedPoint>) {
        updateDraft { draft ->
            draft.copy(metadata = draft.metadata.copy(anchors = anchors))
        }
        transientState.update { it.copy(showAnchorEditor = false) }
    }

    fun saveDraft() {
        val draft = transientState.value.draft ?: return
        val cleanName = draft.name.trim()
        if (cleanName.isEmpty()) {
            updateDraft { it.copy(errorMessage = "Garment name is required.") }
            return
        }
        val imageUri = draft.imageUri
        if (imageUri.isNullOrBlank()) {
            updateDraft { it.copy(errorMessage = "Please import a garment image.") }
            return
        }

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = draft.editingItemId?.let { wardrobeRepository.getById(it) }
            val id = existing?.id ?: UUID.randomUUID().toString()

            val updatedMeta = draft.metadata.copy(
                layerClassification = draft.layerClassification,
                defaultZOrder = draft.layerClassification.baseZOrder,
                isTuckable = draft.isTuckable,
                sizeLabel = draft.sizeLabel.trim().ifEmpty { null },
                measurements = GarmentMeasurements(
                    chestWidthCm = draft.chestCmInput.toDoubleOrNull(),
                    shoulderWidthCm = draft.shoulderCmInput.toDoubleOrNull(),
                    waistWidthCm = draft.waistCmInput.toDoubleOrNull(),
                    lengthCm = draft.lengthCmInput.toDoubleOrNull()
                )
            )

            val item = ClothingItem(
                id = id,
                name = cleanName,
                category = draft.category,
                imageUri = imageUri,
                thumbnailUri = draft.thumbnailUri,
                imageWidth = draft.imageWidth,
                imageHeight = draft.imageHeight,
                primaryColorName = draft.colorName.trim().ifEmpty { "Neutral" },
                primaryColorHex = draft.colorHex,
                isFavorite = existing?.isFavorite ?: false,
                metadata = updatedMeta,
                createdAtEpochMs = existing?.createdAtEpochMs ?: now,
                updatedAtEpochMs = now
            )

            wardrobeRepository.saveItem(item)
            if (existing != null && existing.imageUri != item.imageUri) {
                assetFileStore.deleteAssetUris(existing.imageUri, existing.thumbnailUri)
            }

            transientState.update {
                it.copy(
                    draft = null,
                    showAnchorEditor = false,
                    statusMessage = "Saved \"${item.name}\" to My Wardrobe."
                )
            }
        }
    }

    fun deleteItem(item: ClothingItem) {
        viewModelScope.launch {
            wardrobeRepository.deleteItem(item.id)
            assetFileStore.deleteAssetUris(item.imageUri, item.thumbnailUri)
            transientState.update {
                it.copy(
                    detailItem = null,
                    statusMessage = "Deleted \"${item.name}\" and removed local files."
                )
            }
        }
    }

    fun openClothingAssetCreator(category: GarmentCategory? = null) {
        val draft = transientState.value.draft
        val cat = category ?: draft?.category ?: filterState.value.selectedCategory ?: GarmentCategory.T_SHIRTS
        val prompt = ExternalPromptBuilder.buildClothingAssetPrompt(
            category = cat,
            garmentName = draft?.name?.takeIf { it.isNotBlank() },
            colorHint = draft?.colorName?.takeIf { it.isNotBlank() }
        )
        transientState.update {
            it.copy(
                promptDialogCategory = cat,
                generatedPrompt = prompt,
                chatGptUrl = ExternalPromptBuilder.buildChatGptLaunchUrl(prompt)
            )
        }
    }

    fun changePromptCategory(category: GarmentCategory) {
        val draft = transientState.value.draft
        val prompt = ExternalPromptBuilder.buildClothingAssetPrompt(
            category = category,
            garmentName = draft?.name?.takeIf { it.isNotBlank() },
            colorHint = draft?.colorName?.takeIf { it.isNotBlank() }
        )
        transientState.update {
            it.copy(
                promptDialogCategory = category,
                generatedPrompt = prompt,
                chatGptUrl = ExternalPromptBuilder.buildChatGptLaunchUrl(prompt)
            )
        }
    }

    fun dismissPromptDialog() {
        transientState.update {
            it.copy(promptDialogCategory = null, generatedPrompt = null, chatGptUrl = null)
        }
    }

    fun clearStatusMessage() {
        transientState.update { it.copy(statusMessage = null, errorBanner = null) }
    }

    private fun updateDraft(transform: (GarmentDraftState) -> GarmentDraftState) {
        transientState.update { ui ->
            ui.draft?.let { current -> ui.copy(draft = transform(current)) } ?: ui
        }
    }

    class Factory(
        private val wardrobeRepository: WardrobeRepository,
        private val imageImportProcessor: ImageImportProcessor,
        private val assetFileStore: AssetFileStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WardrobeViewModel(wardrobeRepository, imageImportProcessor, assetFileStore) as T
        }
    }
}
