package com.vestra.core.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Memory-bounded LRU cache for local body and garment Bitmaps.
 * Sizes itself proportionally to available JVM heap so low-memory Android devices stay safe.
 */
class StageBitmapCache(
    private val context: Context,
    private val fileStore: AssetFileStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val maxKb: Int = ((Runtime.getRuntime().maxMemory() / 1024L) / 8L)
        .toInt()
        .coerceIn(8 * 1024, 64 * 1024)

    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    suspend fun getOrLoad(uriString: String, maxEdgePx: Int = 1280): Bitmap? {
        val key = "$uriString@$maxEdgePx"
        cache.get(key)?.takeIf { !it.isRecycled }?.let { return it }

        val loaded = withContext(ioDispatcher) {
            decodeBounded(uriString, maxEdgePx)
        } ?: return null

        cache.put(key, loaded)
        return loaded
    }

    fun evictAll() {
        cache.evictAll()
    }

    fun evict(uriString: String) {
        cache.snapshot().keys
            .filter { it.startsWith("$uriString@") }
            .forEach { cache.remove(it) }
    }

    private fun decodeBounded(uriString: String, maxEdgePx: Int): Bitmap? {
        val localFile = fileStore.resolveLocalFile(uriString)
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }

        if (localFile != null) {
            BitmapFactory.decodeFile(localFile.absolutePath, boundsOpts)
        } else {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            } ?: return null
        }

        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sample = 1
        val largest = max(boundsOpts.outWidth, boundsOpts.outHeight)
        while ((largest / sample) > maxEdgePx * 2) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        return if (localFile != null) {
            BitmapFactory.decodeFile(localFile.absolutePath, decodeOpts)
        } else {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }
    }
}
