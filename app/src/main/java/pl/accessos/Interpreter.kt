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

// Standalone offline pilot. Do not call this before the API or as a silent fallback.
object OfflineDemo : Interpreter {
    override fun cancel() = Unit
    override fun interpret(text: String, result: (Decision) -> Unit) = result(parse(text))

    fun parse(input: String): Command {
        val phrase = input.lowercase(Locale.forLanguageTag("pl"))
            .replace(Regex("[^a-ząćęłńóśźż]+"), " ").trim()
            .removePrefix("proszę ").removeSuffix(" proszę")
        return when (phrase) {
            "która jest godzina", "która godzina", "która jest", "godzina", "podaj godzinę",
            "podaj mi godzinę", "którą mamy godzinę", "jaka jest godzina", "powiedz która jest godzina",
            "powiedz mi która jest godzina", "która teraz jest godzina", "która jest teraz godzina" -> Command.CLOCK
            "powtórz", "powtórzę", "powtórz to", "jeszcze raz", "powiedz jeszcze raz", "powtórz ostatnią odpowiedź" -> Command.REPEAT
            "czytaj", "czytaj tekst", "przeczytaj tekst", "czytaj przykład", "przeczytaj przykład",
            "przeczytaj przykładowy tekst", "czytaj długi tekst", "przeczytaj długi tekst",
            "czytaj wiadomość", "przeczytaj wiadomość", "przeczytaj mi wiadomość", "czytaj maila",
            "przeczytaj maila", "przeczytaj mi maila", "przeczytaj długiego maila", "przeczytaj mail",
            "przeczytaj przykładowego maila", "przeczytaj e mail", "przeczytaj e maila" -> Command.OPEN
            "czytaj od początku", "od początku", "zacznij od początku", "przeczytaj od początku" -> Command.RESTART
            "czytaj dalej", "dalej", "kontynuuj", "wznów", "wznów czytanie", "czytaj dalej od miejsca gdzie przerwałem" -> Command.RESUME
            "wróć o jedno zdanie", "wróć o zdanie", "cofnij o zdanie", "cofnij o jedno zdanie",
            "cofnij się o jedno zdanie", "poprzednie zdanie", "wróć do poprzedniego zdania" -> Command.PREVIOUS
            // Vosk sometimes transcribes the same imperative with an extra final vowel.
            "powtórz ostatnie zdanie", "powtórzę ostatnie zdanie", "powtórz to zdanie",
            "powtórz zdanie", "jeszcze raz ostatnie zdanie" -> Command.REPLAY
            "zwolnij", "wolniej", "czytaj wolniej", "trochę wolniej", "zwolnij tempo" -> Command.SLOW
            "przyspiesz", "szybciej", "czytaj szybciej", "przyśpiesz", "przyspiesza" -> Command.FAST
            "normalne tempo", "zwykłe tempo", "czytaj normalnie", "wróć do normalnego tempa" -> Command.NORMAL
            "zakończ", "zakończę", "zakończ czytanie", "zamknij wiadomość", "zamknij maila", "zakończ lekturę" -> Command.CLOSE
            "pomoc", "co mogę powiedzieć", "jak to działa" -> Command.HELP
            else -> Command.UNKNOWN
        }
    }
}
