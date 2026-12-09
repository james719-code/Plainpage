package com.james.plainpage.data

import com.james.plainpage.ocr.core.Box
import com.james.plainpage.ocr.core.OcrWord
import com.james.plainpage.scan.core.FilterType
import com.james.plainpage.scan.core.Quad
import org.json.JSONArray
import org.json.JSONObject

enum class OcrState { PENDING, DONE, UNAVAILABLE }

data class Page(
    val id: String,
    /** Page corners, normalised to 0..1 of the original photo. */
    val quad: Quad,
    val filter: FilterType,
    /** Clockwise rotation in degrees: 0, 90, 180 or 270. */
    val rotation: Int = 0,
    /** Small deskew after [rotation], degrees clockwise. Set by auto-straighten. */
    val skew: Float = 0f,
    /** Line-angle knots for a curled sheet, applied after [skew] (see Bend). Set by auto-straighten. */
    val bend: List<Float> = emptyList(),
    /** Auto-straighten has looked at this page (it runs once, and never undoes a manual turn). */
    val straightened: Boolean = false,
    /** Bumped whenever the finished image is re-rendered, so caches reload it. */
    val rev: Int = 0,
    val ocrState: OcrState = OcrState.PENDING,
    val text: String = "",
    val words: List<OcrWord> = emptyList(),
)

data class Document(
    val id: String,
    val title: String,
    val created: Long,
    val updated: Long,
    val pages: List<Page>,
) {
    val coverPage: Page? get() = pages.firstOrNull()
    val fullText: String get() = pages.joinToString("\n\n") { it.text }.trim()
}

/** doc.json (de)serialisation with Android's built-in org.json, so no extra library is needed. */
object DocJson {
    fun encode(d: Document): String = JSONObject().apply {
        put("v", 1)
        put("id", d.id); put("title", d.title); put("created", d.created); put("updated", d.updated)
        put("pages", JSONArray().apply { d.pages.forEach { put(encodePage(it)) } })
    }.toString()

    private fun encodePage(p: Page) = JSONObject().apply {
        put("id", p.id)
        put("quad", JSONArray().apply { p.quad.toList().forEach { put(it.toDouble()) } })
        put("filter", p.filter.name); put("rotation", p.rotation); put("rev", p.rev)
        put("skew", p.skew.toDouble()); put("straightened", p.straightened)
        if (p.bend.isNotEmpty()) put("bend", JSONArray().apply { p.bend.forEach { put(it.toDouble()) } })
        put("ocr", p.ocrState.name); put("text", p.text)
        put("words", JSONArray().apply {
            p.words.forEach { w ->
                put(JSONObject().apply {
                    put("t", w.text); put("c", w.confidence.toDouble())
                    put("b", JSONArray().apply { listOf(w.box.l, w.box.t, w.box.r, w.box.b).forEach { put(it.toDouble()) } })
                })
            }
        })
    }

    fun decode(s: String): Document {
        val o = JSONObject(s)
        val pages = o.getJSONArray("pages")
        return Document(
            id = o.getString("id"),
            title = o.optString("title", "Scan"),
            created = o.optLong("created"),
            updated = o.optLong("updated"),
            pages = List(pages.length()) { decodePage(pages.getJSONObject(it)) },
        )
    }

    private fun decodePage(o: JSONObject): Page {
        val q = o.getJSONArray("quad")
        val words = o.optJSONArray("words") ?: JSONArray()
        return Page(
            id = o.getString("id"),
            quad = Quad.fromList(List(q.length()) { q.getDouble(it).toFloat() }) ?: Quad.full(),
            filter = FilterType.parse(o.optString("filter")),
            rotation = o.optInt("rotation"),
            skew = o.optDouble("skew", 0.0).toFloat(),
            bend = o.optJSONArray("bend")?.let { a -> List(a.length()) { a.getDouble(it).toFloat() } } ?: emptyList(),
            // Pages saved before auto-straighten existed are left exactly as the user had them.
            straightened = o.optBoolean("straightened", true),
            rev = o.optInt("rev"),
            ocrState = runCatching { OcrState.valueOf(o.optString("ocr")) }.getOrDefault(OcrState.PENDING),
            text = o.optString("text"),
            words = List(words.length()) { i ->
                val w = words.getJSONObject(i); val b = w.getJSONArray("b")
                OcrWord(
                    w.getString("t"),
                    Box(b.getDouble(0).toFloat(), b.getDouble(1).toFloat(), b.getDouble(2).toFloat(), b.getDouble(3).toFloat()),
                    w.optDouble("c", 1.0).toFloat()
                )
            },
        )
    }
}
