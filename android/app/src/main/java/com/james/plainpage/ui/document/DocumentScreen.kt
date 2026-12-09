package com.james.plainpage.ui.document

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.james.plainpage.R
import com.james.plainpage.data.Document
import com.james.plainpage.data.OcrState
import com.james.plainpage.data.Page
import com.james.plainpage.data.PageSize
import com.james.plainpage.data.PdfQuality
import com.james.plainpage.ui.LocalContainer
import com.james.plainpage.ui.LocalNavigator
import com.james.plainpage.ui.Screen
import com.james.plainpage.ui.components.AppIcons
import com.james.plainpage.ui.components.AppSheet
import com.james.plainpage.ui.components.CommandBar
import com.james.plainpage.ui.components.ConfirmDialog
import com.james.plainpage.ui.components.EmptyState
import com.james.plainpage.ui.components.IconCommand
import com.james.plainpage.ui.components.LocalMessages
import com.james.plainpage.ui.components.Messages
import com.james.plainpage.ui.components.Motion
import com.james.plainpage.ui.components.PrimaryButton
import com.james.plainpage.ui.components.ReserveMessageSpace
import com.james.plainpage.ui.components.SecondaryButton
import com.james.plainpage.ui.components.SegmentedChoice
import com.james.plainpage.ui.components.TextInputDialog
import com.james.plainpage.ui.components.detailRes
import com.james.plainpage.ui.components.labelRes
import com.james.plainpage.ui.components.pressScale
import com.james.plainpage.ui.components.rememberHaptics
import com.james.plainpage.ui.components.rememberPageBitmap
import com.james.plainpage.ui.rememberGallerySaver
import com.james.plainpage.ui.theme.LocalExtraColors
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DocumentScreen(docId: String) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val context = LocalContext.current
    val res = LocalResources.current
    val messages = LocalMessages.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val docs by c.repository.docs.collectAsState()
    val doc = docs.firstOrNull { it.id == docId }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }

    LaunchedEffect(doc == null) { if (doc == null && c.repository.loaded.value) nav.popIfTop(Screen.Doc(docId)) }
    // A document whose last page was deleted stays open for Undo. Once it leaves the back stack
    // (not just covered by the camera), drop it if it is still empty.
    DisposableEffect(docId) {
        onDispose { if (Screen.Doc(docId) !in nav.stack) c.scope.launch { c.repository.pruneEmpty(docId) } }
    }
    LaunchedEffect(docId) {
        // The collector suspends while the message shows, so consuming the prompt cannot cancel it.
        c.repository.undoPrompt.collect { id ->
            if (id == docId) {
                c.repository.consumeUndoPrompt()
                if (messages.ask(res.getString(R.string.doc_page_deleted), res.getString(R.string.action_undo))) c.repository.undoDelete()
            }
        }
    }
    if (doc == null) return
    if (doc.pages.isNotEmpty()) ReserveMessageSpace(84.dp)

    // Drag-to-reorder: a local order while a page is being dragged, committed on drop.
    var localOrder by remember { mutableStateOf<List<Page>?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragStartIndex by remember { mutableStateOf(-1) }
    LaunchedEffect(doc.pages) { if (localOrder?.map { it.id } == doc.pages.map { it.id }) localOrder = null }
    val pages = localOrder ?: doc.pages
    val grid = rememberLazyGridState()
    val currentPages by rememberUpdatedState(pages)
    val scrolled by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 8 } }

    fun dragBy(amount: Offset) {
        val id = draggingId ?: return
        dragOffset += amount
        val items = grid.layoutInfo.visibleItemsInfo
        val me = items.firstOrNull { it.key == id } ?: return
        val center = Offset(me.offset.x + me.size.width / 2f, me.offset.y + me.size.height / 2f) + dragOffset
        val target = items.firstOrNull {
            it.key != id && it.key is String &&
                center.x in it.offset.x.toFloat()..(it.offset.x + it.size.width).toFloat() &&
                center.y in it.offset.y.toFloat()..(it.offset.y + it.size.height).toFloat()
        } ?: return
        val list = currentPages.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = list.indexOfFirst { it.id == target.key }
        if (from < 0 || to < 0) return
        list.add(to, list.removeAt(from))
        localOrder = list
        // Keep the card under the finger as its slot changes.
        dragOffset += Offset((me.offset.x - target.offset.x).toFloat(), (me.offset.y - target.offset.y).toFloat())
        haptics.tick()
    }

    fun endDrag() {
        val id = draggingId ?: return
        val end = currentPages.indexOfFirst { it.id == id }
        val delta = end - dragStartIndex
        if (delta != 0) c.scope.launch { c.repository.movePage(docId, id, delta) } else localOrder = null
        draggingId = null; dragOffset = Offset.Zero
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CommandBar(
                title = doc.title,
                subtitle = pluralStringResource(R.plurals.page_count, doc.pages.size, doc.pages.size),
                onBack = { nav.pop() },
                onTitleClick = { renaming = true },
                titleClickLabel = stringResource(R.string.action_rename),
                elevated = scrolled,
            ) {
                IconCommand(AppIcons.Add, stringResource(R.string.doc_add_pages), { nav.push(Screen.Camera(docId)) })
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconCommand(AppIcons.More, stringResource(R.string.action_more), { menu = true })
                    DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
                        MenuItem(AppIcons.Edit, stringResource(R.string.action_rename)) { menu = false; renaming = true }
                        MenuItem(AppIcons.Copy, stringResource(R.string.doc_copy_all), enabled = doc.fullText.isNotEmpty()) {
                            menu = false; copyText(context, messages, doc.fullText)
                        }
                        MenuItem(AppIcons.Delete, stringResource(R.string.doc_delete), danger = true) { menu = false; deleting = true }
                    }
                }
            }
        },
        bottomBar = {
            if (doc.pages.isNotEmpty()) Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    OcrStatus(doc, Modifier.weight(1f))
                    PrimaryButton(stringResource(R.string.doc_export), { exporting = true }, icon = AppIcons.Share)
                }
            }
        },
    ) { pad ->
        if (doc.pages.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(stringResource(R.string.doc_empty_title), stringResource(R.string.doc_empty_body)) {
                    PrimaryButton(stringResource(R.string.doc_add_pages), { nav.push(Screen.Camera(docId)) }, icon = AppIcons.Camera)
                }
            }
        } else LazyVerticalGrid(
            state = grid,
            columns = GridCells.Adaptive(150.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.padding(pad).fillMaxSize()
        ) {
            if (doc.pages.size > 1) item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Hand, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.doc_reorder_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            itemsIndexed(pages, key = { _, p -> p.id }) { i, p ->
                val dragging = p.id == draggingId
                PageCard(
                    doc, p, i, pages.size, dragging,
                    onClick = { nav.push(Screen.Page(docId, p.id)) },
                    onMove = { delta -> c.scope.launch { c.repository.movePage(docId, p.id, delta) } },
                    modifier = Modifier
                        .then(if (dragging) Modifier.zIndex(1f) else Modifier.animateItem())
                        .graphicsLayer { if (dragging) { translationX = dragOffset.x; translationY = dragOffset.y } }
                        .pointerInput(p.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingId = p.id; dragOffset = Offset.Zero
                                    dragStartIndex = currentPages.indexOfFirst { it.id == p.id }
                                    localOrder = currentPages
                                    haptics.grab()
                                },
                                onDrag = { change, amount -> change.consume(); dragBy(amount) },
                                onDragEnd = { endDrag() },
                                onDragCancel = { endDrag() },
                            )
                        }
                )
            }
        }
    }

    if (renaming) TextInputDialog(stringResource(R.string.doc_rename_title), doc.title, stringResource(R.string.action_rename), { t -> scope.launch { c.repository.rename(docId, t) } }, { renaming = false })
    if (deleting) ConfirmDialog(
        stringResource(R.string.doc_delete_title), pluralStringResource(R.plurals.doc_delete_body, doc.pages.size, doc.title, doc.pages.size),
        stringResource(R.string.action_delete),
        { scope.launch { c.repository.deleteDocument(docId) }; nav.pop() }, { deleting = false }, danger = true
    )
    if (exporting) ExportSheet(doc) { exporting = false }
}

@Composable
private fun MenuItem(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val col = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    DropdownMenuItem(
        text = { Text(text, style = MaterialTheme.typography.bodyLarge, color = if (enabled) col else col.copy(alpha = 0.38f)) },
        leadingIcon = { Icon(icon, null, Modifier.size(20.dp), tint = if (enabled) col else col.copy(alpha = 0.38f)) },
        enabled = enabled, onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)
    )
}

@Composable
private fun OcrStatus(doc: Document, modifier: Modifier) {
    val pending = doc.pages.count { it.ocrState == OcrState.PENDING }
    val extra = LocalExtraColors.current
    val state = when {
        pending > 0 -> 1
        doc.fullText.isNotEmpty() -> 2
        else -> 0
    }
    AnimatedContent(state to pending, modifier, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "ocr") { (s, n) ->
        when (s) {
            1 -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(pluralStringResource(R.plurals.doc_reading_text, n, n), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            2 -> Row(
                Modifier.clip(CircleShape).background(extra.successSoft).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.Check, null, Modifier.size(16.dp), tint = extra.success)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.doc_text_ready), style = MaterialTheme.typography.labelLarge, color = extra.success)
            }
            else -> Spacer(Modifier.height(1.dp))
        }
    }
}

@Composable
private fun PageCard(
    doc: Document, page: Page, index: Int, total: Int, dragging: Boolean,
    onClick: () -> Unit, onMove: (Int) -> Unit, modifier: Modifier = Modifier,
) {
    val c = LocalContainer.current
    val rendering by c.repository.rendering.collectAsState()
    val busy = page.id in rendering
    val bmp by rememberPageBitmap(c.repository.pageFile(doc.id, page.id), page.rev, 480, busy)
    val interaction = remember { MutableInteractionSource() }
    val lift by animateFloatAsState(if (dragging) 1f else 0f, Motion.bouncy(), label = "lift")
    val earlier = stringResource(R.string.page_move_earlier)
    val later = stringResource(R.string.page_move_later)
    Column(
        modifier
            .graphicsLayer { val s = 1f + 0.06f * lift; scaleX = s; scaleY = s }
            .pressScale(interaction)
            .clip(MaterialTheme.shapes.medium)
            .clickable(interaction, indication = androidx.compose.material3.ripple(), role = Role.Button,
                onClickLabel = stringResource(R.string.doc_open_page, index + 1), onClick = onClick)
            .semantics {
                customActions = listOfNotNull(
                    if (index > 0) CustomAccessibilityAction(earlier) { onMove(-1); true } else null,
                    if (index < total - 1) CustomAccessibilityAction(later) { onMove(1); true } else null,
                )
            }
            .padding(4.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.75f)
                .shadow((2 + 10 * lift).dp, RoundedCornerShape(10.dp))
                .clip(RoundedCornerShape(10.dp))
                .background(LocalExtraColors.current.paper),
            contentAlignment = Alignment.Center
        ) {
            bmp?.let {
                Image(it.asImageBitmap(), stringResource(R.string.page_n, index + 1), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
            }
            if (busy || bmp == null) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            Box(
                Modifier.align(Alignment.BottomStart).padding(8.dp)
                    .background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) { Text("${index + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.inverseOnSurface) }
        }
    }
}

private enum class Format { PDF, JPG }

@Composable
private fun ExportSheet(doc: Document, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val res = LocalResources.current
    val messages = LocalMessages.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val settings by c.settings.state.collectAsState()
    var format by remember { mutableStateOf(Format.PDF) }
    var size by remember { mutableStateOf(settings.pageSize) }
    var quality by remember { mutableStateOf(settings.quality) }
    var working by remember { mutableStateOf(false) }
    var built by remember { mutableStateOf<File?>(null) }

    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val f = built ?: return@rememberLauncherForActivityResult
        if (uri != null) scope.launch {
            runCatching { c.exporter.saveTo(f, uri) }
                .onSuccess {
                    haptics.confirm()
                    onDismiss()
                    messages.action(res.getString(R.string.msg_saved_file, f.name), res.getString(R.string.action_open)) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }.onFailure { messages.show(res.getString(R.string.msg_no_pdf_app)) }
                    }
                }
                .onFailure { messages.show(res.getString(R.string.msg_save_failed), error = true) }
        }
    }
    val saveToGallery = rememberGallerySaver(onDone = { haptics.confirm(); onDismiss() })

    fun run(save: Boolean) {
        working = true
        scope.launch {
            runCatching {
                // Remember the choice as the new default.
                c.settings.update { it.copy(pageSize = size, quality = quality) }
                if (format == Format.PDF) {
                    val f = c.exporter.buildPdf(doc, size, quality)
                    built = f
                    if (save) savePdf.launch(f.name) else context.startActivity(c.exporter.shareIntent(listOf(f), "application/pdf"))
                } else if (save) {
                    saveToGallery(doc, doc.pages)
                } else {
                    context.startActivity(c.exporter.shareIntent(c.exporter.pageJpegs(doc), "image/jpeg"))
                }
            }.onFailure { messages.show(res.getString(R.string.msg_export_failed), error = true) }
            working = false
        }
    }

    AppSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text(stringResource(R.string.export_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(2.dp))
            Text(stringResource(R.string.export_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            OptionLabel(stringResource(R.string.export_format))
            SegmentedChoice(Format.entries, format, { stringResource(if (it == Format.PDF) R.string.export_pdf else R.string.export_jpg) }, { format = it })
            AnimatedVisibility(format == Format.PDF, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column {
                    Spacer(Modifier.height(16.dp))
                    OptionLabel(stringResource(R.string.export_page_size))
                    SegmentedChoice(PageSize.entries, size, { stringResource(it.labelRes) }, { size = it })
                    Spacer(Modifier.height(16.dp))
                    OptionLabel(stringResource(R.string.export_quality))
                    SegmentedChoice(PdfQuality.entries, quality, { stringResource(it.labelRes) }, { quality = it })
                }
            }
            Spacer(Modifier.height(16.dp))
            // A one-line summary of what will be made.
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (format == Format.PDF) AppIcons.Document else AppIcons.Gallery, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            if (format == Format.PDF) stringResource(R.string.export_summary_pdf, pluralStringResource(R.plurals.page_count, doc.pages.size, doc.pages.size), stringResource(size.labelRes))
                            else pluralStringResource(R.plurals.export_summary_jpg, doc.pages.size, doc.pages.size),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            if (format == Format.PDF) stringResource(quality.detailRes) +
                                (if (doc.pages.any { it.words.isNotEmpty() }) " · " + stringResource(R.string.export_searchable) else "")
                            else stringResource(R.string.export_jpg_where),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                SecondaryButton(
                    stringResource(if (format == Format.PDF) R.string.export_save else R.string.export_save_gallery), { run(true) }, Modifier.weight(1f),
                    icon = if (format == Format.PDF) AppIcons.Save else AppIcons.Gallery, enabled = !working
                )
                PrimaryButton(stringResource(R.string.action_share), { run(false) }, Modifier.weight(1f), icon = AppIcons.Share, busy = working)
            }
        }
    }
}

@Composable
private fun OptionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
}

fun copyText(context: Context, messages: Messages, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.clip_label), text))
    // Android 13+ shows its own "copied" confirmation.
    if (android.os.Build.VERSION.SDK_INT < 33) messages.show(context.getString(R.string.msg_text_copied))
}
