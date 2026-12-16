package com.vestra.core.model

import kotlinx.serialization.Serializable

@Serializable
data class GarmentTransform(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDegrees: Float = 0f,
    val zOrder: Int = 20,
    val isTuckedIn: Boolean = false,
    val anchorOverrides: Map<GarmentAnchorType, NormalizedPoint> = emptyMap(),
    val isManuallyAdjusted: Boolean = false,
    val bodyHugStrength: Float = 0.85f,
    val shadingIntensity: Float = 0.35f,
    val enableCollarDepth: Boolean = true,
    val enableSleeveSegmentation: Boolean = true,
    val enableHandsOverCuffs: Boolean = true,
    val frontOpeningOverrideRatio: Float? = null
)

@Serializable
data class OutfitGarment(
    val outfitId: String,
    val clothingItemId: String,
    val transform: GarmentTransform
)

@Serializable
data class SavedOutfit(
    val id: String,
    val name: String,
    val bodyModelId: String?,
    val previewImageUri: String?,
    val garments: List<OutfitGarment>,
    val isFavorite: Boolean = false,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)
