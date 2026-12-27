package pl.accessos

/**
 * Local checkpoint for one request. The caller owns consent, expiry and cancellation.
 * Progress IDs come from local verification, never from a model's completion claim.
 * Like Resume63, this holds no reading, observation, action or authorization.
 */
internal class Capsule96 private constructor(
    private var statements: List<String>,
    private var pending: List<Subgoal61>,
    private var proved: Set<String>,
    private var inconclusive: Set<String>,
    private var hasPlan: Boolean,
    val missing: Boolean
) {
    val turns get() = statements.toList()
    val reminder get() = statements.takeIf { it.isNotEmpty() }?.joinToString("\n")
    val clarification get() = if (missing)
        "Brakuje części polecenia. Po zakończeniu prywatnego kroku podaj cały cel bez haseł i kodów."
        else null

    // A dependent read can be pending without being eligible. An uncertain step
    // neither releases its dependants nor becomes a retry after the handoff.
    val remaining get() = pending.map { it.copy(dependsOn = it.dependsOn.toList()) }
    val ready get() = remaining.filter { proved.containsAll(it.dependsOn) }
    val goals get() = when {
        missing -> emptyList()
        hasPlan -> ready.map { it.objective }
        else -> turns
    }
    val completed get() = proved.toSet()
    val uncertain get() = inconclusive.toSet()

    fun forget() {
        statements = emptyList()
        pending = emptyList()
        proved = emptySet()
        inconclusive = emptySet()
        hasPlan = false
    }

    companion object {
        private val id = Regex("[A-Za-z0-9_-]{1,24}")
        private val alias = Regex("""[\p{L}\p{N}_-]{1,64}""")

        fun create(
            turns: List<String>, steps: List<Subgoal61> = emptyList(),
            completed: Set<String> = emptySet(), uncertain: Set<String> = emptySet(),
            needsClarification: Boolean = false
        ): Capsule96? {
            if (turns.size !in 1..6 || steps.size > 6) return null
            val safe = turns.filter(Values96::safeGoal).takeIf(Values96::safeTogether).orEmpty()
            val missing = needsClarification || safe.size != turns.size
            val attempted = completed + uncertain
            if (completed.any { it in uncertain }) return null

            // Accept only the same topological order as Scope61.fromPlan.
            val preceding = mutableSetOf<String>()
            val pending = mutableListOf<Subgoal61>()
            for (step in steps) {
                val deps = step.dependsOn
                if (!id.matches(step.id) || !alias.matches(step.app) || !Values96.safeGoal(step.objective) ||
                    deps.size >= steps.size || deps.distinct().size != deps.size ||
                    !preceding.containsAll(deps) || !preceding.add(step.id)) return null
                if (step.id in attempted) {
                    if (!completed.containsAll(deps)) return null
                } else if (!missing) pending += step.copy(dependsOn = deps.toList())
            }
            if (!preceding.containsAll(attempted)) return null
            return Capsule96(safe, pending, completed.toSet(), uncertain.toSet(), steps.isNotEmpty(), missing)
        }
    }
}
