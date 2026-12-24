package pl.accessos

import android.os.Handler
import android.os.Looper

// One question, owned by the main looper. Call done on that same looper,
// after playback ends (including failure). Cancel before stopping the player.
internal class LocalTurn(
    private val deadline: Deadline,
    private val onCue: (done: () -> Unit) -> Unit
) {
    constructor(onCue: (done: () -> Unit) -> Unit) : this(Deadline { delay, fire ->
        val main = Handler(Looper.getMainLooper())
        val task = Runnable(fire)
        main.postDelayed(task, delay)
        return@Deadline { main.removeCallbacks(task) }
    }, onCue)

    private enum class Phase { NEW, WAITING, PLAYING, READY, CLOSED }
    private var phase = Phase.NEW
    private var disarm: (() -> Unit)? = null
    private var answer: (() -> Unit)? = null

    fun start() {
        if (phase != Phase.NEW) return
        phase = Phase.WAITING
        disarm = deadline.schedule(2_000L) {
            if (phase != Phase.WAITING) return@schedule
            disarm = null
            phase = Phase.PLAYING
            try {
                onCue(::cueEnded)
            } catch (failure: RuntimeException) {
                // A failed cue must not strand the answer. Preserve exceptions
                // thrown by the answer itself during synchronous completion.
                if (phase != Phase.PLAYING) throw failure
                cueEnded()
            }
        }
    }

    private fun cueEnded() {
        if (phase != Phase.PLAYING) return
        phase = Phase.READY
        answer?.let(::finish)
    }

    fun finish(block: () -> Unit) {
        when (phase) {
            Phase.CLOSED -> return
            Phase.PLAYING -> if (answer == null) answer = block
            else -> {
                cancel()
                block()
            }
        }
    }

    fun cancel() {
        phase = Phase.CLOSED
        answer = null
        disarm?.invoke()
        disarm = null
    }
}
