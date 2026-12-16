package com.vestra.app.ui.profile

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
import com.vestra.core.model.BodyLandmarks
import com.vestra.core.model.BodyLandmarkType
import com.vestra.core.model.BodyModel
import com.vestra.core.model.NormalizedPoint
import kotlin.math.hypot

private val skeletonSegments = listOf(
    BodyLandmarkType.NECK_CENTER to BodyLandmarkType.CHEST_CENTER,
    BodyLandmarkType.CHEST_CENTER to BodyLandmarkType.WAIST_CENTER,
    BodyLandmarkType.WAIST_CENTER to BodyLandmarkType.CROTCH_CENTER,
    BodyLandmarkType.LEFT_SHOULDER to BodyLandmarkType.RIGHT_SHOULDER,
    BodyLandmarkType.LEFT_SHOULDER to BodyLandmarkType.LEFT_ELBOW,
    BodyLandmarkType.LEFT_ELBOW to BodyLandmarkType.LEFT_WRIST,
    BodyLandmarkType.RIGHT_SHOULDER to BodyLandmarkType.RIGHT_ELBOW,
    BodyLandmarkType.RIGHT_ELBOW to BodyLandmarkType.RIGHT_WRIST,
    BodyLandmarkType.LEFT_HIP to BodyLandmarkType.RIGHT_HIP,
    BodyLandmarkType.LEFT_HIP to BodyLandmarkType.LEFT_KNEE,
    BodyLandmarkType.LEFT_KNEE to BodyLandmarkType.LEFT_ANKLE,
    BodyLandmarkType.RIGHT_HIP to BodyLandmarkType.RIGHT_KNEE,
    BodyLandmarkType.RIGHT_KNEE to BodyLandmarkType.RIGHT_ANKLE
)

@Composable
fun BodyLandmarkEditorDialog(
    bodyModel: BodyModel,
    onSave: (BodyLandmarks) -> Unit,
    onDismiss: () -> Unit
) {
    var workingLandmarks by remember(bodyModel.id) { mutableStateOf(bodyModel.landmarks) }
    var activeLandmark by remember { mutableStateOf<BodyLandmarkType?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val aspectRatio = if (bodyModel.imageHeight > 0 && bodyModel.imageWidth > 0) {
        (bodyModel.imageWidth.toFloat() / bodyModel.imageHeight.toFloat()).coerceIn(0.45f, 1.0f)
    } else {
        0.58f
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
                        Text(
                            text = "Calibrate Body Landmarks",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = activeLandmark?.let { "Adjusting: ${it.displayName}" }
                                ?: "Drag joints to match your digital body pose",
                            style = MaterialTheme.typography.bodyMedium,
                            color = VestraColors.CharcoalMuted
                        )
                    }
                    TextButton(
                        onClick = {
                            workingLandmarks = BodyLandmarks(
                                points = BodyLandmarks.defaultProportions(),
                                isUserCalibrated = false
                            )
                            activeLandmark = null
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
                            .aspectRatio(aspectRatio)
                            .fillMaxSize()
                            .background(VestraColors.SoftLinen, RoundedCornerShape(12.dp))
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        if (canvasSize.width > 0 && canvasSize.height > 0) {
                                            val nx = offset.x / canvasSize.width.toFloat()
                                            val ny = offset.y / canvasSize.height.toFloat()
                                            val nearest = BodyLandmarkType.entries.minByOrNull { type ->
                                                val p = workingLandmarks.pointOrDefault(type)
                                                hypot(p.x - nx, p.y - ny)
                                            }
                                            if (nearest != null) {
                                                val p = workingLandmarks.pointOrDefault(nearest)
                                                if (hypot(p.x - nx, p.y - ny) <= 0.12f) {
                                                    activeLandmark = nearest
                                                }
                                            }
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        val selected = activeLandmark ?: return@detectDragGestures
                                        if (canvasSize.width > 0 && canvasSize.height > 0) {
                                            change.consume()
                                            val nx = (change.position.x / canvasSize.width.toFloat()).coerceIn(0f, 1f)
                                            val ny = (change.position.y / canvasSize.height.toFloat()).coerceIn(0f, 1f)
                                            workingLandmarks = workingLandmarks.withUpdatedPoint(
                                                selected,
                                                NormalizedPoint(nx, ny)
                                            )
                                        }
                                    },
                                    onDragEnd = { activeLandmark = null }
                                )
                            }
                    ) {
                        AsyncImage(
                            model = bodyModel.imageUri,
                            contentDescription = "Body calibration preview",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            skeletonSegments.forEach { (startType, endType) ->
                                val a = workingLandmarks.pointOrDefault(startType)
                                val b = workingLandmarks.pointOrDefault(endType)
                                drawLine(
                                    color = VestraColors.RefinedBronze.copy(alpha = 0.7f),
                                    start = Offset(a.x * size.width, a.y * size.height),
                                    end = Offset(b.x * size.width, b.y * size.height),
                                    strokeWidth = 3f
                                )
                            }
                            BodyLandmarkType.entries.forEach { type ->
                                val p = workingLandmarks.pointOrDefault(type)
                                val center = Offset(p.x * size.width, p.y * size.height)
                                val isSelected = type == activeLandmark
                                drawCircle(
                                    color = Color.White,
                                    radius = if (isSelected) 16f else 11f,
                                    center = center
                                )
                                drawCircle(
                                    color = if (isSelected) VestraColors.DeepCharcoal else VestraColors.RefinedBronze,
                                    radius = if (isSelected) 12f else 8f,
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
                        text = "Save Landmarks",
                        onClick = { onSave(workingLandmarks.copy(isUserCalibrated = true)) },
                        modifier = Modifier.weight(2f)
                    )
                }
            }
        }
    }
}
