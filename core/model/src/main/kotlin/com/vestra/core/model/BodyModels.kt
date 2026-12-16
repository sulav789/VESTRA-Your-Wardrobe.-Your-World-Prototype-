package com.vestra.core.model

import kotlinx.serialization.Serializable

@Serializable
data class NormalizedPoint(
    val x: Float,
    val y: Float
) {
    fun clamped(): NormalizedPoint = NormalizedPoint(
        x = x.coerceIn(0f, 1f),
        y = y.coerceIn(0f, 1f)
    )
}

@Serializable
enum class GenderPresentation(val label: String) {
    NEUTRAL("Neutral"),
    FEMININE("Feminine"),
    MASCULINE("Masculine"),
    PREFER_NOT_TO_SAY("Prefer not to say")
}

@Serializable
enum class BodyLandmarkType(val displayName: String) {
    NECK_CENTER("Neck Center"),
    LEFT_SHOULDER("Left Shoulder"),
    RIGHT_SHOULDER("Right Shoulder"),
    LEFT_ELBOW("Left Elbow"),
    RIGHT_ELBOW("Right Elbow"),
    LEFT_WRIST("Left Wrist"),
    RIGHT_WRIST("Right Wrist"),
    CHEST_CENTER("Chest Center"),
    WAIST_CENTER("Waist Center"),
    CROTCH_CENTER("Pelvis / Crotch"),
    LEFT_HIP("Left Hip"),
    RIGHT_HIP("Right Hip"),
    LEFT_KNEE("Left Knee"),
    RIGHT_KNEE("Right Knee"),
    LEFT_ANKLE("Left Ankle"),
    RIGHT_ANKLE("Right Ankle")
}

@Serializable
data class BodyLandmarks(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val points: Map<BodyLandmarkType, NormalizedPoint> = defaultProportions(),
    val isUserCalibrated: Boolean = false
) {
    fun pointOrDefault(type: BodyLandmarkType): NormalizedPoint =
        points[type] ?: defaultProportions().getValue(type)

    fun withUpdatedPoint(type: BodyLandmarkType, point: NormalizedPoint): BodyLandmarks =
        copy(
            points = points + (type to point.clamped()),
            isUserCalibrated = true
        )

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        /**
         * Standardized front-facing neutral standing pose coordinates in [0..1] image space.
         * Serves only as an editable starting template; users can calibrate landmarks to match
         * their imported body model image.
         */
        fun defaultProportions(): Map<BodyLandmarkType, NormalizedPoint> = mapOf(
            BodyLandmarkType.NECK_CENTER to NormalizedPoint(0.50f, 0.19f),
            BodyLandmarkType.LEFT_SHOULDER to NormalizedPoint(0.39f, 0.23f),
            BodyLandmarkType.RIGHT_SHOULDER to NormalizedPoint(0.61f, 0.23f),
            BodyLandmarkType.LEFT_ELBOW to NormalizedPoint(0.34f, 0.36f),
            BodyLandmarkType.RIGHT_ELBOW to NormalizedPoint(0.66f, 0.36f),
            BodyLandmarkType.LEFT_WRIST to NormalizedPoint(0.31f, 0.48f),
            BodyLandmarkType.RIGHT_WRIST to NormalizedPoint(0.69f, 0.48f),
            BodyLandmarkType.CHEST_CENTER to NormalizedPoint(0.50f, 0.29f),
            BodyLandmarkType.WAIST_CENTER to NormalizedPoint(0.50f, 0.41f),
            BodyLandmarkType.LEFT_HIP to NormalizedPoint(0.43f, 0.48f),
            BodyLandmarkType.RIGHT_HIP to NormalizedPoint(0.57f, 0.48f),
            BodyLandmarkType.CROTCH_CENTER to NormalizedPoint(0.50f, 0.51f),
            BodyLandmarkType.LEFT_KNEE to NormalizedPoint(0.44f, 0.69f),
            BodyLandmarkType.RIGHT_KNEE to NormalizedPoint(0.56f, 0.69f),
            BodyLandmarkType.LEFT_ANKLE to NormalizedPoint(0.45f, 0.89f),
            BodyLandmarkType.RIGHT_ANKLE to NormalizedPoint(0.55f, 0.89f)
        )
    }
}

@Serializable
data class BodyMeasurements(
    val shoulderWidthCm: Double? = null,
    val chestCm: Double? = null,
    val waistCm: Double? = null,
    val hipCm: Double? = null,
    val inseamCm: Double? = null,
    val neckCm: Double? = null,
    val armLengthCm: Double? = null
)

@Serializable
data class UserProfile(
    val id: Long = 1L,
    val displayName: String,
    val heightCm: Double,
    val weightKg: Double,
    val age: Int? = null,
    val genderPresentation: GenderPresentation = GenderPresentation.NEUTRAL,
    val measurements: BodyMeasurements = BodyMeasurements(),
    val preferredUnits: UnitSystem = UnitSystem.METRIC,
    val isLocalGuest: Boolean = true,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Serializable
data class BodyContourSlice(
    val y: Float,
    val leftX: Float,
    val rightX: Float
) {
    val width: Float get() = (rightX - leftX).coerceAtLeast(0.02f)
    val centerX: Float get() = (leftX + rightX) / 2f
}

@Serializable
data class BodyAnatomyProfile(
    val schemaVersion: Int = 1,
    val headTopY: Float = 0.05f,
    val chinY: Float = 0.165f,
    val neckLeftX: Float = 0.455f,
    val neckRightX: Float = 0.545f,
    val neckBaseY: Float = 0.21f,
    val leftShoulderOuter: NormalizedPoint = NormalizedPoint(0.355f, 0.23f),
    val rightShoulderOuter: NormalizedPoint = NormalizedPoint(0.645f, 0.23f),
    val leftArmpit: NormalizedPoint = NormalizedPoint(0.415f, 0.295f),
    val rightArmpit: NormalizedPoint = NormalizedPoint(0.585f, 0.295f),
    val armThicknessRatio: Float = 0.055f,
    val legThicknessRatio: Float = 0.085f,
    val torsoSlices: List<BodyContourSlice> = defaultTorsoSlices(),
    val detectedByMlKit: Boolean = false
) {
    fun sliceAtY(targetY: Float): BodyContourSlice {
        if (torsoSlices.isEmpty()) return BodyContourSlice(targetY, 0.42f, 0.58f)
        val clampedY = targetY.coerceIn(torsoSlices.first().y, torsoSlices.last().y)
        val upperIdx = torsoSlices.indexOfFirst { it.y >= clampedY }.coerceAtLeast(0)
        if (upperIdx == 0) return torsoSlices.first()
        val a = torsoSlices[upperIdx - 1]
        val b = torsoSlices[upperIdx]
        val span = (b.y - a.y).takeIf { it > 0.0001f } ?: return b
        val t = ((clampedY - a.y) / span).coerceIn(0f, 1f)
        return BodyContourSlice(
            y = clampedY,
            leftX = a.leftX + (b.leftX - a.leftX) * t,
            rightX = a.rightX + (b.rightX - a.rightX) * t
        )
    }

    companion object {
        fun defaultTorsoSlices(): List<BodyContourSlice> = listOf(
            BodyContourSlice(0.21f, 0.39f, 0.61f),
            BodyContourSlice(0.26f, 0.405f, 0.595f),
            BodyContourSlice(0.31f, 0.415f, 0.585f),
            BodyContourSlice(0.36f, 0.425f, 0.575f),
            BodyContourSlice(0.41f, 0.43f, 0.57f),
            BodyContourSlice(0.46f, 0.42f, 0.58f),
            BodyContourSlice(0.51f, 0.415f, 0.585f),
            BodyContourSlice(0.60f, 0.425f, 0.575f),
            BodyContourSlice(0.70f, 0.435f, 0.565f),
            BodyContourSlice(0.80f, 0.445f, 0.555f),
            BodyContourSlice(0.90f, 0.45f, 0.55f)
        )
    }
}

@Serializable
data class BodyModel(
    val id: String,
    val profileId: Long = 1L,
    val imageUri: String,
    val referencePhotoUri: String? = null,
    val imageWidth: Int,
    val imageHeight: Int,
    val hasTransparentBackground: Boolean,
    val landmarks: BodyLandmarks = BodyLandmarks(),
    val anatomyProfile: BodyAnatomyProfile = BodyAnatomyProfile(),
    val notes: String = "",
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)
