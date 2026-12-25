// Copyright 2026 Google LLC (original ARTEMIS algorithms), Apache-2.0.
// AccessOS changes: bounded Kotlin graph, local checks and transient result ledger.
// 0.6.2: bounded reordering of ready goals without editing the graph or its proofs.
// 0.6.3: seal the ledger across pause until a fresh observation in the expected app.
// See assets/licenses/ARTEMIS061-NOTICE.txt.
package pl.accessos

internal data class Subgoal61(
    val id: String, val app: String, val objective: String, val dependsOn: List<String> = emptyList()
)

internal enum class Outcome61 { COMPLETED, PARTIAL, BLOCKED, STOPPED }

internal class Planner61 private constructor(
    private val pending: MutableList<Subgoal61>,
    private val packages: Map<String, String>
) {
    companion object {
        private val idPattern = Regex("[A-Za-z0-9_-]{1,24}")
        private val controls = Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]""")
        private fun safe(s: String) = s.isNotBlank() && !controls.containsMatchIn(s) && !Guard60.privateText(s)

        // Planner.validate_plan_format and Pro plan mutation guards. No model-supplied
        // completion status. Freeze the obligations and order only available goals.
        fun create(plan: List<Subgoal61>, firstApp: String, allowed: Set<String>,
                   packages: Map<String, String> = Apps60.packages): Planner61? {
            if (plan.size !in 1..6 || plan.distinctBy { it.id }.size != plan.size) return null
            for (g in plan) {
                if (!idPattern.matches(g.id) || g.app !in allowed || packages[g.app].isNullOrBlank() ||
                    g.objective.length > 160 || !safe(g.objective) || g.dependsOn.size >= plan.size ||
                    g.dependsOn.distinct().size != g.dependsOn.size) return null
            }
            val ordered = mutableListOf<Subgoal61>()
            val ready = mutableSetOf<String>()
            while (ordered.size < plan.size) {
                val next = plan.firstOrNull { it.id !in ready && ready.containsAll(it.dependsOn) }
                    ?: return null // cycle, self-reference or a missing prerequisite
                ordered.add(next.copy(dependsOn = next.dependsOn.toList()))
                ready.add(next.id)
            }
            if (ordered.first().app != firstApp) return null
            return Planner61(ordered, packages.toMap())
        }
    }

    // Pro checkpoint ledger. Only Android observations can populate it. A model
    // cannot update a past entry or mark a dependent milestone as verified.
    private val originalOrder = pending.map { it.id }
    private var reordered = false
    private val evidence = linkedMapOf<String, String>()
    private var paused = false
    private var checkpoint: Resume63? = null
    private val awaitingView get() = paused || checkpoint != null
    private var stopped = false
    private var uncertainImage = false
    private var postponed: String? = null
    val completed get() = evidence.size
    val remaining get() = pending.size
    val nextApp get() = if (awaitingView) null else pending.getOrNull(1)?.app
    val current get() = pending.firstOrNull()?.let { it.copy(dependsOn = it.dependsOn.toList()) }
    val outcome: Outcome61 get() = when {
        stopped -> Outcome61.STOPPED
        pending.isEmpty() -> Outcome61.COMPLETED
        evidence.isEmpty() -> Outcome61.BLOCKED
        else -> Outcome61.PARTIAL
    }

    private fun String.bounded() = if (length <= 160) this else
        take(159).dropLastWhile { it.isHighSurrogate() } + "…"

    /** First entry is the current objective. The rest are untrusted readings from
     * direct prerequisites only. The caller must recheck all corresponding grants. */
    fun context(): List<String> {
        if (awaitingView) return emptyList()
        val goal = current ?: return emptyList()
        return listOf(goal.objective) + goal.dependsOn.map { id -> "$id — ${evidence.getValue(id)}".bounded() }
    }

    // Pro's protected plan: promote only a ready milestone. Its prerequisites are
    // already proved, so moving it earlier preserves the entire topological order.
    // No nested deferral or bouncing between two blocked goals.
    private fun alternative(): Subgoal61? {
        if (awaitingView || postponed != null) return null
        return pending.drop(1).firstOrNull { evidence.keys.containsAll(it.dependsOn) }
    }

    val alternativeApp get() = alternative()?.app

    fun defer(consume: (String) -> Boolean): Boolean {
        val ready = alternative() ?: return false
        if (!consume(ready.app)) return false
        reordered = true
        postponed = pending.first().id
        pending.remove(ready)
        pending.add(0, ready)
        return true
    }

    // Checker checkpoint. Inconclusive evidence never releases a dependency.
    fun verify(app: String, observed: View60, fresh: View60?, move: Move60,
               pixelsVerified: Boolean = false): Boolean {
        val goal = current ?: return false
        if (awaitingView || app != goal.app || fresh == null || fresh.pkg != packages[app] ||
            !Guard60.safe(fresh) || !evidence.keys.containsAll(goal.dependsOn)) return false
        val item = when (move.op) {
            "done" -> {
                if (move.box != null || move.value.isNotEmpty() || move.id.isBlank() ||
                    !Guard60.sameRead(observed, fresh)) return false
                fresh.items.singleOrNull { it.id == move.id }
            }
            "read_image" -> {
                uncertainImage = true
                val box = move.box ?: return false
                if (!pixelsVerified || fresh.dialog || move.id.isNotEmpty() || move.value.length > 180 ||
                    !safe(move.value) || !Ground60.sameRegion(observed, fresh, box)) return false
                // Explorer._structural_prepass: exactly one matching label, coupled
                // to the observed region. An interpretation alone is never evidence.
                Ground60.reading(fresh, move.value, box)?.takeIf { it.role != "ocr" }
            }
            else -> null
        } ?: return false
        if (item.role == "ocr" || item.id.startsWith("o") || item.id.isBlank() ||
            fresh.items.count { it.id == item.id } != 1) return false
        val result = if (item == Navigation61.selected(fresh)) Navigation61.describe(fresh) else Guard60.spoken(item)
        if (!safe(result)) return false
        evidence[goal.id] = result.bounded()
        pending.removeAt(0)
        if (postponed == goal.id) postponed = null
        uncertainImage = false
        return true
    }

    private fun position(): Resume63 {
        fun point(id: String) = originalOrder.indexOf(id) + 1
        return Resume63(pending.map { point(it.id) }, evidence.keys.map(::point), postponed?.let(::point))
    }

    fun pause(): Boolean {
        if (paused || current == null) return false
        checkpoint = position()
        paused = true
        return true
    }

    fun resume(app: String): Boolean {
        if (!paused || current?.app != app || checkpoint != position()) return false
        paused = false
        return true
    }

    fun canObserve(app: String) = !paused && current?.app == app

    fun restore(runtime: Runtime60): Boolean {
        val saved = checkpoint ?: return !paused
        val goal = current ?: return false
        if (paused || position() != saved || !evidence.keys.containsAll(goal.dependsOn) ||
            !runtime.bindResume(packages.getValue(goal.app), saved)) return false
        checkpoint = null
        return true
    }

    /** Historical observations only. Do not infer completion of a mutation. */
    fun report(): String {
        val summary = when (outcome) {
            Outcome61.COMPLETED -> if(reordered)"Wyniki w kolejności planu." else "Odczytałam kolejno."
            Outcome61.PARTIAL -> "Wynik częściowy. Liczba odczytów ${evidence.size} z ${pending.size + evidence.size}."
            Outcome61.BLOCKED -> "Nie potwierdziłam żadnego odczytu."
            Outcome61.STOPPED -> return ""
        }
        val uncertainty = if (uncertainImage) " Odczyt z obrazu jest niepewny." else ""
        val readings = if (!reordered) evidence.values else originalOrder.mapIndexedNotNull { index,id ->
            evidence[id]?.let { "Punkt ${index+1}. $it" }
        }
        return (summary + uncertainty + " " + readings.joinToString(". ")).trim()
    }

    fun stop() {
        stopped = true
        pending.clear()
        evidence.clear()
        checkpoint = null
        postponed = null
        uncertainImage = false
    }
}
