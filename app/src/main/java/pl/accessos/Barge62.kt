package pl.accessos

/**
 * One prompt, on the main thread. Production uses the offline MilaListen only.
 * The controller can receive STOP or pause, never words, consent or a new goal.
 */
internal class Barge62(
    private val local: MilaEar,
    private val cut: () -> Unit,
    private val interrupted: (stop: Boolean) -> Unit,
    private val done: (Boolean) -> Unit
) {
    private var listening = false
    private var retired = false
    private var finished = false
    var checking = false
        private set

    fun watch(text: String) {
        if (retired || listening) return
        listening = true
        local.speaking(text)
        // MilaDialog requires stable independent words and AEC for general speech.
        // A provisional hypothesis can cut sound, never decide an action.
        local.start({}, {}, ::silence, { words ->
            silence()
            settle(emergencyVoice61(words))
        }, { if (checking) timeout() else close() })
    }

    private fun silence() {
        if (retired || checking) return
        checking = true
        cut()
    }

    fun timeout() = settle(false)

    private fun settle(stop: Boolean) {
        if (retired || !checking) return
        finished = true
        close()
        interrupted(stop)
    }

    // Retiring the microphone when a task ends must not swallow the completion
    // of an uncut progress prompt. A cut prompt will never get a player callback.
    fun close() {
        if (retired) return
        retired = true
        if (listening) {
            local.stop()
            local.speaking(null)
        }
        if (checking && !finished) {
            finished = true
            done(false)
        }
    }

    fun finish(ok: Boolean) {
        if (finished || checking) return
        finished = true
        close()
        done(ok)
    }
}

internal class Voice62Tail(private val now: () -> Long) {
    private var until = 0L
    fun played() { until = now() + 600L }
    fun remaining() = (until - now()).coerceAtLeast(0L)
}
