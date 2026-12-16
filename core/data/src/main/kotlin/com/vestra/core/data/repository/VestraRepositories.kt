package com.vestra.core.data.repository

import com.vestra.core.data.local.BodyModelDao
import com.vestra.core.data.local.ClothingItemDao
import com.vestra.core.data.local.OutfitGarmentEntity
import com.vestra.core.data.local.SavedOutfitDao
import com.vestra.core.data.local.SavedOutfitEntity
import com.vestra.core.data.local.UserPreferencesDao
import com.vestra.core.data.local.UserProfileDao
import com.vestra.core.data.local.toDomain
import com.vestra.core.data.local.toEntity
import com.vestra.core.data.local.toItemEntity
import com.vestra.core.data.local.toMetadataEntity
import com.vestra.core.model.BodyLandmarks
import com.vestra.core.model.BodyModel
import com.vestra.core.model.ClothingItem
import com.vestra.core.model.SavedOutfit
import com.vestra.core.model.UserPreferences
import com.vestra.core.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class ProfileRepository(
    private val userProfileDao: UserProfileDao,
    private val bodyModelDao: BodyModelDao
) {
    fun observeProfile(): Flow<UserProfile?> =
        userProfileDao.observeProfile().map { it?.toDomain() }

    suspend fun getProfile(): UserProfile? =
        userProfileDao.getProfile()?.toDomain()

    suspend fun saveProfile(profile: UserProfile) {
        userProfileDao.upsertProfile(profile.toEntity())
    }

    fun observeActiveBodyModel(): Flow<BodyModel?> =
        bodyModelDao.observeActiveBodyModel().map { it?.toDomain() }

    suspend fun getActiveBodyModel(): BodyModel? =
        bodyModelDao.getActiveBodyModel()?.toDomain()

    suspend fun saveBodyModel(bodyModel: BodyModel) {
        bodyModelDao.upsertBodyModel(bodyModel.toEntity())
    }

    suspend fun updateBodyLandmarks(bodyModelId: String, landmarks: BodyLandmarks, updatedAtMs: Long) {
        val existing = bodyModelDao.getById(bodyModelId) ?: return
        bodyModelDao.upsertBodyModel(
            existing.copy(
                landmarks = landmarks,
                updatedAtEpochMs = updatedAtMs
            )
        )
    }

    suspend fun deleteBodyModel(bodyModelId: String) {
        bodyModelDao.deleteById(bodyModelId)
    }

    suspend fun clearProfileAndBody() {
        bodyModelDao.clearAll()
        userProfileDao.clearAll()
    }
}

class WardrobeRepository(
    private val clothingItemDao: ClothingItemDao
) {
    fun observeAll(): Flow<List<ClothingItem>> =
        clothingItemDao.observeAllWithMetadata().map { list -> list.map { it.toDomain() } }

    fun observeById(id: String): Flow<ClothingItem?> =
        clothingItemDao.observeById(id).map { it?.toDomain() }

    suspend fun getById(id: String): ClothingItem? =
        clothingItemDao.getById(id)?.toDomain()

    fun observeCount(): Flow<Int> = clothingItemDao.observeCount()

    suspend fun saveItem(item: ClothingItem) {
        clothingItemDao.upsertItemWithMetadata(item.toItemEntity(), item.toMetadataEntity())
    }

    suspend fun toggleFavorite(id: String, isFavorite: Boolean, updatedAtMs: Long) {
        clothingItemDao.setFavorite(id, isFavorite, updatedAtMs)
    }

    suspend fun deleteItem(id: String) {
        clothingItemDao.deleteById(id)
    }
}

class OutfitRepository(
    private val savedOutfitDao: SavedOutfitDao
) {
    fun observeAllOutfits(): Flow<List<SavedOutfit>> =
        savedOutfitDao.observeAllOutfits().map { list -> list.map { it.toDomain() } }

    fun observeCount(): Flow<Int> = savedOutfitDao.observeCount()

    suspend fun getOutfitById(id: String): SavedOutfit? =
        savedOutfitDao.getOutfitById(id)?.toDomain()

    suspend fun saveOutfit(outfit: SavedOutfit) {
        val entity = SavedOutfitEntity(
            id = outfit.id,
            name = outfit.name,
            bodyModelId = outfit.bodyModelId,
            previewImageUri = outfit.previewImageUri,
            isFavorite = outfit.isFavorite,
            createdAtEpochMs = outfit.createdAtEpochMs,
            updatedAtEpochMs = outfit.updatedAtEpochMs
        )
        val garmentEntities = outfit.garments.map {
            OutfitGarmentEntity(
                outfitId = outfit.id,
                clothingItemId = it.clothingItemId,
                transform = it.transform
            )
        }
        savedOutfitDao.saveOutfitWithGarments(entity, garmentEntities)
    }

    suspend fun renameOutfit(id: String, newName: String, updatedAtMs: Long) {
        savedOutfitDao.renameOutfit(id, newName, updatedAtMs)
    }

    suspend fun setFavorite(id: String, isFavorite: Boolean, updatedAtMs: Long) {
        savedOutfitDao.setFavorite(id, isFavorite, updatedAtMs)
    }

    suspend fun duplicateOutfit(sourceId: String, nowEpochMs: Long): SavedOutfit? {
        val existing = getOutfitById(sourceId) ?: return null
        val newId = UUID.randomUUID().toString()
        val copy = existing.copy(
            id = newId,
            name = "${existing.name} (Copy)",
            garments = existing.garments.map { it.copy(outfitId = newId) },
            isFavorite = false,
            createdAtEpochMs = nowEpochMs,
            updatedAtEpochMs = nowEpochMs
        )
        saveOutfit(copy)
        return copy
    }

    suspend fun deleteOutfit(id: String) {
        savedOutfitDao.deleteById(id)
    }
}

class PreferencesRepository(
    private val userPreferencesDao: UserPreferencesDao
) {
    fun observePreferences(): Flow<UserPreferences> =
        userPreferencesDao.observePreferences().map { it?.toDomain() ?: UserPreferences() }

    suspend fun getPreferences(): UserPreferences =
        userPreferencesDao.getPreferences()?.toDomain() ?: UserPreferences()

    suspend fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
        val current = getPreferences()
        userPreferencesDao.upsertPreferences(transform(current).toEntity())
    }
}
