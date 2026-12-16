package com.vestra.core.data.local

import com.vestra.core.model.BodyModel
import com.vestra.core.model.ClothingItem
import com.vestra.core.model.GarmentMetadata
import com.vestra.core.model.OutfitGarment
import com.vestra.core.model.SavedOutfit
import com.vestra.core.model.UserPreferences
import com.vestra.core.model.UserProfile

fun UserProfileEntity.toDomain(): UserProfile = UserProfile(
    id = id,
    displayName = displayName,
    heightCm = heightCm,
    weightKg = weightKg,
    age = age,
    genderPresentation = genderPresentation,
    measurements = measurements,
    preferredUnits = preferredUnits,
    isLocalGuest = isLocalGuest,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

fun UserProfile.toEntity(): UserProfileEntity = UserProfileEntity(
    id = id,
    displayName = displayName,
    heightCm = heightCm,
    weightKg = weightKg,
    age = age,
    genderPresentation = genderPresentation,
    measurements = measurements,
    preferredUnits = preferredUnits,
    isLocalGuest = isLocalGuest,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

fun BodyModelEntity.toDomain(): BodyModel = BodyModel(
    id = id,
    profileId = profileId,
    imageUri = imageUri,
    referencePhotoUri = referencePhotoUri,
    imageWidth = imageWidth,
    imageHeight = imageHeight,
    hasTransparentBackground = hasTransparentBackground,
    landmarks = landmarks,
    anatomyProfile = anatomyProfile,
    notes = notes,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

fun BodyModel.toEntity(): BodyModelEntity = BodyModelEntity(
    id = id,
    profileId = profileId,
    imageUri = imageUri,
    referencePhotoUri = referencePhotoUri,
    imageWidth = imageWidth,
    imageHeight = imageHeight,
    hasTransparentBackground = hasTransparentBackground,
    landmarks = landmarks,
    anatomyProfile = anatomyProfile,
    notes = notes,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

fun ClothingItemWithMetadata.toDomain(): ClothingItem {
    val meta = metadata?.let {
        GarmentMetadata(
            schemaVersion = it.schemaVersion,
            anchors = it.anchors,
            layerClassification = it.layerClassification,
            defaultZOrder = it.defaultZOrder,
            isTuckable = it.isTuckable,
            frontOpening = it.frontOpening,
            measurements = it.measurements,
            sizeLabel = it.sizeLabel,
            hasTransparentBackground = it.hasTransparentBackground,
            alphaCoverageRatio = it.alphaCoverageRatio,
            contentBoundsLeft = it.contentBoundsLeft,
            contentBoundsTop = it.contentBoundsTop,
            contentBoundsRight = it.contentBoundsRight,
            contentBoundsBottom = it.contentBoundsBottom,
            partLayout = it.partLayout
        )
    } ?: GarmentMetadata.defaultForCategory(item.category)

    return ClothingItem(
        id = item.id,
        name = item.name,
        category = item.category,
        imageUri = item.imageUri,
        thumbnailUri = item.thumbnailUri,
        imageWidth = item.imageWidth,
        imageHeight = item.imageHeight,
        primaryColorName = item.primaryColorName,
        primaryColorHex = item.primaryColorHex,
        isFavorite = item.isFavorite,
        metadata = meta,
        createdAtEpochMs = item.createdAtEpochMs,
        updatedAtEpochMs = item.updatedAtEpochMs
    )
}

fun ClothingItem.toItemEntity(): ClothingItemEntity = ClothingItemEntity(
    id = id,
    name = name,
    category = category,
    imageUri = imageUri,
    thumbnailUri = thumbnailUri,
    imageWidth = imageWidth,
    imageHeight = imageHeight,
    primaryColorName = primaryColorName,
    primaryColorHex = primaryColorHex,
    isFavorite = isFavorite,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

fun ClothingItem.toMetadataEntity(): GarmentMetadataEntity = GarmentMetadataEntity(
    clothingItemId = id,
    schemaVersion = metadata.schemaVersion,
    anchors = metadata.anchors,
    layerClassification = metadata.layerClassification,
    defaultZOrder = metadata.defaultZOrder,
    isTuckable = metadata.isTuckable,
    frontOpening = metadata.frontOpening,
    measurements = metadata.measurements,
    sizeLabel = metadata.sizeLabel,
    hasTransparentBackground = metadata.hasTransparentBackground,
    alphaCoverageRatio = metadata.alphaCoverageRatio,
    contentBoundsLeft = metadata.contentBoundsLeft,
    contentBoundsTop = metadata.contentBoundsTop,
    contentBoundsRight = metadata.contentBoundsRight,
    contentBoundsBottom = metadata.contentBoundsBottom,
    partLayout = metadata.partLayout
)

fun SavedOutfitWithGarments.toDomain(): SavedOutfit = SavedOutfit(
    id = outfit.id,
    name = outfit.name,
    bodyModelId = outfit.bodyModelId,
    previewImageUri = outfit.previewImageUri,
    garments = garments.map {
        OutfitGarment(
            outfitId = it.outfitId,
            clothingItemId = it.clothingItemId,
            transform = it.transform
        )
    },
    isFavorite = outfit.isFavorite,
    createdAtEpochMs = outfit.createdAtEpochMs,
    updatedAtEpochMs = outfit.updatedAtEpochMs
)

fun UserPreferencesEntity.toDomain(): UserPreferences = UserPreferences(
    id = id,
    hasCompletedOnboarding = hasCompletedOnboarding,
    preferredUnits = preferredUnits,
    showLandmarkGuides = showLandmarkGuides,
    autoMeshDeformationEnabled = autoMeshDeformationEnabled,
    privacyNoticeAcknowledged = privacyNoticeAcknowledged
)

fun UserPreferences.toEntity(): UserPreferencesEntity = UserPreferencesEntity(
    id = id,
    hasCompletedOnboarding = hasCompletedOnboarding,
    preferredUnits = preferredUnits,
    showLandmarkGuides = showLandmarkGuides,
    autoMeshDeformationEnabled = autoMeshDeformationEnabled,
    privacyNoticeAcknowledged = privacyNoticeAcknowledged
)
