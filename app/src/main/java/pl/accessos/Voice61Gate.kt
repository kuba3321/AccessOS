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
 * The worker reports sample pickup and onset, then claims speech before its
 * first outbound frame. No lock is held while calling Android, the network or UI.
 */
internal class Voice61Gate(private val synthetic: Boolean = false) {
    class Input(val pending: String?, val paused: Boolean)
    private var current: Input? = null
    // A loud frame is not consent or permission to transmit. While the final
    // passive answer is arriving, only an already started VAD run may finish.
    private var candidate = false
    private var answerArrived = false
    // Optional progress speech must not cut off the first 28 frames. A QA
    // input may have been open on silence long before its one clip arrives.
    private var initialFrames = 0
    private var sampling: Input? = null

    @Synchronized fun checkedFrame(input: Input) {
        if (current === input && initialFrames < 28) initialFrames++
    }

    @Synchronized fun justListening() = !closed && current != null &&
        (initialFrames < 28 || sampling != null || consideringSpeech())

    // Only delays progress. Never treats taking a sample as a VAD onset,
    // extends a pending decision, or blocks STOP and real window changes.
    @Synchronized fun beginSample(input: Input): Boolean {
        if (!synthetic || closed || blocked || current !== input || answerArrived || sampling != null) return false
        sampling = input
        return true
    }

    @Synchronized fun endSample(input: Input, supplied: Boolean) {
        if (sampling !== input) return
        sampling = null
        if (supplied && current === input) initialFrames = 0
    }

    @Synchronized fun onset(input: Input, high: Boolean) {
        if (closed || current !== input || blocked) return
        if (!high || !answerArrived) candidate = high
    }

    @Synchronized fun consideringSpeech() = !closed && current != null && !blocked && candidate

    @Synchronized fun settleRead(): Boolean {
        if (current == null || closed || blocked) return true
        answerArrived = true
        return !candidate
    }

    private var prompt: Any? = null
    private var awaiting: Voice61Turn? = null
    // Opaque per-task tickets from Control60.ask, never the question or transcript.
    // Only an immediate status follow-up may keep the same proposal alive.
    private val issuedQuestions = mutableSetOf<String>()
    private var afterStatus: String? = null
    private var closed = false
    @Volatile var blocked = false
        private set

    @Synchronized fun arm(pending: String?, paused: Boolean, qaResume178: Boolean = false): Input? {
        if (closed || blocked) return null
        if (synthetic && (pending != null || paused && !qaResume178)) {
            prompt = null
            current = null
            sampling = null
            return null
        }
        // A panel confirmation may re-arm listening immediately before
        // dispatch. Do not replace the input that has just signalled speech.
        if (current != null && candidate) return null
        if (pending != null && pending != afterStatus && !issuedQuestions.add(pending)) return null
        afterStatus = null
        sampling = null
        prompt = null
        initialFrames = 0
        candidate = false
        answerArrived = false
        return Input(pending, paused).also { current = it }
    }

    // Onset and the hand-off to navigation must have a single winner.
    // Unlike settleRead(), a refused hold keeps the same input fully live.
    @Synchronized fun holdWindow(progress: Boolean = false): Boolean {
        if (current != null && candidate || progress && justListening()) return false
        return mute()
    }

    @Synchronized fun mute(): Boolean {
        if (closed || blocked) return false
        afterStatus = null
        sampling = null
        prompt = null
        current = null
        return true
    }

    @Synchronized fun detect(input: Input): Boolean {
        if (closed || blocked || current !== input || (answerArrived && !candidate)) return false
        blocked = true
        return true
    }

    @Synchronized fun finish(input: Input, text: String): Voice61Turn? {
        if (closed || !blocked || current !== input) return null
        current = null
        // A contradictory context must not turn a question into a standalone
        // resume or withdrawal. An empty turn is handled locally as unclear.
        val turn = if (input.pending != null && (input.paused || input.pending.isBlank()))
            Voice61Turn("", null, false) else Voice61Turn(text, input.pending, input.paused)
        awaiting = turn
        return turn
    }

    @Synchronized fun beginPrompt(): Any? {
        if (synthetic || closed || blocked || current != null || awaiting != null) return null
        afterStatus = null
        return Any().also { prompt = it }
    }

    @Synchronized fun propose(ticket: Any, text: String): Voice61Turn? {
        if (prompt !== ticket || closed || blocked || current != null || awaiting != null) return null
        prompt = null
        blocked = true
        return Voice61Turn(text, null, paused = true, overlap = true).also { awaiting = it }
    }

    // Revocation consumes the exact pending utterance without ever reopening
    // the dispatch gate. A regular model command cannot reach this path.
    @Synchronized fun withdraw172(turn:Voice61Turn):Boolean {
        if(closed || !blocked || awaiting !== turn || turn.pending!=null || turn.overlap || turn.text.isBlank())
            return false
        close()
        return true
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
        if (action == "status") afterStatus = turn.pending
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
        issuedQuestions.clear()
        afterStatus = null
        sampling = null
        prompt = null
        current = null
        awaiting = null
    }
}
