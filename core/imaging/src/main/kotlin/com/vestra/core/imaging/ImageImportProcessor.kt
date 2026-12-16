package com.vestra.core.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.vestra.core.model.BodyAnatomyProfile
import com.vestra.core.model.BodyLandmarks
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GarmentMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

sealed class ImageImportResult<out T> {
    data class Success<T>(val data: T) : ImageImportResult<T>()
    data class Error(val message: String, val reason: ImportFailureReason) : ImageImportResult<Nothing>()
}

enum class ImportFailureReason {
    INSUFFICIENT_STORAGE,
    UNREADABLE_URI,
    UNSUPPORTED_OR_CORRUPTED,
    IMAGE_TOO_SMALL,
    PROCESSING_FAILED
}

data class ImportedBodyAsset(
    val fileUri: String,
    val width: Int,
    val height: Int,
    val hasTransparentBackground: Boolean,
    val landmarks: BodyLandmarks = BodyLandmarks(),
    val anatomyProfile: BodyAnatomyProfile = BodyAnatomyProfile()
)

data class ImportedGarmentAsset(
    val imageUri: String,
    val thumbnailUri: String,
    val width: Int,
    val height: Int,
    val colorName: String,
    val colorHex: Long,
    val detectedCategory: GarmentCategory,
    val detectionConfidence: Float,
    val metadata: GarmentMetadata
)

class ImageImportProcessor(
    private val context: Context,
    private val fileStore: AssetFileStore,
    private val bodyAnatomyAnalyzer: BodyAnatomyAnalyzer = BodyAnatomyAnalyzer(),
    private val garmentAutoAnalyzer: GarmentAutoAnalyzer = GarmentAutoAnalyzer()
) {
    suspend fun importBodyModel(
        sourceUri: Uri,
        removeSolidBackground: Boolean = false
    ): ImageImportResult<ImportedBodyAsset> = withContext(Dispatchers.IO) {
        if (!fileStore.hasEnoughFreeSpace()) {
            return@withContext ImageImportResult.Error(
                "Insufficient storage space on device to import body model.",
                ImportFailureReason.INSUFFICIENT_STORAGE
            )
        }

        val decoded = decodeSafeBitmap(sourceUri, maxDimensionPx = MAX_ASSET_EDGE_PX)
        if (decoded !is ImageImportResult.Success) {
            @Suppress("UNCHECKED_CAST")
            return@withContext decoded as ImageImportResult<ImportedBodyAsset>
        }

        val processed = try {
            var bmp = decoded.data
            if (removeSolidBackground) {
                val cleaned = LocalImageAnalyzer.removeUniformBorderBackground(bmp)
                if (cleaned !== bmp) {
                    bmp.recycle()
                    bmp = cleaned
                }
            }
            val analysis = LocalImageAnalyzer.analyzeAlphaAndBounds(bmp)
            val bodyAnalysis = bodyAnatomyAnalyzer.analyze(bmp)
            val destFile = fileStore.newBodyAssetFile()
            writePng(bmp, destFile)
            val width = bmp.width
            val height = bmp.height
            bmp.recycle()

            ImportedBodyAsset(
                fileUri = fileStore.toLocalUriString(destFile),
                width = width,
                height = height,
                hasTransparentBackground = analysis.hasTransparentBackground,
                landmarks = bodyAnalysis.landmarks,
                anatomyProfile = bodyAnalysis.anatomyProfile
            )
        } catch (t: Throwable) {
            decoded.data.recycle()
            return@withContext ImageImportResult.Error(
                "Failed to save imported body model: ${t.message ?: "unknown error"}",
                ImportFailureReason.PROCESSING_FAILED
            )
        }

        ImageImportResult.Success(processed)
    }

    suspend fun importReferencePhoto(sourceUri: Uri): ImageImportResult<String> = withContext(Dispatchers.IO) {
        if (!fileStore.hasEnoughFreeSpace()) {
            return@withContext ImageImportResult.Error(
                "Insufficient storage space to store reference photo.",
                ImportFailureReason.INSUFFICIENT_STORAGE
            )
        }
        val decoded = decodeSafeBitmap(sourceUri, maxDimensionPx = 1600)
        if (decoded !is ImageImportResult.Success) {
            @Suppress("UNCHECKED_CAST")
            return@withContext decoded as ImageImportResult<String>
        }
        return@withContext try {
            val dest = fileStore.newReferencePhotoFile()
            FileOutputStream(dest).use { out ->
                decoded.data.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            decoded.data.recycle()
            ImageImportResult.Success(fileStore.toLocalUriString(dest))
        } catch (t: Throwable) {
            decoded.data.recycle()
            ImageImportResult.Error(
                "Could not store reference photo locally.",
                ImportFailureReason.PROCESSING_FAILED
            )
        }
    }

    suspend fun importGarmentAsset(
        sourceUri: Uri,
        category: GarmentCategory,
        removeSolidBackground: Boolean = false,
        useAutoRecognizedCategory: Boolean = false
    ): ImageImportResult<ImportedGarmentAsset> = withContext(Dispatchers.IO) {
        if (!fileStore.hasEnoughFreeSpace()) {
            return@withContext ImageImportResult.Error(
                "Insufficient storage space on device to import garment.",
                ImportFailureReason.INSUFFICIENT_STORAGE
            )
        }

        val decoded = decodeSafeBitmap(sourceUri, maxDimensionPx = MAX_ASSET_EDGE_PX)
        if (decoded !is ImageImportResult.Success) {
            @Suppress("UNCHECKED_CAST")
            return@withContext decoded as ImageImportResult<ImportedGarmentAsset>
        }

        return@withContext try {
            var bmp = decoded.data
            if (removeSolidBackground) {
                val cleaned = LocalImageAnalyzer.removeUniformBorderBackground(bmp)
                if (cleaned !== bmp) {
                    bmp.recycle()
                    bmp = cleaned
                }
            }

            val color = LocalImageAnalyzer.detectPrimaryColor(bmp)
            val recognition = garmentAutoAnalyzer.analyze(
                bitmap = bmp,
                hintedCategory = if (useAutoRecognizedCategory) null else category
            )

            val mainFile = fileStore.newGarmentAssetFile()
            writePng(bmp, mainFile)

            val thumbBmp = createScaledCopy(bmp, THUMB_MAX_EDGE_PX)
            val thumbFile = fileStore.newThumbnailFile()
            writePng(thumbBmp, thumbFile)
            if (thumbBmp !== bmp) thumbBmp.recycle()

            val width = bmp.width
            val height = bmp.height
            bmp.recycle()

            ImageImportResult.Success(
                ImportedGarmentAsset(
                    imageUri = fileStore.toLocalUriString(mainFile),
                    thumbnailUri = fileStore.toLocalUriString(thumbFile),
                    width = width,
                    height = height,
                    colorName = color.colorName,
                    colorHex = color.colorHex,
                    detectedCategory = recognition.suggestedCategory,
                    detectionConfidence = recognition.confidence,
                    metadata = recognition.detectedMetadata
                )
            )
        } catch (t: Throwable) {
            decoded.data.recycle()
            ImageImportResult.Error(
                "Failed to process garment image: ${t.message ?: "unknown error"}",
                ImportFailureReason.PROCESSING_FAILED
            )
        }
    }

    suspend fun analyzeExistingBodyBitmap(uri: Uri): BodyAnalysisResult? = withContext(Dispatchers.IO) {
        val decoded = decodeSafeBitmap(uri, maxDimensionPx = 1024)
        if (decoded !is ImageImportResult.Success) return@withContext null
        return@withContext try {
            bodyAnatomyAnalyzer.analyze(decoded.data)
        } finally {
            decoded.data.recycle()
        }
    }

    suspend fun analyzeExistingGarmentBitmap(
        uri: Uri,
        hintedCategory: GarmentCategory? = null
    ): GarmentRecognitionResult? = withContext(Dispatchers.IO) {
        val decoded = decodeSafeBitmap(uri, maxDimensionPx = 1024)
        if (decoded !is ImageImportResult.Success) return@withContext null
        return@withContext try {
            garmentAutoAnalyzer.analyze(decoded.data, hintedCategory)
        } finally {
            decoded.data.recycle()
        }
    }

    private fun decodeSafeBitmap(uri: Uri, maxDimensionPx: Int): ImageImportResult<Bitmap> {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }

        val boundsOpened = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
            true
        } ?: false

        if (!boundsOpened) {
            return ImageImportResult.Error(
                "Unable to open selected image URI.",
                ImportFailureReason.UNREADABLE_URI
            )
        }

        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) {
            return ImageImportResult.Error(
                "Unsupported or corrupted image file.",
                ImportFailureReason.UNSUPPORTED_OR_CORRUPTED
            )
        }
        if (srcW < MIN_EDGE_PX || srcH < MIN_EDGE_PX) {
            return ImageImportResult.Error(
                "Image resolution (${srcW}×${srcH}) is too small. Please import at least ${MIN_EDGE_PX}px.",
                ImportFailureReason.IMAGE_TOO_SMALL
            )
        }

        val exifRotation = resolver.openInputStream(uri)?.use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val sampleSize = calculateInSampleSize(srcW, srcH, maxDimensionPx)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = false
        }

        val rawBitmap = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return ImageImportResult.Error(
            "Failed to decode image pixels.",
            ImportFailureReason.UNSUPPORTED_OR_CORRUPTED
        )

        val oriented = applyExifOrientation(rawBitmap, exifRotation)
        if (oriented !== rawBitmap) rawBitmap.recycle()

        val scaled = createScaledCopy(oriented, maxDimensionPx)
        if (scaled !== oriented) oriented.recycle()

        return ImageImportResult.Success(scaled)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        val largest = max(width, height)
        while ((largest / sample) > maxEdge * 2) {
            sample *= 2
        }
        return sample
    }

    private fun createScaledCopy(source: Bitmap, maxEdge: Int): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= maxEdge) {
            return if (source.config == Bitmap.Config.ARGB_8888) source else source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val scale = maxEdge.toFloat() / largest.toFloat()
        val dstW = max(1, (source.width * scale).toInt())
        val dstH = max(1, (source.height * scale).toInt())
        return Bitmap.createScaledBitmap(source, dstW, dstH, true)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun writePng(bitmap: Bitmap, file: File) {
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    companion object {
        const val MAX_ASSET_EDGE_PX = 1600
        const val THUMB_MAX_EDGE_PX = 384
        const val MIN_EDGE_PX = 64
    }
}
