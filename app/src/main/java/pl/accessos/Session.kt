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

// All events, including callbacks from the two audio adapters, arrive on the UI thread.
class Session @JvmOverloads constructor(
    private val mic: Microphone,
    private val voice: Voice,
    private val render: (Screen) -> Unit,
    private val signal: (Signal) -> Unit,
    private val conversation: Conversation = Conversation(),
    private val interpreter: Interpreter = LocalPlanner,
    private val deadline: Deadline? = null
) {
    var screen = Screen()
        private set
    private var epoch = 0L
    private val trace = Trace()
    private var turnId = 0L
    private var original: TaskState? = null
    private var disarm: (() -> Unit)? = null
    var playback = Playback.QUIET
        private set

    fun history(): List<Transition> = trace.snapshot()

    private fun begin() {
        turnId = trace.begin()
        original = conversation.snapshot()
        playback = Playback.QUIET
        trace.add(Step.INPUT, playback)
    }

    private fun cancelSafely(action: () -> Unit) {
        try {
            action()
        } catch (_: Exception) {
            // Failure in one adapter must not leave the others running.
            trace.add(Step.FAULT, playback)
        }
    }

    private fun removeDeadline() {
        val cancel = disarm ?: return
        disarm = null
        cancelSafely(cancel)
    }

    private fun current(): Boolean {
        val state = original ?: return true
        if (conversation.valid(state)) return true
        stop(background = true)
        turnId = trace.begin()
        trace.add(Step.EXPIRED, playback)
        error("Zmiana źródła", "Dane się zmieniły. Otwórz przykład jeszcze raz.")
        return false
    }

    private fun show(next: Screen) {
        screen = next.copy(mail = conversation.bookmark)
        render(screen)
    }

    fun welcome() {
        if (screen.active) return
        begin()
        speak(Answer("Witaj", listOf(
            "Naciśnij środek ekranu i po sygnale powiedz „przeczytaj wiadomość”.",
            "Dotknij ponownie, żeby przerwać. Po pauzie naciśnij i powiedz „czytaj dalej” albo „pomoc”."
        )), Screen(), "Naciśnij ponownie, żeby przerwać.")
    }

    fun start() {
        if (screen.active) return stop()
        begin()
        val ticket = ++epoch
        signal(Signal.PRESS)
        if (ticket != epoch) return
        show(Screen(Phase.STARTING, "Chwileczkę", "Uruchamiam mikrofon. Poczekaj na sygnał."))
        if (ticket != epoch) return
        val ready = {
            if (ticket == epoch && screen.phase == Phase.STARTING) {
                trace.add(Step.READY, playback)
                show(Screen(Phase.LISTENING, "Słucham", "Powiedz teraz, czego potrzebujesz."))
                if (ticket == epoch) signal(Signal.READY)
            }
        }
        fun result(heard: Heard) {
            if (ticket == epoch) {
                ++epoch
                when (heard) {
                    Heard.Silence -> error("Cisza", "Nic nie słyszę. Sprawdź mikrofon i spróbuj ponownie.")
                    Heard.Unclear -> error("Spróbuj ponownie", "Nie rozpoznałam słów. Naciśnij i powiedz jeszcze raz.")
                    Heard.Unavailable -> {
                        val guard = epoch
                        cancelSafely(mic::cancel)
                        if (guard == epoch) error("Brak mikrofonu", "Nie mogę uruchomić mikrofonu. Sprawdź dostęp i spróbuj ponownie.")
                    }
                    is Heard.Words -> respond(heard.text)
                }
            }
        }
        try {
            mic.listen(ready, ::result)
        } catch (_: Exception) {
            if (ticket == epoch) result(Heard.Unavailable)
        }
    }

    fun denied() {
        if (screen.active) return
        begin()
        error("Brak zgody", "Włącz mikrofon w uprawnieniach aplikacji. Potem naciśnij ponownie.", true)
    }

    fun permissionGranted() {
        if (screen.active) return
        begin()
        speak(Answer("Mikrofon dostępny", listOf("Mikrofon dostępny. Naciśnij jeszcze raz, żeby mówić.")), Screen())
    }

    fun command(text: String) {
        if (screen.active) return
        begin()
        respond(text)
    }

    private fun respond(text: String) {
        if (!current()) return
        if (text.isBlank() || text.length > 1024) return execute(Command.UNKNOWN)
        val ticket = ++epoch
        val id = turnId
        val turn = Turn(id, text, checkNotNull(original))
        show(Screen(Phase.THINKING, "Chwileczkę", "Sprawdzam."))
        if (ticket != epoch) return
        signal(Signal.PROCESS)
        if (ticket != epoch) return
        trace.add(Step.PROPOSE, playback)
        fun accept(decision: Decision) {
            if (ticket != epoch) {
                trace.add(Step.STALE, playback, id)
                return
            }
            val guard = ++epoch
            removeDeadline()
            if (guard != epoch || !current()) return
            trace.add(Step.DECISION, playback)
            // Free-form output is restricted to the legacy test interpreter.
            if (decision is Explanation && (interpreter is ModelGateway ||
                    decision.text.isBlank() || decision.text.length > 512)) execute(Command.UNKNOWN)
            else execute(decision)
        }
        fun abort(reason: Step) {
            if (ticket != epoch) return
            val guard = ++epoch
            removeDeadline()
            trace.add(reason, playback)
            cancelSafely(interpreter::cancel)
            if (guard == epoch && current()) error("Brak odpowiedzi", "Nie udało się uzyskać odpowiedzi. Spróbuj ponownie.")
        }
        disarm = deadline?.schedule(8_000L) { abort(Step.TIMEOUT) }
        try {
            if (interpreter is ModelGateway) interpreter.propose(turn, ::accept)
            else interpreter.interpret(text, ::accept)
        } catch (_: Exception) {
            abort(Step.FAULT)
        }
    }

    private fun execute(decision: Decision) {
        val guard = epoch
        val reply = conversation.answer(decision)
        if (guard != epoch) {
            conversation.discardPending()
            return
        }
        if (!current()) return
        when (reply) {
            is Read -> {
                if (!preparing()) return
                if (reply.cue == null) read(reply)
                else play(reply.cue, { Screen(Phase.SPEAKING, "Czytam", reply.cue) }) { read(reply) }
            }
            is Answer -> {
                if (reply.guidance) return error(reply.display, reply.speech.first())
                val hint = if (decision is Inquiry) reply.speech.first()
                    else if (conversation.bookmark != null) "Miejsce w mailu jest zapisane."
                    else "Naciśnij i powiedz „Przeczytaj wiadomość”."
                speak(reply, Screen(title = reply.display, hint = hint),
                    if (decision is Inquiry) hint else "Naciśnij ponownie, żeby przerwać.")
            }
        }
    }

    private fun preparing(): Boolean {
        val ticket = epoch
        if (screen.phase != Phase.THINKING) signal(Signal.PROCESS)
        if (ticket != epoch) return false
        show(Screen(Phase.THINKING, "Chwileczkę", "Przygotowuję odpowiedź."))
        return ticket == epoch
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
        if (!preparing()) return
        fun part(index: Int) {
            play(answer.speech[index], { Screen(Phase.SPEAKING, answer.display, hint) }) {
                if (index < answer.speech.lastIndex) part(index + 1)
                else {
                    conversation.delivered(answer)
                    show(after)
                    signal(Signal.DONE)
                }
            }
        }
        part(0)
    }

    // One ticket per utterance. This also covers preambles and the end cue.
    private fun play(text: String, onStart: () -> Screen, speed: Float = 1f, next: () -> Unit) {
        if (!current()) return
        val ticket = ++epoch
        playback = Playback.QUEUED
        trace.add(Step.QUEUE, playback)
        val started = {
            if (ticket == epoch && playback == Playback.QUEUED && current()) {
                playback = Playback.STARTED
                trace.add(Step.PLAY, playback)
                show(onStart())
            }
        }
        fun finish(success: Boolean) {
            if (ticket != epoch) return
            val guard = ++epoch
            if (!current()) return
            if (success && playback == Playback.STARTED) {
                playback = Playback.COMPLETED
                trace.add(Step.END, playback)
                next()
            } else {
                playback = Playback.FAILED
                trace.add(Step.FAULT, playback)
                conversation.discardPending()
                cancelSafely(voice::stop)
                if (guard != epoch) return
                show(Screen(Phase.ERROR, "Brak głosu", "Nie udało się odtworzyć odpowiedzi. Spróbuj ponownie."))
                if (guard == epoch) signal(Signal.FAULT)
            }
        }
        try {
            voice.say(text, speed, started, ::finish)
        } catch (_: Exception) {
            if (ticket == epoch) finish(false)
        }
    }

    fun focusUnavailable() {
        show(Screen(Phase.ERROR, "Dźwięk zajęty", "Spróbuj ponownie po zakończeniu rozmowy lub odtwarzania."))
        signal(Signal.STOP)
    }

    fun stop(background: Boolean = false) {
        ++epoch // Invalidate callbacks before either adapter can return a final result.
        val expired = original?.let { !conversation.valid(it) } == true
        original = null
        removeDeadline()
        playback = Playback.CANCELLED
        trace.add(Step.STOP, playback)
        cancelSafely(voice::stop)
        cancelSafely(mic::cancel)
        cancelSafely(interpreter::cancel)
        conversation.discardPending()
        if (background || expired) {
            conversation.clear()
            trace.clear()
            show(Screen())
        } else {
            if (conversation.bookmark != null) idleAtBookmark()
            else show(Screen(title = "Zatrzymano", hint = "Naciśnij ponownie, żeby wydać polecenie."))
            signal(Signal.STOP)
        }
    }
}
