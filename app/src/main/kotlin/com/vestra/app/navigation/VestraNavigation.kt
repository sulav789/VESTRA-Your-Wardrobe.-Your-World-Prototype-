package com.vestra.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.ui.graphics.vector.ImageVector

enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    HOME("home", "Home", Icons.Outlined.Home),
    WARDROBE("wardrobe", "My Wardrobe", Icons.Outlined.Checkroom),
    STUDIO("studio", "Outfit Studio", Icons.Outlined.AutoAwesomeMosaic),
    OUTFITS("outfits", "Saved Outfits", Icons.Outlined.CollectionsBookmark),
    PROFILE("profile", "Profile", Icons.Outlined.PersonOutline)
}

object VestraRoutes {
    const val ONBOARDING = "onboarding"
    const val MAIN_GRAPH = "main"
}
