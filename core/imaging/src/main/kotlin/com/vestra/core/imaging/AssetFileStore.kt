package com.vestra.core.imaging

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID

/**
 * Manages VESTRA's private on-device asset directories and safe file lifecycle.
 * Stores all user body models, reference photos, garment PNGs, thumbnails, and outfit previews
 * locally inside app-private storage without touching external cloud services.
 */
class AssetFileStore(context: Context) {
    private val rootDir: File = File(context.applicationContext.filesDir, "vestra").apply { mkdirs() }
    val bodyDir: File = File(rootDir, "body").apply { mkdirs() }
    val referenceDir: File = File(rootDir, "reference").apply { mkdirs() }
    val garmentsDir: File = File(rootDir, "garments").apply { mkdirs() }
    val thumbsDir: File = File(rootDir, "thumbs").apply { mkdirs() }
    val outfitsDir: File = File(rootDir, "outfits").apply { mkdirs() }
    val exportCacheDir: File = File(context.applicationContext.cacheDir, "exports").apply { mkdirs() }

    fun newBodyAssetFile(): File = File(bodyDir, "body_${UUID.randomUUID()}.png")

    fun newReferencePhotoFile(): File = File(referenceDir, "ref_${UUID.randomUUID()}.jpg")

    fun newGarmentAssetFile(): File = File(garmentsDir, "garment_${UUID.randomUUID()}.png")

    fun newThumbnailFile(): File = File(thumbsDir, "thumb_${UUID.randomUUID()}.png")

    fun newOutfitPreviewFile(): File = File(outfitsDir, "outfit_${UUID.randomUUID()}.png")

    fun newExportFile(extension: String): File =
        File(exportCacheDir, "vestra_outfit_${System.currentTimeMillis()}.$extension")

    fun hasEnoughFreeSpace(minRequiredBytes: Long = 10L * 1024L * 1024L): Boolean =
        rootDir.usableSpace >= minRequiredBytes

    fun toLocalUriString(file: File): String = file.toURI().toString()

    fun assetExists(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val uri = Uri.parse(uriString)
        return when (uri.scheme) {
            "file", null -> resolveLocalFile(uriString) != null
            else -> true
        }
    }

    fun resolveLocalFile(uriString: String?): File? {
        if (uriString.isNullOrBlank()) return null
        val uri = Uri.parse(uriString)
        if (uri.scheme == "file") {
            val fromJavaUri = runCatching { File(java.net.URI(uriString)) }.getOrNull()
            if (fromJavaUri != null && fromJavaUri.exists()) return fromJavaUri
            val path = uri.path ?: return null
            val normalized = if (path.length >= 3 && path[0] == '/' && path[2] == ':') {
                path.substring(1)
            } else {
                path
            }
            return File(normalized).takeIf { it.exists() }
        }
        if (uri.scheme == null) {
            val path = uri.path ?: return null
            return File(path).takeIf { it.exists() }
        }
        return null
    }

    fun deleteAssetUris(vararg uris: String?) {
        uris.forEach { raw ->
            resolveLocalFile(raw)?.let { file ->
                if (file.absolutePath.startsWith(rootDir.absolutePath)) {
                    file.delete()
                }
            }
        }
    }

    fun calculateTotalStorageBytes(): Long =
        rootDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /**
     * Deletes local files under vestra/ that are no longer referenced in Room.
     */
    fun pruneOrphanFiles(referencedUris: Set<String>): Int {
        val referencedPaths = referencedUris.mapNotNull { resolveLocalFile(it)?.canonicalPath }.toSet()
        var deleted = 0
        listOf(bodyDir, referenceDir, garmentsDir, thumbsDir, outfitsDir).forEach { dir ->
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.canonicalPath !in referencedPaths) {
                    if (file.delete()) deleted++
                }
            }
        }
        return deleted
    }
}
