package pl.accessos

import java.text.Normalizer

/** ARTEMIS Explorer / ScreenIndex adapted to the local accessibility tree.
 * Only exact, visible labels with known parents can anchor a scroll. Bounds
 * check the hierarchy, never infer it. No OCR, fuzzy matches or persisted index.
 * See assets/licenses/ARTEMIS061-NOTICE.txt. */
internal class ScreenIndex105 private constructor(
    val view: View60, val tabs: List<Item60>, private val strip: List<Item60>, val heading: String?,
    private val fixed: List<Item60>, private val rows: List<Row>, val down: Move60?,
    val vertical106: Item60? = null
) {
    val selected = tabs.indexOf(Navigation61.selected(view))
    // At the viewport edge Android can retain the complete caption of a
    // clipped row. Prefer a full-height row of the incoming list.
    val example get() = (if (vertical106 == null) rows.firstOrNull()
        else rows.maxByOrNull { it.content.box.bottom })?.title

    fun sameSections(after: ScreenIndex105) = strip == after.strip &&
        tabs.map { it.text to it.box } == after.tabs.map { it.text to it.box }

    // Children may receive different Android IDs as the list recycles. Retain
    // their hierarchy and all visible captions relative to the row instead.
    private data class Part(val role: String, val state: String, val text: String,
                            val box: Box60, val children: List<Part>)
    private data class Row(val title: String, val top: Int, val content: Part) {
        val key = labelKey(title)
    }

    fun shiftedTo(after: ScreenIndex105): Boolean {
        if (down == null || fixed != after.fixed || after.rows.isEmpty()) return false
        val start = rows.indexOfFirst { it.key == after.rows.first().key }
        if (start < 1) return false
        val overlap = rows.drop(start)
        if (overlap.size < 2 || overlap.size >= after.rows.size ||
            after.rows.drop(overlap.size).any { fresh -> rows.any { it.key == fresh.key } }) return false
        val distance = overlap.first().top - after.rows.first().top
        return distance > 0 && overlap.indices.all { i ->
            overlap[i].content == after.rows[i].content && overlap[i].top - after.rows[i].top == distance
        }
    }

    // At a full-page jump there may be no common captions. A bound Android
    // scroll event must be accompanied by a newly available reverse action,
    // replacement rows and the same surrounding controls and list geometry.
    // The device evidence collector can check just the geometry. Discovery
    // always supplies the position from the event bound to this motion.
    fun pageDown106(after: ScreenIndex105, position: Int? = null): Boolean {
        val old = vertical106 ?: return false
        val fresh = after.vertical106 ?: return false
        if (down == null || fixed != after.fixed || "up" in old.ops || "up" !in fresh.ops) return false
        val shared = rows.filter { a -> after.rows.any { b -> a.key == b.key } }
        val lost = rows.size - shared.size
        val gained = after.rows.size - shared.size
        if (lost < 1 || gained < 1) return false
        val box = old.box
        // A short displacement cannot be reclassified as a full-page jump
        // just because some of the rows that should still be visible changed.
        val minimum = maxOf(rows[lost-1].bottom - box.top,box.bottom - after.rows[shared.size].top)
        if (position != null && position < minimum) return false
        if (lost == 1 || gained == 1) {
            // A short final scroll can replace only one row. The first
            // anchor's bottom is internal even when its top gets clipped.
            if (shared.size < 2) return false
            val distance = rows[lost].bottom - after.rows.first().bottom
            if (distance < minimum || position != null && position != distance) return false
            return shared.indices.all { i ->
                val a = rows[lost+i]
                val b = after.rows[i]
                a.content.text == b.content.text && a.content.box.left == b.content.box.left &&
                    a.content.box.right == b.content.box.right && b.top == maxOf(box.top,a.top-distance) &&
                    a.bottom == minOf(box.bottom,b.bottom+distance)
            }
        }
        return shared.indices.all { i ->
            val a = rows[rows.size - shared.size + i]
            val b = after.rows[i]
            a.key == b.key && a.content.text == b.content.text && a.top > b.top
        }
    }

    private val Row.bottom get() = top + content.box.bottom

    // Keep only the public row contents, geometry and masked outline until
    // one reverse motion. Neither old node handles nor the editor are needed.
    fun topCheck106(): ((ScreenIndex105) -> Boolean)? {
        if (vertical106 == null || down == null || "up" in vertical106.ops) return null
        val originalRows = rows
        val outline = fixed
        return { fresh -> fresh.vertical106 != null && fresh.down != null &&
            fresh.fixed == outline && fresh.rows == originalRows }
    }

    val up106 get() = vertical106?.takeIf { "up" in it.ops }?.let { Move60("up",it.id) }

    companion object {
        // A collision is a veto only. Positive evidence still needs the full
        // original labels, structure and geometry of the observed nodes.
        private val whitespace = Regex("""[\s\p{Z}]+""")
        fun labelKey(text: String) = Normalizer.normalize(text,Normalizer.Form.NFKC)
            .trim().lowercase().replace(whitespace," ")

        private val layouts = setOf("LinearLayout","FrameLayout","RelativeLayout")

        /** Unmerged accessibility rows with click actions remain data. This
         * index never produces a click or an editable target, even for DEV. */
        fun rows106(grant: Grant61, view: View60): ScreenIndex105? {
            if (!PublicLearning94.extendedTabs(grant) || view.pkg != grant.pkg || view.revision < 0 ||
                view.items.distinctBy { it.id }.size != view.items.size ||
                view.items.any { it.pager105 || it.slider != null || it.externalTab || it.verifiedTab ||
                    it.verifiedWrite || !it.id.matches(Regex("n[0-9]{2,3}")) }) return null
            val list = view.items.singleOrNull { it.role == "ScrollView" } ?: return null
            if (list.text.isNotEmpty() || list.state.isNotEmpty() || list.ops.isEmpty() ||
                list.ops.distinct().size != list.ops.size || list.ops.any { it != "up" && it != "down" }) return null
            val fields = view.items.filter { it.editable }
            if (fields.size > 1 || fields.any {
                    it.role != "EditText" || it.state != "editable" || it.editorText != null ||
                        !HandsPolicy60.clear(it.box,it.box,listOf(list.box))
                } || view.items.any { !it.editable && (it.searchField || it.emptyEditor ||
                    it.editorHint != null || it.editorText != null) }) return null
            if (!Mask62.allowed(view) || Disclosure62.restricted(view) != fields) return null
            val visible = Disclosure62.exposed(view)
            if (list !in visible || visible.size + fields.size != view.items.size) return null
            val children = visible.filter { it.state == "parent=" + list.id }.sortedBy { it.box.top }
            if (children.size !in 3..32 || children.zipWithNext().any { (a,b) -> a.box.bottom > b.box.top })
                return null
            val rows = children.map { item ->
                if (item.role != "View" || item.ops != listOf("click") ||
                    !HandsPolicy60.clear(item.box,list.box,emptyList())) return null
                val title = PublicLearning94.title106(item.text) ?: return null
                val box = item.box
                Row(title,box.top,Part(item.role,"",item.text,
                    box.copy(top = 0,bottom = box.bottom-box.top),emptyList()))
            }
            if (rows.distinctBy { it.key }.size != rows.size) return null
            val fixed = visible.filter { it !in children && it != list }
            for (item in fixed) {
                if (!HandsPolicy60.clear(item.box,item.box,listOf(list.box)) ||
                    item.state !in setOf("","heading") ||
                    item.text.isNotEmpty() && PublicLearning94.title106(item.text) == null) return null
                when (item.role) {
                    "TextView" -> if (item.ops.isNotEmpty()) return null
                    "View" -> if (item.ops.isNotEmpty() && item.ops != listOf("click")) return null
                    "Button","ImageButton" -> if (item.ops != listOf("click")) return null
                    else -> return null
                }
            }
            val down = Move60("down",list.id).takeIf {
                "up" !in list.ops && Guard60.classify(list,"down",grant,view) == Decision60.AUTO
            }
            // The one masked, unfocused editor is not part of the list. Keep
            // only its location in the consistency check, never its caption.
            // Hands60 assigns IDs in traversal order. An extra visible row
            // renumbers a later sibling, even if its role and box are fixed.
            val outline = fields.map { Item60("","",it.role,it.state,it.box,emptyList()) }
            return ScreenIndex105(view,emptyList(),emptyList(),null,
                fixed + outline + list.copy(ops = emptyList()),rows,down,list)
        }

        /** Paths82 has already checked the complete view, IDs, parent chains,
         * depth, and grant. Do not mix multiple scroll containers. */
        fun read(view: View60, parents: Map<String,String>, motions: Set<Move60>): ScreenIndex105? {
            val tabs = view.items.filter { it.role == "Tab" }
            if (tabs.map { parents[it.id] }.distinct().size > 1) return null
            val nodes = view.items.associateBy { it.id }
            fun ancestors(item: Item60) = generateSequence(parents[item.id]) { parents[it] }.map(nodes::getValue)
            val strip = tabs.firstOrNull()?.let { ancestors(it).toList() }.orEmpty()
            if (strip.any { it.role !in layouts && it.role !in setOf("TabLayout","TabWidget") }) return null
            val heading = view.items.singleOrNull { item ->
                if (item.role != "TextView" || item.text.isBlank() || "heading" !in item.state.split(' '))
                    return@singleOrNull false
                val path = ancestors(item).toList()
                path.all { it.role in layouts && HandsPolicy60.clear(item.box,it.box,emptyList()) } &&
                    HandsPolicy60.clear(item.box,item.box,view.items.filter { it != item && it !in path }.map { it.box })
            }?.text
            val lists = view.items.filter { it.role == "ListView" || it.role == "RecyclerView" || it.role == "ScrollView" }
            if (lists.isEmpty()) return if (tabs.isEmpty() && heading == null) null else
                ScreenIndex105(view,tabs,strip,heading,emptyList(),emptyList(),null)
            val list = lists.singleOrNull() ?: return null
            if (list.text.isNotEmpty() || list.state.split(' ').any { it.isNotBlank() && !it.startsWith("parent=") })
                return null
            val children = view.items.groupBy { parents[it.id] }
            val inside = mutableSetOf<String>()
            fun ordered(item: Item60) = children[item.id].orEmpty()
                .sortedWith(compareBy({ it.box.top },{ it.box.left }))

            var container = list
            val wrappers = mutableListOf<Item60>()
            while (true) {
                val next = children[container.id]?.singleOrNull() ?: break
                if (next.role !in layouts) break
                if (next.text.isNotEmpty() ||
                    !HandsPolicy60.clear(next.box,container.box,emptyList())) return null
                inside += next.id
                wrappers += next
                container = next
            }
            val groups = ordered(container)
            if (groups.size !in 1..32 || groups.zipWithNext().any { (a,b) -> a.box.bottom > b.box.top }) return null
            val rows = groups.map { root ->
                val labels = mutableListOf<Item60>()
                fun part(item: Item60, parent: Item60): Part? {
                    if (!HandsPolicy60.clear(item.box,parent.box,emptyList()) || item.ops.isNotEmpty()) return null
                    inside += item.id
                    val members = ordered(item)
                    if (item.role == "TextView") {
                        if (members.isNotEmpty() || item.text.isBlank() ||
                            !HandsPolicy60.clear(item.box,root.box,labels.map { it.box })) return null
                        labels += item
                    } else if (item.role !in layouts || members.isEmpty() || item.text.isNotEmpty()) return null
                    val box = item.box
                    return Part(item.role,item.state.substringAfter(' ',""),item.text,
                        box.copy(top = box.top-root.box.top,bottom = box.bottom-root.box.top),
                        members.map { part(it,item) ?: return null })
                }
                val content = part(root,container) ?: return null
                // A category can precede the title on every row. Use Android's
                // explicit heading when unique and retain the other labels in the proof.
                val title = labels.singleOrNull { "heading" in it.state.split(' ') } ?: labels.firstOrNull()
                Row(title?.text ?: return null,root.box.top,content)
            }
            if (rows.distinctBy { it.key }.size != rows.size) return null
            val outer = ancestors(list).map { it.id }.toSet()
            val fixed = view.items.filter { it.id !in inside && it != list }
            for (item in fixed) {
                if (item.id in outer) {
                    if (item.role !in layouts || !HandsPolicy60.clear(list.box,item.box,emptyList())) return null
                } else if (!HandsPolicy60.clear(item.box,item.box,listOf(list.box))) return null
            }
            val down = Move60("down",list.id).takeIf { rows.size >= 3 && it in motions }
            return ScreenIndex105(view,tabs,strip,heading,fixed + list.copy(ops = emptyList()) + wrappers,rows,down)
        }
    }
}
