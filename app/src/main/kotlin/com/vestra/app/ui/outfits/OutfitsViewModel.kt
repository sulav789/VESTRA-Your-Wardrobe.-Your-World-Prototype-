package com.vestra.app.ui.outfits

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vestra.app.export.ExportResult
import com.vestra.app.export.OutfitExportService
import com.vestra.core.data.repository.OutfitRepository
import com.vestra.core.data.repository.ProfileRepository
import com.vestra.core.data.repository.WardrobeRepository
import com.vestra.core.imaging.AssetFileStore
import com.vestra.core.model.ClothingItem
import com.vestra.core.model.SavedOutfit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OutfitsUiState(
    val outfits: List<SavedOutfit> = emptyList(),
    val wardrobeById: Map<String, ClothingItem> = emptyMap(),
    val renamingOutfit: SavedOutfit? = null,
    val pendingExportOutfit: SavedOutfit? = null,
    val isExporting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class OutfitsViewModel(
    private val outfitRepository: OutfitRepository,
    private val wardrobeRepository: WardrobeRepository,
    private val profileRepository: ProfileRepository,
    private val assetFileStore: AssetFileStore,
    private val outfitExportService: OutfitExportService
) : ViewModel() {

    private val transient = MutableStateFlow(OutfitsUiState())

    val uiState: StateFlow<OutfitsUiState> = combine(
        outfitRepository.observeAllOutfits(),
        wardrobeRepository.observeAll(),
        transient
    ) { outfits, wardrobe, ui ->
        ui.copy(
            outfits = outfits,
            wardrobeById = wardrobe.associateBy { it.id }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = OutfitsUiState()
    )

    fun toggleFavorite(outfit: SavedOutfit) {
        viewModelScope.launch {
            outfitRepository.setFavorite(outfit.id, !outfit.isFavorite, System.currentTimeMillis())
        }
    }

    fun startRename(outfit: SavedOutfit) {
        transient.update { it.copy(renamingOutfit = outfit) }
    }

    fun dismissRename() {
        transient.update { it.copy(renamingOutfit = null) }
    }

    fun confirmRename(newName: String) {
        val target = transient.value.renamingOutfit ?: return
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            outfitRepository.renameOutfit(target.id, clean, System.currentTimeMillis())
            transient.update {
                it.copy(renamingOutfit = null, statusMessage = "Renamed outfit to \"$clean\".")
            }
        }
    }

    fun duplicateOutfit(outfit: SavedOutfit) {
        viewModelScope.launch {
            val copy = outfitRepository.duplicateOutfit(outfit.id, System.currentTimeMillis())
            if (copy != null) {
                transient.update { it.copy(statusMessage = "Duplicated \"${outfit.name}\".") }
            }
        }
    }

    fun deleteOutfit(outfit: SavedOutfit) {
        viewModelScope.launch {
            outfitRepository.deleteOutfit(outfit.id)
            assetFileStore.deleteAssetUris(outfit.previewImageUri)
            transient.update { it.copy(statusMessage = "Deleted \"${outfit.name}\".") }
        }
    }

    fun prepareExport(outfit: SavedOutfit) {
        transient.update { it.copy(pendingExportOutfit = outfit, errorMessage = null) }
    }

    fun exportToUri(destinationUri: Uri) {
        val outfit = transient.value.pendingExportOutfit ?: return
        viewModelScope.launch {
            val bodyModel = profileRepository.getActiveBodyModel()
            if (bodyModel == null) {
                transient.update {
                    it.copy(
                        pendingExportOutfit = null,
                        errorMessage = "Import a digital body model before exporting."
                    )
                }
                return@launch
            }
            val map = uiState.value.wardrobeById
            val pairs = outfit.garments.mapNotNull { og ->
                val item = map[og.clothingItemId] ?: return@mapNotNull null
                item to og.transform
            }
            transient.update { it.copy(isExporting = true) }
            when (
                val result = outfitExportService.exportToDestinationUri(
                    destinationUri = destinationUri,
                    bodyModel = bodyModel,
                    garments = pairs,
                    useMeshDeformation = true
                )
            ) {
                is ExportResult.Error -> transient.update {
                    it.copy(isExporting = false, pendingExportOutfit = null, errorMessage = result.message)
                }
                is ExportResult.Success -> transient.update {
                    it.copy(
                        isExporting = false,
                        pendingExportOutfit = null,
                        statusMessage = "Exported \"${outfit.name}\" offline."
                    )
                }
            }
        }
    }

    class Factory(
        private val outfitRepository: OutfitRepository,
        private val wardrobeRepository: WardrobeRepository,
        private val profileRepository: ProfileRepository,
        private val assetFileStore: AssetFileStore,
        private val outfitExportService: OutfitExportService
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OutfitsViewModel(
                outfitRepository = outfitRepository,
                wardrobeRepository = wardrobeRepository,
                profileRepository = profileRepository,
                assetFileStore = assetFileStore,
                outfitExportService = outfitExportService
            ) as T
        }
    }
}
