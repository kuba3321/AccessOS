package pl.accessos

// Identity, not the contents of the transcript, is the one-use capability.
// Avoid data classes: their default toString would expose the transcription.
internal class Voice61Turn(val text: String, val pending: String?, val paused: Boolean,
    val overlap: Boolean = false)

internal fun emergencyVoice61(text: String): Boolean =
    text.trim().trimEnd('.', '!').equals("stop", ignoreCase = true)

internal class Voice61Limits(private val now: () -> Long) {
    private var end: Long? = null
    fun begin() { if (end == null) end = now() + 150_000L }
    fun live() = end?.let { now() < it } == true

    companion object {
        fun mayOpen(visible: Boolean, consent: Boolean, mic: Boolean, unlocked: Boolean, scribe: Boolean) =
            visible && consent && mic && unlocked && scribe
    }
}

/**
 * The capture thread calls detect before its first outbound audio frame. The main thread
 * owns every other transition. No lock is held while calling Android, the network or UI.
 */
internal class Voice61Gate {
    class Input(val pending: String?, val paused: Boolean)
    private var current: Input? = null
    private var awaiting: Voice61Turn? = null
    private var closed = false
    @Volatile var blocked = false
        private set

    @Synchronized fun arm(pending: String?, paused: Boolean): Input? {
        if (closed || blocked) return null
        return Input(pending?.takeUnless { paused || it.isBlank() }, paused).also { current = it }
    }

    @Synchronized fun mute(): Boolean {
        if (closed || blocked) return false
        current = null
        return true
    }

    @Synchronized fun detect(input: Input): Boolean {
        if (closed || blocked || current !== input) return false
        blocked = true
        return true
    }

    @Synchronized fun finish(input: Input, text: String): Voice61Turn? {
        if (closed || !blocked || current !== input) return null
        current = null
        return Voice61Turn(text, input.pending, input.paused).also { awaiting = it }
    }

    @Synchronized fun propose(text: String): Voice61Turn? {
        if (closed || blocked || current != null || awaiting != null) return null
        blocked = true
        return Voice61Turn(text, null, paused = true, overlap = true).also { awaiting = it }
    }

    @Synchronized fun resolve(turn: Voice61Turn, action: String): String? {
        if (closed || awaiting !== turn) return null
        awaiting = null
        blocked = false
        if (turn.text.isBlank()) return "unclear"
        if (turn.overlap) return when (action) {
            "correct", "cancel", "pause", "status" -> action
            else -> "unclear"
        }
        return when (action) {
            "confirm", "reject" -> if (turn.pending != null && !turn.paused) action else "unclear"
            "resume" -> if (turn.paused) action else "unclear"
            "pause", "status", "correct", "cancel" -> action
            else -> "unclear"
        }
    }

    @Synchronized fun close() {
        closed = true
        blocked = true
        current = null
        awaiting = null
    }
}
