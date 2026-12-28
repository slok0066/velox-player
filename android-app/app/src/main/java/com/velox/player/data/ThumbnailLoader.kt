package com.velox.player.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Zero-dependency thumbnail loader backed by an in-memory LruCache.
 * Avoids heavy third-party image loading libraries to keep APK size minimal.
 */
object ThumbnailLoader {
    private const val MAX_CACHE_BYTES = 16 * 1024 * 1024 // 16 MB max RAM

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun load(context: Context, uriString: String, width: Int = 320, height: Int = 180): Bitmap? {
        cache.get(uriString)?.let { return it }
        if (uriString.startsWith("http") || uriString.startsWith("rtsp")) return null

        return withContext(Dispatchers.IO) {
            val bitmap = runCatching {
                val uri = Uri.parse(uriString)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
                    context.contentResolver.loadThumbnail(uri, Size(width, height), null)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }.getOrNull()

            if (bitmap != null) {
                cache.put(uriString, bitmap)
            }
            bitmap
        }
    }

    fun clear() {
        cache.evictAll()
    }
}
