package com.vestra.app.ui.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.vestra.core.designsystem.VestraCard
import com.vestra.core.designsystem.VestraColors
import com.vestra.core.designsystem.VestraErrorBanner
import com.vestra.core.designsystem.VestraOutlinedButton
import com.vestra.core.designsystem.VestraPrimaryButton
import com.vestra.core.designsystem.VestraSectionHeader
import com.vestra.core.model.GenderPresentation
import com.vestra.core.model.UnitSystem

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lengthUnit = if (state.unitSystem == UnitSystem.METRIC) "cm" else "in"
    val weightUnit = if (state.unitSystem == UnitSystem.METRIC) "kg" else "lbs"

    val referencePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importReferencePhoto(uri)
    }

    val bodyModelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importBodyModelImage(uri)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VestraColors.WarmOffWhite)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        VestraSectionHeader(
            title = "Personal Body Profile",
            subtitle = "Private on-device profile · ${state.storageUsageMb} MB local storage used"
        )

        if (state.isImportingAsset) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (state.validationError != null) {
            VestraErrorBanner(message = state.validationError!!)
        }

        if (state.isBodyAssetMissing) {
            VestraErrorBanner(
                message = "Your saved body model file is missing from local storage. Re-import a body image to restore outfit previews.",
                actionLabel = "RE-IMPORT",
                onAction = {
                    bodyModelPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            )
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
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        // Units Selector
        VestraCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "MEASUREMENT UNITS",
                style = MaterialTheme.typography.labelSmall,
                color = VestraColors.CharcoalMuted
            )
            Spacer(modifier = Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                UnitSystem.entries.forEachIndexed { index, unit ->
                    SegmentedButton(
                        selected = state.unitSystem == unit,
                        onClick = { viewModel.onUnitSystemChanged(unit) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = UnitSystem.entries.size
                        ),
                        label = {
                            Text(if (unit == UnitSystem.METRIC) "Metric (cm / kg)" else "Imperial (ft·in / lbs)")
                        }
                    )
                }
            }
        }

        // Required Profile Fields
        VestraCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "REQUIRED INFORMATION",
                style = MaterialTheme.typography.labelSmall,
                color = VestraColors.RefinedBronze
            )
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = state.displayName,
                onValueChange = viewModel::onDisplayNameChanged,
                label = { Text("Display name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (state.unitSystem == UnitSystem.METRIC) {
                OutlinedTextField(
                    value = state.heightCmInput,
                    onValueChange = viewModel::onHeightCmChanged,
                    label = { Text("Height (cm) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = state.heightFeetInput,
                        onValueChange = viewModel::onHeightFeetChanged,
                        label = { Text("Height (ft) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = state.heightInchesInput,
                        onValueChange = viewModel::onHeightInchesChanged,
                        label = { Text("Inches (in)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = state.weightInput,
                onValueChange = viewModel::onWeightChanged,
                label = { Text("Weight ($weightUnit) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Optional Body Proportions
        VestraCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "OPTIONAL PROPORTIONS & PRESENTATION",
                style = MaterialTheme.typography.labelSmall,
                color = VestraColors.CharcoalMuted
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Height and weight alone do not determine body proportions. Optional measurements improve prompt preparation and sizing notes.",
                style = MaterialTheme.typography.bodyMedium,
                color = VestraColors.CharcoalMuted
            )
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = state.ageInput,
                onValueChange = viewModel::onAgeChanged,
                label = { Text("Age (optional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Preferred body presentation",
                style = MaterialTheme.typography.titleSmall,
                color = VestraColors.DeepCharcoal
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GenderPresentation.entries.forEach { option ->
                    FilterChip(
                        selected = state.genderPresentation == option,
                        onClick = { viewModel.onGenderChanged(option) },
                        label = { Text(option.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VestraColors.DeepCharcoal,
                            selectedLabelColor = VestraColors.CleanWhite
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = state.shoulderWidthInput,
                    onValueChange = viewModel::onShoulderChanged,
                    label = { Text("Shoulders ($lengthUnit)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = state.chestInput,
                    onValueChange = viewModel::onChestChanged,
                    label = { Text("Chest ($lengthUnit)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = state.waistInput,
                    onValueChange = viewModel::onWaistChanged,
                    label = { Text("Waist ($lengthUnit)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = state.hipInput,
                    onValueChange = viewModel::onHipChanged,
                    label = { Text("Hip ($lengthUnit)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = state.inseamInput,
                onValueChange = viewModel::onInseamChanged,
                label = { Text("Inseam ($lengthUnit)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        VestraPrimaryButton(
            text = "Save Local Profile",
            onClick = { viewModel.saveProfile() },
            modifier = Modifier.fillMaxWidth()
        )

        // Body Model Asset Management
        VestraCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "DIGITAL BODY MODEL",
                style = MaterialTheme.typography.labelSmall,
                color = VestraColors.RefinedBronze
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VestraColors.SoftLinen,
                    modifier = Modifier.size(width = 88.dp, height = 128.dp)
                ) {
                    val bodyUri = state.activeBodyModel?.imageUri
                    if (bodyUri != null && !state.isBodyAssetMissing) {
                        AsyncImage(
                            model = bodyUri,
                            contentDescription = "Active body model",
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
                            Icon(
                                imageVector = Icons.Outlined.AccessibilityNew,
                                contentDescription = null,
                                tint = VestraColors.RefinedBronze
                            )
                            Text(
                                text = "No Asset",
                                style = MaterialTheme.typography.labelSmall,
                                color = VestraColors.CharcoalMuted
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (state.activeBodyModel != null) {
                            "Dimensions: ${state.activeBodyModel!!.imageWidth}×${state.activeBodyModel!!.imageHeight}px"
                        } else {
                            "No digital body model imported yet."
                        },
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = buildString {
                            append(
                                if (state.activeBodyModel?.landmarks?.isUserCalibrated == true) {
                                    "Landmarks calibrated"
                                } else {
                                    "Landmarks: Default proportions"
                                }
                            )
                            if (state.activeBodyModel?.anatomyProfile?.detectedByMlKit == true) {
                                append(" · ML Kit Pose + Mask")
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = VestraColors.CharcoalMuted
                    )
                    if (state.activeBodyModel != null && !state.isBodyAssetMissing) {
                        Row {
                            TextButton(onClick = viewModel::openLandmarkEditor) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("CALIBRATE")
                            }
                            TextButton(onClick = viewModel::autoDetectBodyLandmarks) {
                                Text("AUTO-DETECT")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Disclaimer: VESTRA's 2D body model is a visual dressing asset, not a medically accurate or physically measured 3D body scan. Reference photos stay strictly on your device.",
                style = MaterialTheme.typography.bodyMedium,
                color = VestraColors.CharcoalMuted
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = state.removeSolidBgOnImport,
                    onCheckedChange = viewModel::onRemoveSolidBgToggled
                )
                Text(
                    text = "Clean solid studio background on import (local border flood-fill)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VestraColors.DeepCharcoal
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            VestraOutlinedButton(
                text = if (state.referencePhotoUri != null) "Replace Reference Photo" else "Optional: Attach Reference Photo",
                onClick = {
                    referencePhotoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            VestraPrimaryButton(
                text = "Create My Body Model",
                onClick = viewModel::openBodyModelCreator,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            VestraOutlinedButton(
                text = if (state.activeBodyModel != null) "Replace Body Model Image" else "Import Body Model Image",
                onClick = {
                    bodyModelPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (state.hasSavedProfile || state.activeBodyModel != null) {
            TextButton(
                onClick = viewModel::clearAllLocalProfileData,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "DELETE LOCAL PROFILE & BODY DATA",
                    color = VestraColors.ErrorTerracotta,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    if (state.showExternalAssetSheet && state.generatedPrompt != null) {
        ExternalBodyModelDialog(
            prompt = state.generatedPrompt!!,
            chatGptUrl = state.chatGptUrl,
            hasReferencePhoto = state.referencePhotoUri != null,
            onCopyPrompt = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("VESTRA Body Prompt", state.generatedPrompt))
                Toast.makeText(context, "Prompt copied", Toast.LENGTH_SHORT).show()
            },
            onOpenChatGpt = {
                val url = state.chatGptUrl ?: return@ExternalBodyModelDialog
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                runCatching { context.startActivity(intent) }.onFailure {
                    Toast.makeText(context, "No browser found. Copy the prompt manually.", Toast.LENGTH_LONG).show()
                }
            },
            onImportNow = {
                viewModel.dismissExternalAssetSheet()
                bodyModelPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onDismiss = viewModel::dismissExternalAssetSheet
        )
    }

    if (state.showLandmarkEditor && state.activeBodyModel != null) {
        BodyLandmarkEditorDialog(
            bodyModel = state.activeBodyModel!!,
            onSave = viewModel::saveBodyLandmarks,
            onDismiss = viewModel::dismissLandmarkEditor
        )
    }
}

@Composable
private fun ExternalBodyModelDialog(
    prompt: String,
    chatGptUrl: String?,
    hasReferencePhoto: Boolean,
    onCopyPrompt: () -> Unit,
    onOpenChatGpt: () -> Unit,
    onImportNow: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VestraColors.CleanWhite,
        title = {
            Text(
                text = "Create Body Model Externally",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "You are leaving VESTRA to open ChatGPT externally. VESTRA never uploads your private photos automatically, and ChatGPT does not send images back into VESTRA automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VestraColors.CharcoalMuted
                )
                Text(
                    text = buildString {
                        appendLine("Steps:")
                        appendLine("1. Tap OPEN CHATGPT (or COPY PROMPT).")
                        if (hasReferencePhoto) {
                            appendLine("2. Manually attach your reference photo in ChatGPT.")
                        } else {
                            appendLine("2. Optionally attach a front-facing full-body photo in ChatGPT.")
                        }
                        appendLine("3. Save the generated PNG image to your phone.")
                        append("4. Return to VESTRA and tap IMPORT RESULT.")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = VestraColors.DeepCharcoal
                )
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onCopyPrompt) {
                    Text("COPY PROMPT")
                }
                if (chatGptUrl != null) {
                    TextButton(onClick = onOpenChatGpt) {
                        Text("OPEN CHATGPT")
                    }
                }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onImportNow) {
                    Text("IMPORT RESULT")
                }
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(onClick = onDismiss) {
                    Text("CLOSE")
                }
            }
        }
    )
}
