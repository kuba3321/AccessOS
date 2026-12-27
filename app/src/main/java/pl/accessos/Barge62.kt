package pl.accessos

/**
 * One prompt, on the main thread. Production uses the offline MilaListen only.
 * Without a separately authorised proposal channel the controller can
 * receive only STOP or pause. Neither path can authorise an action.
 */
internal class Barge62(
    private val local: MilaEar,
    private val cut: () -> Unit,
    private val interrupted: (stop: Boolean) -> Unit,
    private val done: (Boolean) -> Unit,
    private val overlap: Voice63? = null,
    private val finalRead: Boolean = false
) {
    private var listening = false
    private var retired = false
    private var finished = false
    var checking = false
        private set

    fun watch(text: String, ready: () -> Unit = {}) {
        if (retired || listening) return
        listening = true
        local.speaking(text)
        // MilaDialog requires independent words and AEC before releasing speech.
        // A provisional hypothesis can cut sound, never decide an action.
        local.start({ if (!retired && !checking) ready() }, {}, ::silence, { words ->
            silence()
            settle(words)
        }, {
            if (checking) timeout()
            else if (finalRead && !retired) finish(false)
            else close()
        })
    }

    private fun silence() {
        if (retired || checking) return
        checking = true
        cut()
    }

    fun timeout() = settle(null)

    private fun settle(words: String?) {
        if (retired || !checking) return
        finished = true
        close()
        // MilaDialog has already checked the complete utterance against the clip.
        // A local STOP during progress must not rearm the recorder via pause.
        val stop = if (words.isNullOrBlank()) finalRead else milaStop(words) || emergencyVoice61(words)
        if (stop) interrupted(true)
        else if (words == null || overlap?.offer(words) != true) interrupted(false)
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
