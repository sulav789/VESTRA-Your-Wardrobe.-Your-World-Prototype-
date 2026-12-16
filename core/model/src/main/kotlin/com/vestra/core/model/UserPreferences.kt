package com.vestra.core.model

import kotlinx.serialization.Serializable

@Serializable
data class UserPreferences(
    val id: Long = 1L,
    val hasCompletedOnboarding: Boolean = false,
    val preferredUnits: UnitSystem = UnitSystem.METRIC,
    val showLandmarkGuides: Boolean = true,
    val autoMeshDeformationEnabled: Boolean = true,
    val privacyNoticeAcknowledged: Boolean = false
)

enum class WardrobeSortOption(val label: String) {
    NEWEST("Newest First"),
    OLDEST("Oldest First"),
    NAME_ASC("Name (A–Z)"),
    FAVORITES_FIRST("Favorites First")
}
