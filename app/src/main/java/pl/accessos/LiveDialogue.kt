package pl.accessos

// These are the only two bits of durable memory. No transcript or model-generated
// content can modify them. The default profile can be restored in one action.
internal data class SpeakingStyle(val short: Boolean = false, val formal: Boolean = false) {
    val code get() = (if (short) 1 else 0) + (if (formal) 2 else 0)
    val lengthLabel get() = if (short) "Krótko" else "Standardowo"
    val addressLabel get() = if (formal) "Na pan" else "Na ty"
    val description get() = "Odpowiedzi " + (if (short) "krótkie." else "standardowej długości.") +
        (if (formal) " Zwracam się na pan." else " Zwracam się na ty.")

    fun changed(action: StyleAction) = when (action) {
        StyleAction.LENGTH -> copy(short = !short)
        StyleAction.ADDRESS -> copy(formal = !formal)
        StyleAction.CLEAR -> SpeakingStyle()
        StyleAction.HEAR -> this
    }

    companion object {
        fun from(code: Int) = if (code in 0..3) SpeakingStyle(code and 1 != 0, code and 2 != 0)
            else SpeakingStyle()
    }
}

enum class StyleAction { LENGTH, ADDRESS, HEAR, CLEAR }

internal sealed interface LiveEvent {
    data object Listening : LiveEvent
    data object Speech : LiveEvent
    data object Processing : LiveEvent
    data object Planning : LiveEvent
    data object Speaking : LiveEvent
    data object Played : LiveEvent
    data class Source(val name: String, val unavailable: Boolean = false) : LiveEvent
    data class Job(val state: String) : LiveEvent
    data class End(val reason: String) : LiveEvent
}

internal interface LiveDialogue : Dialogue {
    val style: SpeakingStyle
    fun preference(action: StyleAction)
    fun connect(event: (LiveEvent) -> Unit)
    override fun ask(text: String, history: List<Exchange>, progress: (String) -> Unit, finish: (AiResult) -> Unit) =
        finish(AiResult.Failure("invalid"))
}
