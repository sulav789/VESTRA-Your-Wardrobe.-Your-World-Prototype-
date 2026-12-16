package com.vestra.app.ui.hanger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vestra.core.designsystem.VestraColors
import com.vestra.core.model.ClothingItem
import com.vestra.core.model.GarmentCategory

/**
 * Tactile horizontal virtual clothing hanger rail.
 * Integrates into both Wardrobe preview and Outfit Studio garment selection.
 */
@Composable
fun VirtualHangerBar(
    items: List<ClothingItem>,
    selectedCategory: GarmentCategory?,
    onCategorySelected: (GarmentCategory?) -> Unit,
    selectedItemIds: Set<String>,
    onItemClick: (ClothingItem) -> Unit,
    modifier: Modifier = Modifier,
    showOnlyPopulatedCategories: Boolean = false
) {
    val visibleCategories = if (showOnlyPopulatedCategories) {
        val present = items.map { it.category }.toSet()
        GarmentCategory.entries.filter { it in present }
    } else {
        GarmentCategory.entries
    }

    val filteredItems = if (selectedCategory == null) {
        items
    } else {
        items.filter { it.category == selectedCategory }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Horizontal Hanger Rod Accent
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(VestraColors.WarmStone, RoundedCornerShape(2.dp))
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Category Filter Rail
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { onCategorySelected(null) },
                    label = { Text("All (${items.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = VestraColors.DeepCharcoal,
                        selectedLabelColor = VestraColors.CleanWhite
                    )
                )
            }
            items(visibleCategories) { category ->
                val count = items.count { it.category == category }
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = {
                        onCategorySelected(if (selectedCategory == category) null else category)
                    },
                    label = { Text("${category.displayName} ($count)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = VestraColors.DeepCharcoal,
                        selectedLabelColor = VestraColors.CleanWhite
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filteredItems.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = VestraColors.SoftLinen,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Checkroom,
                        contentDescription = null,
                        tint = VestraColors.RefinedBronze
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (selectedCategory == null) {
                            "No garments on the hanger yet"
                        } else {
                            "No ${selectedCategory.displayName.lowercase()} on the hanger"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = VestraColors.CharcoalMuted
                    )
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp)
            ) {
                items(filteredItems, key = { it.id }) { item ->
                    val isSelected = item.id in selectedItemIds
                    VirtualHangerCard(
                        item = item,
                        isSelected = isSelected,
                        onClick = { onItemClick(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VirtualHangerCard(
    item: ClothingItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = VestraColors.CleanWhite,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) VestraColors.RefinedBronze else VestraColors.MutedBeige
        ),
        modifier = Modifier
            .width(122.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimalist brass hanger silhouette above garment thumbnail
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                HangerHookGraphic(
                    isSelected = isSelected,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                )
                if (isSelected) {
                    Surface(
                        shape = CircleShape,
                        color = VestraColors.RefinedBronze,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(20.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Selected",
                            tint = VestraColors.CleanWhite,
                            modifier = Modifier.padding(3.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(VestraColors.SoftLinen, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = item.thumbnailUri ?: item.imageUri,
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(86.dp)
                        .padding(4.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                color = VestraColors.DeepCharcoal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.category.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = VestraColors.CharcoalMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HangerHookGraphic(
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    val strokeColor = if (isSelected) VestraColors.RefinedBronze else VestraColors.WarmStone
    Canvas(modifier = modifier) {
        val midX = size.width / 2f
        val path = Path().apply {
            moveTo(midX - 5f, 4f)
            quadraticTo(midX, 0f, midX + 4f, 5f)
            lineTo(midX, 9f)
            lineTo(midX - 24f, size.height - 2f)
            moveTo(midX, 9f)
            lineTo(midX + 24f, size.height - 2f)
        }
        drawPath(
            path = path,
            color = strokeColor,
            style = Stroke(width = 2.6f, cap = StrokeCap.Round)
        )
        drawCircle(
            color = strokeColor,
            radius = 2.5f,
            center = Offset(midX, 9f)
        )
    }
}
