package pl.accessos

import android.os.Handler
import android.os.Looper

// Keep only service-owned wording, never the input or a proposed result.
private class Cue50(val label:String, val status:String="$label.")

private fun controlCue50(text: String): Cue50 = when (text) {
    "listen" -> Cue50("Słucham")
    "reading" -> Cue50("Czytam")
    "start" -> Cue50("Zaczynam", "Przygotowuję zadanie.")
    "open" -> Cue50("Otwieram", "Otwieram aplikację.")
    "search" -> Cue50("Szukam", "Szukam kolejnego kroku.")
    "scroll" -> Cue50("Przewijam", "Przewijam ekran.")
    "back" -> Cue50("Wracam", "Wracam do poprzedniego widoku.")
    "verify" -> Cue50("Sprawdzam wynik", "Sprawdzam aktualny widok.")
    "wait" -> Cue50("Czekam na odpowiedź", "Czekam na zmianę ekranu.")
    "error" -> Cue50("Wystąpił błąd")
    else -> Cue50("Sprawdzam", "Sprawdzam ekran.")
}

internal fun controlLabel50(text: String): String = controlCue50(text).label

// Status is requested by the user. Pending consent and verification take
// precedence over the last confirmed transition. Never speak a proposed value.
internal fun controlStatus50(app:String,completed:Int,paused:Boolean,confirming:Boolean,
                             verifying:Boolean,progress:String?):String = buildString {
    append("Aplikacja ").append(app).append(". ")
    if (completed > 0) append("Potwierdzone odczyty: ").append(completed).append(". ")
    append(when {
        paused -> if (confirming || verifying) "Zadanie wstrzymane."
            else "Zadanie wstrzymane. Możesz poprosić o wznowienie."
        confirming -> "Czekam na Twoją decyzję."
        verifying -> "Sprawdzam skutek czynności."
        else -> progress ?: "Sprawdzam ekran."
    })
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
    val waiting: Boolean get() = next != null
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
    private val justListening: () -> Boolean = { false },
    private val speak: (String) -> Unit
) {
    constructor(speak: (String) -> Unit) : this(::postCue, speak = speak)
    companion object {
        fun duringNavigation(justListening:()->Boolean, speak:(String)->Unit) =
            ControlProgress50(::postCue, justListening, speak)
    }
    private var deferred = false

    private class Alarm { var cancel: (() -> Unit)? = null }
    private var pending: Alarm? = null
    private var started = false
    private var closed = false
    private var current = controlCue50("start")
    private var last: String? = null

    // On demand only. Reading the stage never consumes or reschedules a cue.
    fun currentStatus156():String? = if (started && !closed) current.status else null

    fun start(alreadySpoke: Boolean = false) {
        if (started || closed) return
        started = true
        arm(if (alreadySpoke) 5_000 else 2_000)
    }

    fun stage(text: String, dispatching:Boolean=false) {
        if (!started || closed) return
        current = controlCue50(text)
        // An expired timer must not open a voice cue on the call stack
        // between a navigation decision and holdWindow(). Let the same
        // looper finish dispatch first, then recheck the current voice state.
        if (pending == null) {
            if (dispatching) arm(0) else announce()
        }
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
        if (closed || current.label == last) {
            deferred = false
            return
        }
        // A newly opened input may hold the beginning of a word in the VAD
        // pre-roll. Defer only the progress cue, never execution or STOP.
        if (justListening()) {
            // If input is still opening at the second deadline, skip that
            // announcement. A future cue must reflect the then-current stage.
            if (deferred) {
                deferred = false
                return arm(5_000)
            }
            deferred = true
            return arm(1_200)
        }
        deferred = false
        last = current.label
        // Even a re-entrant stage update from the audio owner must wait.
        arm(5_000)
        if (closed) return
        try {
            speak("${current.label}.")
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
