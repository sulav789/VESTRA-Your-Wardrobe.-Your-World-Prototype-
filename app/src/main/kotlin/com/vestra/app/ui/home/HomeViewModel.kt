package com.vestra.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vestra.core.data.repository.OutfitRepository
import com.vestra.core.data.repository.ProfileRepository
import com.vestra.core.data.repository.WardrobeRepository
import com.vestra.core.model.BodyModel
import com.vestra.core.model.ClothingItem
import com.vestra.core.model.SavedOutfit
import com.vestra.core.model.UserProfile
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val profile: UserProfile? = null,
    val bodyModel: BodyModel? = null,
    val wardrobeCount: Int = 0,
    val outfitCount: Int = 0,
    val recentClothes: List<ClothingItem> = emptyList(),
    val recentOutfits: List<SavedOutfit> = emptyList()
)

class HomeViewModel(
    profileRepository: ProfileRepository,
    wardrobeRepository: WardrobeRepository,
    outfitRepository: OutfitRepository
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        profileRepository.observeProfile(),
        profileRepository.observeActiveBodyModel(),
        wardrobeRepository.observeAll(),
        outfitRepository.observeAllOutfits()
    ) { profile, bodyModel, clothes, outfits ->
        HomeUiState(
            profile = profile,
            bodyModel = bodyModel,
            wardrobeCount = clothes.size,
            outfitCount = outfits.size,
            recentClothes = clothes.take(6),
            recentOutfits = outfits.take(4)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    class Factory(
        private val profileRepository: ProfileRepository,
        private val wardrobeRepository: WardrobeRepository,
        private val outfitRepository: OutfitRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(profileRepository, wardrobeRepository, outfitRepository) as T
        }
    }
}
