package pl.accessos

import java.util.Locale

// Exactly one interpreter receives every user turn. Only its decision can reach
// Conversation. Implementations must deliver results on the main thread.
interface Interpreter {
    fun interpret(text: String, result: (Decision) -> Unit)
    fun cancel()
}

// The session passes the whole final utterance and a snapshot, never a document body.
interface ModelGateway : Interpreter {
    fun propose(turn: Turn, result: (Decision) -> Unit)

    override fun interpret(text: String, result: (Decision) -> Unit) =
        propose(Turn(0L, text, TaskState(null, null, SourceStamp())), result)
}

sealed interface Decision
enum class Command : Decision {
    CLOCK, REPEAT, OPEN, RESTART, RESUME, PREVIOUS, REPLAY, SLOW, FAST, NORMAL, CLOSE, HELP,
    PAUSE, CLARIFY, CLARIFY_POSITION, UNKNOWN, UNAVAILABLE
}

// An answer is only for speaking. It can never enter the command parser.
data class Explanation(val text: String) : Decision

// Playback transport only. A complete, fresh utterance can repeat the interrupted
// fragment. It cannot grant an operation or enter a conversation interpreter.
internal val resumePhrases = setOf(
    "czytaj dalej", "dalej", "kontynuuj", "wznów", "wznów czytanie",
    "czytaj dalej od miejsca gdzie przerwałem"
)

internal fun resumeFragment(text: String): Boolean {
    if (text.length !in 1..80 || text.any { it.isISOControl() }) return false
    return text.trim().lowercase(Locale.forLanguageTag("pl")).trimEnd('.', '!')
        .removePrefix("proszę ").removeSuffix(" proszę") in resumePhrases
}
