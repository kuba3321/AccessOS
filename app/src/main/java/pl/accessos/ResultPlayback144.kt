package pl.accessos

/**
 * One verified fragment. No network, tool dispatch, transcript storage or consent.
 * Main thread only. Every transition retires the previous start/finish callbacks.
 */
internal class ResultPlayback144(
    private val local: MilaEar,
    private val allowed: () -> Boolean,
    private val cut: () -> Unit,
    private val play: (text: String, done: (Boolean) -> Unit) -> Unit,
    private val schedule: (delayMs: Long, run: () -> Unit) -> Unit,
    private val ready: () -> Unit,
    private val done: (Boolean) -> Unit
) {
    private var epoch = 0
    private var closed = false
    private var monitor: Barge62? = null

    fun start(text: String) {
        if (closed || epoch != 0) return
        read(text)
    }

    private fun live(id: Int): Boolean {
        if (closed || epoch != id) return false
        if (!allowed()) finish(false)
        return !closed && epoch == id
    }

    private fun read(text: String) {
        val id = ++epoch
        if (!live(id)) return
        var started = false
        lateinit var prompt: Barge62
        prompt = Barge62(local, cut = {
            if (!closed && id == epoch) {
                cut()
                schedule(1_600L) { if (id == epoch && !closed) prompt.timeout() }
            }
        }, interrupted = { stop ->
            if (!closed && id == epoch) {
                monitor = null
                if (stop) finish(false) else pause(text)
            }
        }, done = { ok ->
            if (live(id)) {
                if (!ok && started) cut()
                finish(ok)
            }
        }, finalRead = true)
        monitor = prompt
        schedule(3_000L) { if (id == epoch && !started && !prompt.checking) finish(false) }
        prompt.watch(text) {
            if (!started && live(id)) {
                started = true
                play(text, prompt::finish)
            }
        }
    }

    private fun pause(text: String) {
        val id = ++epoch
        if (!live(id)) return
        play("Przerwałam. Po dwóch wibracjach możesz wznowić odczyt.") { ok ->
            if (!live(id)) return@play
            if (!ok) return@play finish(false)
            // Do not open the new recorder until the cue and its acoustic tail have ended.
            val tail = ++epoch
            schedule(600L) { if (live(tail)) listen(text) }
        }
    }

    private fun listen(text: String) {
        val id = ++epoch
        var opened = false
        schedule(12_000L) { if (!closed && id == epoch) finish(false) }
        local.start({
            if (!opened && live(id)) {
                opened = true
                ready()
            }
        }, {}, {}, { words ->
            if (live(id)) {
                if (!opened || !resumeFragment(words)) finish(false)
                else {
                    ++epoch
                    local.stop()
                    read(text)
                }
            }
        }, { if (id == epoch) finish(false) })
    }

    private fun finish(ok: Boolean) {
        if (closed) return
        close()
        done(ok)
    }

    fun close() {
        if (closed) return
        closed = true
        ++epoch
        monitor?.close()
        monitor = null
        local.stop()
    }
}
