package pl.accessos

enum class Phase { IDLE, STARTING, LISTENING, THINKING, SPEAKING, ERROR }
enum class Signal { PRESS, READY, STOP, PROCESS, FAULT, DONE }

data class Screen(
    val phase: Phase = Phase.IDLE,
    val title: String = "Gotowe",
    val hint: String = "Naciśnij przycisk i mów po sygnale.",
    val settings: Boolean = false
) {
    val active get() = phase != Phase.IDLE && phase != Phase.ERROR
}

sealed interface Heard {
    data class Words(val text: String) : Heard
    data object Silence : Heard
    data object Unclear : Heard
    data object Unavailable : Heard
}

interface Microphone {
    fun listen(ready: () -> Unit, result: (Heard) -> Unit)
    fun cancel()
}

interface Voice {
    fun say(text: String, started: () -> Unit, done: (Boolean) -> Unit)
    fun stop()
}

// All events, including callbacks from the two audio adapters, arrive on the UI thread.
class Session(
    private val mic: Microphone,
    private val voice: Voice,
    private val render: (Screen) -> Unit,
    private val signal: (Signal) -> Unit,
    private val conversation: Conversation = Conversation()
) {
    var screen = Screen()
        private set
    private var epoch = 0L

    private fun show(next: Screen) {
        screen = next
        render(next)
    }

    fun welcome() {
        if (!screen.active) speak(Answer("Witaj", listOf(
            "Naciśnij środek ekranu. Po podwójnym sygnale zapytaj o godzinę."
        )), Screen(), "Naciśnij ponownie, żeby przerwać.")
    }

    fun start() {
        if (screen.active) return stop()
        signal(Signal.PRESS)
        val ticket = ++epoch
        show(Screen(Phase.STARTING, "Chwileczkę", "Uruchamiam mikrofon. Poczekaj na sygnał."))
        mic.listen(ready = {
            if (ticket == epoch && screen.phase == Phase.STARTING) {
                show(Screen(Phase.LISTENING, "Słucham", "Powiedz teraz, czego potrzebujesz."))
                signal(Signal.READY)
            }
        }, result = { heard ->
            if (ticket == epoch) {
                ++epoch
                when (heard) {
                    Heard.Silence -> error("Cisza", "Nic nie słyszę. Sprawdź mikrofon i spróbuj ponownie.")
                    Heard.Unclear -> error("Spróbuj ponownie", "Nie rozpoznałam słów. Naciśnij i powiedz jeszcze raz.")
                    Heard.Unavailable -> error("Brak mikrofonu", "Nie mogę uruchomić mikrofonu. Sprawdź dostęp i spróbuj ponownie.")
                    is Heard.Words -> respond(heard.text)
                }
            }
        })
    }

    fun denied() {
        error("Brak zgody", "Włącz mikrofon w uprawnieniach aplikacji. Potem naciśnij ponownie.", true)
    }

    fun command(text: String) {
        if (!screen.active) respond(text)
    }

    private fun respond(text: String) {
        val answer = conversation.answer(text)
        if (answer.guidance) return error(answer.display, answer.speech.first())
        val idle = Screen(title = if (answer == Conversation.sample) "Koniec czytania" else answer.display,
            hint = "Naciśnij i powiedz „Powtórz” lub zadaj kolejne pytanie.")
        speak(answer, idle)
    }

    private fun error(title: String, message: String, settings: Boolean = false) {
        speak(Answer(title, listOf(message)), Screen(Phase.ERROR, title, message, settings), message)
    }

    private fun speak(answer: Answer, after: Screen, hint: String = "Naciśnij ponownie, żeby przerwać.") {
        show(Screen(Phase.THINKING, "Chwileczkę", "Przygotowuję odpowiedź."))
        signal(Signal.PROCESS)
        fun play(index: Int) {
            val ticket = ++epoch
            voice.say(answer.speech[index], started = {
                if (ticket == epoch) show(Screen(Phase.SPEAKING, answer.display, hint))
            }) { success ->
                if (ticket != epoch) return@say
                ++epoch
                when {
                    !success -> {
                        show(Screen(Phase.ERROR, "Brak głosu", "Nie udało się odtworzyć odpowiedzi. Spróbuj ponownie."))
                        signal(Signal.FAULT)
                    }
                    index < answer.speech.lastIndex -> play(index + 1)
                    else -> {
                        show(after)
                        signal(Signal.DONE)
                    }
                }
            }
        }
        play(0)
    }

    fun focusUnavailable() {
        show(Screen(Phase.ERROR, "Dźwięk zajęty", "Spróbuj ponownie po zakończeniu rozmowy lub odtwarzania."))
        signal(Signal.STOP)
    }

    fun stop(background: Boolean = false) {
        ++epoch // Invalidate callbacks before either adapter can return a final result.
        voice.stop()
        mic.cancel()
        if (background) {
            conversation.clear()
            show(Screen())
        } else {
            show(Screen(title = "Zatrzymano", hint = "Naciśnij ponownie, żeby wydać polecenie."))
            signal(Signal.STOP)
        }
    }
}
