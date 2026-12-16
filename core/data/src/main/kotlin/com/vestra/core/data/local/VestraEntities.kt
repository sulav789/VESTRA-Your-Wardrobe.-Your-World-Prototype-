package com.vestra.core.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.vestra.core.model.BodyAnatomyProfile
import com.vestra.core.model.BodyLandmarks
import com.vestra.core.model.BodyMeasurements
import com.vestra.core.model.FrontOpeningMetadata
import com.vestra.core.model.GarmentAnchorType
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GarmentMeasurements
import com.vestra.core.model.GarmentPartLayout
import com.vestra.core.model.GarmentTransform
import com.vestra.core.model.GenderPresentation
import com.vestra.core.model.LayerClassification
import com.vestra.core.model.NormalizedPoint
import com.vestra.core.model.UnitSystem

@Entity(tableName = "user_profiles")
data class UserProfileEntity(
    @PrimaryKey val id: Long = 1L,
    val displayName: String,
    val heightCm: Double,
    val weightKg: Double,
    val age: Int?,
    val genderPresentation: GenderPresentation,
    val measurements: BodyMeasurements,
    val preferredUnits: UnitSystem,
    val isLocalGuest: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "body_models",
    foreignKeys = [
        ForeignKey(
            entity = UserProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("profileId")]
)
data class BodyModelEntity(
    @PrimaryKey val id: String,
    val profileId: Long,
    val imageUri: String,
    val referencePhotoUri: String?,
    val imageWidth: Int,
    val imageHeight: Int,
    val hasTransparentBackground: Boolean,
    val landmarks: BodyLandmarks,
    val anatomyProfile: BodyAnatomyProfile = BodyAnatomyProfile(),
    val notes: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "clothing_items",
    indices = [Index("category"), Index("isFavorite"), Index("createdAtEpochMs")]
)
data class ClothingItemEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: GarmentCategory,
    val imageUri: String,
    val thumbnailUri: String?,
    val imageWidth: Int,
    val imageHeight: Int,
    val primaryColorName: String,
    val primaryColorHex: Long?,
    val isFavorite: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "garment_metadata",
    foreignKeys = [
        ForeignKey(
            entity = ClothingItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["clothingItemId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class GarmentMetadataEntity(
    @PrimaryKey val clothingItemId: String,
    val schemaVersion: Int,
    val anchors: Map<GarmentAnchorType, NormalizedPoint>,
    val layerClassification: LayerClassification,
    val defaultZOrder: Int,
    val isTuckable: Boolean,
    val frontOpening: FrontOpeningMetadata,
    val measurements: GarmentMeasurements,
    val sizeLabel: String?,
    val hasTransparentBackground: Boolean,
    val alphaCoverageRatio: Float,
    val contentBoundsLeft: Float,
    val contentBoundsTop: Float,
    val contentBoundsRight: Float,
    val contentBoundsBottom: Float,
    val partLayout: GarmentPartLayout = GarmentPartLayout()
)

@Entity(
    tableName = "saved_outfits",
    indices = [Index("updatedAtEpochMs"), Index("isFavorite")]
)
data class SavedOutfitEntity(
    @PrimaryKey val id: String,
    val name: String,
    val bodyModelId: String?,
    val previewImageUri: String?,
    val isFavorite: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "outfit_garments",
    primaryKeys = ["outfitId", "clothingItemId"],
    foreignKeys = [
        ForeignKey(
            entity = SavedOutfitEntity::class,
            parentColumns = ["id"],
            childColumns = ["outfitId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ClothingItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["clothingItemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("outfitId"), Index("clothingItemId")]
)
data class OutfitGarmentEntity(
    val outfitId: String,
    val clothingItemId: String,
    val transform: GarmentTransform
)

@Entity(tableName = "user_preferences")
data class UserPreferencesEntity(
    @PrimaryKey val id: Long = 1L,
    val hasCompletedOnboarding: Boolean,
    val preferredUnits: UnitSystem,
    val showLandmarkGuides: Boolean,
    val autoMeshDeformationEnabled: Boolean,
    val privacyNoticeAcknowledged: Boolean
)
