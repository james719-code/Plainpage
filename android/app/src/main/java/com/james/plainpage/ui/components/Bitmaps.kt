package com.james.plainpage.ui.components

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import com.james.plainpage.scan.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Small in-memory cache for page images and thumbnails (a few MB, sized from the heap). */
object BitmapCache {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount / 1024
    }

    fun key(file: File, rev: Int, maxSide: Int) = "${file.path}#$rev@$maxSide"

    fun get(key: String): Bitmap? = cache.get(key)

    /** Hands over an image already in memory (the camera's own copy of a shot, say). */
    fun put(file: File, rev: Int, maxSide: Int, bitmap: Bitmap) { cache.put(key(file, rev, maxSide), bitmap) }

    /** [exif]: turn by the file's EXIF orientation (page originals can carry one). */
    suspend fun load(file: File, rev: Int, maxSide: Int, exif: Boolean = false): Bitmap? {
        val k = key(file, rev, maxSide)
        cache.get(k)?.let { return it }
        return withContext(Dispatchers.IO) { ImageIO.decodeFile(file, maxSide, exif) }?.also { cache.put(k, it) }
    }
}

/** Loads [file] off the main thread; reloads when [rev] changes. Keeps showing the old image meanwhile. */
@Composable
fun rememberPageBitmap(file: File, rev: Int, maxSide: Int, busy: Boolean = false): State<Bitmap?> =
    produceState(BitmapCache.get(BitmapCache.key(file, rev, maxSide)), file.path, rev, maxSide, busy) {
        if (!busy || value == null) BitmapCache.load(file, rev, maxSide)?.let { value = it }
    }
