package com.vestra.core.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class UnitSystem {
    METRIC,
    IMPERIAL
}

object UnitConverter {
    private const val CM_PER_INCH = 2.54
    private const val KG_PER_LB = 0.45359237

    fun cmToInches(cm: Double): Double = cm / CM_PER_INCH

    fun inchesToCm(inches: Double): Double = inches * CM_PER_INCH

    fun feetInchesToCm(feet: Int, inches: Double): Double = ((feet * 12) + inches) * CM_PER_INCH

    fun cmToFeetAndInches(cm: Double): Pair<Int, Double> {
        val totalInches = cmToInches(cm).coerceAtLeast(0.0)
        val feet = (totalInches / 12.0).toInt()
        val remainingInches = totalInches - (feet * 12)
        return feet to remainingInches
    }

    fun kgToLbs(kg: Double): Double = kg / KG_PER_LB

    fun lbsToKg(lbs: Double): Double = lbs * KG_PER_LB

    fun formatHeight(heightCm: Double, unitSystem: UnitSystem): String {
        return when (unitSystem) {
            UnitSystem.METRIC -> "${heightCm.roundToInt()} cm"
            UnitSystem.IMPERIAL -> {
                val (feet, rawInches) = cmToFeetAndInches(heightCm)
                var roundedInches = rawInches.roundToInt()
                var adjustedFeet = feet
                if (roundedInches == 12) {
                    adjustedFeet += 1
                    roundedInches = 0
                }
                "$adjustedFeet' $roundedInches\""
            }
        }
    }

    fun formatWeight(weightKg: Double, unitSystem: UnitSystem): String {
        return when (unitSystem) {
            UnitSystem.METRIC -> "${((weightKg * 10.0).roundToInt() / 10.0)} kg"
            UnitSystem.IMPERIAL -> "${kgToLbs(weightKg).roundToInt()} lbs"
        }
    }

    fun formatLength(lengthCm: Double, unitSystem: UnitSystem): String {
        return when (unitSystem) {
            UnitSystem.METRIC -> "${((lengthCm * 10.0).roundToInt() / 10.0)} cm"
            UnitSystem.IMPERIAL -> "${((cmToInches(lengthCm) * 10.0).roundToInt() / 10.0)} in"
        }
    }
}
