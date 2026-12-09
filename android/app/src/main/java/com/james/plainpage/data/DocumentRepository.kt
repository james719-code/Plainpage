package com.james.plainpage.data

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.james.plainpage.BuildConfig
import com.james.plainpage.ocr.OcrEngine
import com.james.plainpage.scan.AutoStraightener
import com.james.plainpage.scan.FinishPass
import com.james.plainpage.scan.ImageIO
import com.james.plainpage.scan.ScanPipeline
import com.james.plainpage.scan.core.FilterType
import com.james.plainpage.scan.core.Filters
import com.james.plainpage.scan.core.Quad
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Stores every document as a folder in app-private storage:
 *   docs/<docId>/doc.json, <pageId>-orig.jpg (photo), <pageId>.jpg (finished page).
 * Rendering and OCR run in [scope] so they finish even if the user leaves the screen.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DocumentRepository(
    context: Context,
    private val scope: CoroutineScope,
    private val ocr: OcrEngine,
    private val autoStraightenEnabled: () -> Boolean = { true },
) {
    private val root = File(context.filesDir, "docs")
    private val trash = File(context.filesDir, "trash")
    /** Finished pages per filter, so switching back to a look already seen is a file copy. */
    private val renderCache = File(context.cacheDir, "renders")
    private val mutex = Mutex()
    /** Renders run one at a time, in order, so a later edit can never be overwritten by an earlier one. */
    private val renderLock = Mutex()
    /** Pages are read one at a time on a thread of their own, below the screen's priority (see BackgroundWork). */
    private val ocrDispatcher = java.util.concurrent.Executors.newSingleThreadExecutor(com.james.plainpage.BackgroundWork.threads("ocr-queue")).asCoroutineDispatcher()
    private val straightener = AutoStraightener(ocr)

    /**
     * The last page through [ScanPipeline.flatten] (decode + perspective warp + quarter turns),
     * kept in memory so a filter change, a re-render or the OCR pass skips that work.
     * Guarded by [renderLock]. One page only: it is ~20 MB at full size.
     */
    private class Flat(val pageId: String, val quad: Quad, val rotation: Int, val bitmap: Bitmap)
    private var flat: Flat? = null

    /**
     * A page finished ahead of time: while the crop screen shows the corners found in the photo,
     * the page is rendered with them in the background, so "Keep" with the corners untouched (the
     * usual case) has nothing left to do. [basis] is the page it was rendered from; any change to
     * it (corners moved, a setting changed) and the result is thrown away and the page rendered
     * as before. [stop] asks a run that is no longer wanted to quit at its next step.
     */
    private class Prepared(val page: Page, val file: File, val flat: Bitmap)
    private class Speculation(
        val pageId: String, val basis: Page, val straighten: Boolean, val stop: AtomicBoolean, val job: Deferred<Prepared?>,
    )
    private val speculation = AtomicReference<Speculation?>(null)

    private val _docs = MutableStateFlow<List<Document>>(emptyList())
    val docs: StateFlow<List<Document>> = _docs.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    /** Page ids whose finished image is being rendered right now. */
    private val _rendering = MutableStateFlow<Set<String>>(emptySet())
    val rendering: StateFlow<Set<String>> = _rendering.asStateFlow()

    /** Document id with a just-deleted page that the UI should offer to restore. Survives screen changes. */
    private val _undoPrompt = MutableStateFlow<String?>(null)
    val undoPrompt: StateFlow<String?> = _undoPrompt.asStateFlow()
    fun consumeUndoPrompt() { _undoPrompt.value = null }

    private data class Deleted(val docId: String, val page: Page, val index: Int)
    private var lastDeleted: Deleted? = null

    fun doc(id: String): Document? = _docs.value.firstOrNull { it.id == id }
    fun origFile(docId: String, pageId: String) = File(root, "$docId/$pageId-orig.jpg")
    fun pageFile(docId: String, pageId: String) = File(root, "$docId/$pageId.jpg")

    /** The page's photo, upright: originals can be kept as the camera wrote them, EXIF and all. */
    fun decodeOriginal(docId: String, pageId: String, maxSide: Int) =
        ImageIO.decodeFile(origFile(docId, pageId), maxSide, applyExif = true)

    suspend fun load() = withContext(Dispatchers.IO) {
        trash.deleteRecursively()
        root.mkdirs()
        val list = root.listFiles()?.mapNotNull { dir ->
            val f = File(dir, "doc.json")
            if (!f.exists()) return@mapNotNull null
            runCatching { DocJson.decode(f.readText()) }.onFailure { Log.w(TAG, "Bad ${f.path}", it) }.getOrNull()
        }.orEmpty()
        _docs.value = list.sortedByDescending { it.updated }
        _loaded.value = true
        // A page left on the crop screen when the app was killed has a photo but no finished image yet.
        list.forEach { d ->
            d.pages.filter { !pageFile(d.id, it.id).exists() && origFile(d.id, it.id).exists() }.forEach { p ->
                scope.launch { finishPage(d.id, p.id, null) }
            }
        }
        // Resume OCR that was interrupted (app killed mid-way).
        list.forEach { d -> d.pages.filter { it.ocrState == OcrState.PENDING && pageFile(d.id, it.id).exists() }.forEach { enqueueOcr(d.id, it.id) } }
    }

    suspend fun createDocument(title: String? = null): Document {
        val now = System.currentTimeMillis()
        val d = Document(UUID.randomUUID().toString(), title ?: defaultTitle(now), now, now, emptyList())
        mutex.withLock { write(d); _docs.update { listOf(d) + it } }
        return d
    }

    /**
     * Keeps the photo, renders the finished page and queues OCR. Returns the new page.
     * [keepOriginal] stores the photo file as it is (see [ImageIO.copyJpeg]) and returns false if
     * it can't; [photo] is then saved instead. Either way the page renders at the same time.
     */
    suspend fun addPage(docId: String, photo: Bitmap, quad: Quad?, filter: FilterType, keepOriginal: ((File) -> Boolean)? = null): Page {
        val page = Page(UUID.randomUUID().toString(), quad ?: Quad.full(), filter)
        val done = renderLock.withLock {
            coroutineScope {
                val kept = async(Dispatchers.IO) {
                    val f = origFile(docId, page.id)
                    if (keepOriginal?.invoke(f) != true) ImageIO.saveJpeg(photo, f, 92)
                }
                val done = render(docId, page, photo)
                kept.await()
                mutate(docId) { it.copy(pages = it.pages + done) }
                done
            }
        }
        enqueueOcr(docId, page.id)
        return done
    }

    /**
     * Saves the photo and adds the page without rendering it: the crop screen comes next, and
     * [finishPage] renders it once with the final corners. Shown as busy until then.
     */
    suspend fun addPageForReview(docId: String, photo: File, quad: Quad?, filter: FilterType): Page {
        val page = Page(UUID.randomUUID().toString(), quad ?: Quad.full(), filter)
        withContext(Dispatchers.IO) {
            // The camera's own JPEG becomes the original: no decode or re-encode on the way to the crop screen.
            val f = origFile(docId, page.id)
            if (!ImageIO.moveJpeg(photo, f)) {
                val b = ImageIO.decodeFile(photo, 3200, applyExif = true) ?: error("Cannot read $photo")
                ImageIO.saveJpeg(b, f, 92)
                b.recycle()
                photo.delete()
            }
        }
        _rendering.update { it + page.id }
        mutate(docId) { it.copy(pages = it.pages + page) }
        speculate(docId, page)
        return page
    }

    /** Starts rendering [page] as it stands, for [finishPage] to pick up (see [Speculation]). */
    private fun speculate(docId: String, page: Page) {
        val stop = AtomicBoolean(false)
        val job = scope.async(Dispatchers.Default) {
            runCatching { prepare(docId, page, stop) }.onFailure { Log.w(TAG, "Early render failed", it) }.getOrNull()
        }
        speculation.getAndSet(Speculation(page.id, page, needsStraighten(page), stop, job))?.let { drop(it) }
    }

    /** The work of [render] for a page nobody has kept yet; the finished image goes to a side file. */
    private suspend fun prepare(docId: String, page: Page, stop: AtomicBoolean): Prepared? {
        val src = decodeOriginal(docId, page.id, 3200) ?: return null
        if (stop.get()) { src.recycle(); return null }
        val turned = ScanPipeline.flatten(src, page.quad, page.rotation)
        src.recycle()
        if (stop.get()) { turned.recycle(); return null }
        val (p, done) = finishFlat(page, turned)
        if (done.flat !== turned) turned.recycle()
        if (stop.get()) { done.page.recycle(); done.flat.recycle(); return null }
        val file = File(renderCache, "prepared-${page.id}.jpg")
        ImageIO.saveJpeg(done.page, file, 88)
        done.page.recycle()
        return Prepared(p, file, done.flat)
    }

    /** Takes the early render for [pageId] out of the way, if there is one. */
    private fun takeSpeculation(pageId: String): Speculation? {
        val spec = speculation.get() ?: return null
        return if (spec.pageId == pageId && speculation.compareAndSet(spec, null)) spec else null
    }

    /** Throws an early render away (in the background) once it has stopped. */
    private fun drop(spec: Speculation) {
        spec.stop.set(true)
        scope.launch { spec.job.await()?.let { it.flat.recycle(); it.file.delete() } }
    }

    /**
     * Renders a page added with [addPageForReview], with the final crop ([quad], or as detected),
     * straightened in the same pass, and queues OCR.
     */
    suspend fun finishPage(docId: String, pageId: String, quad: Quad?) {
        val spec = takeSpeculation(pageId)
        renderLock.withLock {
            val old = doc(docId)?.pages?.firstOrNull { it.id == pageId }
                ?: run { spec?.let { drop(it) }; _rendering.update { it - pageId }; return }
            val target = old.copy(quad = quad ?: old.quad, rev = old.rev + 1)
            val ready = when {
                spec == null -> null
                // Rendered from exactly this page: use it (waiting for it if it is still going).
                spec.basis == target.copy(rev = spec.basis.rev) && spec.straighten == needsStraighten(target) -> spec.job.await()
                // The corners moved: stop it and let it finish first, so two full-size renders never
                // hold memory at once.
                else -> { spec.stop.set(true); spec.job.await()?.let { it.flat.recycle(); it.file.delete() }; null }
            }
            val next = if (ready != null) commit(docId, target, ready) else render(docId, target, null)
            mutate(docId) { d -> d.copy(pages = d.pages.map { if (it.id == pageId) next else it }) }
        }
        enqueueOcr(docId, pageId)
    }

    /** Stores an early render as the page's finished image, as [render] would have. Call under [renderLock]. */
    private suspend fun commit(docId: String, target: Page, ready: Prepared): Page {
        val p = ready.page.copy(rev = target.rev)
        val out = pageFile(docId, p.id)
        withContext(Dispatchers.IO) {
            if (!ready.file.renameTo(out)) { ready.file.copyTo(out, overwrite = true); ready.file.delete() }
            keepRender(p, out)
        }
        remember(p, ready.flat)
        _rendering.update { it - p.id }
        return p
    }

    /**
     * Fallback for pages that reach OCR unstraightened (saved by an older version, or with the
     * setting off). New and re-cropped pages are straightened inside [render] instead.
     * Turns sideways/upside-down pages upright and levels tilted text, once per page:
     * [Straighten] finds the line direction and skew, then the OCR recogniser decides
     * between upright and upside down. Returns the page as it now stands.
     */
    private suspend fun autoStraighten(docId: String, start: Page): Page? {
        var page = start
        repeat(3) {
            val decision = if (!autoStraightenEnabled() || page.skew != 0f || page.bend.isNotEmpty()) null else runCatching {
                val src = decodeOriginal(docId, page.id, 2000) ?: return@runCatching null
                val flat = ScanPipeline.geometry(src, page.quad, page.rotation, 0f)
                src.recycle()
                val d = straightener.decide(flat)
                flat.recycle()
                Triple((page.rotation + 90 * d.extraTurns) % 360, d.skew, d.bend)
            }.onFailure { Log.w(TAG, "Auto-straighten failed", it) }.getOrNull()

            var retry = false
            val result = renderLock.withLock {
                val current = doc(docId)?.pages?.firstOrNull { it.id == page.id } ?: return@withLock null
                // Edited meanwhile: a filter change keeps the analysis valid; a geometry change
                // (crop, rotate) means analyse again.
                if (current.quad != page.quad || current.rotation != page.rotation || current.skew != page.skew || current.bend != page.bend) {
                    if (current.straightened) return@withLock current // the user rotated by hand; they win
                    page = current
                    retry = true
                    return@withLock null
                }
                val next = if (decision == null || (decision.first == current.rotation && decision.second == current.skew && decision.third == current.bend))
                    current.copy(straightened = true)
                else current.copy(rotation = decision.first, skew = decision.second, bend = decision.third, straightened = true, rev = current.rev + 1)
                if (next.rev != current.rev) render(docId, next, null)
                mutate(docId, touch = false) { d -> d.copy(pages = d.pages.map { if (it.id == page.id) next else it }) }
                next
            }
            if (!retry) return result
        }
        return doc(docId)?.pages?.firstOrNull { it.id == page.id }
    }

    /** Changes crop, rotation or filter and re-renders. OCR re-runs only when the geometry changed. */
    suspend fun updatePage(
        docId: String, pageId: String,
        quad: Quad? = null, rotation: Int? = null, filter: FilterType? = null,
    ) = renderLock.withLock {
        val old = doc(docId)?.pages?.firstOrNull { it.id == pageId } ?: return@withLock
        val cropChanged = quad != null && quad != old.quad
        val rotated = rotation != null && rotation != old.rotation
        val geometryChanged = cropChanged || rotated
        val next = old.copy(
            quad = quad ?: old.quad,
            rotation = rotation ?: old.rotation,
            // A new crop gets a fresh auto-straighten; a manual turn is never second-guessed.
            skew = if (cropChanged) 0f else old.skew,
            // Bend knots are measured along the page's height; a new crop or a turn invalidates them.
            bend = if (geometryChanged) emptyList() else old.bend,
            straightened = if (cropChanged) false else if (rotated) true else old.straightened,
            filter = filter ?: old.filter,
            rev = old.rev + 1,
            ocrState = if (geometryChanged) OcrState.PENDING else old.ocrState,
            words = if (geometryChanged) emptyList() else old.words,
            text = if (geometryChanged) "" else old.text,
        )
        val done = render(docId, next, null)
        mutate(docId) { d -> d.copy(pages = d.pages.map { if (it.id == pageId) done else it }) }
        if (geometryChanged) enqueueOcr(docId, pageId)
    }

    /**
     * Renders [page] to its finished image and returns the page as rendered. Call under [renderLock].
     *
     * One pass does everything the user waits for: flatten, auto-straighten (for a new or
     * re-cropped page), filter. Straightening here, rather than after OCR, means the page is
     * shown once, already upright, instead of appearing and then turning a moment later.
     * Reuses the cached flat page and the per-filter results when they still match.
     */
    private suspend fun render(docId: String, page: Page, photo: Bitmap?): Page = withContext(Dispatchers.Default) {
        _rendering.update { it + page.id }
        try {
            var p = page
            val out = pageFile(docId, p.id)
            if (photo == null && !needsStraighten(p)) {
                val hit = cachedRender(p)
                if (hit.exists()) {
                    withContext(Dispatchers.IO) { hit.copyTo(out, overwrite = true) }
                    return@withContext p
                }
            }
            var turned = flat?.takeIf { it.pageId == p.id && it.quad == p.quad && it.rotation == p.rotation }?.bitmap
            if (turned == null) {
                val src = photo ?: decodeOriginal(docId, p.id, 3200) ?: return@withContext p
                turned = ScanPipeline.flatten(src, p.quad, p.rotation)
                if (photo == null) src.recycle()
            }
            val (finished, done) = finishFlat(p, turned)
            p = finished
            if (done.flat !== turned && turned !== flat?.bitmap) turned.recycle()
            remember(p, done.flat)
            ImageIO.saveJpeg(done.page, out, 88)
            done.page.recycle()
            withContext(Dispatchers.IO) { keepRender(p, out) }
            p
        } finally {
            _rendering.update { it - page.id }
        }
    }

    /**
     * Filter and straighten decision side by side (see [FinishPass]) on a flattened page.
     * Returns the page as it will be stored (turned and levelled as decided) and the pass result.
     */
    private suspend fun finishFlat(page: Page, turned: Bitmap): Pair<Page, FinishPass.Result> {
        val straighten = needsStraighten(page)
        val done = FinishPass.run(turned, page.filter, page.skew, page.bend, if (straighten) straightener else null)
        if (!straighten) return page to done
        val d = done.decision
        val p = if (d == null) page.copy(straightened = true)
        else page.copy(rotation = (page.rotation + 90 * d.extraTurns) % 360, skew = d.skew, bend = d.bend, straightened = true)
        return p to done
    }

    private fun needsStraighten(p: Page) = !p.straightened && autoStraightenEnabled() && p.skew == 0f && p.bend.isEmpty()

    /** Makes [bitmap] the cached flat page, freeing the previous one. */
    private fun remember(p: Page, bitmap: Bitmap) {
        val old = flat
        if (old?.bitmap === bitmap && old.pageId == p.id && old.quad == p.quad && old.rotation == p.rotation) return
        flat = Flat(p.id, p.quad, p.rotation, bitmap)
        if (old != null && old.bitmap !== bitmap) old.bitmap.recycle()
    }

    private fun forget(pageId: String) {
        if (flat?.pageId == pageId) { flat?.bitmap?.recycle(); flat = null }
        File(renderCache, pageId).deleteRecursively()
    }

    /**
     * Cache key: a crop, turn, deskew or bend change makes every cached filter stale, and so
     * does an app update or a change to how the filters look, so pages never keep an old look.
     */
    private fun geometryKey(p: Page) =
        "%08x".format(listOf(p.quad, p.rotation, p.skew, p.bend, BuildConfig.VERSION_CODE, Filters.LOOK_VERSION).hashCode())

    private fun cachedRender(p: Page) = File(renderCache, "${p.id}/${geometryKey(p)}-${p.filter.name}.jpg")

    /** Keeps a copy of the finished page for its filter; drops copies made for older geometry. */
    private fun keepRender(p: Page, finished: File) {
        val key = geometryKey(p)
        val dir = File(renderCache, p.id).apply { mkdirs() }
        dir.listFiles()?.filterNot { it.name.startsWith(key) }?.forEach { it.delete() }
        runCatching { finished.copyTo(cachedRender(p), overwrite = true) }
    }

    /**
     * A gentle render of the page for OCR, from the cached flat page when it matches;
     * falls back to the finished image if the photo is gone.
     */
    private suspend fun ocrImage(docId: String, page: Page): Bitmap? {
        val cached = renderLock.withLock {
            flat?.takeIf { it.pageId == page.id && it.quad == page.quad && it.rotation == page.rotation }
                ?.bitmap?.copy(Bitmap.Config.ARGB_8888, false)
        }
        if (cached != null) return ScanPipeline.ocrFromFlat(cached, page.skew, page.bend).also { if (it !== cached) cached.recycle() }
        val src = decodeOriginal(docId, page.id, ScanPipeline.MAX_PAGE_SIDE)
            ?: return ImageIO.decodeFile(pageFile(docId, page.id), ScanPipeline.MAX_PAGE_SIDE)
        return ScanPipeline.ocrImage(src, page.quad, page.rotation, page.skew, page.bend).also { src.recycle() }
    }

    /**
     * Screens that need the CPU while they are open (the camera with its live outline and preview,
     * the crop screen with the early render running) hold OCR back; queued pages are read as soon
     * as the last hold is released. A phone trace showed background OCR taking about two cores from
     * the camera preview after every Keep, which made the screen stutter.
     */
    private val ocrHolds = MutableStateFlow(0)

    /** Holds OCR back until the returned function is called (calling it again does nothing). */
    fun holdOcr(): () -> Unit {
        ocrHolds.update { it + 1 }
        val released = AtomicBoolean(false)
        return { if (released.compareAndSet(false, true)) ocrHolds.update { it - 1 } }
    }

    private fun enqueueOcr(docId: String, pageId: String) {
        scope.launch(ocrDispatcher) {
            ocrHolds.first { it == 0 }
            var page = doc(docId)?.pages?.firstOrNull { it.id == pageId } ?: return@launch
            if (page.ocrState != OcrState.PENDING) return@launch
            if (!page.straightened) page = autoStraighten(docId, page) ?: return@launch
            val rev = page.rev
            val result = runCatching {
                val bmp = ocrImage(docId, page) ?: return@launch
                ocr.recognize(bmp).also { bmp.recycle() }
            }.onFailure { Log.w(TAG, "OCR failed", it) }.getOrNull()
            mutate(docId, touch = false) { d ->
                d.copy(pages = d.pages.map { p ->
                    if (p.id != pageId || p.rev != rev) p
                    else if (result == null) p.copy(ocrState = OcrState.UNAVAILABLE)
                    else p.copy(ocrState = OcrState.DONE, text = result.text, words = result.words)
                })
            }
        }
    }

    suspend fun movePage(docId: String, pageId: String, delta: Int) = mutate(docId) { d ->
        val i = d.pages.indexOfFirst { it.id == pageId }
        val j = i + delta
        if (i < 0 || j !in d.pages.indices) d
        else d.copy(pages = d.pages.toMutableList().apply { add(j, removeAt(i)) })
    }

    /** Deletes a page but keeps it recoverable with [undoDelete] until the next delete. */
    suspend fun deletePage(docId: String, pageId: String) {
        val d = doc(docId) ?: return
        val index = d.pages.indexOfFirst { it.id == pageId }
        if (index < 0) return
        withContext(Dispatchers.IO) {
            lastDeleted?.let { prev -> File(trash, prev.page.id).deleteRecursively() }
            val bin = File(trash, pageId).apply { mkdirs() }
            origFile(docId, pageId).renameTo(File(bin, "orig.jpg"))
            pageFile(docId, pageId).renameTo(File(bin, "page.jpg"))
        }
        renderLock.withLock { forget(pageId) }
        lastDeleted = Deleted(docId, d.pages[index], index)
        mutate(docId) { it.copy(pages = it.pages.filterNot { p -> p.id == pageId }) }
        _undoPrompt.value = docId
    }

    suspend fun undoDelete(): Boolean {
        val del = lastDeleted ?: return false
        if (doc(del.docId) == null) return false
        withContext(Dispatchers.IO) {
            val bin = File(trash, del.page.id)
            File(bin, "orig.jpg").renameTo(origFile(del.docId, del.page.id))
            File(bin, "page.jpg").renameTo(pageFile(del.docId, del.page.id))
            bin.deleteRecursively()
        }
        lastDeleted = null
        mutate(del.docId) { d ->
            d.copy(pages = d.pages.toMutableList().apply { add(del.index.coerceIn(0, size), del.page) })
        }
        return true
    }

    /** Removes a page for good (used by "Retake"). */
    suspend fun discardPage(docId: String, pageId: String) {
        takeSpeculation(pageId)?.let { drop(it) }
        _rendering.update { it - pageId }
        renderLock.withLock { forget(pageId) }
        mutate(docId) { it.copy(pages = it.pages.filterNot { p -> p.id == pageId }) }
        withContext(Dispatchers.IO) { origFile(docId, pageId).delete(); pageFile(docId, pageId).delete() }
    }

    suspend fun rename(docId: String, title: String) {
        val t = title.trim()
        if (t.isNotEmpty()) mutate(docId) { it.copy(title = t) }
    }

    suspend fun deleteDocument(docId: String) {
        doc(docId)?.pages?.forEach { p -> takeSpeculation(p.id)?.let { drop(it) } }
        doc(docId)?.pages?.let { pages -> renderLock.withLock { pages.forEach { forget(it.id) } } }
        mutex.withLock { _docs.update { list -> list.filterNot { it.id == docId } } }
        withContext(Dispatchers.IO) { File(root, docId).deleteRecursively() }
    }

    /** Deletes documents that ended up with no pages (e.g. a scan that was cancelled). */
    suspend fun pruneEmpty(docId: String) {
        if (doc(docId)?.pages?.isEmpty() == true) deleteDocument(docId)
    }

    private suspend fun mutate(docId: String, touch: Boolean = true, block: (Document) -> Document) {
        mutex.withLock {
            val cur = _docs.value.firstOrNull { it.id == docId } ?: return
            var next = block(cur)
            if (next == cur) return
            if (touch) next = next.copy(updated = System.currentTimeMillis())
            write(next)
            _docs.update { list -> list.map { if (it.id == docId) next else it }.sortedByDescending { it.updated } }
        }
    }

    private suspend fun write(d: Document) = withContext(Dispatchers.IO) {
        val dir = File(root, d.id).apply { mkdirs() }
        val tmp = File(dir, "doc.json.tmp")
        tmp.writeText(DocJson.encode(d))
        val dest = File(dir, "doc.json")
        if (!tmp.renameTo(dest)) { dest.delete(); tmp.renameTo(dest) }
    }

    private fun defaultTitle(now: Long) =
        "Scan " + SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.getDefault()).format(Date(now))

    companion object { private const val TAG = "DocumentRepository" }
}
