package com.vestra.app.ui.wardrobe

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.vestra.core.designsystem.VestraColors
import com.vestra.core.designsystem.VestraErrorBanner
import com.vestra.core.designsystem.VestraOutlinedButton
import com.vestra.core.designsystem.VestraPrimaryButton
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.LayerClassification

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GarmentEditorDialog(
    draft: GarmentDraftState,
    isImporting: Boolean,
    onNameChange: (String) -> Unit,
    onCategoryChange: (GarmentCategory) -> Unit,
    onColorChange: (String) -> Unit,
    onSizeChange: (String) -> Unit,
    onChestChange: (String) -> Unit,
    onShoulderChange: (String) -> Unit,
    onWaistChange: (String) -> Unit,
    onLengthChange: (String) -> Unit,
    onLayerChange: (LayerClassification) -> Unit,
    onTuckableChange: (Boolean) -> Unit,
    onStripBgChange: (Boolean) -> Unit,
    onAutoDetectChange: (Boolean) -> Unit,
    onReanalyzeParts: () -> Unit,
    onImportImage: (android.net.Uri) -> Unit,
    onOpenAnchorEditor: () -> Unit,
    onOpenChatGptCreator: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImportImage(uri)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            shape = RoundedCornerShape(16.dp),
            color = VestraColors.WarmOffWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (draft.editingItemId == null) "Add Clothing Item" else "Edit Clothing Item",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    TextButton(onClick = onDismiss) {
                        Text("CLOSE")
                    }
                }

                if (isImporting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (draft.errorMessage != null) {
                    VestraErrorBanner(message = draft.errorMessage)
                }

                // Image Preview & Import Actions
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VestraColors.SoftLinen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                ) {
                    if (draft.imageUri != null) {
                        AsyncImage(
                            model = draft.imageUri,
                            contentDescription = "Garment asset preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Outlined.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = VestraColors.RefinedBronze,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Import a front-facing garment PNG or photo",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VestraColors.CharcoalMuted
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = draft.removeSolidBgOnImport,
                        onCheckedChange = onStripBgChange
                    )
                    Text(
                        text = "Remove uniform studio background on import",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = draft.autoDetectCategoryOnImport,
                        onCheckedChange = onAutoDetectChange
                    )
                    Text(
                        text = "Auto-recognize category, collar & garment landmarks",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VestraPrimaryButton(
                        text = if (draft.imageUri == null) "Import Photo" else "Replace Photo",
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    VestraOutlinedButton(
                        text = "Create Clothing Asset",
                        onClick = onOpenChatGptCreator,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (draft.imageUri != null) {
                    if (draft.detectedSummary != null) {
                        Text(
                            text = draft.detectedSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = VestraColors.SuccessSage
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${draft.imageWidth}×${draft.imageHeight}px · ${
                                if (draft.metadata.hasTransparentBackground) "Transparent PNG" else "Opaque background"
                            }",
                            style = MaterialTheme.typography.bodyMedium,
                            color = VestraColors.CharcoalMuted
                        )
                        Row {
                            TextButton(onClick = onReanalyzeParts) {
                                Text("AUTO-SCAN")
                            }
                            TextButton(onClick = onOpenAnchorEditor) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ANCHORS (${draft.metadata.anchors.size})")
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = draft.name,
                    onValueChange = onNameChange,
                    label = { Text("Garment name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Category",
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GarmentCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = draft.category == cat,
                            onClick = { onCategoryChange(cat) },
                            label = { Text(cat.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = VestraColors.DeepCharcoal,
                                selectedLabelColor = VestraColors.CleanWhite
                            )
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draft.colorName,
                        onValueChange = onColorChange,
                        label = { Text("Color") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draft.sizeLabel,
                        onValueChange = onSizeChange,
                        label = { Text("Size (e.g. M, 32)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "Layering Classification",
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LayerClassification.entries
                        .filter { it != LayerClassification.BODY_BASE }
                        .forEach { layer ->
                            FilterChip(
                                selected = draft.layerClassification == layer,
                                onClick = { onLayerChange(layer) },
                                label = { Text(layer.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = VestraColors.RefinedBronze,
                                    selectedLabelColor = VestraColors.CleanWhite
                                )
                            )
                        }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = draft.isTuckable,
                        onCheckedChange = onTuckableChange
                    )
                    Text(
                        text = "Allow tucking behind trousers / skirts",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Text(
                    text = "Optional Garment Measurements (cm)",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draft.chestCmInput,
                        onValueChange = onChestChange,
                        label = { Text("Chest") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draft.shoulderCmInput,
                        onValueChange = onShoulderChange,
                        label = { Text("Shoulders") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draft.waistCmInput,
                        onValueChange = onWaistChange,
                        label = { Text("Waist") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draft.lengthCmInput,
                        onValueChange = onLengthChange,
                        label = { Text("Length") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                VestraPrimaryButton(
                    text = "Save Garment to Wardrobe",
                    onClick = onSave,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
