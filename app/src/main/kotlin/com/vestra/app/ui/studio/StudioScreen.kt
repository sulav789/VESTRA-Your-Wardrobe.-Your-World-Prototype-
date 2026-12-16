package com.vestra.app.ui.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vestra.app.ui.hanger.VirtualHangerBar
import com.vestra.core.designsystem.VestraCard
import com.vestra.core.designsystem.VestraColors
import com.vestra.core.designsystem.VestraEmptyState
import com.vestra.core.designsystem.VestraErrorBanner
import com.vestra.core.designsystem.VestraOutlinedButton
import com.vestra.core.designsystem.VestraPrimaryButton
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GarmentTransform
import com.vestra.dressing.engine.BodyRenderInput
import com.vestra.dressing.engine.RenderOptions
import com.vestra.dressing.engine.StageViewport
import kotlin.math.roundToInt

@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    pendingRestoreOutfitId: String?,
    onRestoreConsumed: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToWardrobe: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    var showAdjustPanel by remember { mutableStateOf(false) }

    LaunchedEffect(pendingRestoreOutfitId) {
        if (pendingRestoreOutfitId != null) {
            viewModel.restoreSavedOutfit(pendingRestoreOutfitId)
            onRestoreConsumed()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) viewModel.exportOutfitToUri(uri)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VestraColors.WarmOffWhite)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Toolbar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Outfit Studio",
                    style = MaterialTheme.typography.headlineSmall,
                    color = VestraColors.DeepCharcoal
                )
                Text(
                    text = if (state.activeOutfitName.isNotBlank()) {
                        "Editing: ${state.activeOutfitName}"
                    } else {
                        "TPS contour & collar-depth dressing engine"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = VestraColors.CharcoalMuted
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = viewModel::undo, enabled = state.canUndo) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo")
                }
                IconButton(onClick = viewModel::redo, enabled = state.canRedo) {
                    Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo")
                }
                IconButton(
                    onClick = viewModel::recalculateAutoFit,
                    enabled = state.bodyModel != null && !state.isRecalculatingFit
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoFixHigh,
                        contentDescription = "Recalculate automatic fit",
                        tint = VestraColors.RefinedBronze
                    )
                }
                IconButton(onClick = viewModel::toggleLandmarkGuides) {
                    Icon(
                        imageVector = Icons.Outlined.GridOn,
                        contentDescription = "Toggle body contour and landmarks",
                        tint = if (state.showLandmarkGuides) VestraColors.RefinedBronze else VestraColors.CharcoalMuted
                    )
                }
                IconButton(
                    onClick = { showAdjustPanel = !showAdjustPanel },
                    enabled = state.selectedItemId != null
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "Garment and depth controls",
                        tint = if (showAdjustPanel && state.selectedItemId != null) {
                            VestraColors.RefinedBronze
                        } else {
                            VestraColors.CharcoalMuted
                        }
                    )
                }
            }
        }

        if (state.isSavingOrExporting || state.isRecalculatingFit) {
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
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Before / After Comparison Mode Bar
        if (state.bodyModel != null && state.appliedItemIds.isNotEmpty()) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                StudioPreviewMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = state.previewMode == mode,
                        onClick = { viewModel.setPreviewMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = StudioPreviewMode.entries.size
                        ),
                        label = { Text(mode.label, maxLines = 1) }
                    )
                }
            }
        }

        // Central Body Preview Stage
        if (state.bodyModel == null || state.bodyBitmap == null || state.isBodyMissing) {
            VestraEmptyState(
                icon = Icons.Outlined.AccessibilityNew,
                title = if (state.isBodyMissing) "Body model image missing" else "No digital body model yet",
                description = "Import your front-facing digital body image in Profile to preview and fit outfits locally.",
                actionText = "Set Up Body Model",
                onActionClick = onNavigateToProfile
            )
        } else {
            val bodyBmp = state.bodyBitmap!!
            val bodyModel = state.bodyModel!!
            val appliedInputs = state.appliedRenderInputs

            val renderOptions = when (state.previewMode) {
                StudioPreviewMode.FITTED -> RenderOptions(
                    enableMeshDeformation = state.meshDeformationEnabled,
                    enableOcclusionMasks = true,
                    enablePartSegmentation = true,
                    enableCylindricalShading = true,
                    showDebugLandmarks = state.showLandmarkGuides,
                    showBeforeRawBodyOnly = false,
                    selectedItemId = state.selectedItemId
                )
                StudioPreviewMode.FLAT_COMPARE -> RenderOptions(
                    enableMeshDeformation = false,
                    enableOcclusionMasks = false,
                    enablePartSegmentation = false,
                    enableCylindricalShading = false,
                    showDebugLandmarks = state.showLandmarkGuides,
                    showBeforeRawBodyOnly = false,
                    selectedItemId = state.selectedItemId
                )
                StudioPreviewMode.RAW_BODY -> RenderOptions(
                    enableMeshDeformation = false,
                    enableOcclusionMasks = false,
                    enablePartSegmentation = false,
                    enableCylindricalShading = false,
                    showDebugLandmarks = state.showLandmarkGuides,
                    showBeforeRawBodyOnly = true,
                    selectedItemId = null
                )
            }

            VestraCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(400.dp)
                        .background(VestraColors.SoftLinen, RoundedCornerShape(10.dp))
                        .onSizeChanged { stageSize = it }
                        .pointerInput(bodyModel.id, appliedInputs, stageSize) {
                            detectTapGestures { offset ->
                                if (stageSize.width > 0 && stageSize.height > 0) {
                                    val hitId = viewModel.dressingEngine.hitTestGarment(
                                        touchX = offset.x,
                                        touchY = offset.y,
                                        body = BodyRenderInput(
                                            bitmap = bodyBmp,
                                            landmarks = bodyModel.landmarks,
                                            anatomyProfile = bodyModel.anatomyProfile
                                        ),
                                        garments = appliedInputs,
                                        viewport = StageViewport(stageSize.width, stageSize.height)
                                    )
                                    viewModel.selectAppliedGarment(hitId)
                                }
                            }
                        }
                        .pointerInput(state.selectedItemId, stageSize) {
                            var recordedForGesture = false
                            detectTransformGestures { _, pan, zoom, rotation ->
                                val selected = state.selectedItemId ?: return@detectTransformGestures
                                if (stageSize.width <= 0 || stageSize.height <= 0) return@detectTransformGestures
                                if (!recordedForGesture) {
                                    viewModel.beginGestureEdit()
                                    recordedForGesture = true
                                }
                                viewModel.applyGestureDelta(
                                    itemId = selected,
                                    deltaOffsetXNorm = pan.x / stageSize.width.toFloat(),
                                    deltaOffsetYNorm = pan.y / stageSize.height.toFloat(),
                                    scaleFactor = zoom,
                                    deltaRotationDeg = rotation
                                )
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width.roundToInt().coerceAtLeast(1)
                        val h = size.height.roundToInt().coerceAtLeast(1)
                        drawIntoCanvas { canvas ->
                            viewModel.dressingEngine.render(
                                canvas = canvas.nativeCanvas,
                                body = BodyRenderInput(
                                    bitmap = bodyBmp,
                                    landmarks = bodyModel.landmarks,
                                    anatomyProfile = bodyModel.anatomyProfile
                                ),
                                garments = appliedInputs,
                                viewport = StageViewport(w, h),
                                options = renderOptions
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = VestraColors.CleanWhite.copy(alpha = 0.88f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = when (state.previewMode) {
                                StudioPreviewMode.FITTED -> "TPS + Depth Fit"
                                StudioPreviewMode.FLAT_COMPARE -> "Flat Comparison"
                                StudioPreviewMode.RAW_BODY -> "Original Body"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = VestraColors.CharcoalMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Applied Garment Layer Selector Chips
        if (state.appliedItemIds.isNotEmpty()) {
            val wardrobeById = state.wardrobeItems.associateBy { it.id }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.appliedItemIds) { id ->
                    val item = wardrobeById[id] ?: return@items
                    val isSelected = id == state.selectedItemId
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            viewModel.selectAppliedGarment(if (isSelected) null else id)
                        },
                        label = { Text(item.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VestraColors.RefinedBronze,
                            selectedLabelColor = VestraColors.CleanWhite
                        )
                    )
                }
            }
        }

        // Expanded Deformation, Part-Depth & Layer Controls for Selected Garment
        val selectedId = state.selectedItemId
        val selectedItem = selectedId?.let { id -> state.wardrobeItems.firstOrNull { it.id == id } }
        if (showAdjustPanel && selectedItem != null) {
            val tx = state.transforms[selectedItem.id]
                ?: GarmentTransform(zOrder = selectedItem.metadata.defaultZOrder)

            VestraCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Fit & Part Controls: ${selectedItem.name}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    TextButton(onClick = viewModel::resetSelectedGarment) {
                        Text("RESET ITEM")
                    }
                }

                Text(
                    text = "Body Hug / Contour Tightness (${((tx.bodyHugStrength * 100).roundToInt())}%)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = tx.bodyHugStrength,
                    onValueChange = { hug ->
                        viewModel.updateSelectedTransform(recordHistory = false) {
                            it.copy(bodyHugStrength = hug)
                        }
                    },
                    onValueChangeFinished = { viewModel.beginGestureEdit() },
                    valueRange = 0f..1f
                )

                Text(
                    text = "3D Contour Shading (${((tx.shadingIntensity * 100).roundToInt())}%)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = tx.shadingIntensity,
                    onValueChange = { sh ->
                        viewModel.updateSelectedTransform(recordHistory = false) {
                            it.copy(shadingIntensity = sh)
                        }
                    },
                    onValueChangeFinished = { viewModel.beginGestureEdit() },
                    valueRange = 0f..1f
                )

                Text(
                    text = "Scale (${((tx.scaleX * 100).roundToInt())}%)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = tx.scaleX,
                    onValueChange = { s ->
                        viewModel.updateSelectedTransform(recordHistory = false) {
                            it.copy(scaleX = s, scaleY = s)
                        }
                    },
                    onValueChangeFinished = { viewModel.beginGestureEdit() },
                    valueRange = 0.5f..1.8f
                )

                Text(
                    text = "Rotation (${tx.rotationDegrees.roundToInt()}°)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = tx.rotationDegrees,
                    onValueChange = { deg ->
                        viewModel.updateSelectedTransform(recordHistory = false) {
                            it.copy(rotationDegrees = deg)
                        }
                    },
                    onValueChangeFinished = { viewModel.beginGestureEdit() },
                    valueRange = -35f..35f
                )

                if (selectedItem.category == GarmentCategory.JACKETS || selectedItem.category == GarmentCategory.COATS) {
                    val openRatio = tx.frontOpeningOverrideRatio ?: selectedItem.metadata.frontOpening.openingWidthRatio
                    Text(
                        text = "Jacket Front Opening (${((openRatio * 100).roundToInt())}%)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = openRatio,
                        onValueChange = { r ->
                            viewModel.updateSelectedTransform(recordHistory = false) {
                                it.copy(frontOpeningOverrideRatio = r)
                            }
                        },
                        onValueChangeFinished = { viewModel.beginGestureEdit() },
                        valueRange = 0f..0.30f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Layer order (z=${tx.zOrder})", style = MaterialTheme.typography.bodyMedium)
                    Row {
                        TextButton(onClick = {
                            viewModel.updateSelectedTransform { it.copy(zOrder = (it.zOrder - 5).coerceAtLeast(1)) }
                        }) { Text("BACKWARD") }
                        TextButton(onClick = {
                            viewModel.updateSelectedTransform { it.copy(zOrder = (it.zOrder + 5).coerceAtMost(99)) }
                        }) { Text("FORWARD") }
                    }
                }

                if (selectedItem.metadata.partLayout.partSegmentationEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Back collar behind neck", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = tx.enableCollarDepth,
                            onCheckedChange = { enabled ->
                                viewModel.updateSelectedTransform { it.copy(enableCollarDepth = enabled) }
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Independent sleeve arm alignment", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = tx.enableSleeveSegmentation,
                            onCheckedChange = { enabled ->
                                viewModel.updateSelectedTransform { it.copy(enableSleeveSegmentation = enabled) }
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Hands over sleeve cuffs", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = tx.enableHandsOverCuffs,
                            onCheckedChange = { enabled ->
                                viewModel.updateSelectedTransform { it.copy(enableHandsOverCuffs = enabled) }
                            }
                        )
                    }
                }

                if (selectedItem.metadata.isTuckable) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tuck into trousers / skirt", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = tx.isTuckedIn,
                            onCheckedChange = { tucked ->
                                viewModel.updateSelectedTransform { it.copy(isTuckedIn = tucked) }
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("2D TPS Mesh Warping", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = state.meshDeformationEnabled,
                        onCheckedChange = { viewModel.toggleMeshDeformation() }
                    )
                }
            }
        }

        // Primary Studio Action Bar: APPLY, RECALCULATE, RESET
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VestraPrimaryButton(
                text = if (state.hasPendingChangesToApply) "Apply (${state.queuedItemIds.size})" else "Apply",
                onClick = viewModel::applyQueuedOutfit,
                modifier = Modifier.weight(1.3f)
            )
            VestraOutlinedButton(
                text = "Recalculate Fit",
                onClick = viewModel::recalculateAutoFit,
                enabled = state.bodyModel != null && state.appliedItemIds.isNotEmpty(),
                modifier = Modifier.weight(1.2f)
            )
            VestraOutlinedButton(
                text = "Reset",
                onClick = viewModel::resetAllTransforms,
                enabled = state.appliedItemIds.isNotEmpty(),
                modifier = Modifier.weight(0.8f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VestraOutlinedButton(
                text = "Save Outfit",
                onClick = viewModel::openSaveOutfitDialog,
                enabled = state.appliedItemIds.isNotEmpty(),
                modifier = Modifier.weight(1f)
            )
            VestraOutlinedButton(
                text = "Export PNG",
                onClick = {
                    val fileName = "${state.activeOutfitName.ifBlank { "vestra_outfit" }}.png"
                    exportLauncher.launch(fileName)
                },
                enabled = state.appliedItemIds.isNotEmpty() && state.bodyModel != null,
                modifier = Modifier.weight(1f)
            )
        }

        // Integrated Virtual Hanger Panel
        if (state.wardrobeItems.isEmpty()) {
            VestraEmptyState(
                icon = Icons.Outlined.Checkroom,
                title = "No garments in your wardrobe",
                description = "Add shirts, trousers, jackets, or dresses in My Wardrobe to try them on here.",
                actionText = "Open My Wardrobe",
                onActionClick = onNavigateToWardrobe
            )
        } else {
            VestraCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "VIRTUAL HANGER",
                        style = MaterialTheme.typography.labelSmall,
                        color = VestraColors.RefinedBronze
                    )
                    Text(
                        text = "${state.queuedItemIds.size} selected · Tap APPLY",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VestraColors.CharcoalMuted
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                VirtualHangerBar(
                    items = state.wardrobeItems,
                    selectedCategory = state.hangerCategoryFilter,
                    onCategorySelected = viewModel::onHangerCategorySelected,
                    selectedItemIds = state.queuedItemIds.toSet(),
                    onItemClick = viewModel::onHangerGarmentClicked,
                    showOnlyPopulatedCategories = true
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }

    if (state.showSaveDialog) {
        SaveOutfitDialog(
            initialName = state.activeOutfitName,
            onSave = viewModel::saveOutfit,
            onDismiss = viewModel::dismissSaveDialog
        )
    }
}

@Composable
private fun SaveOutfitDialog(
    initialName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName.ifBlank { "New Outfit" }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VestraColors.CleanWhite,
        title = { Text("Save Outfit", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Saves selected clothing pieces, layer order, and your manual fit adjustments locally.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VestraColors.CharcoalMuted
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Outfit name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }) {
                Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("SAVE")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL") }
        }
    )
}
