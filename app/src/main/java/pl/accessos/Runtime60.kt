// Copyright 2026 Google LLC (original ARTEMIS algorithms), Apache-2.0.
// AccessOS changes: Kotlin, one action per snapshot, transient structural history,
// positive evidence only, no generic tool execution. See assets/licenses/ARTEMIS060-NOTICE.txt.
// AccessOS 0.6.1 adds checkpoints, pause and alternate attempts. See ARTEMIS061-NOTICE.txt.
// AccessOS 0.6.2 keeps retry protection across branches and limits context to the live goal.
// AccessOS 0.6.3 adds task-local navigation hints and binds a resumed plan to a new observation.
package pl.accessos

/** One bounded task on the control looper. The caller verifies consent and re-reads
 * the actual window (and pixels for a tap) immediately before dispatch or speech. */
internal class Runtime60(
    private val maxSteps: Int = 18,
    private val maxMs: Long = 150_000,
    private val learning: Learning63 = Learning63.local,
    private val now: () -> Long
) {
    // Fingerprints can veto a retry but can never establish freshness or prove success.
    private data class Page(val pkg: String, val dialog: Boolean, val width: Int, val height: Int, val nodes: List<Int>)
    private data class Anchor(val role: String, val label: Int, val box: Box60)
    private data class Edge(val op: String, val target: String = "", val box: Box60? = null,
                            val anchor: Anchor? = null)
    private data class Step(val page: Page, val edge: Edge, val action: String)
    private data class Proposal(val window: Int, val revision: Long, val move: Move60)

    private var proposal: Proposal? = null
    private var via: Way63? = null
    private var route = Route63()
    private var postponedRoute: Route63? = null
    private var routeHint: String? = null
    private var offeredGrant: Grant61? = null

    private val start = now()
    private var stopped = false
    private var paused = false
    private var resuming = false
    private var resumedOffer = false
    private var checkpointHint: String? = null
    private var replans = 0
    private val attempts = mutableListOf<Step>()
    private val trail = ArrayDeque<String>()
    private var offered: View60? = null
    private var offeredAlternative: String? = null
    private var independent = false
    private var requested: View60? = null
    private var visual = false
    private var liveTab:String?=null
    private var transition:Pair<String,String>?=null
    private var reverseId:String?=null

    private fun withinDeadline() = !stopped && now() - start in 0L until maxMs
    private fun active() = !paused && withinDeadline()
    private fun View60.tree() = copy(items = items.filterNot { it.id.startsWith("o") })
    private fun View60.page() = Page(pkg, dialog, width, height, tree().items.map {
        val clock = it.ops.isEmpty() && (it.role == "TextClock" || it.role == "Chronometer")
        if (clock) it.copy(text = "").hashCode() else it.hashCode()
    })

    fun observe(view: View60, grant: Grant61? = null): Boolean {
        if (!active() || attempts.size >= maxSteps || offered != null) return false
        if (grant != null && grant.pkg != view.pkg) return false
        resumedOffer = resuming
        resuming = false
        val page = view.page()
        visual = requested == view.tree()
        requested = null
        offered = view
        offeredGrant = grant
        val first = attempts.indexOfFirst { it.page == page }
        val step = attempts.size + 1
        val link = via.takeIf { !resumedOffer && attempts.lastOrNull()?.page?.pkg == view.pkg }
        route.arrive(if (first < 0) step else first + 1, step, link)
        proposal = null
        via = null
        val selected=Navigation61.selected(view)
        liveTab=selected?.let { it.id+" "+it.text.take(48) }
        // One observation before immediately undoing a verified tab change.
        // Match names, not recycled Android indices. A deliberate wait releases the edge.
        reverseId=transition?.let { (from,to) ->
            if(selected?.text==to) view.items.singleOrNull { (it.verifiedTab || it.externalTab) && it.text==from }?.id else null
        }
        transition=null
        // ARTEMIS Operator's recent match and historical-state hint. Compare trees,
        // never claim that a screenshot or the result of an operation was verified.
        val prior = attempts.lastOrNull() ?: return true
        val match = attempts.indexOfLast { it.page == page }
        val effect = when {
            prior.page == page -> "bez zmiany drzewa"
            match >= 0 -> "powrót do widoku z kroku ${match + 1}"
            else -> "zmiana widoku"
        }
        // ARTEMIS Flash ScrubEdgeCompressor (context_compressor.py), text depth 1.
        // Freeze each past transition once. Only the live observation has UI indices.
        val source = if (prior.page.pkg == page.pkg) "ta sama aplikacja" else "zmiana aplikacji"
        val operation = when (prior.edge.op) {
            "replan" -> "odrzucono powtórkę ${prior.action}, wybierz inny krok"
            "pause" -> "pauza, odczytaj ponownie"
            "defer" -> "odłożono podcel, teraz niezależny odczyt"
            "done", "read_image" -> "odczyt ${prior.action}"
            else -> "próba ${prior.action}"
        }
        val alternate = when (prior.edge.op) {
            "pause", "done", "read_image", "replan", "vision", "defer" -> ""
            else -> if (match >= 0) ". Sprawdź odczyt lub wybierz inną drogę." else ""
        }
        if (trail.size == 8) trail.removeFirst()
        trail.addLast("${attempts.size}. $source, $operation — $effect$alternate".take(160))
        return true
    }

    fun allows(view: View60, move: Move60): Boolean {
        if (!active() || offered != view) return false
        val edge = resolve(view, move) ?: return false
        if (edge.op=="click" && edge.target==reverseId) return false
        if (edge.op in terminal) return true
        // As in the bounded Flash loop, reserve a final turn for the report.
        if (attempts.size + 1 >= maxSteps) return false
        if (edge.op == "vision") return !visual && attempts.lastOrNull()?.edge?.op != "vision"
        val page = view.page()
        val count = attempts.count { it.matches(page, edge) }
        return count < if (edge.op == "wait") 2 else 1
    }

    // A changed focus or an extra label may renumber a control. Its local signature
    // can block a second dispatch, never authorize one or count as evidence.
    private fun Item60.edge(op: String): Edge {
        val action = if (op == "toggle") "click" else op
        val anchor = if (!verifiedTab && !externalTab && (action == "click" || action == "long"))
            Anchor(role, text.hashCode(), box) else null
        return Edge(action, id, anchor = anchor)
    }

    private fun Step.matches(here: Page, next: Edge): Boolean =
        page == here && edge.repeats(next) ||
            page.pkg == here.pkg && edge.op == next.op && next.anchor != null && edge.anchor == next.anchor

    private fun Edge.repeats(other: Edge): Boolean {
        if (box == null || other.box == null) return this == other
        return op == other.op && (box.coversCenter(other.box) || other.box.coversCenter(box))
    }

    private fun Box60.coversCenter(other: Box60): Boolean =
        other.left + (other.right - other.left) / 2 in left until right &&
            other.top + (other.bottom - other.top) / 2 in top until bottom

    /** Marks an attempt even when the device did not acknowledge a change. */
    fun sent(view: View60, move: Move60) {
        if (!allows(view, move)) return
        if (move.op in terminal) return stop()
        val edge = resolve(view, move) ?: return
        consume(view, edge, move.op)
        proposal = Proposal(view.window, view.revision, move.copy(value = ""))
    }

    /** Receipt for the just-issued proposal. The NEXT observation supplies the destination. */
    fun accepted(view: View60, move: Move60) {
        val ticket = proposal ?: return
        if (!active() || offered != null || ticket.window != view.window || ticket.revision != view.revision) return
        val step = attempts.lastOrNull() ?: return
        // A grounded visual tap can reach the actuator as a native click on just that node.
        val nativeTap = step.action == "tap" && step.edge.op == "click" && move == Move60("click", step.edge.target)
        if (step.page != view.page() || !nativeTap && ticket.move != move.copy(value = "")) return
        proposal = null
        if (move.op == "toggle") return
        val motion = motions[step.edge.op] ?: return
        via = Way63(motion, view.items.indexOfFirst { it.id == step.edge.target })
    }

    private fun consume(view: View60, edge: Edge, action: String) {
        if (edge.op=="click") {
            val from=Navigation61.selected(view)
            val to=view.items.singleOrNull { (it.verifiedTab || it.externalTab) && it.id==edge.target }
            if(from!=null && to!=null && from.text!=to.text)transition=from.text to to.text
        }
        attempts.add(Step(view.page(), edge, action))
        requested = if (edge.op == "vision") view.tree() else null
        offered = null
        offeredGrant = null
        routeHint = null
        resumedOffer = false
        checkpointHint = null
        offeredAlternative = null
        liveTab = null
        visual = false
    }

    // Operator.resolve_target_element: disjoint targets by observed ID or visual box.
    private fun resolve(view: View60, move: Move60): Edge? {
        val (op, id, value, box) = move
        val swipe = op in setOf("swipe_left", "swipe_right", "swipe_up", "swipe_down")
        if (op == "tap" || op == "read_image" || op == "read_chart" || op == "drag_slider" || swipe) {
            if (!visual || view.dialog || box == null || id.isNotEmpty()) return null
            if (box.left < 0 || box.top < 0 || box.left >= box.right || box.top >= box.bottom ||
                box.right > view.width || box.bottom > view.height) return null
            if (value.length > 180 || value.any { it.isISOControl() } || Guard60.privateText(value)) return null
            if (op != "tap") return if (value.isBlank()) null else Edge(op, box = box)
            val hit = view.hit(box) ?: return Edge("tap", box = box)
            return hit.edge("click")
        }
        if (box != null) return null
        if (op == "open") return if (id.isEmpty() && value.isNotBlank()) Edge(op, value) else null
        if (op == "set_text" || op == "progress") {
            if (value.isBlank()) return null
        } else if (value.isNotEmpty()) return null
        if (id.isEmpty()) return when (op) {
            "wait", "back", "home", "abort", "vision" -> Edge(op)
            else -> null
        }
        val item = view.items.singleOrNull { it.id == id } ?: return null
        // Missing or ambiguous evidence remains inconclusive, never success.
        if (op == "done") return if (item.text.isNotBlank() || item.state.isNotBlank()) Edge(op, id) else null
        if (op !in item.ops) return null
        return when (op) {
            "toggle", "click", "long", "up", "down", "left", "right", "set_text", "progress" -> item.edge(op)
            else -> null
        }
    }

    // Explorer hit test for retry suppression only. Android right/bottom are exclusive.
    private fun View60.hit(box: Box60): Item60? {
        return items.filter { item ->
            item.box.coversCenter(box) &&
                ("click" in item.ops || "toggle" in item.ops)
        }.minByOrNull { item ->
            val b = item.box
            (b.right.toLong() - b.left) * (b.bottom.toLong() - b.top)
        }
    }

    // Derive routing from the same observation and edge record used by the local
    // checker. No interpretation of app strings, the user's words or trail prose.
    fun progress70(remaining:Int, completed:Int):String {
        val page = checkNotNull(offered).page()
        val last = attempts.lastOrNull()
        val blocked = last != null && (last.edge.op == "replan" ||
            last.edge.op !in setOf("vision","defer","pause","read_image","done") &&
                last.page == page)
        return Progress70.encode(remaining,completed,blocked,replans,resumedOffer || checkpointHint != null)
    }

    fun history(includeTab:Boolean=true): List<String> {
        val lines = trail.toMutableList()
        checkpointHint?.let { lines += it }
        routeHint?.let { lines += it }
        if(includeTab)liveTab?.let { lines += "Otwarta zakładka $it. done z tym id czyta zawartość strony. Jeśli konieczny powrót do poprzedniej zakładki, najpierw wait.".take(160) }
        return lines.takeLast(8)
    }
    // Narrow the controller's offer only. A visual target is checked again once known.
    fun availableOps(view: View60, ops: Set<String>): Set<String> {
        if (!active() || offered != view) return emptySet()
        val available = ops.filterTo(linkedSetOf()) { op ->
            when (op) {
                "wait", "back", "home", "vision" -> allows(view, Move60(op))
                "read_chart" -> visual && !view.dialog
                "tap", "drag_slider", "swipe_up", "swipe_down", "swipe_left", "swipe_right" ->
                    visual && !view.dialog && attempts.size + 1 < maxSteps
                else -> true
            }
        }
        offeredGrant?.let { grant ->
            val back = "back" in available && grant.allows("back") && reverseId == null
            routeHint = route.hint(choices(view, grant), back, learning)
        }
        return available
    }

    // Generate hints only from this offer. The packet and the controller check it again.
    private fun choices(view: View60, grant: Grant61): Map<Way63, String> {
        if (grant.mode == Access61.READ || view.dialog) return emptyMap()
        val visible = Disclosure62.exposed(view).mapTo(mutableSetOf()) { it.id }
        val result = linkedMapOf<Way63, String>()
        available(view).items.forEachIndexed { index, item ->
            if (item.id !in visible || !nodeId.matches(item.id)) return@forEachIndexed
            val original = view.items[index]
            for (op in item.ops) {
                if (op !in nodeMotions || !grant.allows(op) ||
                    Guard60.classify(original, op, grant, view) == Decision60.DENY ||
                    op == "click" && !Guard60.distinct(view, original)) continue
                result[Way63(motions.getValue(op), index)] = "$op ${item.id}"
            }
        }
        return result
    }

    fun available(view: View60): View60 {
        require(view == offered)
        val page = view.page()
        val canAct = active() && attempts.size + 1 < maxSteps
        return view.copy(items = view.items.map { item ->
            item.copy(ops = item.ops.filter { op ->
                val edge = item.edge(op)
                canAct && !(edge.op == "click" && item.id == reverseId) && attempts.none { it.matches(page, edge) }
            })
        })
    }

    // The operator may yield to exactly one alternative offered on this observation.
    // Share the replan budget and reserve at least one read for every open milestone.
    private fun canDefer(remaining: Int) = active() && offered?.dialog == false &&
        replans < 2 && remaining >= 2 && attempts.size + 1 + remaining <= maxSteps

    fun offerDefer(alias: String?, remaining: Int): String? {
        offeredAlternative = alias?.takeIf { canDefer(remaining) }
        return offeredAlternative
    }

    fun defer(view: View60, alias: String, remaining: Int): Boolean {
        if (offered != view || offeredAlternative != alias || !canDefer(remaining)) return false
        replans++
        consume(view, Edge("defer"), "defer")
        independent = true
        postponedRoute = route
        route = Route63()
        trail.clear()
        return true
    }

    /** After a checked intermediate read, reserve at least one decision for the next goal. */
    fun advance(view: View60, move: Move60): Boolean {
        if (move.op != "done" && move.op != "read_image") return false
        if (attempts.size + 1 >= maxSteps || !allows(view, move)) return false
        val action = if (independent) "${move.op}, wróć do odłożonego celu inną drogą" else move.op
        consume(view, Edge(move.op), action)
        route = postponedRoute ?: Route63()
        postponedRoute = null
        independent = false
        trail.clear()
        return true
    }

    /** A well-formed repeated proposal is discarded. Never dispatch it as a retry. */
    fun replan(view: View60, move: Move60): Boolean {
        if (!active() || view != offered || replans >= 2 || attempts.size + 1 >= maxSteps) return false
        val edge = resolve(view, move) ?: return false
        val page = view.page()
        if (allows(view, move) || attempts.none { it.matches(page, edge) }) return false
        replans++
        consume(view, Edge("replan"), move.op)
        return true
    }

    // Only an action awaiting confirmation, never a dispatched action, can be withdrawn.
    fun pause(unissued:Boolean=false): Boolean {
        if (!active()) return false
        paused = true
        if (unissued && proposal != null && offered == null && attempts.isNotEmpty()) {
            val last=attempts.removeAt(attempts.lastIndex)
            attempts.add(Step(last.page,Edge("pause"),"pause"))
            transition = null
        }
        proposal = null
        via = null
        offered?.let { consume(it, Edge("pause"), "pause") }
        requested = null
        visual = false
        return true
    }

    fun prepareCapture(fresh:View60):Boolean {
        if(!active()||offered!=null||fresh.dialog||!Guard60.safe(fresh))return false
        requested=fresh.tree()
        return true
    }
    fun resume(): Boolean {
        if (!paused || !withinDeadline() || attempts.size >= maxSteps) return false
        paused = false
        resuming = true
        return true
    }

    fun bindResume(pkg: String, point: Resume63): Boolean {
        val view = offered ?: return false
        if (!active() || !resumedOffer || view.pkg != pkg || !Guard60.safe(view)) return false
        checkpointHint = point.hint()
        resumedOffer = false
        return true
    }

    fun stop() {
        stopped = true
        offeredGrant = null
        proposal = null
        via = null
        routeHint = null
        route = Route63()
        postponedRoute = null
        checkpointHint = null
        resumedOffer = false
        resuming = false
        offered = null
        offeredAlternative = null
        independent = false
        requested = null
        visual = false
        attempts.clear()
        liveTab=null
        transition=null
        reverseId=null
        trail.clear()
    }

    private companion object {
        val terminal = setOf("done", "read_image", "read_chart", "abort")
        val motions = Motion63.entries.associateBy { it.name.lowercase() }
        val nodeMotions = setOf("click", "up", "down", "left", "right")
        val nodeId = Regex("""n\d{2,3}""")
    }
}
