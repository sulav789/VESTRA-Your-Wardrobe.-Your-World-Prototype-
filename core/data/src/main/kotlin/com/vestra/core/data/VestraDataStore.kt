package com.vestra.core.data

import android.content.Context
import com.vestra.core.data.local.VestraDatabase
import com.vestra.core.data.repository.OutfitRepository
import com.vestra.core.data.repository.PreferencesRepository
import com.vestra.core.data.repository.ProfileRepository
import com.vestra.core.data.repository.WardrobeRepository

/**
 * Encapsulates local Room persistence and repositories inside :core:data so :app
 * never depends directly on Room implementation details.
 */
class VestraDataStore(context: Context) {
    private val database: VestraDatabase = VestraDatabase.create(context.applicationContext)

    val profileRepository: ProfileRepository by lazy {
        ProfileRepository(
            userProfileDao = database.userProfileDao(),
            bodyModelDao = database.bodyModelDao()
        )
    }

    val wardrobeRepository: WardrobeRepository by lazy {
        WardrobeRepository(
            clothingItemDao = database.clothingItemDao()
        )
    }

    val outfitRepository: OutfitRepository by lazy {
        OutfitRepository(
            savedOutfitDao = database.savedOutfitDao()
        )
    }

    val preferencesRepository: PreferencesRepository by lazy {
        PreferencesRepository(
            userPreferencesDao = database.userPreferencesDao()
        )
    }
}
