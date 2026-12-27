package pl.accessos

import java.text.Normalizer

/** One explicit, local exploration. The caller owns STOP, fresh observations,
 * grant revalidation, dispatch and disposal. No title or id leaves this session. */
internal class Explore83(
    private val grant: Grant61, private val networkApproved: Boolean = false, private val listOnly: Boolean = false,
    private val extended:Boolean=false, steps:Int=0, discover105:Boolean=false
) {
    private class Strip(val window: Int, val tabs: List<Item60>, val selected: Item60) {
        val titles = tabs.map { it.text }
        val moves = tabs.filter { it != selected }.map { Move60("click", it.id) }
    }

    private class Pending(val move: Move60, val title: String, val before: View60)

    private var window: Int? = null
    private var titles = emptyList<String>()
    private val visited = linkedSetOf<String>()
    private var pending: Pending? = null
    private var ended = false
    private var listStart: View60? = null
    private var verifiedView: View60? = null
    private var listComplete = false
    private val limit=when {
        discover105 && (!extended || networkApproved) -> 0
        !extended -> 4
        listOnly || steps<11 || !PublicLearning94.extendedTabs(grant) -> 0
        else -> minOf(steps-1,11)
    }
    private val discovery = if (discover105) Discovery105(grant,limit) { validatedStrip(it)?.moves } else null
    private var timeLimit=false
    private fun allowed() = limit>0 && (!grant.network || networkApproved && PublicLearning94.allows(grant, true, listOnly))

    // Both kinds of tab must be a complete strip. A role supplied by the app
    // alone does not count. Never substitute a different action for a tab.
    private fun strip(view: View60): Strip? {
        if (!allowed() || grant.network && Paths82.structure(grant, view, networkApproved) == null) return null
        if (extended && (!PublicLearning94.safe(grant,view) || Paths82.structure(grant,view)==null))return null
        return validatedStrip(view)
    }

    // Discovery105 calls this only after the same structural checks in Paths82.index105.
    private fun validatedStrip(view: View60): Strip? {
        val system = grant.pkg in Apps60.packages.values
        if (!grant.allows("click") || (!system && !grant.autoTabs) ||
            view.pkg != grant.pkg || view.dialog || !Mask62.allowed(view) ||
            Disclosure62.restricted(view).isNotEmpty() ||
            view.items.any { it.role.endsWith("WebView") || it.editorText != null || it.editorHint != null } ||
            view.items.distinctBy { it.id }.size != view.items.size) return null

        val tabs = view.items.filter { it.role == "Tab" || it.verifiedTab || it.externalTab }
        if (tabs.size !in 2..16 || tabs.distinctBy {
                Normalizer.normalize(it.text, Normalizer.Form.NFKC).trim().lowercase()
            }.size != tabs.size) return null
        val selected = Navigation61.selected(view) ?: return null
        for (tab in tabs) {
            if (tab.role != "Tab" || tab.verifiedTab != system || tab.externalTab == system ||
                tab.slider != null || !node.matches(tab.id) || !title.matches(tab.text) ||
                !Ground60.safeLabel(tab.text) || riskyTitle(tab.text)) return null
            val flags = tab.state.split(' ').filter { it.isNotBlank() && !it.startsWith("parent=") }
            if (tab == selected) {
                if (flags != listOf("selected")) return null
            } else if (flags.isNotEmpty() || tab.ops != listOf("click") ||
                !Guard60.distinct(view, tab) || Guard60.classify(tab, "click", grant, view) != Decision60.AUTO) return null
        }
        // PublicAccess62.canSwitch checks external geometry inside Guard60.
        if (system) {
            val boxes = tabs.map { it.box }
            val row = boxes.sortedBy { it.left }.zipWithNext().all { (a, b) ->
                a.right <= b.left && a.top == b.top && a.bottom == b.bottom
            }
            if (!row && !boxes.sortedBy { it.top }.zipWithNext().all { (a, b) ->
                    a.bottom <= b.top && a.left == b.left && a.right == b.right
                }) return null
        }
        return Strip(view.window, tabs, selected)
    }

    fun options(view: View60): List<Move60> {
        discovery?.let { return it.options(view) }
        if (ended || !allowed()) return emptyList()
        if (!listOnly) return strip(view)?.moves.orEmpty()
        if (listStart != null && listStart != view) return emptyList()
        return listOfNotNull(PublicLearning94.scroll(grant, view))
    }

    private fun matches(bar: Strip) = bar.window == window && bar.titles == titles

    fun accepted106(before: View60, move: Move60, at: Long) {
        discovery?.accepted106(before,move,at)
    }
    fun scroll106(event: android.view.accessibility.AccessibilityEvent, revision: Long) {
        if (discovery?.pendingScroll106 != true) return
        scroll106(runCatching { Scroll106.sample(event,revision) }.getOrNull())
    }
    fun scroll106(sample: Scroll106.Sample?) { discovery?.scroll106(sample) }

    // A changed tree or an accepted dispatch is insufficient evidence.
    fun confirmed(before: View60, after: View60, move: Move60): Boolean {
        discovery?.let { return it.confirmed(before,after,move) }
        verifiedView = null
        if (ended || !allowed() || after.revision <= before.revision) return false
        if (listOnly) {
            if (before != listStart || !PublicLearning94.scrolled(grant, before, after, move)) return false
            verifiedView = after
            return true
        }
        val expected = pending ?: return false
        if (move != expected.move || before != expected.before) return false
        val old = strip(before) ?: return false
        val fresh = strip(after) ?: return false
        if ((grant.network || extended) && (before.width != after.width || before.height != after.height ||
                old.tabs.map { it.box } != fresh.tabs.map { it.box })) return false
        val confirmed = matches(old) && matches(fresh) && old.selected.text == visited.last() &&
            move in old.moves && old.tabs.single { it.id == move.id }.text == expected.title &&
            fresh.selected.text == expected.title
        if (confirmed) verifiedView = after
        return confirmed
    }

    /** Call once per observation. History is a tie breaker within the live offer. */
    fun next(view: View60, live: List<Move60>, known: Set<String> = emptySet(),remainingMs:Long=0): Move60? {
        discovery?.let { return it.next(view,live,known,remainingMs) }
        if (ended) return null
        if (listOnly) {
            if (listStart != null) {
                listComplete = verifiedView == view
                return finish(uncertain = !listComplete)
            }
            val move = options(view).singleOrNull()?.takeIf { it in live } ?: return finish(uncertain = true)
            listStart = view
            return move
        }
        val bar = strip(view) ?: return finish(uncertain = true)
        val expected = pending
        if (expected == null) {
            window = bar.window
            titles = bar.titles
        } else if (!matches(bar) || view.revision <= expected.before.revision || bar.selected.text != expected.title ||
            verifiedView != view) {
            return finish(uncertain = true)
        }
        verifiedView = null
        visited += bar.selected.text
        if (visited.size > limit) return finish()
        val target = bar.tabs.filter { it.text !in visited && Move60("click", it.id) in live }
            .minByOrNull { it.id in known } ?: return finish()
        // Keep time for the follow-up observation and a local spoken report.
        if(extended && remainingMs < if(visited.size==1)45_000L else 25_000L) {
            timeLimit=true
            return finish(uncertain=visited.size==1)
        }
        val move = Move60("click", target.id)
        pending = Pending(move, target.text, view)
        return move
    }

    private fun finish(uncertain: Boolean = false): Move60? {
        ended = true
        verifiedView = null
        listStart = null
        pending = null
        if (uncertain) {
            visited.clear()
            titles = emptyList()
        }
        return null
    }

    fun verified()=discovery?.verified() ?: (ended && pending==null && (listComplete || visited.isNotEmpty()))

    fun stop(){
        discovery?.let { return it.stop() }
        listComplete=false
        timeLimit=false
        finish(uncertain=true)
    }

    fun summary(): String {
        discovery?.let { return it.summary() }
        if(timeLimit && visited.isEmpty())return "Za mało czasu na dłuższą wizytę. Nie zmieniałam karty."
        if (listOnly) return if (listComplete)
            "Potwierdziłam jedno przewinięcie listy w dół. Lista pozostała w nowym położeniu."
        else "Nie mogę potwierdzić przewinięcia listy. Sprawdź bieżący ekran."
        if (visited.isEmpty() || pending != null)
            return "Nie mogę bezpiecznie potwierdzić kart. Sprawdź bieżący ekran."
        if (grant.network) return "Liczba rozpoznanych kart wynosi ${titles.size}. " +
            "Liczba potwierdzonych przejść wynosi ${visited.size - 1}."
        return buildString {
            if(timeLimit)append("Zakończyłam wcześniej z powodu limitu czasu. ")
            append("Rozpoznane karty to ")
            append(titles.take(5).joinToString(", "))
            if (titles.size > 5) append(" i inne")
            append(". Liczba potwierdzonych przejść wynosi ${visited.size - 1}. ")
            append("Aktywna karta to ${visited.last()}.")
        }
    }

    companion object {
        private val mutation=Regex("""(?iu)\b(zapisz|zapiszmy|wykonaj|dodaj|utwórz|zmień|aktywuj|uruchom|wyłącz|włącz|wznów|start|save|submit|create|add|apply|enable|disable|update|edit|erase|cancel|install)\b""")
        fun riskyTitle(text:String)=Visual61.risky(text) || mutation.containsMatchIn(
            Normalizer.normalize(text,Normalizer.Form.NFKC))
        private val node = Regex("n[0-9]{2,3}")
        private val title = Regex("""[\p{L}][\p{L}\p{M} -]{0,31}""")
    }
}
