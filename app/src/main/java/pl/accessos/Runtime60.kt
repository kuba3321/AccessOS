// Copyright 2026 Google LLC (original ARTEMIS algorithms), Apache-2.0.
// AccessOS changes: Kotlin, one action per snapshot, transient structural history,
// positive evidence only, no generic tool execution. See assets/licenses/ARTEMIS060-NOTICE.txt.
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
    private val attempts = mutableListOf<Step>()
    private val trail = ArrayDeque<String>()
    private var offered: View60? = null
    private var requested: View60? = null
    private var visual = false

    private fun active() = !stopped && now() - start in 0L until maxMs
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
        val operation = prior.action.substringBefore(' ')
        if (trail.size == 8) trail.removeFirst()
        trail.addLast("${attempts.size}. ${prior.page.pkg.take(64)} próba $operation — $effect".take(160))
        return true
    }

    fun allows(view: View60, move: Move60): Boolean {
        if (!active() || offered != view) return false
        val edge = resolve(view, move) ?: return false
        if (edge.op == "done" || edge.op == "abort") return true
        // As in the bounded Flash loop, reserve a final turn for the report.
        if (attempts.size + 1 >= maxSteps) return false
        if (edge.op == "vision") return !visual && attempts.lastOrNull()?.edge?.op != "vision"
        val page = view.page()
        val count = attempts.count { it.page == page && it.edge.repeats(edge) }
        return count < if (edge.op == "wait") 2 else 1
    }

    private fun Edge.repeats(other: Edge): Boolean {
        if (box == null || other.box == null) return this == other
        return box.coversCenter(other.box) || other.box.coversCenter(box)
    }

    private fun Box60.coversCenter(other: Box60): Boolean =
        other.left + (other.right - other.left) / 2 in left until right &&
            other.top + (other.bottom - other.top) / 2 in top until bottom

    /** Marks an attempt even when the device did not acknowledge a change. */
    fun sent(view: View60, move: Move60) {
        if (!allows(view, move)) return
        if (move.op == "done" || move.op == "abort") return stop()
        val edge = resolve(view, move) ?: return
        val action = when (move.op) {
            "tap" -> "tap obraz ${edge.target}"
            "open" -> "open"
            else -> "${move.op} ${move.id}".trimEnd()
        }
        attempts.add(Step(view.page(), edge, action))
        if (move.op == "vision") requested = view.tree()
        offered = null
        visual = false
    }

    // Operator.resolve_target_element: disjoint targets by observed ID or visual box.
    private fun resolve(view: View60, move: Move60): Edge? {
        val (op, id, value, box) = move
        if (op == "tap") {
            if (!visual || box == null || id.isNotEmpty() || value.isNotEmpty()) return null
            if (box.left < 0 || box.top < 0 || box.left >= box.right || box.top >= box.bottom ||
                box.right > view.width || box.bottom > view.height) return null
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

    fun history(): List<String> = trail.toList()

    fun stop() {
        stopped = true
        offered = null
        requested = null
        visual = false
        attempts.clear()
        trail.clear()
    }
}
