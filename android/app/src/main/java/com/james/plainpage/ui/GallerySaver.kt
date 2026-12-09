package com.james.plainpage.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.content.ContextCompat
import com.james.plainpage.data.Document
import com.james.plainpage.data.Page
import com.james.plainpage.R
import com.james.plainpage.export.Exporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Returns a function that saves pages to the gallery as separate images (Pictures/Plainpage).
 * Android 10+ needs no permission; on Android 7–9 it asks for storage access first.
 * [onDone] runs on the main thread after a successful save.
 */
@Composable
fun rememberGallerySaver(onDone: () -> Unit = {}): (Document, List<Page>) -> Unit {
    val c = LocalContainer.current
    val context = LocalContext.current
    val res = LocalResources.current
    var pending by remember { mutableStateOf<Pair<Document, List<Page>>?>(null) }

    fun save(doc: Document, pages: List<Page>) {
        c.scope.launch {
            val result = runCatching { c.exporter.saveToGallery(doc, pages) }
            withContext(Dispatchers.Main) {
                result.onSuccess { n ->
                    c.messages.show(res.getQuantityString(R.plurals.msg_saved_images, n, n, "Pictures/${Exporter.GALLERY_FOLDER}"))
                    onDone()
                }.onFailure {
                    c.messages.show(res.getString(R.string.msg_gallery_failed), error = true)
                }
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val p = pending
        pending = null
        if (p == null) return@rememberLauncherForActivityResult
        if (granted) save(p.first, p.second)
        else c.messages.show(res.getString(R.string.msg_storage_needed), error = true)
    }

    return { doc, pages ->
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pending = doc to pages
            permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else save(doc, pages)
    }
}
