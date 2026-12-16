package com.vestra.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeasurementUnitsTest {

    @Test
    fun `metric and imperial height round-trip stays within 0_1 cm`() {
        val originalCm = 175.0
        val (feet, inches) = UnitConverter.cmToFeetAndInches(originalCm)
        val reconstructedCm = UnitConverter.feetInchesToCm(feet, inches)
        assertEquals(originalCm, reconstructedCm, 0.1)
    }

    @Test
    fun `formatHeight handles imperial 12 inch rollover`() {
        // 182.88 cm is exactly 6'0"
        val formatted = UnitConverter.formatHeight(182.80, UnitSystem.IMPERIAL)
        assertEquals("6' 0\"", formatted)
    }

    @Test
    fun `weight conversion round-trips accurately`() {
        val kg = 68.5
        val lbs = UnitConverter.kgToLbs(kg)
        assertEquals(kg, UnitConverter.lbsToKg(lbs), 0.01)
    }

    @Test
    fun `normalized point clamps out of range values`() {
        val clamped = NormalizedPoint(-0.4f, 1.35f).clamped()
        assertEquals(0f, clamped.x, 0.0001f)
        assertEquals(1f, clamped.y, 0.0001f)
    }

    @Test
    fun `every garment category produces non-empty default metadata anchors`() {
        GarmentCategory.entries.forEach { category ->
            val metadata = GarmentMetadata.defaultForCategory(category)
            assertTrue("Expected anchors for $category", metadata.anchors.isNotEmpty())
            assertEquals(category.defaultLayer, metadata.layerClassification)
            assertEquals(category.defaultZOrder, metadata.defaultZOrder)
        }
    }
}
