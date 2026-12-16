package com.vestra.core.data

import com.vestra.core.data.prompt.ExternalPromptBuilder
import com.vestra.core.model.BodyMeasurements
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GenderPresentation
import com.vestra.core.model.UnitSystem
import com.vestra.core.model.UserProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalPromptBuilderTest {

    @Test
    fun `body model prompt includes profile measurements and neutral pose rules`() {
        val profile = UserProfile(
            displayName = "Maya",
            heightCm = 168.0,
            weightKg = 60.0,
            age = 26,
            genderPresentation = GenderPresentation.FEMININE,
            measurements = BodyMeasurements(waistCm = 68.0, hipCm = 94.0),
            preferredUnits = UnitSystem.METRIC,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L
        )
        val prompt = ExternalPromptBuilder.buildBodyModelPrompt(profile, hasReferencePhoto = true)
        assertTrue(prompt.contains("168 cm"))
        assertTrue(prompt.contains("60.0 kg"))
        assertTrue(prompt.contains("Waist: 68.0 cm"))
        assertTrue(prompt.contains("front-facing standing pose"))
        assertTrue(prompt.contains("reference photograph I attach"))
    }

    @Test
    fun `clothing prompt enforces transparent background and no human model`() {
        val prompt = ExternalPromptBuilder.buildClothingAssetPrompt(
            category = GarmentCategory.JACKETS,
            garmentName = "Camel Trench",
            colorHint = "Camel"
        )
        assertTrue(prompt.contains("Jackets"))
        assertTrue(prompt.contains("Transparent background"))
        assertTrue(prompt.contains("No human model"))
        assertTrue(prompt.contains("mannequin", ignoreCase = true))
    }

    @Test
    fun `launch url encodes query safely without inventing upload params`() {
        val url = ExternalPromptBuilder.buildChatGptLaunchUrl("Hello world & garment")
        assertTrue(url.startsWith("https://chatgpt.com/?q="))
        assertFalse(url.contains(" "))
        assertFalse(url.contains("upload="))
    }
}
