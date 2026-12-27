package pl.accessos

import java.text.Normalizer

/** Local literal lookup on one already observed document viewport.
 * Pass the final offered subset for this observation, including any wire omissions.
 * null rejects the lookup. An empty list says nothing about off-screen text.
 * IDs expire with this view. The caller still checks live access, DONE and readback.
 */
internal object WebFind176 {
    private val spaces = Regex("""[\p{Z}\n]+""")
    private fun comparable(text: String) =
        Normalizer.normalize(text, Normalizer.Form.NFC).lowercase().replace(spaces, " ").trim()

    // A quote originating in the model must match a single whole label
    // both in text and on screen. A substring cannot certify a statement.
    fun corroborate(g:Grant61, view:View60, available:View60, query:String, area:Box60):Item60? {
        val id=matches(g,view,available,query)?.singleOrNull() ?: return null
        return view.items.singleOrNull { it.id==id && comparable(it.text)==comparable(query) &&
            (HandsPolicy60.clear(area,it.box,emptyList()) || HandsPolicy60.clear(it.box,area,emptyList())) }
    }

    fun matches(g: Grant61, view: View60, available: View60, query: String): List<String>? {
        if (query.length !in 1..300 || query.none(Char::isLetterOrDigit) ||
            query.any { it.isISOControl() || it.category == CharCategory.FORMAT } ||
            !LocalFrame106.publicText(query, document = true)) return null
        if (available.copy(items = view.items) != view || available.items.size > view.items.size) return null
        val host = view.items.singleOrNull { it.role == "WebView" } ?: return null
        if (!WebScroll175.target(view, host)) return null
        val page = BrowsePage106.read(g, view, hybrid149 = true) ?: return null

        // Filtering may remove nodes or actions, never change their source.
        val original = view.items.associateBy { it.id }
        val offered = mutableSetOf<String>()
        for (item in available.items) {
            val source = original[item.id] ?: return null
            if (!offered.add(item.id) || item.copy(ops = source.ops) != source ||
                source.ops.filter { it in item.ops } != item.ops) return null
        }

        val phrase = comparable(query)
        val branch = mutableSetOf(host.id)
        val hits = mutableListOf<String>()
        for (item in view.items) {
            val parent = item.state.substringBefore(' ').removePrefix("parent=")
            if (parent !in branch) continue
            branch.add(item.id)
            if (item.id !in offered || item.role !in setOf("TextView", "View") ||
                item.ops.isNotEmpty() || !comparable(item.text).contains(phrase)) continue
            // Same static citation proof as Browse106.done. Keep every distinct
            // candidate so repeated paragraphs never silently select the first.
            if (page.readable(item.id) && ScreenReading60.capture(view, item.id) != null)
                hits.add(item.id)
        }
        return hits
    }
}
