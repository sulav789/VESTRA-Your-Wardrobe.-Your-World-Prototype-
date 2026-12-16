package com.vestra.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class GarmentCategory(
    val displayName: String,
    val defaultLayer: LayerClassification,
    val defaultZOrder: Int,
    val isTuckable: Boolean = false
) {
    T_SHIRTS("T-Shirts", LayerClassification.BASE_TOP, 20, isTuckable = true),
    SHIRTS("Shirts", LayerClassification.BASE_TOP, 22, isTuckable = true),
    SWEATERS("Sweaters", LayerClassification.MID_TOP, 25, isTuckable = false),
    HOODIES("Hoodies", LayerClassification.MID_TOP, 26, isTuckable = false),
    TROUSERS("Trousers", LayerClassification.BOTTOM, 35, isTuckable = false),
    JEANS("Jeans", LayerClassification.BOTTOM, 35, isTuckable = false),
    SHORTS("Shorts", LayerClassification.BOTTOM, 35, isTuckable = false),
    SKIRTS("Skirts", LayerClassification.BOTTOM, 36, isTuckable = false),
    DRESSES("Dresses", LayerClassification.FULL_BODY, 30, isTuckable = false),
    SHOES("Shoes", LayerClassification.FOOTWEAR, 42, isTuckable = false),
    JACKETS("Jackets", LayerClassification.OUTERWEAR, 50, isTuckable = false),
    COATS("Coats", LayerClassification.OUTERWEAR, 52, isTuckable = false),
    ACCESSORIES("Accessories", LayerClassification.ACCESSORY, 60, isTuckable = false)
}

@Serializable
enum class LayerClassification(val label: String, val baseZOrder: Int) {
    BODY_BASE("Body Base", 0),
    UNDERWEAR("Undergarment", 10),
    BASE_TOP("Base Top", 20),
    MID_TOP("Mid Top", 25),
    FULL_BODY("Full Body", 30),
    BOTTOM("Bottom", 35),
    FOOTWEAR("Footwear", 42),
    OUTERWEAR("Outerwear", 50),
    ACCESSORY("Accessory", 60)
}

@Serializable
enum class GarmentAnchorType(val displayName: String) {
    NECK("Neck"),
    LEFT_SHOULDER("Left Shoulder"),
    RIGHT_SHOULDER("Right Shoulder"),
    LEFT_SLEEVE_END("Left Sleeve End"),
    RIGHT_SLEEVE_END("Right Sleeve End"),
    LEFT_WAIST("Left Waist"),
    RIGHT_WAIST("Right Waist"),
    WAIST_CENTER("Waist Center"),
    CROTCH("Crotch"),
    LEFT_HIP("Left Hip"),
    RIGHT_HIP("Right Hip"),
    LEFT_LEG_END("Left Leg End"),
    RIGHT_LEG_END("Right Leg End"),
    BOTTOM_HEM_CENTER("Bottom Hem"),
    BOTTOM_HEM_LEFT("Bottom Hem Left"),
    BOTTOM_HEM_RIGHT("Bottom Hem Right"),
    PRIMARY_CENTER("Primary Anchor"),
    COLLAR_BACK_CENTER("Back Collar"),
    COLLAR_LEFT_PEAK("Left Collar Tip"),
    COLLAR_RIGHT_PEAK("Right Collar Tip"),
    LEFT_ARMPIT("Left Armpit"),
    RIGHT_ARMPIT("Right Armpit"),
    LEFT_CUFF("Left Cuff"),
    RIGHT_CUFF("Right Cuff")
}

@Serializable
data class GarmentPartLayout(
    val hasCollaredNeckline: Boolean = false,
    val collarBackBottomY: Float = 0.15f,
    val collarOpeningHalfWidth: Float = 0.085f,
    val neckDipDepthY: Float = 0.22f,
    val armholeSplitLeftX: Float = 0.29f,
    val armholeSplitRightX: Float = 0.71f,
    val armholeBottomY: Float = 0.37f,
    val autoDetectedCategory: GarmentCategory? = null,
    val detectionConfidence: Float = 0f,
    val partSegmentationEnabled: Boolean = true
)

@Serializable
enum class FrontOpeningType {
    NONE,
    CENTER_ZIP,
    OPEN_FRONT,
    BUTTONED
}

@Serializable
data class FrontOpeningMetadata(
    val type: FrontOpeningType = FrontOpeningType.NONE,
    val splitCenterX: Float = 0.5f,
    val openingWidthRatio: Float = 0.0f
)

@Serializable
data class GarmentMeasurements(
    val chestWidthCm: Double? = null,
    val lengthCm: Double? = null,
    val shoulderWidthCm: Double? = null,
    val waistWidthCm: Double? = null,
    val hipWidthCm: Double? = null,
    val inseamCm: Double? = null
)

@Serializable
data class GarmentMetadata(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val anchors: Map<GarmentAnchorType, NormalizedPoint> = emptyMap(),
    val layerClassification: LayerClassification = LayerClassification.BASE_TOP,
    val defaultZOrder: Int = 20,
    val isTuckable: Boolean = false,
    val frontOpening: FrontOpeningMetadata = FrontOpeningMetadata(),
    val measurements: GarmentMeasurements = GarmentMeasurements(),
    val sizeLabel: String? = null,
    val hasTransparentBackground: Boolean = false,
    val alphaCoverageRatio: Float = 1f,
    val contentBoundsLeft: Float = 0f,
    val contentBoundsTop: Float = 0f,
    val contentBoundsRight: Float = 1f,
    val contentBoundsBottom: Float = 1f,
    val partLayout: GarmentPartLayout = GarmentPartLayout()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        fun defaultForCategory(category: GarmentCategory): GarmentMetadata {
            val anchors = when (category) {
                GarmentCategory.T_SHIRTS,
                GarmentCategory.SHIRTS,
                GarmentCategory.SWEATERS,
                GarmentCategory.HOODIES -> mapOf(
                    GarmentAnchorType.NECK to NormalizedPoint(0.50f, 0.14f),
                    GarmentAnchorType.LEFT_SHOULDER to NormalizedPoint(0.28f, 0.19f),
                    GarmentAnchorType.RIGHT_SHOULDER to NormalizedPoint(0.72f, 0.19f),
                    GarmentAnchorType.LEFT_SLEEVE_END to NormalizedPoint(0.12f, 0.45f),
                    GarmentAnchorType.RIGHT_SLEEVE_END to NormalizedPoint(0.88f, 0.45f),
                    GarmentAnchorType.LEFT_WAIST to NormalizedPoint(0.28f, 0.78f),
                    GarmentAnchorType.RIGHT_WAIST to NormalizedPoint(0.72f, 0.78f),
                    GarmentAnchorType.BOTTOM_HEM_CENTER to NormalizedPoint(0.50f, 0.90f)
                )

                GarmentCategory.JACKETS,
                GarmentCategory.COATS -> mapOf(
                    GarmentAnchorType.NECK to NormalizedPoint(0.50f, 0.12f),
                    GarmentAnchorType.LEFT_SHOULDER to NormalizedPoint(0.27f, 0.18f),
                    GarmentAnchorType.RIGHT_SHOULDER to NormalizedPoint(0.73f, 0.18f),
                    GarmentAnchorType.LEFT_SLEEVE_END to NormalizedPoint(0.10f, 0.78f),
                    GarmentAnchorType.RIGHT_SLEEVE_END to NormalizedPoint(0.90f, 0.78f),
                    GarmentAnchorType.LEFT_WAIST to NormalizedPoint(0.27f, 0.74f),
                    GarmentAnchorType.RIGHT_WAIST to NormalizedPoint(0.73f, 0.74f),
                    GarmentAnchorType.BOTTOM_HEM_CENTER to NormalizedPoint(0.50f, 0.92f)
                )

                GarmentCategory.TROUSERS,
                GarmentCategory.JEANS,
                GarmentCategory.SHORTS -> mapOf(
                    GarmentAnchorType.WAIST_CENTER to NormalizedPoint(0.50f, 0.08f),
                    GarmentAnchorType.LEFT_WAIST to NormalizedPoint(0.28f, 0.08f),
                    GarmentAnchorType.RIGHT_WAIST to NormalizedPoint(0.72f, 0.08f),
                    GarmentAnchorType.CROTCH to NormalizedPoint(0.50f, 0.32f),
                    GarmentAnchorType.LEFT_LEG_END to NormalizedPoint(0.32f, 0.94f),
                    GarmentAnchorType.RIGHT_LEG_END to NormalizedPoint(0.68f, 0.94f),
                    GarmentAnchorType.BOTTOM_HEM_LEFT to NormalizedPoint(0.32f, 0.94f),
                    GarmentAnchorType.BOTTOM_HEM_RIGHT to NormalizedPoint(0.68f, 0.94f)
                )

                GarmentCategory.SKIRTS -> mapOf(
                    GarmentAnchorType.WAIST_CENTER to NormalizedPoint(0.50f, 0.08f),
                    GarmentAnchorType.LEFT_WAIST to NormalizedPoint(0.30f, 0.08f),
                    GarmentAnchorType.RIGHT_WAIST to NormalizedPoint(0.70f, 0.08f),
                    GarmentAnchorType.LEFT_HIP to NormalizedPoint(0.24f, 0.34f),
                    GarmentAnchorType.RIGHT_HIP to NormalizedPoint(0.76f, 0.34f),
                    GarmentAnchorType.BOTTOM_HEM_LEFT to NormalizedPoint(0.20f, 0.92f),
                    GarmentAnchorType.BOTTOM_HEM_RIGHT to NormalizedPoint(0.80f, 0.92f)
                )

                GarmentCategory.DRESSES -> mapOf(
                    GarmentAnchorType.NECK to NormalizedPoint(0.50f, 0.10f),
                    GarmentAnchorType.LEFT_SHOULDER to NormalizedPoint(0.31f, 0.14f),
                    GarmentAnchorType.RIGHT_SHOULDER to NormalizedPoint(0.69f, 0.14f),
                    GarmentAnchorType.LEFT_WAIST to NormalizedPoint(0.34f, 0.42f),
                    GarmentAnchorType.RIGHT_WAIST to NormalizedPoint(0.66f, 0.42f),
                    GarmentAnchorType.LEFT_HIP to NormalizedPoint(0.28f, 0.56f),
                    GarmentAnchorType.RIGHT_HIP to NormalizedPoint(0.72f, 0.56f),
                    GarmentAnchorType.BOTTOM_HEM_LEFT to NormalizedPoint(0.24f, 0.93f),
                    GarmentAnchorType.BOTTOM_HEM_RIGHT to NormalizedPoint(0.76f, 0.93f)
                )

                GarmentCategory.SHOES -> mapOf(
                    GarmentAnchorType.PRIMARY_CENTER to NormalizedPoint(0.50f, 0.50f),
                    GarmentAnchorType.LEFT_LEG_END to NormalizedPoint(0.32f, 0.35f),
                    GarmentAnchorType.RIGHT_LEG_END to NormalizedPoint(0.68f, 0.35f)
                )

                GarmentCategory.ACCESSORIES -> mapOf(
                    GarmentAnchorType.PRIMARY_CENTER to NormalizedPoint(0.50f, 0.50f)
                )
            }

            val opening = if (category == GarmentCategory.JACKETS || category == GarmentCategory.COATS) {
                FrontOpeningMetadata(type = FrontOpeningType.OPEN_FRONT, splitCenterX = 0.50f, openingWidthRatio = 0.12f)
            } else {
                FrontOpeningMetadata()
            }

            val partLayout = when (category) {
                GarmentCategory.SHIRTS -> GarmentPartLayout(
                    hasCollaredNeckline = true,
                    collarBackBottomY = 0.145f,
                    collarOpeningHalfWidth = 0.085f,
                    neckDipDepthY = 0.23f,
                    armholeSplitLeftX = 0.29f,
                    armholeSplitRightX = 0.71f,
                    armholeBottomY = 0.38f,
                    partSegmentationEnabled = true
                )
                GarmentCategory.JACKETS, GarmentCategory.COATS -> GarmentPartLayout(
                    hasCollaredNeckline = true,
                    collarBackBottomY = 0.135f,
                    collarOpeningHalfWidth = 0.095f,
                    neckDipDepthY = 0.28f,
                    armholeSplitLeftX = 0.28f,
                    armholeSplitRightX = 0.72f,
                    armholeBottomY = 0.39f,
                    partSegmentationEnabled = true
                )
                GarmentCategory.T_SHIRTS, GarmentCategory.SWEATERS, GarmentCategory.HOODIES -> GarmentPartLayout(
                    hasCollaredNeckline = false,
                    collarBackBottomY = 0.135f,
                    collarOpeningHalfWidth = 0.095f,
                    neckDipDepthY = 0.19f,
                    armholeSplitLeftX = 0.29f,
                    armholeSplitRightX = 0.71f,
                    armholeBottomY = 0.37f,
                    partSegmentationEnabled = true
                )
                else -> GarmentPartLayout(partSegmentationEnabled = false)
            }

            return GarmentMetadata(
                anchors = anchors,
                layerClassification = category.defaultLayer,
                defaultZOrder = category.defaultZOrder,
                isTuckable = category.isTuckable,
                frontOpening = opening,
                partLayout = partLayout
            )
        }
    }
}

@Serializable
data class ClothingItem(
    val id: String,
    val name: String,
    val category: GarmentCategory,
    val imageUri: String,
    val thumbnailUri: String? = null,
    val imageWidth: Int,
    val imageHeight: Int,
    val primaryColorName: String,
    val primaryColorHex: Long? = null,
    val isFavorite: Boolean = false,
    val metadata: GarmentMetadata,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)
