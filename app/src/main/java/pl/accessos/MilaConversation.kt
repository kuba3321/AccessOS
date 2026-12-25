package pl.accessos

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.concurrent.thread
import java.util.concurrent.atomic.AtomicBoolean

internal interface MilaEar {
    fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
        onFinal: (String) -> Unit, onError: () -> Unit)
    fun speaking(text: String?)
    fun stop()
}

internal class MilaMetrics {
    var completed = 0
    var interrupted = 0
    var failures = 0
    var lastStartMs = -1L
    var lastDecisionMs = -1L
}

// null means there was no prerecorded clip. A failed clip can mean route loss.
internal fun offlineExit(voice: Voice, clipPlayed: Boolean?, dismiss: () -> Unit) {
    if (clipPlayed == false) return dismiss()
    val reason = if (clipPlayed == null) "Nie mam połączenia z internetem. " else ""
    voice.say(reason + "W aplikacji AccessOS wybierz przycisk Rozmawiaj bez internetu.", 1f, {}) { dismiss() }
}

internal class MilaIdle(private val deadline: Deadline, private val onReady: () -> Unit,
    private val expire: () -> Unit) {
    private var disarm: (() -> Unit)? = null
    private var generation = 0L

    fun ready(captureReady: Boolean) {
        cancel()
        if (!captureReady) return
        val current = generation
        disarm = deadline.schedule(15_000) {
            if (current == generation) {
                cancel()
                expire()
            }
        }
        onReady()
    }

    fun cancel() {
        generation++
        disarm?.invoke()
        disarm = null
    }
}

/** One foreground conversation. Only the main looper can advance, cancel or commit a turn. */
internal class MilaConversation(
    private val context: Context,
    private val profile: MilaProfile?,
    private val state: (String) -> Unit,
    private val dismiss: () -> Unit,
    private val microphone: MilaEar = if (profile?.scribe == true) MilaCloudEar(context,profile) else MilaListen(context),
    private val client: (MilaProfile) -> MilaClient = { MilaClient(it) },
    private val level: (Float) -> Unit = {}
) {
    private val session = MilaSession(online = profile != null, expanded = profile?.selectiveContext == true)
    private val bookmark = MilaBookmark()
    private val memory = MilaMemory()
    private var candidate: MilaReading? = null
    private var lookup: AtomicBoolean? = null
    private val handler = Handler(Looper.getMainLooper())
    private val voice = (context.applicationContext as AccessApp).liveVoice
    private val queue = ArrayDeque<String>()
    private var reading: MilaVoiceStream? = null
    private var request: MilaClient? = null
    private var synth: MilaClient? = null
    private var catalog: MilaClient? = null
    private var captureReady = false
    private var unclear = 0
    private var pendingVoice: String? = null
    private var localResult = false
    private var playing = false
    private var waiting = false
    private var started = false
    private var complete = false
    private var ending = false
    private var closed = false
    private var task50:Task50?=null
    private var launch60:Control60?=null
    private var launch50:Control50?=null
    private val navigationCue=ControlHandoff50()
    private var announced=false
    private var work = 0L
    private var audioId = 0L
    private var captureId = 0L
    private var time = 0L
    private var voices = listOf("local")
    private val idle = MilaIdle(Deadline { delay, fire ->
        val task = Runnable(fire)
        handler.postDelayed(task, delay)
        return@Deadline { handler.removeCallbacks(task) }
    }, { state(if (profile == null) "Słucham lokalnie" else "Słucham") },
        ::expire)
    val metrics = MilaMetrics()

    private var opening = false
    fun start(beforeListen: (() -> Unit) -> Unit = { it() }) {
        check(!closed && !opening && captureId == 0L)
        opening = true
        var cueReady = false
        var catalogReady = profile?.externalVoice != true || MilaVoices.selected(context) == "local"
        fun arm() {
            if (!closed && !ending && opening && cueReady && catalogReady) {
                opening = false
                listen()
            }
        }
        // The local cue and catalog lookup can run in parallel after explicit consent.
        // Never start the recorder until both the cue and external voice check succeeded.
        beforeListen { cueReady = true; arm() }
        if (profile?.externalVoice == true) {
            val usingLocal = MilaVoices.selected(context) == "local"
            if (!usingLocal) state("Sprawdzam dostępność głosu")
            val call = client(profile)
            catalog = call
            thread(isDaemon = true) {
                val ids = runCatching { call.voices() }.getOrNull()
                handler.post {
                    if (closed || ending || catalog !== call) return@post
                    catalog = null
                    MilaVoices.updateServer(context,ids.orEmpty())
                    if (usingLocal) return@post
                    if (ids == null || MilaVoices.selected(context) !in ids) {
                        fail("Głos jest niedostępny. Sprawdź połączenie lub wybierz Justynę.", connection = true)
                    } else {
                        if (MilaVoices.selected(context) !in MilaVoices.available(context)) {
                            fail("Brak próbki wybranego głosu. W ustawieniach wybierz Justynę.")
                        } else { catalogReady = true; arm() }
                    }
                }
            }
        } else arm()
    }

    private fun listen() {
        captureReady = false
        val n = ++captureId
        fun valid() = !closed && !ending && n == captureId
        microphone.start(
            {
                if (valid() && !captureReady) {
                    captureReady = true
                    if (!session.current(work)) ready()
                }
            },
            {}, // onSpeech reports the first accepted hypothesis once.
            {
                if (valid()) {
                    idle.cancel()
                    if (session.current(work)) {
                        metrics.interrupted++
                        val cutAt = SystemClock.elapsedRealtime()
                        if (started && !waiting) {
                            if (!localResult) bookmark.pause(queue.toList())
                            session.breakSpeech(work)
                        }
                        interrupt()
                        android.util.Log.i("MilaTiming", "cancel_ms=" + (SystemClock.elapsedRealtime() - cutAt))
                    }
                    state("Słucham pytania")
                }
            },
            { if (valid()) heard(it.trim()) },
            { if (valid()) {
                if (profile?.scribe == true) fail("Nie mogę rozpoznać mowy online. Sprawdź połączenie lub wybierz rozpoznawanie na telefonie.",connection=true)
                else fail("Nie mam dostępu do mikrofonu. Spróbuj ponownie.")
            } }
        )
    }

    private fun ready() = idle.ready(captureReady)

    private fun heard(text: String) {
        val control = milaInterruption(text)
        if (control == MilaInterruption.STOP) {
            ending = true
            teardown()
            dismiss()
            return
        }
        ++captureId
        idle.cancel()
        if (session.current(work)) interrupt()
        if (text.isBlank() || text.length > 500) {
            if (++unclear > 1) return fail("Nie usłyszałam wyraźnie. Uruchom Milę ponownie.")
            state("Powtórz pytanie")
            voice.say("Powtórz proszę pytanie.",1f,{}) { ok ->
                if (!closed && !ending) {
                    if (ok) listen() else dismiss()
                }
            }
            return
        }
        unclear = 0
        // A pause leaves the current conversation open for the next question.
        // It must never enter provider history or trigger another answer.
        if (control == MilaInterruption.PAUSE) { state("Wstrzymano"); return listen() }
        android.util.Log.i("MilaTiming", "final")
        if (profile != null && Guard60.privateText(text))
            return fail("Dane logowania i kody zostaw w telefonie. Podaj cel bez danych poufnych.")
        val id = session.begin(text)
        announced=false
        work = id
        localResult = false
        time = SystemClock.elapsedRealtime()
        metrics.lastStartMs = -1
        metrics.lastDecisionMs = -1
        state(if (profile == null) "Sprawdzam" else "Analizuję")
        voices = if (profile?.externalVoice == true) MilaVoices.available(context) else listOf("local")
        listen() // Keep capturing while the model and player are busy.
        if (!session.current(id)) return
        if (profile == null) {
            val choice = MilaSession.voiceRequest(text)
            val field = DiagnosticLanguage.field(text) ?: MilaLanguage.offline(text)
            val action = when {
                choice in voices -> MilaFrame("voice",checkNotNull(choice))
                field != null -> MilaFrame("read",field)
                else -> MilaFrame("refuse")
            }
            accept(id,action)
            accept(id,MilaFrame("done"))
            return
        }
        val dailyAllowed = context is MilaFrontActivity && DailyAccess.allowsVoice(context) && context.dailyUnlocked()
        val task=if(context is MilaFrontActivity)Task50(text,IntegrationHub50.offered(context)) else null
        task50=task
        val previous = if(profile.selectiveContext) session.takeContext(text) else session.takeContext()
        bookmark.checkAccess(::privateAllowed)
        if (!dailyAllowed || task?.offered?.contains("gmail_read") != true) mailContext=false
        val history = if (mailContext && dailyAllowed) previous.takeLast(5) +
            MilaExchange("Poczta Gmail.", "Bieżąca wiadomość jest wybierana na telefonie.") else previous
        val canResume = bookmark.available
        val options = voices
        val call = client(profile)
        request = call
        handler.postDelayed({
            if (session.current(id) && !playing && !complete && metrics.lastStartMs < 0) {
                speak(id,"Już sprawdzam.", "wait")
            }
        }, 2_650)
        thread(name = "Mila-turn", isDaemon = true) {
            try {
                call.plan(text, history, options, canResume, dailyAllowed,task) { frame -> handler.post { accept(id,frame) } }
            } catch (problem: Exception) {
                handler.post {
                    if (!session.current(id)) return@post
                    if (problem is MilaHttpFailure) fail(problem.hint)
                    else fail("Nie udało mi się uzyskać odpowiedzi. Spróbuj ponownie albo wybierz rozmowę bez internetu.", connection = true)
                }
            }
        }
    }

    private fun accept(id: Long, frame: MilaFrame) {
        if (!session.current(id)) return
        try {
            session.event(id,frame,voices)?.let { queue.addLast(it) }
            if (frame.type == "done") {
                metrics.lastDecisionMs = SystemClock.elapsedRealtime() - time
                complete = true
                request = null
                val command = session.command(id)
                when (command?.type) {
                    "voice" -> {
                        pendingVoice = command.value
                        queue.addLast("Teraz mówi " + MilaVoices.name(command.value) + ".")
                    }
                    "navigate" -> {
                        navigationCue.offer(waiting && started && playing) { start60(id,command.value) }
                        return
                    }
                    "control" -> {
                        navigationCue.offer(waiting && started && playing) { startControl(id) }
                        return
                    }
                    "daily" -> return daily(id,command.value)
                    "bundle" -> return sequence(id,command.value)
                    "plan" -> return execute(id, command.value)
                    "read" -> return execute(id, "now." + command.value)
                    "resume" -> {
                        val paused=bookmark.takePrivate(::privateAllowed)
                        if(paused!=null){
                            if(waiting)stopSound()
                            protectPrivate(paused.grants)
                            candidate=paused.reading?.takeIf(memory::current)
                            queue.addAll(paused.remaining)
                        } else {
                            check(bookmark.available)
                            queue.addAll(bookmark.take())
                        }
                    }
                    "end" -> return dismiss()
                    "refuse" -> queue.addLast(session.clarification(id) ?: if (profile == null)
                        "Lokalnie mogę sprawdzić podstawowe dane telefonu. Zapytaj na przykład o baterię."
                        else "Nie mogę tego bezpiecznie zrobić. Możesz zadać inne pytanie.")
                }
            }
            if (waiting && !started && queue.isNotEmpty()) stopSound()
            drain(id)
        } catch (_: Exception) {
            fail("Nie mogę potwierdzić tej odpowiedzi. Spróbuj ponownie.")
        }
    }

    private fun start60(id:Long,route:String){
        val app=route.substringBefore('|')
        if(closed || ending || !session.current(id))return
        val goal=task50
        val service=NavService.current
        if(context !is MilaFrontActivity || goal==null || service==null || profile==null ||
            service.run50!=null || service.run60!=null ||
            "app_"+app !in goal.offered || "app_"+app !in Apps60.grants(context))
            return fail("Nie mogę otworzyć aplikacji. Sprawdź dostęp w integracjach.")
        val scope=runCatching{Scope61.parse(route,goal,Registry61.grants(context))}.getOrNull()
            ?:return fail("Nie mogę potwierdzić planu. Sprawdź dostęp do aplikacji.")
        ending=true
        teardown()
        val run=Control60(service,goal,profile,app,scope){
            launch60=null
            dismiss()
        }
        launch60=run
        run.start(announced,context)
    }

    private fun startControl(id:Long) {
        if(closed || ending || !session.current(id))return
        val goal=task50
        val host=context as? MilaFrontActivity
        val service=NavService.current
        val pilot=profile
        if(goal==null || host==null || service==null || pilot==null ||
            service.run60!=null || "android_control" !in goal.offered || "android_control" !in IntegrationHub50.offered(host))
            return fail("Nie mogę teraz sterować Pracownią. Sprawdź dostęp w integracjach.")
        ending=true
        teardown()
        val run=Control50(service,goal,pilot) {
            launch50=null
            dismiss()
        }
        launch50=run
        run.begin(announced)
    }

    // Every system value is rendered on this phone. Neither the provider nor a
    // remote speech service receives any of these results, even on a mixed turn.
    private fun execute(id: Long, steps: String) {
        localResult = true
        complete = false
        state("Wykonuję")
        val pending = AtomicBoolean(true)
        lookup = pending
        fun deliver(result: MilaReading?, problem: String) {
            if (!pending.getAndSet(false) || !session.current(id)) return
            lookup = null
            candidate = result
            if (result == null) queue.addLast(problem) else queue.addAll(result.speech)
            if (waiting && !started) stopSound()
            complete = true
            drain(id)
        }
        handler.postDelayed({ deliver(null,"Telefon nie odpowiedział na czas. Spróbuj ponownie.") }, 4_000)
        thread(name="Mila-local",isDaemon=true) {
            try {
                val result = memory.prepare(steps) { field ->
                    check(pending.get())
                    readNative(field)
                }
                handler.post { deliver(result, "") }
            } catch (e: Exception) {
                if (pending.get()) {
                    val message = PhoneDiagnostics(context).failure(e)
                    handler.post { deliver(null, message) }
                }
            }
        }
    }

    private fun readNative(field:String) = if (field in diagnosticNames) PhoneDiagnostics(context).measured(field)
        else PhoneTools(context).spoken(field)

    private fun sequence(id: Long, raw: String) {
        val task = checkNotNull(task50)
        require(context is MilaFrontActivity && task.supports70 && ReadSequence70.allowed(raw,task.offered))
        val grants = ReadSequence70.grants(raw)
        require(privateAllowed(grants))
        complete=false
        state("Wykonuję")
        val pending=AtomicBoolean(true)
        lookup=pending
        fun finish(result: ReadResults70?, expired: Boolean=false) {
            if (!pending.getAndSet(false) || !session.current(id) || task !== task50) return
            lookup=null
            if (!privateAllowed(grants)) return dismiss()
            if (waiting) stopSound()
            protectPrivate(grants)
            bookmark.forgetPrivate()
            mailContext=false
            candidate=result?.measurements()
            when {
                result != null -> queue.addAll(result.speech())
                expired -> queue.addLast("Odczyt trwał za długo. Spróbuj ponownie.")
                else -> queue.addLast("Nie udało mi się potwierdzić dostępu do danych.")
            }
            complete=true
            drain(id)
        }
        handler.postDelayed({finish(null,true)},12_000)
        thread(name="Mila-sequence",isDaemon=true) {
            val result=runCatching {
                val today=java.time.LocalDate.now()
                ReadSequence70.run(raw,task.offered,pending::get,{IntegrationHub50.status(context).offered}) { step ->
                    var verified=false
                    val key=step.substringAfter('.')
                    when (step.substringBefore('.')) {
                        "agenda" -> {
                            val day=DailyTask.parse("agenda|"+key).date(today)
                            val text=Day48.agenda(context,day) { verified=true }
                            LocalEvidence70(text,verified)
                        }
                        "notifications" -> {
                            val text=Day48.notifications(context,key) { verified=true }
                            LocalEvidence70(text,verified)
                        }
                        else -> {
                            val reading=memory.prepare(step) {
                                check(pending.get())
                                readNative(it)
                            }
                            LocalEvidence70(reading.speech.single(),reading.remember,reading)
                        }
                    }
                }
            }.getOrNull()
            if(pending.get()) handler.post { finish(result) }
        }
    }

    // Private sources never pass through the remote voice, bookmark or provider history.
    private var readingDaily=false
    private var currentPrivate=""
    private var mailInFlight=false
    private var localMuted=false
    private var mailContext=false

    private var activeGrants=emptySet<String>()
    private fun privateAllowed(grants:Set<String>) = context.dailyUnlocked() && DailyAccess.allowsVoice(context) &&
        (grants.isEmpty() || IntegrationHub50.status(context).offered.containsAll(grants))

    private fun protectPrivate(grants:Set<String>) {
        activeGrants=grants
        readingDaily=true
        localResult=true
        if(microphone is MilaListen) {
            ++captureId
            microphone.stop()
            captureReady=false
            localMuted=true
        }
    }

    private fun finishPrivate() {
        activeGrants=emptySet()
        readingDaily=false
        currentPrivate=""
        if(localMuted && !closed && !ending){
            localMuted=false
            val capture=captureId
            handler.postDelayed({if(!closed && !ending && captureId==capture) listen()},600)
        }
    }

    fun pauseDaily() {
        if(!readingDaily || !started || !session.current(work))return
        bookmark.pausePrivate(listOf(currentPrivate)+queue.toList(),activeGrants,candidate)
        interrupt()
        finishPrivate()
        state("Wstrzymano")
        ready()
    }

    private fun daily(id:Long, raw:String) {
        require(context is MilaFrontActivity && context.dailyUnlocked() && DailyAccess.allowsVoice(context))
        val task=DailyTask.parse(raw)
        val grant=when(task.kind) {
            "notice"->"notifications"
            "agenda"->"agenda"
            "mail"->"gmail_read"
            else->"proposal"
        }
        require(task.mode!="draft" && grant in checkNotNull(task50).offered && grant in IntegrationHub50.offered(context))
        if(task.proposal){
            ending=true
            teardown()
            context.startActivity(android.content.Intent(context,DailyActivity::class.java).putExtra("proposal",raw))
            dismiss()
            return
        }
        complete=false
        state("Wykonuję")
        val pending=AtomicBoolean(true)
        lookup=pending
        val mail=if(task.kind=="mail")DailyAccess.mailbox() else null
        mailInFlight=mail!=null
        fun finish(result:String, expired:Boolean=false) {
            if(!pending.getAndSet(false) || !session.current(id))return
            lookup=null
            if(expired && mailInFlight)DailyAccess.clearReader()
            mailInFlight=false
            if(!privateAllowed(setOf(grant)))return dismiss()
            mailContext=task.kind=="mail" && mail!=null && !expired
            if(waiting)stopSound()
            protectPrivate(setOf(grant))
            if(task.kind=="mail" && task.mode in setOf("search","read","thread"))bookmark.forgetPrivate()
            queue.addAll(privateChunks(result))
            complete=true
            drain(id)
        }
        handler.postDelayed({finish("Odczyt trwał za długo. Spróbuj ponownie.",true)},15_000)
        thread(name="Mila-private",isDaemon=true) {
            val result=runCatching {
                check(pending.get() && privateAllowed(setOf(grant)) && pending.get())
                readDaily(context,task,mail)
            }.getOrDefault("Nie udało mi się odczytać danych.")
            handler.post{finish(result)}
        }
    }

    private fun drain(id: Long) {
        if (!session.current(id) || playing) return
        if(readingDaily && !privateAllowed(activeGrants))return dismiss()
        if (queue.isNotEmpty()) return speak(id,queue.removeFirst())
        if (!complete) return
        val selected = pendingVoice
        if (selected != null && !MilaVoices.choose(context,selected))
            return fail("Nie udało mi się zmienić głosu. Zachowuję poprzedni.")
        pendingVoice = null
        val completed = candidate
        check(session.played(id, remember = !localResult || completed?.remember == true,
            measured = completed?.measurements?.keys.orEmpty()))
        if (completed != null) memory.commit(completed)
        candidate = null
        if(readingDaily)finishPrivate()
        metrics.completed++
        complete = false
        ready()
    }

    private fun speak(id: Long, text: String, cue: String? = null) {
        val n = ++audioId
        playing = true
        started = false
        waiting = cue != null
        fun active() = n == audioId && session.current(id)
        fun audible() {
            if (!active()) return
            if (!localResult && cue == null && (session.command(id)?.type in listOf(null,"resume"))) bookmark.start(text)
            microphone.speaking(text)
            started = true
            if (cue != null) announced=true
            if (cue == null && metrics.lastStartMs < 0) {
                metrics.lastStartMs = SystemClock.elapsedRealtime() - time
                android.util.Log.i("MilaTiming","decision_ms=" + metrics.lastDecisionMs +
                    " playback_ms=" + metrics.lastStartMs)
            }
            if(readingDaily)currentPrivate=text
            state(if (readingDaily) "Odczytuję lokalnie" else if (cue == null) "Odpowiadam" else "Sprawdzam")
        }
        fun done(ok: Boolean) {
            if (!active()) return
            if (!ok || !started) {
                // A failed output may mean the private route was lost.
                metrics.failures++
                dismiss()
                return
            }
            bookmark.completed()
            playing = false
            waiting = false
            reading = null
            synth = null
            if (localResult) (microphone as? MilaCloudEar)?.shield(false)
            microphone.speaking(null)
            if(!navigationCue.completed()) drain(id)
        }
        val selected = pendingVoice ?: if (!localResult && profile?.externalVoice == true) MilaVoices.selected(context) else "local"
        if (localResult) (microphone as? MilaCloudEar)?.shield(true)
        val clip = cue?.let { MilaVoices.clip(context,selected,it) }
        if (selected == "local" || (cue != null && clip == null)) {
            voice.say(text, 1f, ::audible, ::done)
            return
        }
        val player = MilaVoiceStream(context, ::audible, ::done, voice.currentRoute) { if (active()) level(it) }
        reading = player
        val call = if (clip == null) client(checkNotNull(profile)) else null
        synth = call
        thread(name = "Mila-voice", isDaemon = true) {
            try {
                if (clip != null) player.write(clip)
                else checkNotNull(call).speech(selected, text, player::write)
                player.finish()
            } catch (_: Exception) {
                handler.post { if (active()) fail("Nie udało mi się pobrać głosu. Sprawdź połączenie.", connection = true) }
            }
        }
    }

    private fun stopSound() {
        ++audioId
        playing = false
        waiting = false
        reading?.stop()
        reading = null
        voice.interruptClip()
        if (localResult) (microphone as? MilaCloudEar)?.shield(false)
        microphone.speaking(null)
        synth?.stop()
        synth = null
    }

    private fun interrupt() {
        navigationCue.cancel()
        task50=null
        session.interrupt()
        bookmark.completed()
        if(mailInFlight)DailyAccess.clearReader()
        mailInFlight=false
        lookup?.set(false)
        lookup = null
        candidate = null
        pendingVoice = null
        complete = false
        queue.clear()
        stopSound()
        request?.stop()
        request = null
    }

    private fun fail(message: String, connection: Boolean = false) {
        if (closed || ending) return
        ending = true
        metrics.failures++
        teardown()
        state("Rozmowa przerwana")
        val offline = profile != null && connection && withoutNetwork()
        if (offline) finishOffline()
        else voice.say(message,1f,{}) { if (!closed) dismiss() }
    }

    private fun withoutNetwork(): Boolean = runCatching {
            context.getSystemService(android.net.ConnectivityManager::class.java).activeNetwork == null
        }.getOrDefault(false)

    private fun finishOffline() {
        fun finish(played: Boolean?) {
            if (!closed) offlineExit(voice, played) { if (!closed) dismiss() }
        }
        val clip = if (profile?.externalVoice == true)
            MilaVoices.clip(context, MilaVoices.selected(context), "offline") else null
        if (clip == null) return finish(null)
        val player = MilaVoiceStream(context, {}, ::finish, voice.currentRoute)
        reading = player
        thread(isDaemon = true) { player.write(clip); player.finish() }
    }

    private fun teardown() {
        idle.cancel()
        session.close()
        memory.clear()
        bookmark.clear()
        activeGrants=emptySet()
        currentPrivate=""
        DailyAccess.clearReader()
        ++captureId
        microphone.stop()
        interrupt()
        catalog?.stop()
        catalog = null
        handler.removeCallbacksAndMessages(null)
    }

    // Both the idle timer and the coordinator's watchdog can arrive here.
    // Stop input and outstanding work before speaking the local exit prompt.
    fun expire() {
        if (closed || ending) return
        ending = true
        teardown()
        state("Mikrofon wyłączony")
        if (closed) return
        val timeout = Runnable { if (!closed) dismiss() }
        handler.postDelayed(timeout, 8_000)
        voice.say("Wyłączyłam mikrofon. Żeby wrócić, uruchom Milę ponownie.", 1f, {}) {
            handler.removeCallbacks(timeout)
            if (!closed) dismiss()
        }
    }

    fun close() {
        if (closed) return
        closed = true
        launch60?.stop()
        launch60=null
        launch50?.stop()
        launch50=null
        teardown()
        voice.stop()
    }
}
