package pl.accessos

/** Ephemeral results of authorized, independent local reads. No toString of their contents. */
internal class LocalEvidence70(val speech: String, val verified: Boolean, val native: MilaReading? = null)
internal enum class Outcome70 { VERIFIED, PARTIAL, UNVERIFIED, FAILED }

internal class ReadResults70(val evidence: List<LocalEvidence70?>) {
    val status = when {
        evidence.all { it?.verified == true } -> Outcome70.VERIFIED
        evidence.any { it?.verified == true } -> Outcome70.PARTIAL
        evidence.any { it != null } -> Outcome70.UNVERIFIED
        else -> Outcome70.FAILED
    }

    // Only completed device measurements may be committed, and only after playback.
    fun measurements(): MilaReading? {
        val readings = evidence.filterNotNull().mapNotNull { it.native }
        val revision = readings.firstOrNull()?.revision ?: return null
        if (readings.any { it.revision !== revision }) return null
        return MilaReading(emptyList(), false, revision, readings.flatMap { it.measurements.toList() }.toMap())
    }

    fun speech(): List<String> = buildList {
        when (status) {
            Outcome70.PARTIAL -> add("Mam tylko część informacji.")
            Outcome70.FAILED -> { add("Nie udało mi się pobrać informacji."); return@buildList }
            Outcome70.UNVERIFIED -> add("Nie mogę potwierdzić tych informacji.")
            Outcome70.VERIFIED -> Unit
        }
        evidence.forEach { addAll(privateChunks(it?.speech ?: "Ten odczyt jest niedostępny.")) }
    }
}

/** A restricted plan in the existing Task50, not a second scheduler. No dependent
 * actions, snippets, arbitrary arguments, new accounts, messages or writes. */
internal object ReadSequence70 {
    private val personal = mapOf(
        "agenda" to setOf("today", "tomorrow", "after_tomorrow"),
        "notifications" to setOf("all", "important", "calls")
    )

    private fun source(step: String): String? {
        if (MilaMemory.valid(step)) return "phone"
        val kind = step.substringBefore('.')
        return kind.takeIf { personal[it]?.contains(step.substringAfter('.')) == true }
    }

    fun valid(raw: String): Boolean {
        if (raw.length !in 1..128) return false
        val steps = raw.split(',')
        if (steps.size !in 2..4 || steps.distinct().size != steps.size) return false
        val origins = steps.map { source(it) ?: return false }
        return origins.distinct().size >= 2
    }

    fun grants(raw: String): Set<String> {
        require(valid(raw))
        return raw.split(',').mapNotNull(::source).filterNot { it == "phone" }.toSet()
    }

    fun allowed(raw: String, offered: Collection<String>) = valid(raw) && offered.containsAll(grants(raw))

    // Cancellation or changed authorization invalidates the whole batch. A failed
    // individual read may leave independently verified results available locally.
    fun run(raw: String, offered: Collection<String>, active: () -> Boolean,
            current: () -> Collection<String>, read: (String) -> LocalEvidence70?): ReadResults70? {
        if (!allowed(raw,offered)) return null
        val scope = grants(raw)
        fun authorized() = active() && current().containsAll(scope) && active()
        val results = mutableListOf<LocalEvidence70?>()
        for (step in raw.split(',')) {
            if (!authorized()) return null
            val result = try { read(step) } catch (_: Exception) { null }
            if (!authorized()) return null
            results.add(result?.takeIf { it.speech.isNotBlank() })
        }
        return ReadResults70(results)
    }
}

/** Routing signal with no app names, screen labels, values, secrets or grant bits. */
internal object Progress70 {
    fun encode(remaining: Int, completed: Int, blocked: Boolean, replans: Int, resumed: Boolean): String {
        require(remaining in 1..6 && completed in 0..5 && remaining + completed <= 6 && replans in 0..2)
        return listOf(1, remaining, completed, if (blocked) 1 else 0, replans, if (resumed) 1 else 0).joinToString(".")
    }
}
