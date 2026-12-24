package pl.accessos

// One short local cue per processing frame. The connection's reader supplies
// stages in order, never via asynchronous UI posts. Each timer captures its
// own turn, including a delayed analysis with no intervening speech frame.
internal class WaitVoice(
    private val schedule: (Long, () -> Unit) -> (() -> Unit),
    private val play: (String) -> Unit,
    private val delayMs: Long = 2000L
) {
    private class Turn {
        var stage = "check"
        var unschedule: (() -> Unit)? = null
    }

    private val gate = Any()
    private var pending: Turn? = null

    init { require(delayMs >= 0) }

    fun begin() {
        val turn = Turn()
        replace(turn)
        val remove = try {
            schedule(delayMs) { fire(turn) }
        } catch (_: RuntimeException) {
            // A missing timer must not take down the answer or a newer turn.
            synchronized(gate) { if (pending === turn) pending = null }
            return
        }
        // The timer may have run or been cancelled even before registration
        // returned. Never install an old cancellation handle on a new turn.
        synchronized(gate) {
            if (pending === turn) {
                turn.unschedule = remove
                return
            }
        }
        discard(remove)
    }

    fun stage(name: String) {
        when (name) {
            "check", "search", "compare", "details", "long" ->
                synchronized(gate) { pending?.stage = name }
        }
    }

    fun ready() = replace(null)
    fun cancel() = replace(null)

    private fun replace(next: Turn?) {
        val remove = synchronized(gate) {
            val current = pending
            pending = next
            current?.unschedule
        }
        if (remove != null) discard(remove)
    }

    private fun discard(remove: () -> Unit) {
        // Best effort only. Identity, not the scheduler, invalidates a callback.
        try { remove() } catch (_: RuntimeException) { }
    }

    private fun fire(turn: Turn) {
        synchronized(gate) {
            if (pending !== turn) return
            pending = null
            // Only a synchronous enqueue of preloaded PCM is allowed here.
            // ready/cancel cannot return between the check and this FIFO write.
            play(turn.stage)
        }
    }
}
