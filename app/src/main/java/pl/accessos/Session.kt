package pl.accessos

enum class Phase { IDLE, STARTING, LISTENING, THINKING, SPEAKING, ERROR }
enum class Signal { PRESS, READY, STOP, PROCESS, FAULT, DONE }

data class Screen(
    val phase: Phase = Phase.IDLE,
    val title: String = "Gotowe",
    val hint: String = "Naciśnij przycisk i mów po sygnale.",
    val settings: Boolean = false,
    val mail: Bookmark? = null,
    val readingIndex: Int? = null,
    val stats: AiStats? = null,
    val acceptedInput: Boolean = false,
    val liveStatus: String? = null,
    val jobStatus: String? = null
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
    private val interpreter: Interpreter? = null,
    private val deadline: Deadline? = null,
    private val dialogue: Dialogue? = null
) {
    var screen = Screen()
        private set
    private var epoch = 0L
    private val trace = Trace()
    private val exchanges = ArrayDeque<Exchange>()
    private var announcedSource: DialogueSource? = null
    internal val needsCloudNotice: Boolean
        get() = dialogue?.source?.let { (it.isCloud || it.realtime) && it != announcedSource } == true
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

    internal fun welcomeMobile() {
        if (screen.active) return
        begin()
        speak(Answer("Mila Live",listOf("Tu Mila. Dotknij środka ekranu, żeby rozpocząć rozmowę. Stop wyłącza mikrofon.")),
            Screen(), "Naciśnij ponownie, żeby przerwać.")
    }

    fun welcome() {
        if (screen.active) return
        begin()
        if (dialogue != null) {
            val source = dialogue.source
            if (source.isCloud || source.realtime) {
                if (source != announcedSource) exchanges.clear()
                announcedSource = null
            }
            val hint = if (source.realtime) "Naciśnij Mów. Po sygnale możesz rozmawiać bez naciskania. Stop kończy rozmowę."
                else "Naciśnij Mów i po sygnale zapytaj o telefon. Używaj tylko danych testowych."
            // Each local utterance has its own 20 s watchdog. Keep the complete
            // disclosure on screen and grant nothing until the last part ends.
            val disclosure = if (source == DialogueSource.DEVICE)
                source.spokenNotice.split(". ").map { if (it.endsWith('.')) it else "$it." }
            else listOf(source.spokenNotice)
            return speak(Answer("AccessOS", disclosure + hint), Screen(hint = hint), source.notice) {
                announcedSource = source
            }
        }
        speak(Answer("Witaj", listOf(
            "Naciśnij środek ekranu i po sygnale powiedz „przeczytaj wiadomość”.",
            "Dotknij ponownie, żeby przerwać. Po pauzie naciśnij i powiedz „czytaj dalej” albo „pomoc”."
        )), Screen(), "Naciśnij ponownie, żeby przerwać.")
    }

    fun start() {
        if (screen.active) return stop()
        if (needsCloudNotice) return welcome()
        begin()
        if (dialogue is LiveDialogue) return live(dialogue)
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
        error("Brak zgody", "Nie słucham. Włącz mikrofon w uprawnieniach aplikacji. Po powrocie naciśnij Mów.", true)
    }

    fun permissionGranted(localOnly: Boolean = false) {
        if (screen.active) return
        if (needsCloudNotice) return welcome()
        begin()
        val hint = if (localOnly) "Aby rozmawiać bez internetu, naciśnij Mów na środku ekranu."
            else "Naciśnij Mów na środku ekranu."
        speak(Answer("Mikrofon dostępny", listOf("Mikrofon dostępny. Jeszcze nie słucham. $hint")), Screen(), hint)
    }

    internal fun diagnostic(title: String, fetch: ((String) -> Unit) -> Unit) {
        if (screen.active) return
        begin()
        val ticket = ++epoch
        if (!preparing()) return
        fun finish(result: String) {
            if (ticket != epoch || !current()) return
            ++epoch
            removeDeadline()
            speak(Answer(title,listOf(result)), Screen(),result)
        }
        disarm = deadline?.schedule(4_000L) { finish("Telefon nie odpowiedział na czas. Spróbuj ponownie.") }
        if (ticket == epoch) fetch(::finish)
    }

    fun command(text: String) {
        if (screen.active) return
        if (dialogue is LiveDialogue) return
        if (needsCloudNotice) return welcome()
        begin()
        respond(text)
    }

    internal fun preference(action: StyleAction) {
        val engine = dialogue as? LiveDialogue ?: return
        if (screen.active) return
        begin()
        engine.preference(action)
        val label = when (action) {
            StyleAction.CLEAR -> "Usunięto preferencje"
            StyleAction.HEAR -> "Pamięć rozmów"
            else -> "Zapisano na urządzeniu"
        }
        val summary = engine.style.description
        speak(Answer(label, listOf("$label. $summary")), Screen(hint = summary), summary)
    }

    private fun live(engine: LiveDialogue) {
        val ticket = ++epoch
        var job: String? = null
        var source: String? = null
        val sources = linkedMapOf<String, String>()
        var started = false
        var alarm = 0L
        fun state(phase: Phase, title: String, hint: String) {
            show(Screen(phase, title, hint, liveStatus = source ?: "Mikrofon aktywny", jobStatus = job))
        }
        fun finish(reason: String) {
            if (ticket != epoch) return
            val guard = ++epoch
            removeDeadline()
            cancelSafely(engine::cancel)
            if (guard != epoch) return
            val message = when (reason) {
                "quiet" -> "Kończę po chwili ciszy. Mikrofon wyłączony."
                "finished" -> "Rozmowa zakończona. Mikrofon wyłączony."
                "limit" -> "Osiągnięto limit. Kończę rozmowę."
                "timeout" -> "Minął czas oczekiwania. Mikrofon wyłączony."
                "evidence" -> "Nie mogę potwierdzić tej odpowiedzi. Kończę rozmowę. Mikrofon wyłączony."
                "changed" -> "Ekran się zmienił. Zapytaj o niego ponownie. Mikrofon wyłączony."
                else -> "Połączenie przerwane. Mikrofon wyłączony."
            }
            speak(Answer("Koniec rozmowy", listOf(message)), Screen(title = "Rozłączono", hint = message), message)
        }
        fun arm(delay: Long, reason: String) {
            val id = ++alarm
            removeDeadline()
            if (ticket != epoch) return
            val cancel = deadline?.schedule(delay) { if (alarm == id) finish(reason) } ?: return
            if (ticket == epoch && alarm == id) disarm = cancel else cancelSafely(cancel)
        }
        signal(Signal.PRESS)
        if (ticket != epoch) return
        show(Screen(Phase.STARTING, "Łączę", "Poczekaj na podwójny sygnał."))
        if (ticket != epoch) return
        try {
            arm(15_000, "timeout")
            if (ticket != epoch) return
            engine.connect { event ->
                if (ticket != epoch) return@connect
                if (!started && event !is LiveEvent.Listening && event !is LiveEvent.End) return@connect finish("invalid")
                when (event) {
                    LiveEvent.Listening -> {
                        if (started) return@connect finish("invalid")
                        started = true
                        arm(180_000, "limit")
                        if (ticket != epoch) return@connect
                        state(Phase.LISTENING, "Słucham", "Możesz mówić. Nie musisz naciskać ponownie.")
                        if (ticket == epoch) signal(Signal.READY)
                    }
                    LiveEvent.Speech -> {
                        sources.clear()
                        source = null
                        state(Phase.LISTENING, "Słucham", "Mów dalej, słucham.")
                    }
                    LiveEvent.Processing -> state(Phase.THINKING, "Sprawdzam", "Możesz mi przerwać głosem.")
                    LiveEvent.Planning -> {
                        if (!engine.source.deviceMode) return@connect finish("invalid")
                        state(Phase.THINKING, "Sprawdzam plan", "Porównuję czas i warunki. Możesz mi przerwać.")
                    }
                    LiveEvent.Speaking -> state(Phase.SPEAKING, "Odpowiadam", "Zacznij mówić, żeby mi przerwać.")
                    LiveEvent.Played -> state(Phase.LISTENING, "Słucham", "Możesz dopytać albo zmienić temat.")
                    is LiveEvent.Source -> {
                        val label = toolLabels[event.name] ?: if (engine.source.deviceMode) deviceLabels[event.name] else null
                        if (label == null) return@connect finish("invalid")
                        sources[event.name] = if (event.unavailable) "$label (brak danych)" else label
                        source = "Odczyt z telefonu • " + sources.values.joinToString(", ")
                        show(screen.copy(liveStatus = source))
                    }
                    is LiveEvent.Job -> {
                        job = when (event.state) {
                            "running" -> "Analiza w tle"
                            "ready" -> "Analiza zakończona"
                            else -> null
                        }
                        show(screen.copy(jobStatus = job))
                    }
                    is LiveEvent.End -> finish(event.reason)
                }
            }
        } catch (_: Exception) { finish("error") }
    }

    private fun respond(text: String) {
        if (!current()) return
        if (dialogue != null) return ask(dialogue, text)
        // Only the standalone practice session can reach the old grammar.
        val interpreter = this.interpreter ?: LocalPlanner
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

    // The full question goes directly to the chosen provider. No parser or automatic retry.
    private fun ask(engine: Dialogue, text: String) {
        if (!validLine(text, 600)) return error("Sprawdź pytanie", "Zadaj krótsze pytanie, do sześciuset znaków.")
        val ticket = ++epoch
        val id = turnId
        show(Screen(Phase.THINKING, "Myślę", "Czekam na odpowiedź modelu.", acceptedInput = true))
        if (ticket != epoch) return
        signal(Signal.PROCESS)
        if (ticket != epoch) return
        trace.add(Step.PROPOSE, playback)
        fun finish(result: AiResult) {
            if (ticket != epoch) {
                trace.add(Step.STALE, playback, id)
                return
            }
            val guard = ++epoch
            removeDeadline()
            if (guard != epoch || !current()) return
            if (result !is AiResult.Success || !validLine(result.text, 1200)) {
                val reason = (result as? AiResult.Failure)?.reason
                trace.add(if (reason == "timeout") Step.TIMEOUT else Step.FAULT, playback)
                cancelSafely(engine::cancel)
                if (guard != epoch) return
                val message = when (reason) {
                    "limit" -> "Osiągnięto limit. Nie ponawiam pytania."
                    "busy" -> "Model jest zajęty. Spróbuj za chwilę."
                    "evidence" -> "Nie mogę potwierdzić tej odpowiedzi w odczytach telefonu. Zapytaj jeszcze raz."
                    "timeout" -> "Minął czas oczekiwania. Spróbuj ponownie."
                    "auth", "connection" -> "Brak połączenia z komputerem. Sprawdź, czy działa pośrednik."
                    else -> "Model nie zwrócił pełnej odpowiedzi. Spróbuj ponownie."
                }
                return error("Brak odpowiedzi", message)
            }
            trace.add(Step.DECISION, playback)
            val after = Screen(title = "Odpowiedź", hint = result.text, stats = result.stats)
            val readings = result.stats.tools.mapNotNull { toolLabels[it] }
            val source = if (readings.isEmpty()) "Bez odczytu telefonu."
                else "Odczyt z telefonu. " + readings.joinToString(", ") + "."
            val answer = Answer(after.title, listOf(source) + speechParts(spokenUnits(result.text)))
            speak(answer, after, result.text) {
                if (exchanges.size == 4) exchanges.removeFirst()
                exchanges.addLast(Exchange(text, result.text))
            }
        }
        val timer = deadline?.schedule(65_000L) { finish(AiResult.Failure("timeout")) }
        if (ticket != epoch) {
            timer?.let { cancelSafely(it) }
            return
        }
        disarm = timer
        try {
            engine.ask(text, exchanges.toList(), { status ->
                if (ticket == epoch) {
                    val hint = toolLabels[status]?.let { "Odczyt z telefonu • $it" } ?: "Układam odpowiedź."
                    show(Screen(Phase.THINKING, "Myślę", hint))
                }
            }, ::finish)
        } catch (_: Exception) {
            finish(AiResult.Failure("connection"))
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

    private fun speak(answer: Answer, after: Screen, hint: String = "Naciśnij ponownie, żeby przerwać.",
                      delivered: () -> Unit = {}) {
        if (!preparing()) return
        fun part(index: Int) {
            play(answer.speech[index], { Screen(Phase.SPEAKING, answer.display, hint, stats = after.stats) }) {
                if (index < answer.speech.lastIndex) part(index + 1)
                else {
                    conversation.delivered(answer)
                    delivered()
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
        if (dialogue != null) cancelSafely(dialogue::cancel)
        else interpreter?.let { cancelSafely(it::cancel) }
        conversation.discardPending()
        if (background || expired) {
            exchanges.clear()
            announcedSource = null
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
