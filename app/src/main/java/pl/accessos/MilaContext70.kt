package pl.accessos

/** One session on the main looper. No tool values, screen snapshots, permissions or executable frames. */
internal class MilaContext70(private val online: Boolean, private val expanded: Boolean=true) {
    private class Turn(val number: Long, val pair: MilaExchange, val terms: Set<String>, val sources: List<Long>) {
        val asksForReply = pair.answer.trimEnd().endsWith('?')
    }

    private val turns = mutableListOf<Turn>()
    // Positions only. A reference cannot keep an evicted turn or a measurement alive.
    private val readings = mutableMapOf<String, Long>()
    val history get() = turns.takeLast(WIRE_LIMIT).map { it.pair }

    fun clear() {
        turns.clear()
        readings.clear()
    }

    fun shareable(text: String) = !controls.containsMatchIn(text) && !Guard60.privateText(text)

    fun played(number: Long, pair: MilaExchange?, steps: List<String>) {
        // Resolve first/last against the snapshot BEFORE any now step in the same plan.
        // A missing or withheld turn has no entry to follow, even if a fresh local reading succeeded.
        val sources = steps.mapNotNull { readings[it] }.toMutableList()
        for (step in steps) if (step.startsWith("now.")) {
            val field = step.substringAfter('.')
            readings.putIfAbsent("first.$field", number)
            readings["last.$field"] = number
        }
        if (pair == null) return
        if (online && (!shareable(pair.user) || !shareable(pair.answer) ||
                steps.isEmpty() && pair.answer.any { it in "[]<>{}" })) return
        // Keep a clarification with its direct reply. Never bridge a private, dropped or cancelled turn.
        val previous = turns.lastOrNull()
        if (previous != null && previous.asksForReply && previous.number + 1 == number) sources += previous.number
        val text = if (steps.isEmpty()) pair.user + " " + pair.answer else pair.user
        val capacity = if (online && expanded) SESSION_LIMIT else WIRE_LIMIT
        if (turns.size == capacity) turns.removeAt(0)
        turns += Turn(number, pair, if (online) terms(text) else emptySet(), sources)
    }

    fun select(text: String, interrupted: MilaExchange?): List<MilaExchange> {
        if (!online || text.isBlank() || text.length > 500 || !shareable(text)) return emptyList()
        val limit = if (interrupted == null) WIRE_LIMIT else WIRE_LIMIT - 1
        val selected = turns.takeLast(RECENT).toMutableSet()
        fun include(turn: Turn?) {
            if (turn != null && selected.size < limit) selected += turn
        }

        // Repeated terms common to most turns are poor retrieval cues. No command vocabulary.
        val cues = terms(text).filter { word -> turns.count { word in it.terms } * 2 <= turns.size }
        val ranked = turns.dropLast(RECENT).reversed().map { turn ->
            turn to cues.count { it in turn.terms }
        }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
        val match = ranked.firstOrNull()
        include(match)
        if (match != null && match.asksForReply) include(turns.find { it.number == match.number + 1 })
        val sources = selected.flatMap { it.sources }.toSet()
        turns.reversed().filter { it.number in sources }.forEach(::include)
        ranked.drop(1).forEach(::include)

        val chronological = turns.filter { it in selected }.map { it.pair }
        return if (interrupted == null) chronological else chronological + interrupted
    }

    companion object {
        private const val SESSION_LIMIT = 16
        private const val WIRE_LIMIT = 6
        private const val RECENT = 3
        private val controls = Regex("""[\p{Cc}\p{Cf}\p{Cs}]""")
        private val word = Regex("""[\p{L}\p{N}]+""")
        private fun terms(text: String) = word.findAll(text.lowercase()).map { it.value }
            .filter { it.length >= 4 || it.all(Char::isDigit) }.map { it.take(5) }.toSet()
    }
}
