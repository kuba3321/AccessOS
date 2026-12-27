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
            current: () -> Collection<String>, concurrent: Boolean = false, read: (String) -> LocalEvidence70?): ReadResults70? {
        if (!allowed(raw,offered)) return null
        val scope = grants(raw)
        fun authorized() = active() && current().containsAll(scope) && active()
        if (concurrent) {
            val steps = raw.split(',')
            val groups = steps.indices.groupBy { source(steps[it]) }
            // One worker per source. Operations on the same provider stay ordered.
            val workers = java.util.concurrent.Executors.newFixedThreadPool(minOf(3, groups.size)) {
                Thread(it, "Mila-independent-read").apply { isDaemon = true }
            }
            val live = java.util.concurrent.atomic.AtomicBoolean(true)
            fun validNow() = live.get() && authorized().also { if (!it) live.set(false) }
            try {
                val slots = arrayOfNulls<LocalEvidence70>(steps.size)
                val jobs = groups.values.map { indices ->
                    java.util.concurrent.Callable {
                        for (index in indices) {
                            if (!validNow()) return@Callable false
                            val result = try { read(steps[index]) } catch (_: Exception) { null }
                            if (!validNow()) return@Callable false
                            slots[index] = result?.takeIf { it.speech.isNotBlank() }
                        }
                        true
                    }
                }
                val all = workers.invokeAll(jobs, 11, java.util.concurrent.TimeUnit.SECONDS)
                return if (all.all { !it.isCancelled && it.get() } && validNow()) ReadResults70(slots.toList()) else null
            } catch (_: Exception) {
                return null
            } finally {
                live.set(false)
                workers.shutdownNow()
            }
        }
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
        return packet(1, remaining, completed, blocked, replans, resumed)
    }

    fun encode101(remaining: Int, completed: Int, blocked: Boolean, replans: Int, resumed: Boolean,
                  profile: ControlProfile101): String {
        require(remaining in 1..profile.goals && completed in 0 until profile.goals &&
            remaining + completed <= profile.goals && replans in 0..profile.replans)
        return packet(2, remaining, completed, blocked, replans, resumed)
    }

    private fun packet(version: Int, remaining: Int, completed: Int, blocked: Boolean, replans: Int, resumed: Boolean) =
        listOf(version, remaining, completed, if (blocked) 1 else 0, replans, if (resumed) 1 else 0).joinToString(".")
}
