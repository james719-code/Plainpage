package com.james.plainpage.ui

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import com.james.plainpage.AppContainer
import com.james.plainpage.R
import com.james.plainpage.scan.ImageIO
import com.james.plainpage.ui.components.ScanProgress
import com.james.plainpage.ui.components.ScanStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Where a photo import is: which photo of how many, and a dimmed preview of it. */
class ImportState(val index: Int, val total: Int, val preview: ImageBitmap?)

object ScanActions {
    /**
     * Imports photos into [docId] (or a new document) with auto-crop and auto-straighten.
     * [onProgress] runs on the main thread before each photo. Returns the document id.
     */
    suspend fun importImages(
        c: AppContainer, cr: ContentResolver, uris: List<Uri>, docId: String?,
        onProgress: (ImportState) -> Unit = {},
    ): String? {
        var id = docId
        for ((i, uri) in uris.withIndex()) {
            coroutineScope {
                // The full photo decodes while a small copy finds the page and fills the preview:
                // the corner models work at 256 px, so the small copy finds the same corners.
                val full = async(Dispatchers.IO) { ImageIO.decodeUri(cr, uri, 3200) }
                val small = withContext(Dispatchers.IO) { ImageIO.decodeUri(cr, uri, FIND_SIDE) }
                if (small == null) { full.await()?.recycle(); return@coroutineScope }
                val preview = withContext(Dispatchers.Default) {
                    val s = 720f / maxOf(small.width, small.height)
                    runCatching { ImageIO.smoothScale(small, (small.width * s).toInt(), (small.height * s).toInt()).asImageBitmap() }.getOrNull()
                }
                withContext(Dispatchers.Main) { onProgress(ImportState(i + 1, uris.size, preview)) }
                val det = withContext(Dispatchers.Default) { c.detector.detect(small) }
                small.recycle()
                val bmp = full.await() ?: return@coroutineScope
                // The document appears in the library once it has its first finished page.
                val target = id ?: c.repository.createDocument().id.also { id = it }
                c.repository.addPage(target, bmp, det?.quad, c.settings.state.value.defaultFilter) { f -> ImageIO.copyJpeg(cr, uri, f) }
                bmp.recycle()
            }
        }
        return id
    }

    /** Long side of the copy the page is found on (and the preview made from). */
    private const val FIND_SIDE = 1024
}

/** The import's single loading step: the same full-screen view as a camera scan. */
@Composable
fun ImportProgress(state: ImportState) {
    ScanProgress(
        step = ScanStep.PROCESS,
        title = stringResource(R.string.lib_importing),
        detail = if (state.total > 1) stringResource(R.string.import_page_of, state.index, state.total)
        else stringResource(R.string.import_detail),
        preview = state.preview,
        showSteps = false,
    )
}
