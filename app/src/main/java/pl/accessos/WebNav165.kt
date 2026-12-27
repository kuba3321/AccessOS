package pl.accessos

/** Local evidence only. A web label, role or rectangle cannot grant a click.
 * Hands60 must first attest the Android collection and each of its cells. */
internal object WebNav165 {
    private val id = Regex("n[0-9]{2,3}")
    private val containers = setOf("View", "LinearLayout", "FrameLayout", "RelativeLayout", "TabLayout", "TabWidget")
    private val passive = containers + setOf("TextView", "ImageView")
    private val Item60.parent get() = state.substringBefore(' ').takeIf { it.startsWith("parent=") }?.removePrefix("parent=")

    private data class Menu(val ancestors: List<Item60>, val tabs: List<Item60>, val content: Sequence<String>)

    private fun plainHost(i: Item60, state: String) =
        i == Item60(i.id, i.text, "WebView", state, i.box, i.ops) &&
            i.ops.distinct().size == i.ops.size && i.ops.all { it == "up" || it == "down" }

    // At most one scaled layout pixel plus a device pixel at the trailing
    // edge of a shared viewport. Never translate a document or trim a cell.
    fun documentBounds(shell: Box60, doc: Box60, dpi: Int): Box60? {
        if (HandsPolicy60.clear(doc,shell,emptyList())) return doc
        if (dpi !in 1..800) return null
        val limit = (dpi + 159) / 160 + 1
        fun edge(a:Int, b:Int, start:Int, end:Int) = end <= b ||
            start == a && end.toLong() - b <= limit && (end.toLong() - b) * 100 <= b.toLong() - a
        if (!edge(shell.left,shell.right,doc.left,doc.right) ||
            !edge(shell.top,shell.bottom,doc.top,doc.bottom)) return null
        val visible = doc.copy(right = minOf(shell.right,doc.right),bottom = minOf(shell.bottom,doc.bottom))
        return visible.takeIf { HandsPolicy60.clear(it,shell,emptyList()) }
    }

    // Hands60 supplies the ID only for Android's isFocused flag, never an
    // application description. Window focus is verified separately on both reads.
    fun normalizeHost(items: MutableList<Item60>, focusedId: String?, documentId: String? = null, dpi: Int = 0) {
        if (items.none { it.webTab165 != null } || items.any { it.editable }) return
        if (documentId != null) {
            val hosts = items.filter { it.role.endsWith("WebView", true) }
            if (hosts.size != 2) return
            val (shell, document) = hosts
            val parent = "parent=${shell.id}"
            val state = if (focusedId == document.id) "$parent focused" else parent
            val visible = documentBounds(shell.box,document.box,dpi) ?: return
            if (document.id != documentId || shell.text.isNotEmpty() ||
                shell.ops.isNotEmpty() || !plainHost(shell, if (focusedId == shell.id) "focused" else "") ||
                !plainHost(document, state) || items.singleOrNull { it.parent == shell.id } != document ||
                items.indexOf(document) != items.indexOf(shell) + 1) return
            // A short document may leave space inside its native container.
            // Never ignore another view overlapping that space with the shell removed.
            if (items.any { it != shell && it != document && !HandsPolicy60.clear(it.box,visible,emptyList()) &&
                    !HandsPolicy60.clear(it.box,it.box,listOf(shell.box)) }) return
            items[items.indexOf(document)] = document.copy(state = "",box = visible)
            items.remove(shell)
            return
        }
        if (focusedId == null) return
        val host = items.singleOrNull { it.role.endsWith("WebView", true) } ?: return
        if (host.id == focusedId && plainHost(host, "focused"))
            items[items.indexOf(host)] = host.copy(state = "")
    }

    // Chromium rounds the two edges of a shared CSS boundary independently.
    // Only the ID-based tab action can use this evidence. Keep every original
    // rectangle for containment, foreign overlaps and fresh-view comparison.
    fun orderedRow(cells: List<Item60>, tabWidget: Boolean): Boolean {
        if (cells.size !in 2..12 || cells.maxOf { it.box.top } >= cells.minOf { it.box.bottom }) return false
        fun adjacent(a: Box60, b: Box60): Boolean {
            if (a.right <= b.left) return true
            val overlap = a.right.toLong() - b.left
            val width = a.right.toLong() - a.left
            return tabWidget && overlap in 1L..2L && overlap * 100 < width &&
                width == b.right.toLong() - b.left && a.top == b.top && a.bottom == b.bottom
        }
        val pairs = cells.zipWithNext()
        return pairs.all { (a,b) -> adjacent(a.box,b.box) } ||
            pairs.all { (a,b) -> adjacent(b.box,a.box) }
    }

    private fun menu(v: View60): Menu? {
        if (!v.localOcrVeto || v.omitted161.isNotEmpty() || !Window162.valid(v) ||
            !ImageGate104.public149(v, hybrid149 = true)) return null
        val host = v.items.singleOrNull { it.role.endsWith("WebView", true) } ?: return null
        if (!plainHost(host, "")) return null
        val tabs = v.items.filter { it.webTab165 != null }.sortedBy { it.webTab165?.index }
        if (tabs.size !in 2..12 || tabs.count { it.webTab165?.selected == true } != 1 ||
            tabs.distinctBy { ScreenIndex105.labelKey(it.text) }.size != tabs.size) return null
        val group = tabs.first().webTab165?.group ?: return null
        val parent = tabs.first().parent ?: return null
        if (group !in 1..512) return null
        for ((index, tab) in tabs.withIndex()) {
            val selected = tab.webTab165?.selected ?: return null
            val state = if (selected) "parent=$parent selected" else "parent=$parent"
            val ops = if (selected) emptyList() else listOf("click")
            if (tab != Item60(tab.id, tab.text, "Tab", state, tab.box, ops,
                    webTab165 = WebTab165(group, index, tabs.size, selected)) ||
                tab.text.length !in 1..48 || BrowsePage106.destination(tab.text) != tab.text) return null
        }

        // public149 establishes unique IDs and a depth-first traversal. Require
        // containment at every parent edge, including any visible tab bar.
        val seen = mutableMapOf<String, Item60>()
        val web = mutableSetOf(host.id)
        val parents = v.items.mapNotNullTo(mutableSetOf()) { it.parent }
        for (item in v.items) {
            if (!id.matches(item.id) || Explore83.riskyTitle(item.text)) return null
            val ancestor = item.parent?.let { seen[it] ?: return null }
            seen[item.id] = item
            if (item == host) continue
            if (ancestor != null) {
                if (ancestor.webTab165 != null || !HandsPolicy60.clear(item.box, ancestor.box, emptyList())) return null
                if (ancestor.id in web) web.add(item.id)
            }
            if (item.id !in web && !HandsPolicy60.clear(item.box, item.box, listOf(host.box))) return null
            if (item.webTab165 != null) continue
            val prefix = if (ancestor == null) "" else "parent=${ancestor.id}"
            if (item.role !in passive ||
                item.state != prefix && item.state != "$prefix heading".trimStart() ||
                item != Item60(item.id, item.text, item.role, item.state, item.box, emptyList())) return null
        }
        if (parent !in web) return null
        fun ancestors(item: Item60) = generateSequence(item) { node -> node.parent?.let { seen[it] } }.drop(1).toList()
        val chain = ancestors(tabs.first())
        if (chain.lastOrNull() != host || chain.any { it != host &&
            (it.role !in containers || it.state != "parent=${it.parent}") }) return null
        if (!orderedRow(tabs, seen[parent]?.role == "TabWidget")) return null
        fun adjacentTabs(a: Item60, b: Item60): Boolean =
            a.webTab165 != null && b.webTab165 != null && kotlin.math.abs(a.webTab165.index - b.webTab165.index) == 1
        fun isolated(item: Item60, path: List<Item60>) = HandsPolicy60.clear(item.box, host.box,
            v.items.filter { it != item && it !in path && !adjacentTabs(item,it) }.map { it.box })
        if (tabs.any { !isolated(it, chain) }) return null

        // Never count a recycled cell, the menu's own labels or a detached
        // heading as independent evidence of a change in web content.
        val labels = (tabs + chain).mapTo(mutableSetOf()) { ScreenIndex105.labelKey(it.text) }
        val content = v.items.asSequence().filter {
            it.id in web && it.id !in parents && (it.role == "View" || it.role == "TextView") &&
                it.text.length >= 2 && it.text.any(Char::isLetter) && '\n' !in it.text &&
                Ground60.safeLabel(it.text) && !ScreenReading60.timeSensitive(it) &&
                ScreenIndex105.labelKey(it.text) !in labels
        }.filter { item ->
            val path = ancestors(item)
            path.none { it != host && it in chain } && isolated(item, path)
        }.map { ScreenIndex105.labelKey(it.text) }
        return Menu(chain, tabs, content)
    }

    fun target(v: View60, i: Item60): Boolean {
        if (i.webTab165?.selected != false || !Guard60.distinct(v, i) ||
            Guard60.classify(i, "click", view = v) == Decision60.DENY) return false
        val menu = menu(v) ?: return false
        return i in menu.tabs && menu.content.any()
    }

    fun switched(before: View60, m: Move60, after: View60): Boolean {
        if (m != Move60("click", m.id) || after.revision <= before.revision ||
            !Guard60.sameObservationWindow(before, after)) return false
        val old = menu(before) ?: return false
        val fresh = menu(after) ?: return false
        // A taller panel can enable scrolling on the same host. Both menus
        // allow only vertical scroll actions there. Keep all other evidence exact.
        if (old.ancestors.dropLast(1) != fresh.ancestors.dropLast(1) ||
            old.ancestors.last().copy(ops = fresh.ancestors.last().ops) != fresh.ancestors.last() ||
            old.tabs.size != fresh.tabs.size ||
            old.tabs.none { it.id == m.id && it.webTab165?.selected == false }) return false
        for ((a, b) in old.tabs.zip(fresh.tabs)) {
            val selected = a.id == m.id
            if (b.webTab165?.selected != selected ||
                a.copy(state = b.state, ops = b.ops, webTab165 = a.webTab165?.copy(selected = selected)) != b) return false
        }
        fun labels(v: View60) = v.items.flatMap { it.text.lines() + it.text }
            .mapTo(mutableSetOf()) { ScreenIndex105.labelKey(it) }
        val prior = labels(before)
        val current = labels(after)
        return fresh.content.any { it !in prior } && old.content.any { it !in current }
    }
}
