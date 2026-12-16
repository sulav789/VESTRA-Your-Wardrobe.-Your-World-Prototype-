package com.vestra.app.ui.wardrobe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.vestra.core.designsystem.VestraColors
import com.vestra.core.designsystem.VestraPrimaryButton
import com.vestra.core.model.GarmentAnchorType
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GarmentMetadata
import com.vestra.core.model.NormalizedPoint
import kotlin.math.hypot

@Composable
fun GarmentAnchorEditorDialog(
    imageUri: String,
    imageWidth: Int,
    imageHeight: Int,
    category: GarmentCategory,
    initialAnchors: Map<GarmentAnchorType, NormalizedPoint>,
    onSave: (Map<GarmentAnchorType, NormalizedPoint>) -> Unit,
    onDismiss: () -> Unit
) {
    var anchors by remember(imageUri) { mutableStateOf(initialAnchors) }
    var activeAnchor by remember { mutableStateOf<GarmentAnchorType?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val aspect = if (imageWidth > 0 && imageHeight > 0) {
        (imageWidth.toFloat() / imageHeight.toFloat()).coerceIn(0.55f, 1.35f)
    } else {
        0.85f
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            color = VestraColors.WarmOffWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Edit Garment Anchors", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = activeAnchor?.let { "Moving: ${it.displayName}" }
                                ?: "Drag anchor points to match garment seams & hems",
                            style = MaterialTheme.typography.bodyMedium,
                            color = VestraColors.CharcoalMuted
                        )
                    }
                    TextButton(
                        onClick = {
                            anchors = GarmentMetadata.defaultForCategory(category).anchors
                            activeAnchor = null
                        }
                    ) {
                        Text("RESET")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .aspectRatio(aspect)
                            .fillMaxSize()
                            .background(VestraColors.SoftLinen, RoundedCornerShape(12.dp))
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        if (canvasSize.width > 0 && canvasSize.height > 0) {
                                            val nx = offset.x / canvasSize.width.toFloat()
                                            val ny = offset.y / canvasSize.height.toFloat()
                                            val nearest = anchors.entries.minByOrNull { (_, p) ->
                                                hypot(p.x - nx, p.y - ny)
                                            }
                                            if (nearest != null && hypot(nearest.value.x - nx, nearest.value.y - ny) <= 0.14f) {
                                                activeAnchor = nearest.key
                                            }
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        val selected = activeAnchor ?: return@detectDragGestures
                                        if (canvasSize.width > 0 && canvasSize.height > 0) {
                                            change.consume()
                                            val nx = (change.position.x / canvasSize.width.toFloat()).coerceIn(0f, 1f)
                                            val ny = (change.position.y / canvasSize.height.toFloat()).coerceIn(0f, 1f)
                                            anchors = anchors + (selected to NormalizedPoint(nx, ny))
                                        }
                                    },
                                    onDragEnd = { activeAnchor = null }
                                )
                            }
                    ) {
                        AsyncImage(
                            model = imageUri,
                            contentDescription = "Garment anchor calibration",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            anchors.forEach { (type, p) ->
                                val center = Offset(p.x * size.width, p.y * size.height)
                                val selected = type == activeAnchor
                                drawCircle(
                                    color = Color.White,
                                    radius = if (selected) 16f else 11f,
                                    center = center
                                )
                                drawCircle(
                                    color = if (selected) VestraColors.DeepCharcoal else VestraColors.RefinedBronze,
                                    radius = if (selected) 12f else 8f,
                                    center = center
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("CANCEL")
                    }
                    VestraPrimaryButton(
                        text = "Save Anchors",
                        onClick = { onSave(anchors) },
                        modifier = Modifier.weight(2f)
                    )
                }
            }
        }
    }
}
