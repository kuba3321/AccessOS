package pl.accessos

/** One milestone. The path is the observed branch, never an Android back stack.
 * Keys are local step numbers. An edge carries no permission or completion status. */
internal class Route63 {
    private val edges = mutableListOf<Passage63>()
    private val path = mutableListOf<Int>()
    private val open = mutableMapOf<Int, Set<Way63>>()
    private val firstSeen = mutableMapOf<Int, Int>()

    fun arrive(page: Int, step: Int, via: Way63?) {
        val here = firstSeen.getOrPut(page) { step }
        val from = path.lastOrNull()
        if (via != null && from != null) {
            edges += Passage63(from, via, here)
            open[from] = open[from].orEmpty() - via
        }
        val known = path.indexOf(here)
        when {
            // A wait, a pause or an unexpected return cannot establish a new link.
            (via == null && from != here) || (via?.motion == Motion63.BACK && known < 0) -> path.clear()
            known >= 0 -> path.subList(known, path.size).clear()
        }
        path += here
    }

    fun hint(live: Map<Way63, String>, canGoBack: Boolean, learning: Learning63): String? {
        val here = path.lastOrNull() ?: return null
        val tried = edges.filter { it.from == here }.map { it.via }.toSet()
        val choices = live.keys - tried
        open[here] = choices
        if (edges.isEmpty()) return null
        val branch = if (canGoBack) path.dropLast(1).lastOrNull { !open[it].isNullOrEmpty() } else null
        val alternative = if (choices.isEmpty()) "" else {
            val ranked = runCatching { learning.rank(Options63(here, edges.toList(), choices.toList())) }
                .getOrDefault(emptyList())
            // An unknown, stale or fabricated slot cannot create a new suggestion.
            val order = ranked.filterTo(linkedSetOf()) { it in choices } + choices
            order.take(3).joinToString(", ") { live.getValue(it) }
        }
        if (alternative.isEmpty() && branch == null) return null
        return buildString {
            append("Jeśli brak wyniku, rozważ ")
            if (alternative.isNotEmpty()) append(alternative)
            if (branch != null) {
                if (alternative.isNotEmpty()) append(" lub ")
                append("back. Inna droga była na ekranie z kroku $branch")
            }
            append(". Sprawdź nowy widok.")
        }
    }
}
