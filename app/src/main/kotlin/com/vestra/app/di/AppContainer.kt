package com.vestra.app.di

import android.content.Context
import com.vestra.app.export.OutfitExportService
import com.vestra.core.data.VestraDataStore
import com.vestra.core.data.repository.OutfitRepository
import com.vestra.core.data.repository.PreferencesRepository
import com.vestra.core.data.repository.ProfileRepository
import com.vestra.core.data.repository.WardrobeRepository
import com.vestra.core.imaging.AssetFileStore
import com.vestra.core.imaging.ImageImportProcessor
import com.vestra.core.imaging.StageBitmapCache
import com.vestra.dressing.engine.DressingEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val dataStore: VestraDataStore by lazy {
        VestraDataStore(appContext)
    }

    val assetFileStore: AssetFileStore by lazy {
        AssetFileStore(appContext)
    }

    val imageImportProcessor: ImageImportProcessor by lazy {
        ImageImportProcessor(appContext, assetFileStore)
    }

    val stageBitmapCache: StageBitmapCache by lazy {
        StageBitmapCache(appContext, assetFileStore)
    }

    val dressingEngine: DressingEngine by lazy {
        DressingEngine()
    }

    val outfitExportService: OutfitExportService by lazy {
        OutfitExportService(
            context = appContext,
            fileStore = assetFileStore,
            bitmapCache = stageBitmapCache,
            dressingEngine = dressingEngine
        )
    }

    /** Holds an outfit ID requested to be opened in Outfit Studio without re-composing. */
    private val _pendingOutfitRestoreId = MutableStateFlow<String?>(null)
    val pendingOutfitRestoreId = _pendingOutfitRestoreId.asStateFlow()

    fun requestOpenOutfitInStudio(outfitId: String) {
        _pendingOutfitRestoreId.value = outfitId
    }

    fun consumePendingOutfitRestore(): String? {
        val current = _pendingOutfitRestoreId.value
        _pendingOutfitRestoreId.value = null
        return current
    }

    val profileRepository: ProfileRepository get() = dataStore.profileRepository
    val wardrobeRepository: WardrobeRepository get() = dataStore.wardrobeRepository
    val outfitRepository: OutfitRepository get() = dataStore.outfitRepository
    val preferencesRepository: PreferencesRepository get() = dataStore.preferencesRepository
}
