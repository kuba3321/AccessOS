package pl.accessos

enum class Phase { IDLE, STARTING, LISTENING, THINKING, SPEAKING, ERROR }
enum class Signal { PRESS, READY, STOP, PROCESS, FAULT, DONE }

data class Screen(
    val phase: Phase = Phase.IDLE,
    val title: String = "Gotowe",
    val hint: String = "Naciśnij przycisk i mów po sygnale.",
    val settings: Boolean = false,
    val mail: Bookmark? = null,
    val readingIndex: Int? = null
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
    fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit)
    fun stop()
}

// All events, including callbacks from the two audio adapters, arrive on the UI thread.
class Session(
    private val mic: Microphone,
    private val voice: Voice,
    private val render: (Screen) -> Unit,
    private val signal: (Signal) -> Unit,
    private val conversation: Conversation = Conversation(),
    private val interpreter: Interpreter = OfflineDemo
) {
    var screen = Screen()
        private set
    private var epoch = 0L

    private fun show(next: Screen) {
        screen = next.copy(mail = conversation.bookmark)
        render(screen)
    }

    fun welcome() {
        if (!screen.active) speak(Answer("Witaj", listOf(
            "Naciśnij środek ekranu i po sygnale powiedz „przeczytaj wiadomość”.",
            "Dotknij ponownie, żeby przerwać. Po pauzie naciśnij i powiedz „czytaj dalej” albo „pomoc”."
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
        val ticket = ++epoch
        show(Screen(Phase.THINKING, "Chwileczkę", "Sprawdzam."))
        signal(Signal.PROCESS)
        interpreter.interpret(text) { decision ->
            if (ticket != epoch) return@interpret
            ++epoch
            execute(decision)
        }
    }

    private fun execute(decision: Decision) {
        when (val reply = conversation.answer(decision)) {
            is Read -> {
                preparing()
                if (reply.cue == null) read(reply)
                else play(reply.cue, { Screen(Phase.SPEAKING, "Czytam", reply.cue) }) { read(reply) }
            }
            is Answer -> {
                if (reply.guidance) return error(reply.display, reply.speech.first())
                val hint = if (conversation.bookmark != null) "Miejsce w mailu jest zapisane."
                    else "Naciśnij i powiedz „Przeczytaj wiadomość”."
                speak(reply, Screen(title = reply.display, hint = hint))
            }
        }
    }

    private fun preparing() {
        if (screen.phase != Phase.THINKING) signal(Signal.PROCESS)
        show(Screen(Phase.THINKING, "Chwileczkę", "Przygotowuję odpowiedź."))
    }

    private fun read(plan: Read) {
        val index = plan.from
        val text = conversation.sentences[index]
        val pace = checkNotNull(conversation.bookmark).pace
        play(text, {
            conversation.started(index)
            Screen(Phase.SPEAKING, if (plan.once) "Powtarzam" else "Czytam mail", text,
                readingIndex = index)
        }, pace.speed) {
            if (plan.once) {
                idleAtBookmark()
                signal(Signal.DONE)
            } else {
                conversation.completed(index)
                if (index < conversation.sentences.lastIndex) {
                    read(Read(index + 1))
                } else {
                    val end = "Koniec wiadomości"
                    play("$end.", { Screen(Phase.SPEAKING, end, "Przeczytano całą wiadomość.") }) {
                        idleAtBookmark()
                        signal(Signal.DONE)
                    }
                }
            }
        }
    }

    private fun idleAtBookmark() {
        val mark = checkNotNull(conversation.bookmark)
        show(if (mark.finished) Screen(title = "Koniec wiadomości", hint = "Powiedz „Czytaj od początku” lub „Zakończ”.")
        else Screen(title = "Pauza", hint = conversation.sentences[mark.next]))
    }

    private fun error(title: String, message: String, settings: Boolean = false) {
        speak(Answer(title, listOf(message)), Screen(Phase.ERROR, title, message, settings), message)
    }

    private fun speak(answer: Answer, after: Screen, hint: String = "Naciśnij ponownie, żeby przerwać.") {
        preparing()
        fun part(index: Int) {
            play(answer.speech[index], { Screen(Phase.SPEAKING, answer.display, hint) }) {
                if (index < answer.speech.lastIndex) part(index + 1)
                else {
                    show(after)
                    signal(Signal.DONE)
                }
            }
        }
        part(0)
    }

    // One ticket per utterance. This also covers preambles and the end cue.
    private fun play(text: String, onStart: () -> Screen, speed: Float = 1f, next: () -> Unit) {
        val ticket = ++epoch
        voice.say(text, speed, started = {
            if (ticket == epoch) show(onStart())
        }) { success ->
            if (ticket != epoch) return@say
            ++epoch
            if (success) next()
            else {
                show(Screen(Phase.ERROR, "Brak głosu", "Nie udało się odtworzyć odpowiedzi. Spróbuj ponownie."))
                signal(Signal.FAULT)
            }
        }
    }

    fun focusUnavailable() {
        show(Screen(Phase.ERROR, "Dźwięk zajęty", "Spróbuj ponownie po zakończeniu rozmowy lub odtwarzania."))
        signal(Signal.STOP)
    }

    fun stop(background: Boolean = false) {
        ++epoch // Invalidate callbacks before either adapter can return a final result.
        voice.stop()
        mic.cancel()
        interpreter.cancel()
        if (background) {
            conversation.clear()
            show(Screen())
        } else {
            if (conversation.bookmark != null) idleAtBookmark()
            else show(Screen(title = "Zatrzymano", hint = "Naciśnij ponownie, żeby wydać polecenie."))
            signal(Signal.STOP)
        }
    }
}
