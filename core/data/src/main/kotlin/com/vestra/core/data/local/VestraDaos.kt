package com.vestra.core.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class ClothingItemWithMetadata(
    @Embedded val item: ClothingItemEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "clothingItemId"
    )
    val metadata: GarmentMetadataEntity?
)

data class SavedOutfitWithGarments(
    @Embedded val outfit: SavedOutfitEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "outfitId"
    )
    val garments: List<OutfitGarmentEntity>
)

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profiles WHERE id = 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profiles WHERE id = 1")
    suspend fun getProfile(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfileEntity)

    @Query("DELETE FROM user_profiles")
    suspend fun clearAll()
}

@Dao
interface BodyModelDao {
    @Query("SELECT * FROM body_models WHERE profileId = 1 ORDER BY updatedAtEpochMs DESC LIMIT 1")
    fun observeActiveBodyModel(): Flow<BodyModelEntity?>

    @Query("SELECT * FROM body_models WHERE profileId = 1 ORDER BY updatedAtEpochMs DESC LIMIT 1")
    suspend fun getActiveBodyModel(): BodyModelEntity?

    @Query("SELECT * FROM body_models WHERE id = :id")
    suspend fun getById(id: String): BodyModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBodyModel(model: BodyModelEntity)

    @Query("DELETE FROM body_models WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM body_models")
    suspend fun clearAll()
}

@Dao
interface ClothingItemDao {
    @Transaction
    @Query("SELECT * FROM clothing_items ORDER BY createdAtEpochMs DESC")
    fun observeAllWithMetadata(): Flow<List<ClothingItemWithMetadata>>

    @Transaction
    @Query("SELECT * FROM clothing_items WHERE id = :id")
    fun observeById(id: String): Flow<ClothingItemWithMetadata?>

    @Transaction
    @Query("SELECT * FROM clothing_items WHERE id = :id")
    suspend fun getById(id: String): ClothingItemWithMetadata?

    @Query("SELECT COUNT(*) FROM clothing_items")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: ClothingItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetadata(metadata: GarmentMetadataEntity)

    @Transaction
    suspend fun upsertItemWithMetadata(item: ClothingItemEntity, metadata: GarmentMetadataEntity) {
        upsertItem(item)
        upsertMetadata(metadata)
    }

    @Query("UPDATE clothing_items SET isFavorite = :isFavorite, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean, updatedAt: Long)

    @Query("DELETE FROM clothing_items WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SavedOutfitDao {
    @Transaction
    @Query("SELECT * FROM saved_outfits ORDER BY updatedAtEpochMs DESC")
    fun observeAllOutfits(): Flow<List<SavedOutfitWithGarments>>

    @Transaction
    @Query("SELECT * FROM saved_outfits WHERE id = :id")
    suspend fun getOutfitById(id: String): SavedOutfitWithGarments?

    @Query("SELECT COUNT(*) FROM saved_outfits")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOutfit(outfit: SavedOutfitEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOutfitGarments(garments: List<OutfitGarmentEntity>)

    @Query("DELETE FROM outfit_garments WHERE outfitId = :outfitId")
    suspend fun deleteGarmentsForOutfit(outfitId: String)

    @Transaction
    suspend fun saveOutfitWithGarments(
        outfit: SavedOutfitEntity,
        garments: List<OutfitGarmentEntity>
    ) {
        upsertOutfit(outfit)
        deleteGarmentsForOutfit(outfit.id)
        if (garments.isNotEmpty()) {
            upsertOutfitGarments(garments)
        }
    }

    @Query("UPDATE saved_outfits SET name = :name, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun renameOutfit(id: String, name: String, updatedAt: Long)

    @Query("UPDATE saved_outfits SET isFavorite = :isFavorite, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean, updatedAt: Long)

    @Query("DELETE FROM saved_outfits WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface UserPreferencesDao {
    @Query("SELECT * FROM user_preferences WHERE id = 1")
    fun observePreferences(): Flow<UserPreferencesEntity?>

    @Query("SELECT * FROM user_preferences WHERE id = 1")
    suspend fun getPreferences(): UserPreferencesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreferences(preferences: UserPreferencesEntity)
}
