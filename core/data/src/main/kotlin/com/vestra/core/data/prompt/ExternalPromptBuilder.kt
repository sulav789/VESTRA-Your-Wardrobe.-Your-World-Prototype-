package com.vestra.core.data.prompt

import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GenderPresentation
import com.vestra.core.model.UnitConverter
import com.vestra.core.model.UserProfile
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Generates local, safely URL-encoded prompts for optional manual use in external ChatGPT.
 * VESTRA never calls OpenAI APIs, never auto-uploads private photos, and never assumes
 * ChatGPT automatically returns generated images back into the app.
 */
object ExternalPromptBuilder {
    private const val CHATGPT_BASE_URL = "https://chatgpt.com/"

    fun buildBodyModelPrompt(profile: UserProfile, hasReferencePhoto: Boolean): String {
        val units = profile.preferredUnits
        val heightText = UnitConverter.formatHeight(profile.heightCm, units)
        val weightText = UnitConverter.formatWeight(profile.weightKg, units)

        val optionalMeasurements = buildList {
            profile.age?.let { add("Age: $it") }
            if (profile.genderPresentation != GenderPresentation.PREFER_NOT_TO_SAY) {
                add("Presentation: ${profile.genderPresentation.label}")
            }
            profile.measurements.shoulderWidthCm?.let {
                add("Shoulder width: ${UnitConverter.formatLength(it, units)}")
            }
            profile.measurements.chestCm?.let {
                add("Chest: ${UnitConverter.formatLength(it, units)}")
            }
            profile.measurements.waistCm?.let {
                add("Waist: ${UnitConverter.formatLength(it, units)}")
            }
            profile.measurements.hipCm?.let {
                add("Hip: ${UnitConverter.formatLength(it, units)}")
            }
            profile.measurements.inseamCm?.let {
                add("Inseam: ${UnitConverter.formatLength(it, units)}")
            }
        }

        val referenceInstruction = if (hasReferencePhoto) {
            "Use the front-facing full-body reference photograph I attach in this chat to preserve my likeness, skin tone, hair, and build."
        } else {
            "Create a realistic, natural human figure matching these proportions."
        }

        return buildString {
            appendLine("Create a clean, standardized full-body 2D virtual dressing avatar PNG.")
            appendLine(referenceInstruction)
            appendLine()
            appendLine("Profile proportions:")
            appendLine("- Height: $heightText")
            appendLine("- Weight: $weightText")
            if (optionalMeasurements.isNotEmpty()) {
                optionalMeasurements.forEach { appendLine("- $it") }
            }
            appendLine()
            appendLine("Strict asset requirements:")
            appendLine("- Exact front-facing standing pose, looking straight ahead, neutral posture.")
            appendLine("- Full body visible from top of head to feet with small equal margins.")
            appendLine("- Arms relaxed slightly away from the torso (natural A-pose) so hands/arms do not block the waist or hips.")
            appendLine("- Plain, fitted neutral base layer (simple seamless tank top and fitted shorts/leggings) so layered clothes fit cleanly.")
            appendLine("- Transparent background (or solid flat pure white #FFFFFF studio background if transparency is unavailable), no floor shadows, no props, no text.")
            append("- Consistent studio lighting, sharp edges, high-resolution portrait aspect ratio (e.g. 1024x1792).")
        }.trim()
    }

    fun buildClothingAssetPrompt(
        category: GarmentCategory,
        garmentName: String? = null,
        colorHint: String? = null
    ): String {
        val categoryGuidance = when (category) {
            GarmentCategory.T_SHIRTS, GarmentCategory.SHIRTS, GarmentCategory.SWEATERS, GarmentCategory.HOODIES ->
                "Garment sleeves angled slightly outward symmetrically so they align naturally onto a standing A-pose figure."
            GarmentCategory.JACKETS, GarmentCategory.COATS ->
                "Keep the front cleanly framed and symmetrical with sleeves angled slightly outward for layering over tops."
            GarmentCategory.TROUSERS, GarmentCategory.JEANS, GarmentCategory.SHORTS ->
                "Straight front-facing view, waistband level at top, legs slightly separated symmetrically."
            GarmentCategory.SKIRTS, GarmentCategory.DRESSES ->
                "Clean symmetrical front-facing silhouette hanging naturally without twisting."
            GarmentCategory.SHOES ->
                "Clean front-facing pair of shoes aligned side-by-side at eye-level angle suitable for standing feet."
            GarmentCategory.ACCESSORIES ->
                "Centered straight-on front view ready to place over an outfit."
        }

        val itemLine = buildString {
            append("Category: ${category.displayName}")
            if (!garmentName.isNullOrBlank()) append(" ($garmentName)")
            if (!colorHint.isNullOrBlank()) append(", Color: $colorHint")
        }

        return buildString {
            appendLine("Extract and standardize the clothing item from the photo I attach into a clean 2D digital wardrobe asset.")
            appendLine(itemLine)
            appendLine()
            appendLine("Strict requirements:")
            appendLine("- Clean front-facing flat/ghost-mannequin garment representation.")
            appendLine("- Preserve the exact original garment color, texture, pattern, prints, buttons, and design details.")
            appendLine("- Transparent background (PNG). No human model, no visible mannequin, no hangers, no hands, no background clutter.")
            appendLine("- No drop shadows or cast shadows.")
            appendLine("- Standardized straight vertical orientation, centered with balanced margins.")
            append("- $categoryGuidance")
        }.trim()
    }

    fun buildChatGptLaunchUrl(prompt: String): String {
        val encoded = URLEncoder.encode(prompt, StandardCharsets.UTF_8.toString())
            .replace("+", "%20")
        return "$CHATGPT_BASE_URL?q=$encoded"
    }
}
