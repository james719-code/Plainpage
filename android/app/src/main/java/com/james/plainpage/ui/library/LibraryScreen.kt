package com.james.plainpage.ui.library

import android.content.Context
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.james.plainpage.R
import com.james.plainpage.data.Document
import com.james.plainpage.ui.LocalContainer
import com.james.plainpage.ui.LocalNavigator
import com.james.plainpage.ui.ImportProgress
import com.james.plainpage.ui.ImportState
import com.james.plainpage.ui.ScanActions
import com.james.plainpage.ui.Screen
import com.james.plainpage.ui.components.AppIcons
import com.james.plainpage.ui.components.BrandMark
import com.james.plainpage.ui.components.CommandBar
import com.james.plainpage.ui.components.ConfirmDialog
import com.james.plainpage.ui.components.EmptyState
import com.james.plainpage.ui.components.IconCommand
import com.james.plainpage.ui.components.LargeTitle
import com.james.plainpage.ui.components.LocalMessages
import com.james.plainpage.ui.components.PageThumb
import com.james.plainpage.ui.components.PillChip
import com.james.plainpage.ui.components.PrimaryButton
import com.james.plainpage.ui.components.SearchIllustration
import com.james.plainpage.ui.components.SecondaryButton
import com.james.plainpage.ui.components.TextInputDialog
import com.james.plainpage.ui.components.pressScale
import com.james.plainpage.ui.components.rememberHaptics
import com.james.plainpage.ui.theme.LocalExtraColors
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private enum class Sort { RECENT, NAME }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen() {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val context = LocalContext.current
    val res = LocalResources.current
    val messages = LocalMessages.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val allDocs by c.repository.docs.collectAsState()
    // A document with no finished page yet (an import still running) has nothing to show.
    val docs = remember(allDocs) { allDocs.filter { it.pages.isNotEmpty() } }
    val loaded by c.repository.loaded.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(Sort.RECENT) }
    var importing by remember { mutableStateOf<ImportState?>(null) }
    var sharing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Document?>(null) }
    var deleting by remember { mutableStateOf<List<Document>?>(null) }
    var selection by rememberSaveable { mutableStateOf(setOf<String>()) }
    val selecting = selection.isNotEmpty()
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 40 } }

    // Drop ids of documents that no longer exist (deleted elsewhere).
    LaunchedEffect(docs) { selection = selection.filterTo(mutableSetOf()) { id -> docs.any { it.id == id } } }
    BackHandler(enabled = selecting) { selection = emptySet() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = ImportState(1, uris.size, null)
        scope.launch {
            val id = ScanActions.importImages(c, context.contentResolver, uris, null) { importing = it }
            importing = null
            if (id != null) nav.push(Screen.Doc(id))
        }
    }
    val importImages = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    fun sharePdfs(targets: List<Document>) {
        if (targets.isEmpty() || sharing) return
        sharing = true
        scope.launch {
            runCatching {
                val s = c.settings.state.value
                val files = targets.filter { it.pages.isNotEmpty() }.map { c.exporter.buildPdf(it, s.pageSize, s.quality) }
                if (files.isNotEmpty()) context.startActivity(c.exporter.shareIntent(files, "application/pdf"))
            }.onFailure { messages.show(res.getString(R.string.msg_export_failed), error = true) }
            sharing = false
            selection = emptySet()
        }
    }

    val shown = remember(docs, query, sort) {
        val q = query.trim()
        val filtered = if (q.isEmpty()) docs else docs.filter {
            it.title.contains(q, ignoreCase = true) || it.pages.any { p -> p.text.contains(q, ignoreCase = true) }
        }
        when (sort) {
            Sort.RECENT -> filtered
            Sort.NAME -> filtered.sortedBy { it.title.lowercase() }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AnimatedContent(selecting, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "libraryBar") { sel ->
                if (sel) CommandBar(
                    title = pluralStringResource(R.plurals.lib_selected, selection.size, selection.size),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    leading = { IconCommand(AppIcons.Close, stringResource(R.string.lib_clear_selection), { selection = emptySet() }) },
                ) {
                    IconCommand(AppIcons.Select, stringResource(R.string.lib_select_all), { selection = shown.map { it.id }.toSet() })
                    IconCommand(AppIcons.Share, stringResource(R.string.action_share_pdf), { sharePdfs(docs.filter { it.id in selection }) })
                    IconCommand(AppIcons.Delete, stringResource(R.string.action_delete), { deleting = docs.filter { it.id in selection } }, tint = MaterialTheme.colorScheme.error)
                }
                else CommandBar(
                    title = stringResource(R.string.app_name),
                    showTitle = scrolled || docs.isEmpty(),
                    elevated = scrolled,
                ) {
                    IconCommand(AppIcons.Gallery, stringResource(R.string.action_import_photos), importImages)
                    IconCommand(AppIcons.Settings, stringResource(R.string.settings_title), { nav.push(Screen.Settings) })
                }
            }
        },
        floatingActionButton = {
            // The empty state has its own Scan and Import buttons.
            AnimatedVisibility(docs.isNotEmpty() && !selecting, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                ExtendedFloatingActionButton(
                    onClick = { nav.push(Screen.Camera(null)) },
                    expanded = !scrolled,
                    icon = { Icon(AppIcons.Camera, null, Modifier.size(26.dp)) },
                    text = { Text(stringResource(R.string.action_scan), style = MaterialTheme.typography.titleMedium) },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(4.dp, 2.dp, 4.dp, 4.dp),
                    modifier = Modifier.navigationBarsPadding().heightIn(min = 64.dp)
                )
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                docs.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(stringResource(R.string.lib_empty_title), stringResource(R.string.lib_empty_body)) {
                        Column(Modifier.widthIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PrimaryButton(stringResource(R.string.lib_scan_first), { nav.push(Screen.Camera(null)) }, Modifier.fillMaxWidth().heightIn(min = 56.dp), icon = AppIcons.Camera)
                            SecondaryButton(stringResource(R.string.action_import_photos), importImages, Modifier.fillMaxWidth().heightIn(min = 56.dp), icon = AppIcons.Gallery)
                        }
                    }
                }
                else -> LazyColumn(
                    state = list,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "title") {
                        LargeTitle(
                            stringResource(R.string.app_name),
                            subtitle = stringResource(R.string.lib_subtitle),
                            modifier = Modifier.padding(start = 0.dp),
                            trailing = { BrandMark(Modifier.size(44.dp)) }
                        )
                    }
                    item(key = "search") {
                        SearchRow(query, { query = it }, sort, { sort = it; haptics.tick() })
                    }
                    item(key = "count") {
                        Text(
                            if (query.isBlank()) pluralStringResource(R.plurals.lib_doc_count, docs.size, docs.size)
                            else pluralStringResource(R.plurals.lib_found_count, shown.size, shown.size),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                    if (shown.isEmpty()) item(key = "none") {
                        EmptyState(
                            stringResource(R.string.lib_nothing_title), stringResource(R.string.lib_nothing_body, query.trim()),
                            illustration = { SearchIllustration(Modifier.size(140.dp)) }
                        )
                    }
                    items(shown, key = { it.id }) { d ->
                        val selected = d.id in selection
                        DocumentCard(
                            d, query.trim(), selected, selecting,
                            onOpen = {
                                if (selecting) selection = if (selected) selection - d.id else selection + d.id
                                else nav.push(Screen.Doc(d.id))
                            },
                            onLongPress = { haptics.longPress(); selection = if (selected) selection - d.id else selection + d.id },
                            onShare = { sharePdfs(listOf(d)) },
                            onRename = { renaming = d },
                            onDelete = { deleting = listOf(d) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
            if (sharing) BusyCard(stringResource(R.string.lib_preparing_pdfs), Modifier.align(Alignment.Center))
        }
    }
    // One full-screen loading step for imports, the same as after a camera scan.
    importing?.let { ImportProgress(it) }
    }

    renaming?.let { d ->
        TextInputDialog(stringResource(R.string.doc_rename_title), d.title, stringResource(R.string.action_rename), { t -> scope.launch { c.repository.rename(d.id, t) } }, { renaming = null })
    }
    deleting?.let { targets ->
        val pages = targets.sumOf { it.pages.size }
        ConfirmDialog(
            if (targets.size == 1) stringResource(R.string.doc_delete_title) else pluralStringResource(R.plurals.lib_delete_many_title, targets.size, targets.size),
            if (targets.size == 1) pluralStringResource(R.plurals.doc_delete_body, pages, targets[0].title, pages)
            else stringResource(R.string.lib_delete_many_body),
            stringResource(R.string.action_delete),
            {
                scope.launch { targets.forEach { c.repository.deleteDocument(it.id) } }
                selection = emptySet()
            },
            { deleting = null }, danger = true
        )
    }
}

@Composable
private fun SearchRow(query: String, onQuery: (String) -> Unit, sort: Sort, onSort: (Sort) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = query, onValueChange = onQuery,
            placeholder = { Text(stringResource(R.string.lib_search_hint), style = MaterialTheme.typography.bodyLarge) },
            leadingIcon = { Icon(AppIcons.Search, null, Modifier.size(22.dp)) },
            trailingIcon = if (query.isNotEmpty()) ({ IconCommand(AppIcons.Close, stringResource(R.string.lib_clear_search), { onQuery("") }) }) else null,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge,
            shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier.weight(1f).heightIn(min = 56.dp)
        )
        Spacer(Modifier.width(8.dp))
        var open by remember { mutableStateOf(false) }
        Box {
            PillChip(
                stringResource(if (sort == Sort.RECENT) R.string.sort_recent else R.string.sort_name),
                trailingIcon = AppIcons.ChevronDown, onClick = { open = true },
                onClickLabel = stringResource(R.string.lib_sort_label), modifier = Modifier.heightIn(min = 56.dp)
            )
            DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium) {
                Sort.entries.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(stringResource(if (s == Sort.RECENT) R.string.sort_recent else R.string.sort_name), style = MaterialTheme.typography.bodyLarge) },
                        onClick = { onSort(s); open = false },
                        trailingIcon = if (s == sort) ({ Icon(AppIcons.Check, null, Modifier.size(20.dp)) }) else null,
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentCard(
    d: Document, query: String, selected: Boolean, selecting: Boolean,
    onOpen: () -> Unit, onLongPress: () -> Unit, onShare: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val rendering by c.repository.rendering.collectAsState()
    val extra = LocalExtraColors.current
    var menu by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface, label = "cardBg")
    val selectedLabel = stringResource(R.string.lib_state_selected)
    Surface(
        shape = MaterialTheme.shapes.large, color = bg,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.fillMaxWidth().pressScale(interaction, 0.98f).clip(MaterialTheme.shapes.large)
            .combinedClickable(
                interactionSource = interaction, indication = androidx.compose.material3.ripple(),
                onClickLabel = stringResource(if (selecting) R.string.lib_toggle_select else R.string.lib_open_doc),
                onLongClickLabel = stringResource(R.string.lib_select),
                onClick = onOpen, onLongClick = onLongPress, role = Role.Button,
            )
            .semantics { this.selected = selected; if (selecting) stateDescription = if (selected) selectedLabel else "" }
    ) {
        Row(Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(64.dp)) {
                val cover = d.coverPage
                PageThumb(
                    cover?.let { c.repository.pageFile(d.id, it.id) }, cover?.rev ?: 0, cover?.id in rendering,
                    Modifier.fillMaxWidth(), stack = d.pages.size.coerceAtMost(3), maxSide = 220
                )
                androidx.compose.animation.AnimatedVisibility(selected, Modifier.align(Alignment.TopStart), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                    Box(Modifier.size(26.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(d.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(
                    pluralStringResource(R.plurals.page_count, d.pages.size, d.pages.size) + " · " + friendlyDate(context, d.updated),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val snippet = remember(d, query) { matchSnippet(d, query) }
                if (snippet != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        highlight(snippet, query, extra.highlightSoft), style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!selecting) {
                IconCommand(AppIcons.Share, stringResource(R.string.lib_share_doc, d.title), onShare, enabled = d.pages.isNotEmpty())
                Box {
                    IconCommand(AppIcons.More, stringResource(R.string.lib_more_for, d.title), { menu = true })
                    DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_rename), style = MaterialTheme.typography.bodyLarge) },
                            leadingIcon = { Icon(AppIcons.Edit, null, Modifier.size(20.dp)) },
                            onClick = { menu = false; onRename() }, modifier = Modifier.heightIn(min = 48.dp)
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.lib_select), style = MaterialTheme.typography.bodyLarge) },
                            leadingIcon = { Icon(AppIcons.Select, null, Modifier.size(20.dp)) },
                            onClick = { menu = false; onLongPress() }, modifier = Modifier.heightIn(min = 48.dp)
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge) },
                            leadingIcon = { Icon(AppIcons.Delete, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; onDelete() }, modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            } else Spacer(Modifier.width(8.dp))
        }
    }
}

@Composable
private fun BusyCard(text: String, modifier: Modifier = Modifier) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp, modifier = modifier.align(Alignment.Center).padding(32.dp)) {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                Spacer(Modifier.width(16.dp))
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** "Today, 3:41 PM", "Yesterday, 9:02 AM", "3 days ago, …", or a plain date for older documents. */
fun friendlyDate(context: Context, time: Long): String {
    val now = System.currentTimeMillis()
    val clock = android.text.format.DateFormat.getTimeFormat(context).format(Date(time))
    return if (now - time < 7 * DateUtils.DAY_IN_MILLIS) {
        val day = DateUtils.getRelativeTimeSpanString(time, now, DateUtils.DAY_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
        "$day, $clock"
    } else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(time))
}

/** The query inside [text] with a marker-pen background. */
private fun highlight(text: String, q: String, mark: androidx.compose.ui.graphics.Color): AnnotatedString = buildAnnotatedString {
    val i = text.indexOf(q, ignoreCase = true)
    if (q.isEmpty() || i < 0) { append(text); return@buildAnnotatedString }
    append(text.substring(0, i))
    withStyle(SpanStyle(background = mark)) { append(text.substring(i, i + q.length)) }
    append(text.substring(i + q.length))
}

/** A short excerpt around the first OCR match, so search results show why they matched. */
private fun matchSnippet(d: Document, q: String): String? {
    if (q.isEmpty() || d.title.contains(q, ignoreCase = true)) return null
    val text = d.pages.firstOrNull { it.text.contains(q, ignoreCase = true) }?.text ?: return null
    val i = text.indexOf(q, ignoreCase = true)
    val start = (i - 30).coerceAtLeast(0)
    return (if (start > 0) "…" else "") + text.substring(start, (i + q.length + 60).coerceAtMost(text.length)).replace('\n', ' ')
}
