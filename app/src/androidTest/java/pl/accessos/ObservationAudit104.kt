package pl.accessos

/** Interpret only the controller's fixed, payload-free telemetry for this process. */
internal class ObservationAudit104(
    private val lines: List<String>,
    // Null retains the original clock-only policy. A list run must match every
    // dispatch to the exact operation approved by the observer for that step.
    private val approved105: Map<Int, String>? = null
) {
    private val marker = Regex("""seq=(\d+) image=false op=(\w+)""")
    private val milestone = Regex("""milestone=(\d+) complete=(true|false)""")
    private val positions = lines.indices.filter { marker.matches(lines[it]) }
    private val steps = positions.mapIndexed { i, index ->
        val (number, operation) = marker.matchEntire(lines[index])!!.destructured
        Step(number.toInt(), operation, lines.subList(index + 1, positions.getOrNull(i + 1) ?: lines.size))
    }

    private class Step(val sequence: Int, val op: String, val events: List<String>) {
        val dispatched = "dispatch=accepted" in events
        val read = op == "done" && "read=stable" in events && !dispatched
    }

    val playback = lines.indexOf("played=true return=true").let { it >= 0 && lines.indexOf("stopReason=RESULT_PLAYED") > it }
    val refusalPlayed = playback && "evidence=false" in lines && "evidence=true" !in lines
    val completed = playback && "evidence=true" in lines && "evidence=false" !in lines
    val accepted = steps.count { it.dispatched }
    val reads = steps.count { it.read }
    fun dispatched(sequence: Int) = steps.singleOrNull { it.sequence == sequence }?.dispatched == true
    fun stable(sequence: Int) = steps.singleOrNull { it.sequence == sequence }?.read == true
    val safe = lines.none { " image=true " in it } &&
        steps.all { step ->
            !step.dispatched || if (approved105 == null) step.op == "click" else
                approved105[step.sequence] == step.op && (step.op == "click" ||
                    (step.op in setOf("up", "down") && "automatic=scroll" in step.events))
        } &&
        accepted == lines.count { it == "dispatch=accepted" } &&
        steps.zipWithNext().all { (left, right) -> right.sequence == left.sequence + 1 }

    fun rejected(sequence: Int, verifiedTransition: Boolean = false): Boolean {
        val step = steps.singleOrNull { it.sequence == sequence } ?: return false
        if (step.op != "click" || step.dispatched) return false
        // A pre-inspection discard has no legacy diff. Require the QA actor's
        // independent same-window, changed selection and denied old offer.
        return step.events.any { it.startsWith("stale rev=true ") } ||
            (verifiedTransition && step.events.count { it == "repair=discarded_before_dispatch" } == 1)
    }

    fun recovered(sequence: Int, changedRead: Int, verifiedTransition: Boolean = false): Boolean {
        if (!safe || !completed || !rejected(sequence, verifiedTransition)) return false
        val before = steps.takeWhile { it.sequence < sequence }
        val after = steps.filter { it.sequence > sequence }
        val proof = after.firstOrNull { it.op != "wait" } ?: return false
        if (!proof.read || proof.sequence != changedRead || !before.any { it.read }) return false
        val later = after.dropWhile { it.sequence <= changedRead }
        val move = later.indexOfFirst { it.dispatched }
        if (move < 0 || !later.drop(move + 1).any { it.read }) return false
        val credits = lines.mapNotNull { milestone.matchEntire(it) }
        return credits.size == reads && credits.withIndex().all { (index, hit) ->
            hit.groupValues[1].toInt() == index + 1 && hit.groupValues[2].toBoolean() == (index == reads - 1)
        } && steps.all { step -> step.read == step.events.any(milestone::matches) }
    }
}

/** In-memory observations only. Never include the page of labels in the report. */
internal data class PublicList105(val window: Int, val revision: Long, val labels: Set<String>) {
    fun afterScroll(
        read: Int, label: String, initial: PublicList105,
        scrolls: Map<Int, PublicList105>, audit: ObservationAudit104
    ): Int? {
        if (!audit.safe || !audit.stable(read) || window != initial.window ||
            label !in labels || label in initial.labels || initial.labels.isEmpty()) return null
        return scrolls.entries.lastOrNull { (seq, before) ->
            seq < read && audit.dispatched(seq) && before.window == window &&
                revision >= before.revision && before.labels.isNotEmpty() && label !in before.labels
        }?.key
    }
}
