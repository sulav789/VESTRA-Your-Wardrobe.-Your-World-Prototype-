package com.vestra.app.ui.outfits

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.vestra.core.designsystem.VestraCard
import com.vestra.core.designsystem.VestraColors
import com.vestra.core.designsystem.VestraEmptyState
import com.vestra.core.designsystem.VestraErrorBanner
import com.vestra.core.designsystem.VestraOutlinedButton
import com.vestra.core.designsystem.VestraSectionHeader
import com.vestra.core.model.SavedOutfit
import java.text.DateFormat
import java.util.Date

@Composable
fun OutfitsScreen(
    viewModel: OutfitsViewModel,
    onOpenInStudio: (String) -> Unit,
    onGoToStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) viewModel.exportToUri(uri)
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 172.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .background(VestraColors.WarmOffWhite)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VestraSectionHeader(
                    title = "Saved Outfits",
                    subtitle = "${state.outfits.size} curated looks stored offline"
                )
                if (state.isExporting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (state.errorMessage != null) {
                    VestraErrorBanner(message = state.errorMessage!!)
                }
                if (state.statusMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = VestraColors.SuccessSoft,
                        border = BorderStroke(1.dp, VestraColors.SuccessSage.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.statusMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = VestraColors.SuccessSage,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        if (state.outfits.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                VestraEmptyState(
                    icon = Icons.Outlined.CollectionsBookmark,
                    title = "No saved outfits yet",
                    description = "Build an outfit in Outfit Studio, press APPLY, and save your look to reopen or export anytime.",
                    actionText = "Open Outfit Studio",
                    onActionClick = onGoToStudio
                )
            }
        } else {
            items(state.outfits, key = { it.id }) { outfit ->
                SavedOutfitCard(
                    outfit = outfit,
                    onOpen = { onOpenInStudio(outfit.id) },
                    onToggleFavorite = { viewModel.toggleFavorite(outfit) },
                    onRename = { viewModel.startRename(outfit) },
                    onDuplicate = { viewModel.duplicateOutfit(outfit) },
                    onExport = {
                        viewModel.prepareExport(outfit)
                        exportLauncher.launch("${outfit.name}.png")
                    },
                    onDelete = { viewModel.deleteOutfit(outfit) }
                )
            }
        }
    }

    state.renamingOutfit?.let { outfit ->
        RenameOutfitDialog(
            currentName = outfit.name,
            onConfirm = viewModel::confirmRename,
            onDismiss = viewModel::dismissRename
        )
    }
}

@Composable
private fun SavedOutfitCard(
    outfit: SavedOutfit,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val dateText = remember(outfit.updatedAtEpochMs) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(outfit.updatedAtEpochMs))
    }

    VestraCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .background(VestraColors.SoftLinen, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (outfit.previewImageUri != null) {
                AsyncImage(
                    model = outfit.previewImageUri,
                    contentDescription = outfit.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesomeMosaic,
                    contentDescription = null,
                    tint = VestraColors.RefinedBronze
                )
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Icon(
                    imageVector = if (outfit.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Favorite outfit",
                    tint = if (outfit.isFavorite) VestraColors.RefinedBronze else VestraColors.CharcoalMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = outfit.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${outfit.garments.size} pieces · $dateText",
            style = MaterialTheme.typography.bodyMedium,
            color = VestraColors.CharcoalMuted,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(8.dp))

        VestraOutlinedButton(
            text = "Open in Studio",
            onClick = onOpen,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onRename) {
                Icon(Icons.Outlined.Edit, contentDescription = "Rename")
            }
            IconButton(onClick = onDuplicate) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate")
            }
            IconButton(onClick = onExport) {
                Icon(Icons.Outlined.Download, contentDescription = "Export PNG")
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete",
                    tint = VestraColors.ErrorTerracotta
                )
            }
        }
    }
}

@Composable
private fun RenameOutfitDialog(
    currentName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VestraColors.CleanWhite,
        title = { Text("Rename Outfit", style = MaterialTheme.typography.headlineSmall) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Outfit name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) { Text("SAVE") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL") }
        }
    )
}
