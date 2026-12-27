// Copyright 2026 Google LLC (original ARTEMIS algorithms), Apache-2.0.
// AccessOS changes: bounded Kotlin graph, local checks and transient result ledger.
// 0.6.2: bounded reordering of ready goals without editing the graph or its proofs.
// 0.6.3: seal the ledger across pause until a fresh observation in the expected app.
// 0.9.6: copy dependency ordinals and progress only, never the rendered evidence.
// 0.10.2: preserve each original obligation while adding a local prerequisite.
// See assets/licenses/ARTEMIS061-NOTICE.txt.
package pl.accessos

import java.text.Normalizer

internal data class Subgoal61(
    val id: String, val app: String, val objective: String, val dependsOn: List<String> = emptyList()
)

internal enum class Outcome61 { COMPLETED, PARTIAL, BLOCKED, STOPPED }

internal class Planner61 private constructor(
    private val pending: MutableList<Subgoal61>,
    private val packages: Map<String, String>,
    private val control101: ControlProfile101?
) {
    companion object {
        private val idPattern = Regex("[A-Za-z0-9_-]{1,24}")
        private val controls = Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]""")
        private fun safe(s: String) = s.isNotBlank() && !controls.containsMatchIn(s) && !Guard60.privateText(s)
        private fun objectiveKey(s:String) = Normalizer.normalize(s,Normalizer.Form.NFKC)
            .lowercase().filter(Char::isLetterOrDigit)
        // Preserve internal punctuation, including decimal separators.
        private fun readKey(s:String) = Normalizer.normalize(s,Normalizer.Form.NFKC)
            .lowercase().trim().trimEnd('.', '!', '?').trimEnd()

        // Planner.validate_plan_format and Pro plan mutation guards. No model-supplied
        // completion status. Freeze the obligations and order only available goals.
        fun create(plan: List<Subgoal61>, firstApp: String, allowed: Set<String>,
                   packages: Map<String, String> = Apps60.packages,
                   control101: ControlProfile101? = null): Planner61? {
            if (plan.size !in 1..(control101?.goals ?: 6) || plan.distinctBy { it.id }.size != plan.size) return null
            for (g in plan) {
                if (!idPattern.matches(g.id) || g.app !in allowed || packages[g.app].isNullOrBlank() ||
                    g.objective.length > 160 || !safe(g.objective) || g.dependsOn.size >= plan.size ||
                    g.dependsOn.size > ControlProfile101.MAX_PREREQUISITES ||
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
            return Planner61(ordered, packages.toMap(), control101)
        }
    }

    // Pro checkpoint ledger. Only Android observations can populate it. A model
    // cannot update a past entry or mark a dependent milestone as verified.
    private val originalOrder = pending.map { it.id }
    private val stages96 = pending.map { it.copy(dependsOn=it.dependsOn.toList()) }.toMutableList()

    // Export only dependency state. Do not copy evidence, observed text, or move handles.
    fun capsule96(turns:List<String>,unresolved:Boolean):Capsule96? {
        if(stopped)return null
        val uncertain=if(unresolved || uncertainImage) setOfNotNull(milestone?.id) else emptySet()
        return Capsule96.create(turns,stages96,evidence.keys,uncertain)
    }
    // Local ordinals encode only prerequisite links. No objectives or provider IDs leave RAM.
    val shape83 = pending.map { goal -> goal.app to goal.dependsOn.fold(0){ mask,id->
        mask or (1 shl originalOrder.indexOf(id))
    } }
    val completed83 get()=evidence.keys.fold(0){ mask,id->mask or (1 shl originalOrder.indexOf(id)) }
    val index83 get()=originalOrder.indexOf(milestone?.id)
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

    // The original graph owns progress, pause ordinals and user-visible output.
    // Auxiliary evidence exists only until its direct parent is proved.
    private val helpers = mutableMapOf<String,Subgoal61>()
    private var intermediate: String? = null
    private var reserving = false
    val helper104 get() = pending.firstOrNull()?.let { it.id !in originalOrder } == true
    private val milestone get() = pending.getOrNull(if (helper104) 1 else 0)
    val canSplit104: Boolean get() {
        val goal = pending.firstOrNull() ?: return false
        return control101 != null && !stopped && !awaitingView && !reserving && !uncertainImage &&
            postponed == null && !helper104 && goal.id !in helpers &&
            originalOrder.size + helpers.size < control101.goals &&
            goal.dependsOn.size < ControlProfile101.MAX_PREREQUISITES
    }

    // ARTEMIS multiset guard. A read retains its app, text and ID. Each incoming
    // edge is a separate obligation of that same ID, irrespective of list order.
    private fun obligations(goals:List<Subgoal61>) = buildList {
        for (g in goals) {
            add(Proof50("read", g.app, g.objective, g.id))
            for (id in g.dependsOn) add(Proof50("requires", "before", id, g.id))
        }
    }

    // The control looper may be interrupted inside a budget callback. STOP
    // and pause always win. A callback may not commit a second graph change.
    private fun reserve(consume:()->Boolean):Boolean {
        if (reserving || stopped || awaitingView) return false
        reserving = true
        return try { consume() && !stopped && !awaitingView }
        finally { reserving = false }
    }

    fun split104(objective:String, consume:(Int)->Boolean):Boolean {
        if (!canSplit104 || objective.length !in 1..120 || !Values96.safeGoal(objective)) return false
        val parent = pending.first()
        val pair = listOf(parent.objective,objective)
        if (!Values96.safeTogether(pair) || !Values96.safeTogether(pair.asReversed())) return false
        val target = objectiveKey(objective)
        if ((stages96 + helpers.values).any { objectiveKey(it.objective) == target }) return false
        val used = helpers.values.mapTo(originalOrder.toMutableSet()) { it.id }
        val id = (1..used.size+1).map { "h$it" }.first { it !in used }
        val helper = Subgoal61(id,parent.app,objective)
        val revised = parent.copy(dependsOn=parent.dependsOn + id)
        val proposed = listOf(helper,revised) + pending.drop(1)
        if (!preserves50(obligations(pending),obligations(proposed))) return false
        val approved = try { reserve { consume(proposed.size) } } catch (_: IllegalStateException) { false }
        if (!approved) return false
        issued.clear()
        helpers[parent.id] = helper
        pending.clear()
        pending.addAll(proposed)
        return true
    }

    private fun proof(goal:Subgoal61,id:String):String? {
        val helper = helpers[goal.id]
        return if (helper?.id == id && helper.app == goal.app) intermediate else evidence[id]
    }

    // The identity survives pause, but context() still seals all evidence until
    // restore. Use the actual pending ID, not the parent's checkpoint ordinal.
    fun correctionId179(app: String, pkg: String): String? {
        val goal = pending.firstOrNull() ?: return null
        if (stopped || reserving || uncertainImage || goal.app != app || packages[app] != pkg ||
            goal.id in evidence || goal.dependsOn.any { proof(goal, it) == null }) return null
        return goal.id
    }

    /** First entry is the current objective. The rest are untrusted readings from
     * direct prerequisites only. The caller must recheck all corresponding grants. */
    fun context(): List<String> {
        if (awaitingView) return emptyList()
        val goal = current ?: return emptyList()
        return listOf(goal.objective) + goal.dependsOn.map { id -> "$id — ${checkNotNull(proof(goal,id))}" }
    }

    // Pro's protected plan: promote only a ready milestone. Its prerequisites are
    // already proved, so moving it earlier preserves the entire topological order.
    // No nested deferral or bouncing between two blocked goals.
    // Older servers only see an alias. Keep both exact milestone IDs locally.
    data class Alternative(val from: String, val to: String, val app: String, val planning104: Boolean)

    // Only the original handle from this plan can select a goal. In particular,
    // a copy of the legacy offer cannot select a different read in the same app.
    private val issued = mutableListOf<Alternative>()

    private fun offer(goal: Subgoal61, adaptive: Boolean): Alternative {
        val choice = Alternative(pending.first().id, goal.id, goal.app, adaptive)
        return issued.firstOrNull { it == choice } ?: choice.also { issued.add(it) }
    }

    private fun readyAlternatives(choices163: Boolean = false): List<Subgoal61> {
        if (stopped || awaitingView || reserving || helper104 || intermediate != null ||
            uncertainImage || pending.size < 2) return emptyList()
        val active = pending.first()
        if (postponed != null) {
            // Only a verified read removes a promoted milestone. On return
            // require that exact progress in another package. Legacy alias
            // offers and same-app reads retain their one-deferral boundary.
            if (!choices163 || active.id != postponed) return emptyList()
            val last = evidence.keys.lastOrNull() ?: return emptyList()
            val proved = stages96.singleOrNull { it.id == last } ?: return emptyList()
            if (packages[proved.app] == packages[active.app]) return emptyList()
        }
        return pending.drop(1).filter { goal ->
            evidence.keys.containsAll(goal.dependsOn) &&
                (packages[goal.app] != packages[active.app] ||
                    goal.dependsOn.toSet() != active.dependsOn.toSet() ||
                    readKey(goal.objective) != readKey(active.objective))
        }
    }

    fun alternatives163(): List<Alternative> =
        if (control101 == null) emptyList() else readyAlternatives(choices163=true).map { offer(it, true) }

    private fun candidate(offer: Alternative): Subgoal61? {
        if (issued.none { it === offer } || pending.firstOrNull()?.id != offer.from) return null
        return readyAlternatives(offer.planning104).singleOrNull { it.id == offer.to && it.app == offer.app }
    }

    fun description163(offer: Alternative): String? =
        if (offer.planning104) candidate(offer)?.objective else null

    private fun switchesAfterPromotion(candidate: Subgoal61): Int {
        // Start at the current app, visit the candidate and return to the
        // postponed read. No other obligation changes position relative to its peers.
        val route = listOf(pending.first(), candidate) + pending.filterNot { it.id == candidate.id }
        return route.zipWithNext().count { (a, b) -> a.app != b.app }
    }

    // Only count goals whose last missing proof would be this candidate.
    // A predicted benefit is never entered into the evidence ledger.
    private fun newlyReady(candidate: Subgoal61): Int = pending.count { goal ->
        candidate.id in goal.dependsOn && goal.dependsOn.all { it == candidate.id || it in evidence }
    }

    fun alternative(planning104: Boolean): Alternative? {
        val ready = readyAlternatives()
        val adaptive = planning104 && control101 != null
        // Two independent reads in the same app may unlock different goals.
        // The first original candidate wins when both criteria tie.
        val selected = if (adaptive) ready.minWithOrNull(
            compareBy<Subgoal61> { switchesAfterPromotion(it) }.thenByDescending { newlyReady(it) }
        ) else ready.firstOrNull()
        return selected?.let { offer(it, adaptive) }
    }

    val alternativeApp get() = alternative(false)?.app

    fun defer(consume: (String) -> Boolean): Boolean {
        val offer = alternative(false) ?: return false
        return defer(offer, consume)
    }

    fun defer(offer: Alternative, consume: (String) -> Boolean): Boolean {
        val ready = candidate(offer) ?: return false
        issued.clear()
        if (!reserve { consume(ready.app) }) return false
        reordered = true
        postponed = pending.first().id
        pending.remove(ready)
        pending.add(0, ready)
        return true
    }

    // Checker checkpoint. Inconclusive evidence never releases a dependency.
    fun verify(app: String, observed: View60, fresh: View60?, move: Move60,
               pixelsVerified: Boolean = false, cited: Boolean = false): Boolean {
        val goal = current ?: return false
        if (reserving || awaitingView || helper104 && !cited || app != goal.app || fresh == null ||
            fresh.pkg != packages[app] || !Guard60.safe(fresh) ||
            goal.dependsOn.any { proof(goal,it) == null }) return false
        // Use the same read-only evidence on both sides of the checkpoint.
        // Never rebind a changed node ID for a gesture or a pixel decision.
        if (cited) {
            if (move != Move60("done", move.id)) return false
            val capture = ScreenReading60.capture(observed,move.id) ?: return false
            val result = capture.read(fresh) ?: return false
            return commitReading(goal,if(capture.timeSensitive) atObservation(result) else result)
        }
        val item = when (move.op) {
            "done" -> {
                if (move.box != null || move.value.isNotEmpty() || move.id.isBlank() ||
                    !Guard60.sameRead(observed, fresh)) return false
                // Identical observations can both be malformed. Require the
                // same local source proof even when no citation was requested.
                val witness = ScreenReading60.capture(observed,move.id) ?: return false
                if (witness.read(fresh)==null) return false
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
        if(Navigation61.requiresGroup104(fresh,item))return false
        val result = if (item == Navigation61.selected(fresh)) Navigation61.describe(fresh) else Guard60.spoken(item)
        return commitReading(goal,if(ScreenReading60.timeSensitive(item)) atObservation(result) else result)
    }

    private fun atObservation(value:String) = when {
        value.startsWith("Godzina ") || value=="Północ" -> "W chwili odczytu na ekranie widniała "+value.replaceFirstChar{it.lowercaseChar()}
        else -> "W chwili odczytu — $value"
    }

    private fun commitReading(goal:Subgoal61,result:String):Boolean {
        if (!safe(result)) return false
        issued.clear()
        if (helper104) intermediate = result else {
            evidence[goal.id] = result
            intermediate = null
        }
        pending.removeAt(0)
        if (postponed == goal.id) postponed = null
        uncertainImage = false
        return true
    }

    private fun position(): Resume63 {
        fun point(id: String) = originalOrder.indexOf(id) + 1
        return Resume63(pending.filter { it.id in originalOrder }.map { point(it.id) },
            evidence.keys.map(::point), postponed?.let(::point))
    }

    fun pause(): Boolean {
        if (paused || current == null) return false
        issued.clear()
        checkpoint = position()
        paused = true
        return true
    }

    fun resume(app: String): Boolean {
        if (reserving || !paused || current?.app != app || checkpoint != position()) return false
        paused = false
        return true
    }

    fun canObserve(app: String) = !paused && current?.app == app

    fun restore(runtime: Runtime60): Boolean {
        val saved = checkpoint ?: return !paused
        val goal = current ?: return false
        if (paused || position() != saved || goal.dependsOn.any { proof(goal,it) == null }) return false
        // The positional checkpoint omits auxiliary reads. Reserve room for
        // those too and keep prerequisites sealed until any new frame is live.
        return runtime.bindResume(packages.getValue(goal.app), saved, remaining) {
            if (!stopped && !paused && checkpoint === saved) checkpoint = null
        }
    }

    /** Historical observations only. Do not infer completion of a mutation. */
    fun report(): String {
        val summary = when (outcome) {
            Outcome61.COMPLETED -> if(reordered)"Wyniki w kolejności planu." else "Odczytałam kolejno."
            Outcome61.PARTIAL -> "Wynik częściowy. Liczba odczytów ${evidence.size} z ${originalOrder.size}."
            Outcome61.BLOCKED -> "Nie potwierdziłam żadnego odczytu."
            Outcome61.STOPPED -> return ""
        }
        val uncertainty = if (uncertainImage) " Odczyt z obrazu jest niepewny." else ""
        val readings = if (!reordered) evidence.values else originalOrder.mapIndexedNotNull { index,id ->
            evidence[id]?.let { "Punkt ${index+1}. $it" }
        }
        // Preserve the original value and punctuation. A duplicate full stop
        // formed a separate clip pronounced as a literal punctuation mark.
        return buildString {
            append(summary).append(uncertainty)
            for (value in readings) {
                if (lastOrNull() !in listOf('.', '!', '?', '…')) append('.')
                append(' ').append(value)
            }
        }
    }

    fun stop() {
        stopped = true
        issued.clear()
        stages96.clear()
        pending.clear()
        evidence.clear()
        helpers.clear()
        intermediate = null
        checkpoint = null
        postponed = null
        uncertainImage = false
    }
}
