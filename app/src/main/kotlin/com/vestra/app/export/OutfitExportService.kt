package com.vestra.app.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.vestra.core.imaging.AssetFileStore
import com.vestra.core.imaging.StageBitmapCache
import com.vestra.core.model.BodyModel
import com.vestra.core.model.ClothingItem
import com.vestra.core.model.GarmentTransform
import com.vestra.dressing.engine.BodyRenderInput
import com.vestra.dressing.engine.DressingEngine
import com.vestra.dressing.engine.GarmentRenderInput
import com.vestra.dressing.engine.RenderOptions
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream

sealed class ExportResult {
    data class Success(val uriString: String) : ExportResult()
    data class Error(val message: String) : ExportResult()
}

/**
 * Renders outfits offline using [DressingEngine] and writes local preview PNGs or user-selected
 * export images via Android Storage Access Framework without network calls.
 */
class OutfitExportService(
    private val context: Context,
    private val fileStore: AssetFileStore,
    private val bitmapCache: StageBitmapCache,
    private val dressingEngine: DressingEngine,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    suspend fun renderAndSavePreview(
        bodyModel: BodyModel,
        garments: List<Pair<ClothingItem, GarmentTransform>>,
        useMeshDeformation: Boolean
    ): ExportResult = withContext(ioDispatcher) {
        if (!fileStore.hasEnoughFreeSpace(4L * 1024L * 1024L)) {
            return@withContext ExportResult.Error("Insufficient storage space to save outfit preview.")
        }
        val rendered = renderCompositionBitmap(
            bodyModel = bodyModel,
            garments = garments,
            widthPx = 900,
            heightPx = 1440,
            backgroundColor = Color.rgb(250, 247, 242),
            useMeshDeformation = useMeshDeformation
        ) ?: return@withContext ExportResult.Error("Failed to render outfit preview locally.")

        return@withContext try {
            val outFile = fileStore.newOutfitPreviewFile()
            FileOutputStream(outFile).use { out ->
                rendered.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            rendered.recycle()
            ExportResult.Success(fileStore.toLocalUriString(outFile))
        } catch (t: Throwable) {
            rendered.recycle()
            ExportResult.Error("Could not write outfit preview: ${t.message ?: "I/O error"}")
        }
    }

    suspend fun exportToDestinationUri(
        destinationUri: Uri,
        bodyModel: BodyModel,
        garments: List<Pair<ClothingItem, GarmentTransform>>,
        useMeshDeformation: Boolean,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG
    ): ExportResult = withContext(ioDispatcher) {
        val rendered = renderCompositionBitmap(
            bodyModel = bodyModel,
            garments = garments,
            widthPx = 1200,
            heightPx = 1920,
            backgroundColor = Color.rgb(250, 247, 242),
            useMeshDeformation = useMeshDeformation
        ) ?: return@withContext ExportResult.Error("Rendering failed. Check that body and garment files exist.")

        return@withContext try {
            val wrote = context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                rendered.compress(format, 96, out)
            } ?: false
            rendered.recycle()
            if (wrote) {
                ExportResult.Success(destinationUri.toString())
            } else {
                ExportResult.Error("Failed to write image to selected destination.")
            }
        } catch (t: Throwable) {
            rendered.recycle()
            ExportResult.Error("Export failed: ${t.message ?: "unable to write file"}")
        }
    }

    private suspend fun renderCompositionBitmap(
        bodyModel: BodyModel,
        garments: List<Pair<ClothingItem, GarmentTransform>>,
        widthPx: Int,
        heightPx: Int,
        backgroundColor: Int,
        useMeshDeformation: Boolean
    ): Bitmap? {
        val bodyBmp = bitmapCache.getOrLoad(bodyModel.imageUri, maxEdgePx = 1600) ?: return null
        val renderInputs = garments.mapNotNull { (item, transform) ->
            val bmp = bitmapCache.getOrLoad(item.imageUri, maxEdgePx = 1400) ?: return@mapNotNull null
            GarmentRenderInput(
                itemId = item.id,
                category = item.category,
                bitmap = bmp,
                metadata = item.metadata,
                transform = transform
            )
        }
        return dressingEngine.renderOffscreenBitmap(
            body = BodyRenderInput(
                bitmap = bodyBmp,
                landmarks = bodyModel.landmarks,
                anatomyProfile = bodyModel.anatomyProfile
            ),
            garments = renderInputs,
            widthPx = widthPx,
            heightPx = heightPx,
            backgroundColor = backgroundColor,
            options = RenderOptions(
                enableMeshDeformation = useMeshDeformation,
                enableOcclusionMasks = true,
                enablePartSegmentation = true,
                enableCylindricalShading = true,
                showDebugLandmarks = false,
                selectedItemId = null
            )
        )
    }
}
