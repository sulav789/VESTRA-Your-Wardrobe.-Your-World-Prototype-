package com.vestra.core.data.local

import androidx.room.TypeConverter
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class VestraTypeConverters {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @TypeConverter
    fun fromUnitSystem(value: UnitSystem): String = value.name

    @TypeConverter
    fun toUnitSystem(raw: String): UnitSystem = UnitSystem.valueOf(raw)

    @TypeConverter
    fun fromGenderPresentation(value: GenderPresentation): String = value.name

    @TypeConverter
    fun toGenderPresentation(raw: String): GenderPresentation = GenderPresentation.valueOf(raw)

    @TypeConverter
    fun fromGarmentCategory(value: GarmentCategory): String = value.name

    @TypeConverter
    fun toGarmentCategory(raw: String): GarmentCategory = GarmentCategory.valueOf(raw)

    @TypeConverter
    fun fromLayerClassification(value: LayerClassification): String = value.name

    @TypeConverter
    fun toLayerClassification(raw: String): LayerClassification = LayerClassification.valueOf(raw)

    @TypeConverter
    fun fromBodyMeasurements(value: BodyMeasurements): String = json.encodeToString(value)

    @TypeConverter
    fun toBodyMeasurements(raw: String): BodyMeasurements = json.decodeFromString(raw)

    @TypeConverter
    fun fromBodyLandmarks(value: BodyLandmarks): String = json.encodeToString(value)

    @TypeConverter
    fun toBodyLandmarks(raw: String): BodyLandmarks = json.decodeFromString(raw)

    @TypeConverter
    fun fromAnchorsMap(value: Map<GarmentAnchorType, NormalizedPoint>): String =
        json.encodeToString(value)

    @TypeConverter
    fun toAnchorsMap(raw: String): Map<GarmentAnchorType, NormalizedPoint> =
        json.decodeFromString(raw)

    @TypeConverter
    fun fromFrontOpening(value: FrontOpeningMetadata): String = json.encodeToString(value)

    @TypeConverter
    fun toFrontOpening(raw: String): FrontOpeningMetadata = json.decodeFromString(raw)

    @TypeConverter
    fun fromGarmentMeasurements(value: GarmentMeasurements): String = json.encodeToString(value)

    @TypeConverter
    fun toGarmentMeasurements(raw: String): GarmentMeasurements = json.decodeFromString(raw)

    @TypeConverter
    fun fromGarmentTransform(value: GarmentTransform): String = json.encodeToString(value)

    @TypeConverter
    fun toGarmentTransform(raw: String): GarmentTransform = json.decodeFromString(raw)

    @TypeConverter
    fun fromBodyAnatomyProfile(value: BodyAnatomyProfile): String = json.encodeToString(value)

    @TypeConverter
    fun toBodyAnatomyProfile(raw: String): BodyAnatomyProfile =
        runCatching { json.decodeFromString<BodyAnatomyProfile>(raw) }.getOrDefault(BodyAnatomyProfile())

    @TypeConverter
    fun fromGarmentPartLayout(value: GarmentPartLayout): String = json.encodeToString(value)

    @TypeConverter
    fun toGarmentPartLayout(raw: String): GarmentPartLayout =
        runCatching { json.decodeFromString<GarmentPartLayout>(raw) }.getOrDefault(GarmentPartLayout())
}
