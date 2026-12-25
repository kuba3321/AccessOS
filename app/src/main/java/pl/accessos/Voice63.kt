package pl.accessos

/** One local prompt. Only the main thread may check consent or deliver a turn. */
internal class Voice63(
    prompt: String,
    private val gate: Voice61Gate,
    private val allowed: () -> Boolean,
    private val deliver: (Voice61Turn) -> Unit
) {
    private fun permitted() = runCatching(allowed).getOrDefault(false)
    // Never start collecting evidence retrospectively if consent changes mid-clip.
    val evidence = if (permitted()) Evidence(prompt) else null

    fun offer(words: String): Boolean {
        if (evidence?.accepts(words) != true || !permitted()) return false
        val turn = gate.propose(words) ?: return false
        deliver(turn)
        return true
    }

    /** Written only by the local decoder, read after its terminal callback on the UI.
     * The decoder has no reference to the controller, network or consent settings. */
    class Evidence(private val prompt: String) {
        private val spoken = word.findAll(prompt.lowercase()).map { it.value }.toSet()
        private var usable = spoken.isNotEmpty() && prompt.none { it.isDigit() }
        private var prefix = ""
        private var stable = false

        fun frame(playing: String?, isolated: Boolean) {
            if (playing != prompt || !isolated) usable = false
        }

        // A disappearing negation or a changed word invalidates the entire prompt.
        // A partial may corroborate a later final, but can never supply missing words.
        fun hypothesis(text: String) {
            if (!usable || text.isEmpty()) return
            if (text.length > 135 || !extendsPrefix(text)) {
                usable = false
                return
            }
            if (' ' in prefix) stable = true
            prefix = text
        }

        private fun extendsPrefix(text: String) =
            prefix.isEmpty() || text == prefix || text.startsWith("$prefix ")

        fun accepts(text: String): Boolean {
            if (!usable || !stable || text.length !in 1..135 || !extendsPrefix(text)) return false
            usable = false
            prefix = ""
            if (!phrase.matches(text) || milaInterruption(text) != null ||
                Mask62.forbidden(text) || Mask62.risk(text)) return false
            val words = text.lowercase().split(' ')
            // Offline recognition can spell out each digit of a credential.
            if (words.any { code.matches(it) } || words.windowed(3).any { run -> run.all { it in digits } })
                return false
            return words.distinct().size >= 2 && words.none { it in spoken }
        }

        private companion object {
            val word = Regex("""\p{L}+""")
            val phrase = Regex("""\p{L}+(?: \p{L}+)+""")
            val code = Regex("""kod(?:y|u|em|ów|ami)?|codes?""")
            val digits = setOf("zero", "jeden", "jedna", "dwa", "dwie", "trzy", "cztery", "pięć",
                "sześć", "siedem", "osiem", "dziewięć")
        }
    }
}
