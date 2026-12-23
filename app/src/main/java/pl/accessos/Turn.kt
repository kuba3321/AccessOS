package pl.accessos

// These types describe the in-process demo. They are never sent or persisted.
data class Turn(val id: Long, val text: String, val context: TaskState)
data class TaskState(val bookmark: Bookmark?, val topic: Inquiry?, val source: SourceStamp)
data class SourceStamp(val window: Long = 1, val revision: Long = 1)

enum class Topic { START, ARRIVAL, MEETING_POINT, CONFIRMATION, ATTACHMENT, HELP_BY, SOURCE, TEMPERATURE, SETPOINT }
enum class Room { LIVING, OFFICE }
data class Inquiry(val topic: Topic, val room: Room? = null) : Decision
data class Finding(val answer: Answer, val subject: Inquiry, val source: SourceStamp)

// Separate the playback lifecycle from the task and the user's point in a document.
enum class Playback { QUIET, QUEUED, STARTED, COMPLETED, CANCELLED, FAILED }
enum class Step {
    INPUT, READY, PROPOSE, DECISION, TIMEOUT, FAULT, EXPIRED, STALE, QUEUE, PLAY, END, STOP
}

data class Transition(val turn: Long, val elapsedMs: Long, val step: Step, val playback: Playback)

// Main-thread ring, intentionally incapable of storing text, values, names or recordings.
internal class Trace {
    private val events = ArrayDeque<Transition>()
    private var turn = 0L
    private var origin = 0L
    private var clearedThrough = -1L

    fun begin(): Long {
        origin = System.nanoTime()
        return ++turn
    }

    fun add(step: Step, playback: Playback, id: Long = turn) {
        if (id <= clearedThrough) return
        if (events.size == 96) events.removeFirst()
        val ms = if (id == turn && turn != 0L) (System.nanoTime() - origin) / 1_000_000L else 0L
        events.addLast(Transition(id, ms, step, playback))
    }

    fun snapshot() = events.toList()
    fun clear() {
        events.clear()
        clearedThrough = turn
    }
}

// Schedule on the same thread that owns the session. The returned function disarms the alarm.
fun interface Deadline {
    fun schedule(delayMs: Long, expire: () -> Unit): () -> Unit
}
