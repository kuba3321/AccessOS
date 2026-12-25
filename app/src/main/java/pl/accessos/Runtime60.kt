// Copyright 2026 Google LLC (original ARTEMIS algorithms), Apache-2.0.
// AccessOS changes: Kotlin, one action per snapshot, transient structural history,
// positive evidence only, no generic tool execution. See assets/licenses/ARTEMIS060-NOTICE.txt.
// AccessOS 0.6.1 adds checkpoints, pause and alternate attempts. See ARTEMIS061-NOTICE.txt.
package pl.accessos

/** One bounded task on the control looper. The caller verifies consent and re-reads
 * the actual window (and pixels for a tap) immediately before dispatch or speech. */
internal class Runtime60(
    private val maxSteps: Int = 18,
    private val maxMs: Long = 150_000,
    private val now: () -> Long
) {
    // Fingerprints can veto a retry but can never establish freshness or prove success.
    private data class Page(val pkg: String, val dialog: Boolean, val width: Int, val height: Int, val nodes: List<Int>)
    private data class Edge(val op: String, val target: String = "", val box: Box60? = null)
    private data class Step(val page: Page, val edge: Edge, val action: String)

    private val start = now()
    private var stopped = false
    private var paused = false
    private var replans = 0
    private val attempts = mutableListOf<Step>()
    private val trail = ArrayDeque<String>()
    private var offered: View60? = null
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

    fun observe(view: View60): Boolean {
        if (!active() || attempts.size >= maxSteps || offered != null) return false
        val page = view.page()
        visual = requested == view.tree()
        requested = null
        offered = view
        val selected=Navigation61.selected(view)
        liveTab=selected?.let { it.id+" "+it.text.take(48) }
        // One observation before immediately undoing a verified tab change.
        // Match names, not recycled Android indices. A deliberate wait releases the edge.
        reverseId=transition?.let { (from,to) ->
            if(selected?.text==to) view.items.singleOrNull { it.verifiedTab && it.text==from }?.id else null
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
            "done", "read_image" -> "odczyt ${prior.action}"
            else -> "próba ${prior.action}"
        }
        if (trail.size == 8) trail.removeFirst()
        trail.addLast("${attempts.size}. $source, $operation — $effect".take(160))
        return true
    }

    fun allows(view: View60, move: Move60): Boolean {
        if (!active() || offered != view) return false
        val edge = resolve(view, move) ?: return false
        if (edge.op=="click" && edge.target==reverseId) return false
        if (edge.op == "done" || edge.op == "read_image" || edge.op == "abort") return true
        // As in the bounded Flash loop, reserve a final turn for the report.
        if (attempts.size + 1 >= maxSteps) return false
        if (edge.op == "vision") return !visual && attempts.lastOrNull()?.edge?.op != "vision"
        val page = view.page()
        val count = attempts.count { it.page == page && it.edge.repeats(edge) }
        return count < if (edge.op == "wait") 2 else 1
    }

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
        if (move.op == "done" || move.op == "read_image" || move.op == "abort") return stop()
        val edge = resolve(view, move) ?: return
        consume(view, edge, move.op)
    }

    private fun consume(view: View60, edge: Edge, action: String) {
        if (edge.op=="click") {
            val from=Navigation61.selected(view)
            val to=view.items.singleOrNull { it.verifiedTab && it.id==edge.target }
            if(from!=null && to!=null && from.text!=to.text)transition=from.text to to.text
        }
        attempts.add(Step(view.page(), edge, action))
        requested = if (edge.op == "vision") view.tree() else null
        offered = null
        visual = false
    }

    // Operator.resolve_target_element: disjoint targets by observed ID or visual box.
    private fun resolve(view: View60, move: Move60): Edge? {
        val (op, id, value, box) = move
        val swipe = op in setOf("swipe_left", "swipe_right", "swipe_up", "swipe_down")
        if (op == "tap" || op == "read_image" || swipe) {
            if (!visual || view.dialog || box == null || id.isNotEmpty()) return null
            if (box.left < 0 || box.top < 0 || box.left >= box.right || box.top >= box.bottom ||
                box.right > view.width || box.bottom > view.height) return null
            if (value.length > 180 || value.any { it.isISOControl() } || Guard60.privateText(value)) return null
            if (op != "tap") return if (value.isBlank()) null else Edge(op, box = box)
            val hit = view.hit(box) ?: return Edge("tap", box = box)
            return Edge("click", hit.id)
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
            "toggle", "click" -> Edge("click", id)
            "long", "up", "down", "left", "right", "set_text", "progress" -> Edge(op, id)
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

    fun history(): List<String> {
        val tab=liveTab?:return trail.toList()
        return trail.toList().takeLast(7)+"Otwarta zakładka $tab. done z tym id czyta zawartość strony. Jeśli konieczny powrót do poprzedniej zakładki, najpierw wait."
    }
    fun available(view:View60):View60{
        require(view==offered)
        val page=view.page()
        val used=attempts.filter{it.page==page}.map{it.edge}.toSet()
        return view.copy(items=view.items.map{i->
            i.copy(ops=i.ops.filter{op->!(op=="click" && i.id==reverseId) && Edge(if(op=="toggle")"click" else op,i.id) !in used})
        })
    }

    /** After a checked intermediate read, reserve at least one decision for the next goal. */
    fun advance(view: View60, move: Move60): Boolean {
        if (move.op != "done" && move.op != "read_image") return false
        if (attempts.size + 1 >= maxSteps || !allows(view, move)) return false
        consume(view, Edge(move.op), move.op)
        return true
    }

    /** A well-formed repeated proposal is discarded. Never dispatch it as a retry. */
    fun replan(view: View60, move: Move60): Boolean {
        if (!active() || view != offered || replans >= 2 || attempts.size + 1 >= maxSteps) return false
        val edge = resolve(view, move) ?: return false
        if (allows(view, move) || attempts.none { it.page == view.page() && it.edge.repeats(edge) }) return false
        replans++
        consume(view, Edge("replan"), move.op)
        return true
    }

    // Only an action awaiting confirmation, never a dispatched action, can be withdrawn.
    fun pause(unissued:Boolean=false): Boolean {
        if (!active()) return false
        paused = true
        if(unissued && offered==null && attempts.isNotEmpty()){
            val last=attempts.removeAt(attempts.lastIndex)
            attempts.add(Step(last.page,Edge("pause"),"pause"))
        }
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
        return true
    }

    fun stop() {
        stopped = true
        offered = null
        requested = null
        visual = false
        attempts.clear()
        liveTab=null
        transition=null
        reverseId=null
        trail.clear()
    }
}
