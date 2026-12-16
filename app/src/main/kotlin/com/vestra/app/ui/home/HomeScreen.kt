package com.vestra.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.vestra.core.designsystem.VestraCard
import com.vestra.core.designsystem.VestraColors
import com.vestra.core.designsystem.VestraEmptyState
import com.vestra.core.designsystem.VestraOutlinedButton
import com.vestra.core.designsystem.VestraPrimaryButton
import com.vestra.core.designsystem.VestraSectionHeader
import com.vestra.core.model.UnitConverter

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenStudio: () -> Unit,
    onOpenWardrobe: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenOutfits: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VestraColors.WarmOffWhite)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Brand Masthead
        Column {
            Text(
                text = "VESTRA · YOUR WARDROBE. YOUR WORLD.",
                style = MaterialTheme.typography.labelSmall,
                color = VestraColors.RefinedBronze
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = state.profile?.let { "Welcome back, ${it.displayName}" }
                    ?: "Welcome to your private studio",
                style = MaterialTheme.typography.displaySmall,
                color = VestraColors.DeepCharcoal
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Offline-first personal wardrobe and 2D dressing engine.",
                style = MaterialTheme.typography.bodyMedium,
                color = VestraColors.CharcoalMuted
            )
        }

        // Body Model Preview + Studio Shortcut
        VestraCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VestraColors.SoftLinen,
                    modifier = Modifier.size(width = 86.dp, height = 118.dp)
                ) {
                    val bodyUri = state.bodyModel?.imageUri
                    if (bodyUri != null) {
                        AsyncImage(
                            model = bodyUri,
                            contentDescription = "Digital body model preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = Icons.Outlined.AccessibilityNew,
                                contentDescription = null,
                                tint = VestraColors.RefinedBronze
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "No body",
                                style = MaterialTheme.typography.labelSmall,
                                color = VestraColors.CharcoalMuted
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.bodyModel != null) "Digital Body Ready" else "Body Profile Setup",
                        style = MaterialTheme.typography.titleMedium,
                        color = VestraColors.DeepCharcoal
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val profileSummary = state.profile?.let {
                        "${UnitConverter.formatHeight(it.heightCm, it.preferredUnits)} · ${UnitConverter.formatWeight(it.weightKg, it.preferredUnits)}"
                    } ?: "Add your height, weight, and digital body asset."
                    Text(
                        text = profileSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = VestraColors.CharcoalMuted
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    if (state.bodyModel != null) {
                        VestraPrimaryButton(
                            text = "Open Outfit Studio",
                            onClick = onOpenStudio,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        VestraOutlinedButton(
                            text = if (state.profile == null) "Set Up Profile" else "Configure Body",
                            onClick = onOpenProfile,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Quick Wardrobe Statistics
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatCard(
                label = "WARDROBE ITEMS",
                value = state.wardrobeCount.toString(),
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "SAVED OUTFITS",
                value = state.outfitCount.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        // Recently Added Clothes
        VestraSectionHeader(
            title = "Recently Added Clothes",
            action = {
                androidx.compose.material3.TextButton(onClick = onOpenWardrobe) {
                    Text("VIEW ALL", style = MaterialTheme.typography.labelLarge)
                }
            }
        )

        if (state.recentClothes.isEmpty()) {
            VestraEmptyState(
                icon = Icons.Outlined.Checkroom,
                title = "Your digital wardrobe is empty",
                description = "Import clothing items in My Wardrobe to organize pieces and try them on in Outfit Studio.",
                actionText = "Go to My Wardrobe",
                onActionClick = onOpenWardrobe
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                items(state.recentClothes, key = { it.id }) { item ->
                    VestraCard(
                        modifier = Modifier.width(126.dp),
                        contentPadding = PaddingValues(10.dp)
                    ) {
                        AsyncImage(
                            model = item.thumbnailUri ?: item.imageUri,
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                                .background(VestraColors.SoftLinen, RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1
                        )
                        Text(
                            text = item.category.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = VestraColors.CharcoalMuted,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Recently Saved Outfits
        VestraSectionHeader(
            title = "Recently Saved Outfits",
            action = {
                androidx.compose.material3.TextButton(onClick = onOpenOutfits) {
                    Text("COLLECTION", style = MaterialTheme.typography.labelLarge)
                }
            }
        )

        if (state.recentOutfits.isEmpty()) {
            VestraEmptyState(
                icon = Icons.Outlined.CollectionsBookmark,
                title = "No saved outfits yet",
                description = "Compose an outfit in Outfit Studio and save it for quick offline preview and export.",
                actionText = "Open Outfit Studio",
                onActionClick = onOpenStudio
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                items(state.recentOutfits, key = { it.id }) { outfit ->
                    VestraCard(
                        modifier = Modifier.width(150.dp),
                        contentPadding = PaddingValues(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = VestraColors.SoftLinen,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                        ) {
                            if (outfit.previewImageUri != null) {
                                AsyncImage(
                                    model = outfit.previewImageUri,
                                    contentDescription = outfit.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                androidx.compose.material3.Icon(
                                    imageVector = Icons.Outlined.AutoAwesomeMosaic,
                                    contentDescription = null,
                                    tint = VestraColors.RefinedBronze,
                                    modifier = Modifier.padding(32.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = outfit.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1
                        )
                        Text(
                            text = "${outfit.garments.size} pieces",
                            style = MaterialTheme.typography.bodyMedium,
                            color = VestraColors.CharcoalMuted
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    VestraCard(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = VestraColors.CharcoalMuted
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = VestraColors.DeepCharcoal
        )
    }
}
