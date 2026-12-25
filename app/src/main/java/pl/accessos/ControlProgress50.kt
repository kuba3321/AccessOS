package pl.accessos

import android.os.Handler
import android.os.Looper

// Only service-owned stage identifiers may reach either output.
internal fun controlLabel50(text: String): String = when (text) {
    "listen" -> "Słucham"
    "start" -> "Zaczynam"
    "open" -> "Otwieram"
    "search" -> "Szukam"
    "scroll" -> "Przewijam"
    "back" -> "Wracam"
    "verify" -> "Sprawdzam wynik"
    "wait" -> "Czekam na odpowiedź"
    "error" -> "Wystąpił błąd"
    else -> "Sprawdzam"
}

private fun postCue(delay: Long, fire: () -> Unit): () -> Unit {
    val main = Handler(Looper.getMainLooper())
    val task = Runnable(fire)
    check(main.postDelayed(task, delay))
    return { main.removeCallbacks(task) }
}

// A spoken progress cue is allowed to finish. Losing the turn cancels any queued transition.
internal class ControlHandoff50 {
    private var next: (() -> Unit)? = null
    fun offer(audible: Boolean, action: () -> Unit) {
        check(next == null)
        if (audible) next = action else action()
    }
    fun completed(): Boolean {
        val action = next ?: return false
        next = null
        action()
        return true
    }
    fun cancel() { next = null }
}

// One instance per task, all calls on main. The owner stops active audio.
internal class ControlProgress50(
    private val schedule: (Long, () -> Unit) -> (() -> Unit),
    private val speak: (String) -> Unit
) {
    constructor(speak: (String) -> Unit) : this(::postCue, speak)

    private class Alarm { var cancel: (() -> Unit)? = null }
    private var pending: Alarm? = null
    private var started = false
    private var closed = false
    private var current = controlLabel50("start")
    private var last: String? = null

    fun start(alreadySpoke: Boolean = false) {
        if (started || closed) return
        started = true
        arm(if (alreadySpoke) 5_000 else 2_000)
    }

    fun stage(text: String) {
        if (!started || closed) return
        current = controlLabel50(text)
        if (pending == null) announce()
    }

    private fun arm(delay: Long) {
        val alarm = Alarm()
        pending = alarm
        try {
            alarm.cancel = schedule(delay) {
                if (pending === alarm) {
                    pending = null
                    announce()
                }
            }
        } catch (_: RuntimeException) {
            close()
        }
    }

    private fun announce() {
        if (closed || current == last) return
        last = current
        // Even a re-entrant stage update from the audio owner must wait.
        arm(5_000)
        if (closed) return
        try {
            speak("$current.")
        } catch (_: RuntimeException) {
            close()
        }
    }

    fun close() {
        closed = true
        val alarm = pending
        pending = null
        try { alarm?.cancel?.invoke() } catch (_: RuntimeException) {
            // A callback already removed from the queue cannot pass the identity check.
        }
    }
}
