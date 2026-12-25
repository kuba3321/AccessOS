package pl.accessos

// One task. All entry points and callbacks, including the planner's reply, run on the main
// thread. The planner and the scheduler must return immediately. STOP never waits for either.
internal class NavEngine(
    private val surface: NavSurface,
    private val plan: (NavFrame, (NavStep?) -> Unit) -> Unit,
    private val launch: (NavSnapshot) -> Boolean,
    private val later: (Long, () -> Unit) -> Unit,
    private val status: (String) -> Unit,
    private val finish: (Boolean, String) -> Unit
) {
    var evidence: NavSnapshot? = null
        private set
    private var started = false
    private var active = false
    private var generation = 0L
    private val attempted = mutableSetOf<Pair<NavFrame, NavStep>>()

    fun start() {
        if (started) return
        started = true
        active = true
        guarded {
            status("Sprawdzam ekran")
            if (!active) return@guarded
            val first = surface.snapshot()
            if (first == null) changed() else ask(first)
        }
    }

    fun stop() {
        evidence = null
        started = true
        active = false
        ++generation
        attempted.clear()
    }

    private fun end(message: String, proof: NavSnapshot? = null) {
        if (!active) return
        stop()
        evidence = proof
        finish(proof != null, message)
    }

    private fun changed() = end("Ekran się zmienił lub jest niedostępny. Zatrzymuję nawigację.")

    private inline fun guarded(block: () -> Unit) {
        if (!active) return
        try {
            block()
        } catch (_: RuntimeException) {
            end("Nie udało się bezpiecznie sprawdzić ekranu.")
        }
    }

    private fun ask(view: NavSnapshot) {
        if (!active) return
        if (!NavPolicy.valid(view.frame) || view.window < 0) return changed()
        status("Analizuję ekran")
        if (!active) return
        val ticket = ++generation
        // Never allow a mutable planner-side list to alter the local evidence.
        plan(view.frame.copy(nodes = view.frame.nodes.toList())) { step ->
            if (active && generation == ticket) {
                ++generation
                guarded { apply(view, step) }
            }
        }
        if (active && generation == ticket) watch(ticket, view, 75)
    }

    private fun watch(ticket: Long, view: NavSnapshot, remaining: Int) {
        later(400L) {
            if (active && generation == ticket) guarded {
                when {
                    !surface.stillCurrent(view) -> changed()
                    remaining <= 1 -> end("Zbyt długo czekam na decyzję. Zatrzymuję nawigację.")
                    else -> watch(ticket, view, remaining - 1)
                }
            }
        }
    }

    private fun apply(view: NavSnapshot, step: NavStep?) {
        val frame = view.frame
        if (step == null || step.op == "abort") return end("Nie udało mi się ustalić bezpiecznego kroku.")
        if (!NavPolicy.permits(frame, step)) return end("Ta czynność nie jest dozwolona na bieżącym ekranie.")
        if (step.op != "done" && (attempted.size >= 8 || !attempted.add(frame to step))) {
            return end("Nie widzę dalszej drogi. Zatrzymuję nawigację.")
        }
        status(when (step.op) {
            "launch" -> "Otwieram aplikację"
            "scroll" -> "Przewijam"
            "click" -> "Otwieram szczegóły"
            else -> "Sprawdzam odpowiedź"
        })
        if (!active) return
        if (!surface.recheck(view)) return changed()
        if (!active) return
        if (step.op == "done") {
            // The answer is a fresh, visible source label, never arbitrary planner prose.
            return end(frame.nodes.single { it.id == step.id }.text, proof = view)
        }
        val accepted = if (step.op == "launch") launch(view) else surface.perform(view, step)
        if (!active) return
        if (!accepted) return end("Nie udało się wykonać kroku. Zatrzymuję nawigację.")
        if (active) verify(view, null, if (step.op == "launch") 46 else 15)
    }

    // Android can accept an action before its effect is visible. Never repeat the action.
    // Wait for two matching changed snapshots. Opening is the only permitted window change.
    private fun verify(before: NavSnapshot, candidate: NavSnapshot?, remaining: Int) {
        val ticket = ++generation
        // Android 16 can expose two identical scaled trees mid-launch. Skip the first
        // transition frames, then still require matching window, geometry and revision.
        val delay = when {
            before.frame.opened -> 120L
            remaining == 46 -> 600L
            candidate != null && remaining >= 42 -> 420L
            else -> 120L
        }
        later(delay) {
            if (active && generation == ticket) guarded {
                if (remaining == (if (before.frame.opened) 15 else 46)) status("Sprawdzam wynik")
                if (!active) return@guarded
                val after = surface.snapshot()
                if (!active) return@guarded
                if (!before.frame.opened && after != null && !after.frame.opened && after.window != before.window) {
                    return@guarded changed()
                }
                val expectedWindow = if (before.frame.opened) before.window else candidate?.window
                if (expectedWindow != null && (after?.window != expectedWindow || !after.frame.opened)) {
                    return@guarded changed()
                }
                val next = after?.takeIf { it.frame.opened && it.frame.nodes != before.frame.nodes }
                when {
                    next != null && next == candidate -> ask(next)
                    remaining <= 1 -> end("Nie udało się potwierdzić zmiany ekranu.")
                    else -> verify(before, next, remaining - 1)
                }
            }
        }
    }
}
