package com.vestra.app.ui.wardrobe

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.vestra.app.ui.hanger.VirtualHangerBar
import com.vestra.core.designsystem.VestraCard
import com.vestra.core.designsystem.VestraColors
import com.vestra.core.designsystem.VestraEmptyState
import com.vestra.core.designsystem.VestraErrorBanner
import com.vestra.core.designsystem.VestraOutlinedButton
import com.vestra.core.designsystem.VestraPrimaryButton
import com.vestra.core.designsystem.VestraSectionHeader
import com.vestra.core.model.ClothingItem
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.WardrobeSortOption
import java.text.DateFormat
import java.util.Date

@Composable
fun WardrobeScreen(
    viewModel: WardrobeViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VestraColors.WarmOffWhite)
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 158.dp),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    VestraSectionHeader(
                        title = "My Wardrobe",
                        subtitle = "${state.allItems.size} digitized garments · 100% offline",
                        action = {
                            TextButton(onClick = { viewModel.openClothingAssetCreator() }) {
                                Text("CREATE ASSET")
                            }
                        }
                    )

                    if (state.statusMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = VestraColors.SuccessSoft,
                            border = BorderStroke(1.dp, VestraColors.SuccessSage.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = state.statusMessage!!,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VestraColors.SuccessSage,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = viewModel::clearStatusMessage) {
                                    Text("DISMISS")
                                }
                            }
                        }
                    }

                    // Search + Sort + Favorites controls
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::onSearchQueryChanged,
                        placeholder = { Text("Search name, color, size, or category") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = state.favoritesOnly,
                                onClick = viewModel::onFavoritesOnlyToggled,
                                label = { Text("Favorites") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = VestraColors.RefinedBronze,
                                    selectedLabelColor = VestraColors.CleanWhite
                                )
                            )
                            FilterChip(
                                selected = state.showHangerPreview,
                                onClick = viewModel::onToggleHangerView,
                                label = { Text("Virtual Hanger") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = VestraColors.DeepCharcoal,
                                    selectedLabelColor = VestraColors.CleanWhite
                                )
                            )
                        }

                        Box {
                            TextButton(onClick = { sortMenuExpanded = true }) {
                                Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(state.sortOption.label)
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false }
                            ) {
                                WardrobeSortOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        onClick = {
                                            viewModel.onSortChanged(option)
                                            sortMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Virtual Hanger Section
                    if (state.showHangerPreview) {
                        VestraCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Text(
                                text = "VIRTUAL HANGER",
                                style = MaterialTheme.typography.labelSmall,
                                color = VestraColors.RefinedBronze
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            VirtualHangerBar(
                                items = state.allItems,
                                selectedCategory = state.selectedCategory,
                                onCategorySelected = viewModel::onCategorySelected,
                                selectedItemIds = setOfNotNull(state.hangerSelectedId),
                                onItemClick = viewModel::onHangerItemSelected
                            )
                        }
                    }
                }
            }

            if (state.filteredItems.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    VestraEmptyState(
                        icon = Icons.Outlined.Checkroom,
                        title = if (state.allItems.isEmpty()) {
                            "No clothing items added yet"
                        } else {
                            "No garments match current filters"
                        },
                        description = if (state.allItems.isEmpty()) {
                            "Import clean PNGs or photos of your clothes, or generate standardized assets with ChatGPT."
                        } else {
                            "Try clearing the search query, category filter, or favorites filter."
                        },
                        actionText = if (state.allItems.isEmpty()) "Add First Garment" else "Clear Category Filter",
                        onActionClick = {
                            if (state.allItems.isEmpty()) {
                                viewModel.startAddNew()
                            } else {
                                viewModel.onCategorySelected(null)
                                viewModel.onSearchQueryChanged("")
                            }
                        }
                    )
                }
            } else {
                items(state.filteredItems, key = { it.id }) { item ->
                    ClothingGridCard(
                        item = item,
                        isAssetMissing = item.id in state.missingAssetIds,
                        onClick = { viewModel.openDetails(item) },
                        onToggleFavorite = { viewModel.toggleFavorite(item) }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { viewModel.startAddNew() },
            containerColor = VestraColors.DeepCharcoal,
            contentColor = VestraColors.CleanWhite,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Add clothing item")
        }
    }

    // Detail Modal
    state.detailItem?.let { item ->
        ClothingDetailDialog(
            item = item,
            isMissing = item.id in state.missingAssetIds,
            onToggleFavorite = { viewModel.toggleFavorite(item) },
            onEdit = { viewModel.startEdit(item) },
            onDelete = { viewModel.deleteItem(item) },
            onDismiss = viewModel::closeDetails
        )
    }

    // Add/Edit Garment Modal
    state.draft?.let { draft ->
        GarmentEditorDialog(
            draft = draft,
            isImporting = state.isImporting,
            onNameChange = viewModel::updateDraftName,
            onCategoryChange = viewModel::updateDraftCategory,
            onColorChange = viewModel::updateDraftColor,
            onSizeChange = viewModel::updateDraftSize,
            onChestChange = viewModel::updateDraftChest,
            onShoulderChange = viewModel::updateDraftShoulder,
            onWaistChange = viewModel::updateDraftWaist,
            onLengthChange = viewModel::updateDraftLength,
            onLayerChange = viewModel::updateDraftLayer,
            onTuckableChange = viewModel::updateDraftTuckable,
            onStripBgChange = viewModel::updateDraftStripBg,
            onAutoDetectChange = viewModel::updateDraftAutoDetectCategory,
            onReanalyzeParts = viewModel::reanalyzeDraftParts,
            onImportImage = viewModel::importGarmentImageIntoDraft,
            onOpenAnchorEditor = viewModel::openAnchorEditor,
            onOpenChatGptCreator = { viewModel.openClothingAssetCreator(draft.category) },
            onSave = viewModel::saveDraft,
            onDismiss = viewModel::dismissDraft
        )

        if (state.showAnchorEditor && draft.imageUri != null) {
            GarmentAnchorEditorDialog(
                imageUri = draft.imageUri,
                imageWidth = draft.imageWidth,
                imageHeight = draft.imageHeight,
                category = draft.category,
                initialAnchors = draft.metadata.anchors,
                onSave = viewModel::saveDraftAnchors,
                onDismiss = viewModel::dismissAnchorEditor
            )
        }
    }

    // External ChatGPT Clothing Prompt Dialog
    if (state.promptDialogCategory != null && state.generatedPrompt != null) {
        ExternalClothingPromptDialog(
            category = state.promptDialogCategory!!,
            prompt = state.generatedPrompt!!,
            onCategorySelected = viewModel::changePromptCategory,
            onCopyPrompt = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("VESTRA Clothing Prompt", state.generatedPrompt))
                Toast.makeText(context, "Clothing prompt copied", Toast.LENGTH_SHORT).show()
            },
            onOpenChatGpt = {
                val url = state.chatGptUrl ?: return@ExternalClothingPromptDialog
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }.onFailure {
                    Toast.makeText(context, "No browser found. Copy prompt manually.", Toast.LENGTH_LONG).show()
                }
            },
            onImportResult = {
                val cat = state.promptDialogCategory!!
                viewModel.dismissPromptDialog()
                if (state.draft == null) {
                    viewModel.startAddNew(cat)
                }
            },
            onDismiss = viewModel::dismissPromptDialog
        )
    }
}

@Composable
private fun ClothingGridCard(
    item: ClothingItem,
    isAssetMissing: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    VestraCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        contentPadding = PaddingValues(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .background(VestraColors.SoftLinen, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (!isAssetMissing) {
                AsyncImage(
                    model = item.thumbnailUri ?: item.imageUri,
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                )
            } else {
                Text(
                    text = "Missing File",
                    style = MaterialTheme.typography.labelSmall,
                    color = VestraColors.ErrorTerracotta
                )
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Icon(
                    imageVector = if (item.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (item.isFavorite) VestraColors.RefinedBronze else VestraColors.CharcoalMuted
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${item.category.displayName} · ${item.primaryColorName}",
            style = MaterialTheme.typography.bodyMedium,
            color = VestraColors.CharcoalMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ClothingDetailDialog(
    item: ClothingItem,
    isMissing: Boolean,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val dateText = remember(item.createdAtEpochMs) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.createdAtEpochMs))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VestraColors.CleanWhite,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(item.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (item.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (item.isFavorite) VestraColors.RefinedBronze else VestraColors.CharcoalMuted
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isMissing) {
                    VestraErrorBanner(
                        message = "Local image file is missing. Tap Edit to re-import this garment image."
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = VestraColors.SoftLinen,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                    ) {
                        AsyncImage(
                            model = item.imageUri,
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                        )
                    }
                }
                Text("Category: ${item.category.displayName}", style = MaterialTheme.typography.bodyMedium)
                Text("Layer: ${item.metadata.layerClassification.label} (z=${item.metadata.defaultZOrder})", style = MaterialTheme.typography.bodyMedium)
                Text("Color: ${item.primaryColorName}", style = MaterialTheme.typography.bodyMedium)
                item.metadata.sizeLabel?.let {
                    Text("Size: $it", style = MaterialTheme.typography.bodyMedium)
                }
                Text("Dimensions: ${item.imageWidth}×${item.imageHeight}px", style = MaterialTheme.typography.bodyMedium)
                Text("Anchors configured: ${item.metadata.anchors.size}", style = MaterialTheme.typography.bodyMedium)
                Text("Added: $dateText", style = MaterialTheme.typography.bodyMedium, color = VestraColors.CharcoalMuted)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = VestraColors.ErrorTerracotta)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("DELETE", color = VestraColors.ErrorTerracotta)
                }
                TextButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("EDIT")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CLOSE")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExternalClothingPromptDialog(
    category: GarmentCategory,
    prompt: String,
    onCategorySelected: (GarmentCategory) -> Unit,
    onCopyPrompt: () -> Unit,
    onOpenChatGpt: () -> Unit,
    onImportResult: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VestraColors.CleanWhite,
        title = {
            Text("Create Clothing Asset Externally", style = MaterialTheme.typography.headlineSmall)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "You are leaving VESTRA to open ChatGPT manually. Attach your clothing photo inside ChatGPT, save the generated PNG to your phone, then return to import it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VestraColors.CharcoalMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GarmentCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { onCategorySelected(cat) },
                            label = { Text(cat.displayName) }
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = VestraColors.SoftLinen,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onCopyPrompt) { Text("COPY") }
                TextButton(onClick = onOpenChatGpt) { Text("OPEN CHATGPT") }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onImportResult) { Text("IMPORT PNG") }
                TextButton(onClick = onDismiss) { Text("CLOSE") }
            }
        }
    )
}
