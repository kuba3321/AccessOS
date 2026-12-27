package pl.accessos

import java.util.concurrent.Executor

sealed interface Heard {
    data class Words(val text: String) : Heard
    data object Silence : Heard
    data object Unclear : Heard
    data object Unavailable : Heard
}

// Calls and callbacks are serialized on the UI thread. Cancellation is silent.
interface Microphone {
    fun listen(ready: () -> Unit, result: (Heard) -> Unit)
    fun cancel()
}

interface Voice {
    // started follows playback progress. done(true) means the whole fragment finished.
    fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit)
    fun stop()
}

interface VoiceEngine {
    val microphone: Microphone
    val voice: Voice
}

// One handle per listen. Start and stop run off the UI thread. The lock prevents
// a late stop from touching a released recorder, even when STOP races its start.
internal class Capture(private val stopper: Executor, private val local: Handoff91.Ticket?) {
    constructor(stopper: Executor) : this(stopper, null)

    private val permit = if (local == null) Handoff91.audio.permit() else null
    @Volatile private var stopped = false
    val cancelled get() = stopped || if (local == null) !Handoff91.audio.valid(permit) else !Handoff91.audio.localAllowed(local)

    // stopRecording() only halts reads. AudioRecord.release() is the barrier.
    inline fun <T> useRecorder(open: () -> T, release: (T) -> Unit, record: (T) -> Unit) {
        val lease = (if (local == null) Handoff91.audio.reserve(permit, ::cancel)
            else Handoff91.audio.reserveLocal(local, ::cancel)) ?: return
        var released = true
        try {
            val input = open()
            try {
                if (!cancelled) record(input)
            } finally {
                stopRecording()
                released = runCatching { release(input) }.isSuccess
                check(released)
            }
        } finally { lease.released(released) }
    }

    private var stop: (() -> Unit)? = null

    @Synchronized fun start(begin: () -> Unit, end: () -> Unit): Boolean {
        if (cancelled) return false
        begin()
        stop = end
        return !cancelled
    }

    fun cancel() {
        if (stopped) return
        stopped = true
        stopper.execute { stopRecording() }
    }

    @Synchronized fun stopRecording() {
        val end = stop ?: return
        stop = null
        runCatching { end() }
    }
}

// First non-silent PCM frame, with the same amplitude threshold as the emulator probe.
internal fun firstSignal(pcm: ShortArray): Int =
    pcm.indexOfFirst { it.toInt() !in -60..60 }.also { check(it >= 0) }

// A public demo may begin on a speaker. Keep the first known route across
// all clips in a turn, including synthesis gaps without an AudioTrack.
internal class TurnRoute {
    @Volatile private var expected: Set<Int>? = null
    val established get() = expected != null

    @Synchronized fun changed(outputs: Set<Int>): Boolean {
        val previous = expected
        if (previous != null) return previous != outputs
        if (outputs.isNotEmpty()) expected = outputs
        return false
    }

    fun removed(id: Int) = expected?.contains(id) == true
}

// Only the synthesis worker reads active off the UI thread.
internal class ClipPlayback(
    private val started: () -> Unit,
    private val done: (Boolean) -> Unit,
    private val route: TurnRoute = TurnRoute()
) {
    @Volatile var active = true
        private set
    var began = false
        private set
    private var hasRoute = false
    // A second track may provisionally return no route while it is starting.
    // Do not acknowledge progress once the first signal is due unless it matches.
    val missingRoute get() = route.established && !hasRoute

    fun position(framesPlayed: Int, firstSignal: Int) {
        if (active && !began && framesPlayed > firstSignal) {
            began = true
            started()
        }
    }

    // A newly started AudioTrack can transiently have no route.
    fun routeChanged(outputs: Set<Int>): Boolean {
        if (!active) return false
        if (outputs.isEmpty() && !hasRoute) return false
        hasRoute = true
        return route.changed(outputs)
    }

    fun marker(frames: Int, firstSignal: Int, checkRoute: () -> Unit) {
        if (!active) return
        checkRoute()
        // A short clip can end before the UI processes the first progress check.
        // Both callbacks below recheck active in case the route or start triggered STOP.
        position(frames, firstSignal)
        finish(true)
    }

    fun cancel() { active = false }

    fun finish(success: Boolean) {
        if (!active) return
        active = false
        done(success && began)
    }
}

internal fun localPlaybackDeadline101(samples:Int,rate:Int):Long {
    require(samples>0 && rate>0)
    return ((samples*1000L+rate-1)/rate+5000L).coerceIn(8000L,120000L)
}
