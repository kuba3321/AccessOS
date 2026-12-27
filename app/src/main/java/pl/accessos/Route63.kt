package pl.accessos

/** One milestone. The path is the observed branch, never an Android back stack.
 * Keys are local step numbers. An edge carries no permission or completion status. */
internal class Route63 {
    private val edges = mutableListOf<Passage63>()
    private val path = mutableListOf<Int>()
    private val open = mutableMapOf<Int, Set<Way63>>()
    private val firstSeen = mutableMapOf<Int, Int>()
    private val native = Regex("""(?:click|up|down|left|right) n[0-9]{2,3}""")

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
        val attempts = edges.filter { it.from == here }
        val tried = attempts.map { it.via }.toSet()
        val tokens = live.filter { (way, token) ->
            native.matches(token) && token.substringBefore(' ') == way.motion.name.lowercase()
        }
        val choices = tokens.keys - tried
        open[here] = choices
        if (edges.isEmpty()) return null
        val branch = if (canGoBack) path.dropLast(1).lastOrNull { !open[it].isNullOrEmpty() } else null
        val order = if (choices.isEmpty() || learning === Learning63.local) choices else {
            val ranked = runCatching { learning.rank(Options63(here, edges.toList(), choices.toList())) }
                .getOrDefault(emptyList())
            // An unknown, stale or fabricated slot cannot create a new suggestion.
            ranked.filterTo(linkedSetOf()) { it in choices } + choices
        }
        if (order.isEmpty() && branch == null) return null
        // Only report observed transitions. A changed tree does not prove
        // that the action succeeded, nor does an unchanged one prove failure.
        return buildList {
            if (attempts.isNotEmpty()) {
                val same = attempts.count { it.from == it.to }
                add("Po ruchach stąd zmiana drzewa ×${attempts.size-same}, bez zmiany ×$same.")
            }
            if (order.isNotEmpty()) add("Dostępne m.in. "+order.take(3).joinToString(", ") { tokens.getValue(it) }+".")
            if (branch != null) add("Dostępny back. Inna droga była w kroku $branch.")
        }.joinToString(" ")
    }
}
