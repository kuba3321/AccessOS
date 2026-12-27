package pl.accessos

/** Local evidence for a terminal, nonvisual read. Node IDs belong to one observation. */
internal class ScreenReading60 private constructor(
    private val source: View60,
    private val cited: List<Citation>,
    private val selectedTab: List<Item60>?,
    private val tabSummary: Boolean,
    private val compositeIndex: Int?,
    private val expectedText: String
) {
    private data class Citation(val path: List<Item60>, val neighborhood: List<List<Item60>>)

    // A previous page is evidence only of what its clock or meter showed then.
    val timeSensitive get()=cited.any { timeSensitive(it.path.first()) }

    internal enum class Rejection { WINDOW, DISCLOSURE, SELECTED_TAB, CITATION, NEIGHBORHOOD, TEXT }

    fun read(fresh: View60?, rejected: (Rejection) -> Unit = {}): String? {
        fun reject(reason: Rejection): String? {
            rejected(reason)
            return null
        }
        if (fresh == null || fresh.revision < source.revision || fresh.dialog ||
            source.copy(items = fresh.items, revision = fresh.revision) != fresh) return reject(Rejection.WINDOW)
        if (!Guard60.safe(fresh)) return reject(Rejection.DISCLOSURE)
        val index = ReadIndex(fresh)
        if (!index.unique || index.hasAmbiguousTab ||
            (index.selected != null) != (selectedTab != null) || index.selected?.let(index::path) != selectedTab)
            return reject(Rejection.SELECTED_TAB)
        val matches = cited.map { citation ->
            val item = index.match(citation.path) ?: return reject(Rejection.CITATION)
            if (index.citation(item) != citation) return reject(Rejection.NEIGHBORHOOD)
            item
        }
        val text = if (compositeIndex != null) {
            val display=Navigation61.display104(fresh,matches[compositeIndex])
            if (display?.cited != matches) return reject(Rejection.NEIGHBORHOOD)
            display.text
        } else if (Navigation61.requiresGroup104(fresh,matches.first())) return reject(Rejection.NEIGHBORHOOD)
        else if (tabSummary) Navigation61.describe(fresh.copy(items = matches))
            else singleReading(matches.single())
        if (text != expectedText) return reject(Rejection.TEXT)
        // Localize a verified system tab heading for Polish speech only. Never
        // rewrite an observation, an action target, numeric evidence or free text.
        if (compositeIndex != null) {
            val tab = matches.first()
            val heading = speechTitles[tab.text.lowercase()]
            if (heading != null && tab.verifiedTab && tab == index.selected &&
                text.startsWith(tab.text + ". ")) return heading + text.removePrefix(tab.text)
        }
        return text
    }

    companion object {
        private fun singleReading(item:Item60)=LabelSpeech105.measuredStatus(item) ?: Guard60.spoken(item)

        fun timeSensitive(item:Item60)=item.role=="TextClock" || item.role=="Chronometer" ||
            item.display104==Display104.TIME || Guard60.explicitClock106(item.text) ||
            item.slider!=null || LabelSpeech105.measuredStatus(item)!=null

        private val speechTitles = mapOf(
            "alarm" to "Budzik", "alarms" to "Budziki", "clock" to "Zegar",
            "world clock" to "Zegar światowy", "timer" to "Minutnik",
            "timers" to "Minutniki", "stopwatch" to "Stoper"
        )
        fun capture(view: View60, id: String): ScreenReading60? {
            if (view.dialog || !Guard60.safe(view)) return null
            val index = ReadIndex(view)
            if (!index.unique || index.hasAmbiguousTab) return null
            val target = index.exposed.singleOrNull { it.id == id } ?: return null
            val summary = target == index.selected
            val display = Navigation61.display104(view,target)
            if(display==null && Navigation61.requiresGroup104(view,target))return null
            val description = display ?: if (summary) Navigation61.description(view) ?: return null else null
            val sources = description?.cited ?: listOf(target)
            val expectedText = description?.text ?: singleReading(target)
            val quantity = description==null && target.ops.isEmpty() && expectedText==target.text &&
                PublicNumbers149.kind(expectedText)==PublicNumbers149.Kind.QUANTITY &&
                !Mask62.forbiddenObservation(target.text,target.state,target.role)
            if (expectedText.isBlank() || !quantity && Guard60.privateText(expectedText)) return null
            val cites = sources.map { item ->
                val citation = index.citation(item) ?: return null
                if (index.match(citation.path) != item) return null
                citation
            }
            val tab = index.selected?.let { index.path(it) ?: return null }
            return ScreenReading60(view.copy(items = emptyList()), cites, tab, summary, display?.cited?.indexOf(target), expectedText)
        }
    }

    private class ReadIndex(private val view: View60) {
        private val nodes = view.items.associateBy { it.id }
        private val paths = mutableMapOf<String, List<Item60>>()
        val unique = nodes.size == view.items.size
        val exposed = Disclosure62.exposed(view)
        val selected = Navigation61.selected(view)
        val hasAmbiguousTab = view.items.count {
            (it.verifiedTab || it.externalTab) && it.role == "Tab" && "selected" in it.state.split(' ')
        } > 1

        fun match(expected: List<Item60>) = exposed.singleOrNull { item ->
            item.detached() == expected.first() && path(item) == expected
        }

        fun citation(item: Item60): Citation? {
            if (item.linkedLabel138 != null && !ControlLabel138.valid(view,item)) return null
            if (!item.id.startsWith("n") || item.role == "ocr" || item.editable ||
                item.box.left >= item.box.right || item.box.top >= item.box.bottom || !consistentRange(item)) return null
            val path = path(item) ?: return null
            // A new overlapping node may cover or change the meaning of this result.
            val neighborhood = view.items.filter { it.box.overlaps(item.box) }.map {
                path(it) ?: return null
            }
            return Citation(path, neighborhood)
        }

        // The text used for speech must describe the actual RangeInfo on
        // this node. A second copy of a forged or stale state is not proof.
        private fun consistentRange(item:Item60):Boolean {
            val fields=item.state.split(' ').filter { "current=" in it || "range=" in it || "step=" in it }
            val range=item.slider ?: return fields.isEmpty()
            return range.valid && "checked=" !in item.state && fields==range.description().split(' ')
        }

        fun path(item: Item60): List<Item60>? = paths[item.id] ?: parentPath(item)?.also { paths[item.id] = it }

        private fun parentPath(item: Item60): List<Item60>? {
            val result = mutableListOf<Item60>()
            val visited = mutableSetOf<String>()
            var current = item
            while (visited.add(current.id)) {
                result += current.detached()
                val parent = current.state.substringBefore(' ').takeIf { it.startsWith("parent=") }
                    ?: return result
                current = nodes[parent.removePrefix("parent=")] ?: return null
            }
            return null
        }

        private fun Item60.detached() = copy(id = "", parent104 = null, state = if (state.startsWith("parent="))
            state.substringAfter(' ', "") else state)

        private fun Box60.overlaps(other: Box60) =
            left < other.right && other.left < right && top < other.bottom && other.top < bottom
    }
}
