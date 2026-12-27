package pl.accessos

/** One consented DEV visit. Each move needs a fresh source and destination.
 * The top of a standalone list can additionally verify one return.
 * The controller still checks its live offer, STOP and grant before dispatch. */
internal class Discovery105(
    private val grant: Grant61, private val limit: Int,
    private val verifiedTabs: (View60) -> List<Move60>?
) {
    private class Page(val screen: ScreenIndex105, val clicks: List<Move60>)
    private class Pending(val source: Page, val move: Move60)
    private var pending: Pending? = null
    private var scroll: Scroll106? = null
    private class Return(val y: Int, val atTop: (ScreenIndex105) -> Boolean)
    private var restore: Return? = null
    val pendingScroll106 get() = scroll != null
    private var confirmed: Page? = null
    private val visited = linkedSetOf<Int>()
    private val lists = linkedSetOf<Int>()
    private val scrolled = mutableSetOf<Int>()
    private var steps = 0
    private var ended = false
    private var report: String? = null
    private var failure = "Nie potwierdziłam bezpiecznego widoku. Sprawdź bieżący ekran."

    private fun read(view: View60): Page? {
        if (ended || limit <= 0) return null
        val screen = Paths82.index105(grant,view) ?: return null
        val clicks = if (screen.tabs.isEmpty()) emptyList() else verifiedTabs(view) ?: return null
        return Page(screen,clicks)
    }

    private fun candidates(page: Page): List<Move60> {
        val screen = page.screen
        if (restore != null) return listOfNotNull(screen.up106)
        val origin = visited.firstOrNull() ?: screen.selected
        if (screen.selected == origin && pending?.move?.op == "click") return emptyList()
        val scroll = screen.down?.takeIf {
            pending?.move?.op != "down" && screen.selected !in scrolled &&
                (screen.tabs.isEmpty() || screen.selected != origin)
        }
        return page.clicks + listOfNotNull(scroll)
    }

    fun options(view: View60): List<Move60> {
        if (scroll != null) return emptyList()
        confirmed?.let { return if (it.screen.view == view) candidates(it) else emptyList() }
        pending?.let { return if (it.source.screen.view == view) listOf(it.move) else emptyList() }
        return read(view)?.let(::candidates).orEmpty()
    }

    fun accepted106(before: View60, move: Move60, at: Long) {
        val sent = pending ?: return
        val screen = sent.source.screen
        val list = screen.vertical106 ?: return
        val expected = if (restore == null) screen.down else screen.up106
        if (scroll != null || before != screen.view || sent.move != move || expected != move)
            return stop()
        scroll = Scroll106(before,list.box,at,restore?.y)
    }

    fun scroll106(sample: Scroll106.Sample?) { scroll?.observe(sample) }

    fun confirmed(before: View60, after: View60, move: Move60): Boolean {
        fun reject(): Boolean { stop(); return false }
        val sent = pending ?: return reject()
        if (confirmed != null || sent.move != move || sent.source.screen.view != before ||
            after.revision <= before.revision || !Guard60.sameObservationWindow(before,after)) return reject()
        val page = read(after) ?: return reject()
        val old = sent.source.screen
        val fresh = page.screen
        if (!old.sameSections(fresh)) return reject()
        if (old.vertical106 != null) {
            val y = scroll?.position(after) ?: return reject()
            val origin = restore
            if (origin == null) {
                if (move != old.down || !old.pageDown106(fresh,y)) return reject()
                restore = Return(y,old.topCheck106() ?: return reject())
            } else {
                if (move != old.up106 || y != 0 || !origin.atTop(fresh)) return reject()
                restore = null
            }
            scroll = null
            confirmed = page
            return true
        }
        if (Transit82.verdict(before,move,after) != true) return reject()
        when (move.op) {
            "click" -> if (move !in sent.source.clicks ||
                old.tabs.indexOfFirst { it.id == move.id } != fresh.selected) return reject()
            "down" -> if (move != old.down || old.selected != fresh.selected || !old.shiftedTo(fresh)) return reject()
            else -> return reject()
        }
        confirmed = page
        return true
    }

    fun next(view: View60, live: List<Move60>, known: Set<String>, remainingMs: Long): Move60? {
        if (ended) return null
        val sent = pending
        val page = if (sent == null) read(view) else confirmed?.takeIf { it.screen.view == view }
        if (page == null) { stop(); return null }
        pending = null
        confirmed = null
        val screen = page.screen
        val current = screen.selected
        if (sent != null) {
            steps++
            if (sent.move.op == "down") scrolled += current
        }
        val origin = visited.firstOrNull() ?: current
        val returned = sent?.move?.op == "up" || sent?.move?.op == "click" && current == origin
        visited += current
        if (screen.example != null) lists += current
        val timeLimit = remainingMs < if (steps == 0) 45_000L else 25_000L
        if (timeLimit && steps == 0) {
            failure = "Za mało czasu na poznanie aplikacji. Nie wykonałam ruchu."
            stop()
            return null
        }
        if (!returned && !timeLimit && steps < limit) {
            // Reserve a final live action for returning. Never force a reverse
            // edge refused by Runtime60 or revive a slot from an older offer.
            val offered = candidates(page).filter { it in live }
            val next = when {
                restore != null -> screen.up106?.takeIf { it in offered }
                current != origin && (steps + 1 == limit || remainingMs < 35_000) -> null
                else -> screen.down?.takeIf { it in offered } ?: screen.tabs.indices
                    .filter { it !in visited }.map { Move60("click",screen.tabs[it].id) }
                    .filter { it in offered }.minByOrNull { it.id in known }
            }
            val move = next ?: screen.tabs.getOrNull(origin)?.let { Move60("click",it.id) }?.takeIf { it in offered }
            if (move != null) {
                pending = Pending(page,move)
                return move
            }
        }
        report = describe(screen,returned,timeLimit)
        restore = null
        ended = true
        return null
    }

    private fun describe(screen: ScreenIndex105, returned: Boolean, timeLimit: Boolean) = buildString {
        fun names(slots: Set<Int>) = slots.take(4).joinToString(", ") { screen.tabs[it].text }
        if (!returned || screen.tabs.isNotEmpty() && visited.size != screen.tabs.size) append("Wynik częściowy. ")
        if (timeLimit) append("Kończy się czas wizyty. ")
        if (screen.tabs.isNotEmpty()) {
            when {
                visited.size > 4 -> append("Sprawdziłam ${visited.size} z ${screen.tabs.size} kart, w tym ")
                visited.size == 1 -> append("Sprawdziłam kartę ")
                else -> append("Sprawdziłam karty ")
            }
            append(names(visited)).append(". ")
            if (lists.isNotEmpty()) {
                append(if (lists.size == 1) "Listę widziałam na karcie " else "Widoki z listą to ")
                append(names(lists)).append(if (lists.size > 4) " i inne. " else ". ")
            }
            append(if (returned) "Wróciłam do karty " else "Aktywna karta to ")
            append(screen.tabs[screen.selected].text).append(". ")
        }
        if (screen.vertical106 != null && returned) {
            append("Przewinęłam listę w dół. Wróciłam na początek listy. ")
        } else if (scrolled.isNotEmpty()) {
            if (scrolled.size == 1) append("Potwierdziłam jedno przewinięcie listy. ")
            else append("Liczba potwierdzonych przewinięć to ").append(scrolled.size).append(". ")
            if (screen.tabs.isEmpty()) append("Lista została w nowym położeniu. ")
        }
        screen.example?.let { append("Na liście widzę między innymi „$it”.") }
            ?: screen.heading?.let { append("Teraz widzę nagłówek „$it”.") }
    }.trimEnd()

    fun verified() = report != null
    fun summary() = report ?: failure
    fun stop() {
        ended = true
        scroll = null
        restore = null
        report = null
        pending = null
        confirmed = null
        visited.clear()
        lists.clear()
        scrolled.clear()
    }
}
