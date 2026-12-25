package pl.accessos

internal object MilaEndpoint {
    // The operator enters an exact Cloud Run origin and a single, revocable device credential.
    private val run = Regex("""https://[a-z0-9][a-z0-9-]{0,62}(?:\.[a-z0-9][a-z0-9-]{0,62}){0,3}\.run\.app""")
    fun trusted(origin: String, allowed: String) = origin == allowed && run.matches(origin)
    fun valid(origin: String) = trusted(origin, BuildConfig.MILA_ORIGIN)
    val provisionable get() = BuildConfig.BUILD_TYPE in setOf("pilot","release") && valid(BuildConfig.MILA_ORIGIN)
}

internal class LiveDeadline {
    private var until = 0L
    fun progress(now: Long) { until = now + 120_000L }
    fun remaining(now: Long) = (until - now).coerceAtLeast(0L)
}

internal class MilaFrame(val type: String, val value: String = "")
internal class MilaExchange(val user: String, val answer: String)

/** Owned by one foreground window. All operations run on the main looper. */
internal class MilaSession(private val online: Boolean = false, expanded:Boolean = true) {
    private val context = MilaContext70(online,expanded)
    private var turn = 0L
    val history get() = context.history
    private class Interrupted(val turn: Long, val marker: MilaExchange)
    private var cutOff: Interrupted? = null
    // A follow-up may refer to a topic even when none of the answer was completed.
    // The marker is consumed once and never becomes a committed answer or a tool result.
    fun breakSpeech(id: Long) {
        if (!current(id)) return
        if (online && done && chosen == null && parts.isNotEmpty() && context.shareable(question))
            cutOff = Interrupted(turn, MilaExchange(question, "Wypowiedź została przerwana w trakcie wyjaśnienia."))
        interrupt()
    }
    fun takeContext(): List<MilaExchange> {
        val previous = cutOff?.marker ?: return history
        cutOff = null
        return history.takeLast(5) + previous
    }
    fun takeContext(text: String): List<MilaExchange> {
        val previous = cutOff?.marker
        cutOff = null
        return context.select(text, previous)
    }
    private var epoch = 0L
    private var closed = false
    private var question = ""
    private var chosen: MilaFrame? = null
    private val parts = mutableListOf<String>()
    private var done = false

    fun current(id: Long) = !closed && id == epoch && question.isNotEmpty()
    fun begin(text: String): Long {
        check(!closed)
        require(text.isNotBlank() && text.length <= 500)
        interrupt()
        if (cutOff?.turn != turn) cutOff = null
        turn++
        question = text
        return epoch
    }
    fun interrupt() {
        epoch++
        question = ""
        chosen = null
        parts.clear()
        done = false
    }
    fun close() {
        closed = true
        interrupt()
        cutOff = null
        context.clear()
    }

    // A proposed side effect without explicit local authorization becomes a spoken
    // refusal. Never reinterpret it as permission and never end an otherwise valid turn.
    fun checkedControl(id: Long, frame: MilaFrame, voices: List<String>): MilaFrame {
        require(current(id))
        val authorized = when (frame.type) {
            "voice" -> frame.value in voices && voiceRequest(question) == frame.value
            "end" -> frame.value.isEmpty() && explicitEnd.matches(question.trim().lowercase())
            else -> true
        }
        return if (authorized) frame else MilaFrame("refuse")
    }

    fun event(id: Long, frame: MilaFrame, voices: List<String>): String? {
        if (!current(id)) return null
        require(!done)
        when (frame.type) {
            "done" -> {
                require(chosen != null || parts.isNotEmpty())
                done = true
            }
            "say" -> {
                require(online || !MilaLanguage.needsRead(question))
                val text = frame.value
                require(chosen == null && text.isNotBlank() && text.length <= 450 &&
                    !text.any(Char::isISOControl) && parts.size < 4)
                require(parts.sumOf { it.length + 1 } + text.length <= 900)
                parts += text
                return text
            }
            else -> {
                require(chosen == null && parts.isEmpty())
                when (frame.type) {
                    "voice", "end" -> require(checkedControl(id,frame,voices) === frame)
                    "read" -> require(!online && permits(question, frame.value))
                    "plan" -> require(online && MilaMemory.valid(frame.value))
                    "bundle" -> require(online && ReadSequence70.valid(frame.value))
                    "navigate" -> require(online && frame.value.length<=2048 && frame.value.substringBefore('|').let{
                        it in Apps60.packages || Regex("""x[0-9a-f]{8}_[\p{L}\p{N}_]{1,36}""").matches(it)
                    })
                    "control" -> require(online && frame.value.isEmpty())
                    "daily" -> require(online && DailyTask.valid(frame.value))
                    "resume" -> require(online && frame.value.isEmpty())
                    "refuse" -> require(frame.value.isEmpty())
                    else -> throw IllegalArgumentException()
                }
                chosen = frame
            }
        }
        return null
    }
    fun clarification(id: Long): String? = if (!online && current(id)) DiagnosticLanguage.clarify(question) else null
    fun command(id: Long) = if (current(id) && done) chosen else null

    fun played(id: Long, remember: Boolean = true, measured: Set<String>? = null): Boolean {
        if (!current(id) || !done) return false
        // Never put local tool values or rejected input in the next provider request.
        val frame = chosen
        val answer = when (frame?.type) {
            "plan" -> "[plan:" + frame.value + "]"
            "read" -> frame.value.takeUnless { it in diagnosticNames }?.let { "[$it]" }
            null -> parts.joinToString(" ")
            else -> null
        }
        val steps = when (frame?.type) {
            "plan" -> frame.value.split(',')
            // A private batch may supersede a measurement. Expose only affected device field names.
            "bundle", "resume" -> measured?.map { "now.$it" }
                ?: frame.value.split(',').filter { it.startsWith("now.") }
            else -> emptyList()
        }
        val pair = if (remember && answer != null) MilaExchange(question, answer) else null
        if (pair != null || steps.isNotEmpty()) context.played(turn, pair, steps)
        interrupt()
        return true
    }

    companion object {
        private val explicitEnd = Regex("""(?:mila,? )?(?:zakończ(?: rozmowę)?|koniec(?: rozmowy)?|stop|anuluj|zatrzymaj)(?: proszę)?[.!]?""")
        fun permits(question: String, field: String) = MilaLanguage.permits(question,field)

        private val names = mapOf("ada" to "ada", "adę" to "ada", "ady" to "ada",
            "ewa" to "ewa", "ewę" to "ewa", "ewy" to "ewa", "iga" to "iga", "igę" to "iga",
            "igi" to "iga", "ola" to "ola", "olę" to "ola", "oli" to "ola", "zosia" to "zosia",
            "zosię" to "zosia", "zosi" to "zosia", "lokalny" to "local", "justynę" to "local", "justyny" to "local", "justyna" to "local",
            "lunę" to "luna", "luny" to "luna", "selenę" to "selena", "seleny" to "selena",
            "elarę" to "elara", "elary" to "elara", "dianę" to "diana", "diany" to "diana",
            "lirę" to "lira", "liry" to "lira", "wegę" to "wega", "wegi" to "wega",
            "astrę" to "astra", "astry" to "astra", "ledę" to "leda", "ledy" to "leda",
            "mirandę" to "miranda", "mirandy" to "miranda", "reę" to "rea", "rei" to "rea",
            "talasę" to "talasa", "talasy" to "talasa", "asterię" to "asteria", "asterii" to "asteria"
        ) + MilaVoices.voiceIds.associateWith { it }
        fun voiceRequest(question: String): String? {
            // Do not turn a quoted phrase, question or numbered variant into a command.
            if (!Regex("""[\p{L} ,]+[.!]?""").matches(question.trim())) return null
            val q = question.lowercase().replace(Regex("""[^\p{L}]+"""), " ").trim()
            val request = """(?:(?:proszę )?(?:zmień|wybierz|ustaw|przełącz) (?:mi )?(?:swój )?głos (?:mili )?(?:na )?|(?:nie zmieniaj tempa )?(?:(?:poproszę|proszę) o|chcę) głos )"""
            val m = Regex("""(?:mila )?$request(\p{L}+)(?: proszę)?""").matchEntire(q)
            return names[m?.groupValues?.last()]
        }
    }
}
