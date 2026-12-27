package pl.accessos

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

internal interface MilaEar {
    fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
        onFinal: (String) -> Unit, onError: () -> Unit)
    fun speaking(text: String?)
    fun stop()
}

// A rejected synthesis is recoverable only before any PCM and only for an
// already validated, ordinary answer. Never replay a partial or revoked turn.
internal fun localSpeech101(error:Exception, anyPcm:Boolean, started:Boolean, valid:Boolean) =
    valid && !anyPcm && !started && error is MilaHttpFailure && error.code==502 && error.localVoice101

// Confined to the main thread. A refused synthesis can arrive before
// the turn stream closes. A newer turn or STOP discards the old callback.
internal class PendingSpeech101 {
    private var pending:Pair<Long,()->Unit>?=null
    fun afterAnswer(id:Long, complete:Boolean, play:()->Unit) {
        cancel()
        if (complete) play() else pending=id to play
    }
    fun completed(id:Long) {
        val next=pending ?: return
        cancel()
        if(next.first==id)next.second()
    }
    fun cancel(){pending=null}
}

internal class MilaMetrics {
    var speechFallbacks = 0
    var localPlayed = 0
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

// A paused private queue has no authority of its own. The old lease is
// checked by current(), the new turn must independently offer Gmail MCP.
internal fun MilaBookmark.Local.replay104(mail:Epoch90.Lease?, current:()->Boolean,
    reader:(Epoch90.Lease)->Boolean):List<String>? = remaining.takeIf {
    if(Wire100.GMAIL !in grants)current()
    else mail!=null && Wire100.replay(mail,current){reader(mail)}
}

private fun conversationEar(context: Context, profile: MilaProfile?): MilaEar = when {
    profile?.scribe!=true -> MilaListen(context, longTurn = profile?.processor?.openai101 == true)
    profile.owner106 -> MilaCloudEar(context,profile,ownerValid105={OwnerConsent106.current(context,profile)})
    else -> MilaCloudEar(context,profile)
}

/** One foreground conversation. Only the main looper can advance, cancel or commit a turn. */
internal class MilaConversation(
    private val context: Context,
    private val profile: MilaProfile?,
    private val state: (String) -> Unit,
    private val dismiss: () -> Unit,
    microphone: MilaEar = conversationEar(context, profile),
    private val client: (MilaProfile) -> MilaClient = { MilaClient(it) },
    private val level: (Float) -> Unit = {},
    private val contactDisclosure: Epoch90.Lease? = null,
    private val armAfterPrivate: (() -> Unit) -> Unit = { dismiss() }
) {
    private val session = MilaSession(online = profile != null, extended101=profile?.processor?.openai101==true, expanded = profile?.selectiveContext == true, selection93=(context as? MilaFrontActivity)?.memoryAccess81?.selection)
    private val bookmark = MilaBookmark()
    private val memory = MilaMemory()
    private var candidate: MilaReading? = null
    private var lookup: AtomicBoolean? = null
    private var providerRead101: android.os.CancellationSignal? = null
    private val handler = Handler(Looper.getMainLooper())
    private val voice = (context.applicationContext as AccessApp).liveVoice
    private val microphone = PrivateVoice100(Handoff91.audio, microphone,
        { conversationEar(context, profile) }, SystemClock::elapsedRealtime,
        { delay, check -> handler.postDelayed(check, delay) }, dismiss)
    private val queue = ArrayDeque<String>()
    private var reading: MilaVoiceStream? = null
    private var request: MilaClient? = null
    private var synth: MilaClient? = null
    private var catalog: MilaClient? = null
    private var captureReady = false
    private var unclear = 0
    private var pendingVoice: String? = null
    private var localResult = false
    private var speechOffline101 = false
    private val pendingSpeech101 = PendingSpeech101()
    private var playing = false
    private var waiting = false
    private var started = false
    private var complete = false
    private var ending = false
    private var closed = false
    private var task50:Task50?=null
    private var ownerTurn106:OwnerVoice106?=null
    private var catalogQuestion172:Any?=null
    private var catalog106=emptyList<String>()
    private fun profileLive106()=profile?.owner106!=true || OwnerConsent106.current(context,profile)
    private fun watch106() {
        if(closed || ending)return
        if(!profileLive106())return dismiss()
        handler.postDelayed(::watch106,250)
    }

    // The controller inherits the original visit. All other exits consume it here.
    private fun finishTurn106() {
        if(profile?.owner106!=true)return
        ownerTurn106?.stop()
        ownerTurn106=null
        catalogQuestion172=null
        task50?.let(Owner106::finish)
    }
    private var audio96=Handoff91.audio.permit()
    private val pending71=Pending71()
    private var question71:String?=null
    // Scoped to the active task only. No local results, identifiers or grants.
    private val details101=mutableListOf<Pair<String,String>>()
    private var selected71=emptyList<MilaExchange>()
    private var decision71=0
    private var flow71:Flow71?=null
    private var resultUntil71=0L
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

    private val note83=(context as? MilaFrontActivity)?.note83
    private val visit82=(context as? MilaFrontActivity)?.visit82
    private val access81=(context as? MilaFrontActivity)?.memoryAccess81
    private val single81=access81?.lookupOnly==false
    private var memoryEpoch80 = -1L
    private var localSpeed80 = 1f
    private fun personal80() = memoryEpoch80 == Memory80.epoch && context.dailyUnlocked()
    private var opening = false
    fun start(beforeListen: (() -> Unit) -> Unit = { it() }) {
        check(!closed && !opening && captureId == 0L)
        opening = true
        if(profile?.owner106==true) {
            if(!profileLive106() || access81!=null || note83!=null || visit82!=null || contactDisclosure!=null)
                return dismiss()
            watch106()
            if(closed || ending)return
        }
        if (profile?.access96!=Access96.OWNER && (context as? MilaFrontActivity)?.noMemory80==false) {
            Memory80.load(context) { result ->
                if(!closed && !ending) result.getOrNull()?.takeIf { it.personal }?.let {
                    localSpeed80=it.rate
                    memoryEpoch80=Memory80.epoch
                }
            }
        }
        var cueReady = false
        var catalogReady = profile?.externalVoice != true || !profile.owner106 && MilaVoices.selected(context) == "local"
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
            if(profile.owner106 && (closed || ending || !profileLive106()))return dismiss()
            val usingLocal = MilaVoices.selected(context) == "local"
            if (!usingLocal || profile.owner106) state("Sprawdzam dostępność głosu")
            val call = client(profile)
            if(profile.owner106)call.ownerValid105=::profileLive106
            catalog = call
            thread(isDaemon = true) {
                val ids = runCatching { call.voices() }.getOrNull()
                handler.post {
                    if (closed || ending || catalog !== call) return@post
                    catalog = null
                    if(!profileLive106())return@post dismiss()
                    if(profile.owner106)catalog106=OwnerVoice106.catalog(true,ids.orEmpty(),ids.orEmpty())
                    val offered=if(profile.owner106)catalog106 else ids.orEmpty()
                    MilaVoices.updateServer(context,offered)
                    if (usingLocal && !profile.owner106) return@post
                    if (ids == null || MilaVoices.selected(context) !in offered) {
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
        if(!profileLive106())return dismiss()
        captureReady = false
        val n = ++captureId
        var independent172:Boolean?=null
        fun valid() = !closed && !ending && n == captureId && Handoff91.audio.valid(audio96)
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
                    // A hypothesis that cut playback can interrupt it, never
                    // authorize a change of access in this same utterance.
                    if(independent172==null)independent172 = !playing
                    idle.cancel()
                    if (session.current(work)) {
                        metrics.interrupted++
                        val cutAt = SystemClock.elapsedRealtime()
                        if (started && !waiting) {
                            if (!localResult && profile?.owner106!=true) bookmark.pause(queue.toList())
                            if(decision71==0 && profile?.owner106!=true) session.breakSpeech(work) else session.interrupt()
                        }
                        interrupt()
                        android.util.Log.i("MilaTiming", "cancel_ms=" + (SystemClock.elapsedRealtime() - cutAt))
                    }
                    state("Słucham pytania")
                }
            },
            { raw ->
                if(valid()) {
                    val received=VoicePrivacy96.receive(Handoff91.audio,audio96,raw.trim()) {
                        heard(it,independent172==true && !playing)
                    }
                    if(!received && valid())fail("Nie dyktuj haseł ani kodów. Użyj metody logowania w aplikacji.")
                }
            },
            { if (valid()) {
                if (profile?.scribe == true) fail("Nie mogę rozpoznać mowy online. Sprawdź połączenie lub wybierz rozpoznawanie na telefonie.",connection=true)
                else fail("Nie mam dostępu do mikrofonu. Spróbuj ponownie.")
            } }
        )
    }

    private fun ready() = idle.ready(captureReady)

    // A name selects an existing permission. It cannot append instructions,
    // open another conversation, refresh a lease or grant an application.
    private class Name167(val goal:String,val token:Any,val until:Long)
    private var name167:Name167?=null
    private fun requestName167(goal:String,token:Any) {
        if (closed || ending || !context.dailyUnlocked() || !profileLive106() ||
            !Handoff91.audio.valid(audio96) || !Values96.safeGoal(goal) || !OwnerProtocol106.public129(goal))
            return fail("Powtórz prośbę z nazwą aplikacji, bez danych poufnych.")
        ++captureId
        idle.cancel()
        interrupt()
        val generation=captureId
        val message="Z której aplikacji skorzystać? Powiedz tylko jej pełną nazwę."
        state(message)
        microphone.speaking(message)
        voice.say(message,1f,{}) { ok ->
            if (!closed && !ending && captureId==generation) {
                microphone.speaking(null)
                if(!ok || !context.dailyUnlocked() || !profileLive106() || !Handoff91.audio.valid(audio96)) {
                    dismiss()
                } else {
                    name167=Name167(goal,token,SystemClock.elapsedRealtime()+30_000L)
                    listen()
                }
            }
        }
    }

    private fun heard(raw167: String,independent172:Boolean) {
        val lookup=name167
        name167=null
        val text=lookup?.goal ?: raw167
        if(!Handoff91.audio.valid(audio96) || !profileLive106())return dismiss()
        val control = milaInterruption(raw167)
        if (control == MilaInterruption.STOP) {
            ending = true
            teardown()
            dismiss()
            return
        }
        ++captureId
        idle.cancel()
        if (session.current(work)) interrupt()
        if (raw167.isBlank() || raw167.length > (if(profile?.processor?.openai101==true)2000 else 500)) {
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
        if (control == MilaInterruption.PAUSE) {
            details101.clear()
            pending71.clear()
            question71=null
            state("Wstrzymano")
            return listen()
        }
        if(lookup!=null && (context !is MilaFrontActivity || profile?.owner106!=true ||
            !context.dailyUnlocked() || SystemClock.elapsedRealtime()>=lookup.until ||
            raw167.length>160 || !Guard71.safe(raw167,true) || !OwnerProtocol106.public129(raw167) ||
            Owner106.catalogToken167(context,profile)!=lookup.token))
            return fail("Nie potwierdziłam wyboru aplikacji. Powtórz całą prośbę.")
        android.util.Log.i("MilaTiming", "final")
        if(access81!=null && (!access81.valid() || !context.dailyUnlocked() ||
            profile?.supports81!=true || !profile.orchestration71 || !profile.selectiveContext ||
            !Core80.allowed(text)))
            return fail("Nie mogę bezpiecznie obsłużyć tej prośby. Skorzystaj z pamięci na telefonie.")
        val detail=question71
        question71=null
        val resumed=pending71.take(SystemClock.elapsedRealtime())
        if(resumed==null)details101.clear()
        if(detail!=null && (resumed==null || profile?.orchestration71!=true || !context.dailyUnlocked() ||
            !Guard71.safe(text,answer=true) || resumed.task.offered!=conversationOffer()))
            return fail("Nie mogę bezpiecznie połączyć odpowiedzi z poprzednim pytaniem. Podaj cały cel bez danych poufnych.")
        val id = session.begin(text)
        announced=false
        work = id
        localResult = false
        time = SystemClock.elapsedRealtime()
        metrics.lastStartMs = -1
        metrics.lastDecisionMs = -1
        state(if (profile == null) "Sprawdzam" else "Analizuję")
        voices = when {
            speechOffline101 || profile?.externalVoice!=true -> listOf("local")
            profile.owner106 -> OwnerVoice106.catalog(profile.externalVoice,catalog106,MilaVoices.available(context))
            else -> MilaVoices.available(context)
        }
        // In the dedicated single-request mode close the microphone before sending text.
        if(single81) microphone.stop() else listen()
        if (!session.current(id)) return
        if (profile == null) {
            accept(id,session.offlineDecision(id, voices))
            accept(id,MilaFrame("done"))
            return
        }
        val owner=profile.access96==Access96.OWNER
        if(owner && (resumed!=null || access81!=null || visit82!=null || note83!=null || single81))
            return fail("To parowanie pozwala na publiczne odczyty bez pamięci.")
        val dailyAllowed = !owner && context is MilaFrontActivity && DailyAccess.allowsVoice(context) && context.dailyUnlocked()
        if(visit82!=null && (profile.access96!=Access96.DEV || !visit82.valid(context) || !visit82.explore && !profile.paths82 || !profile.supports81 || !profile.orchestration71 ||
            !profile.selectiveContext || resumed!=null || "app_"+visit82.grant.alias !in Apps60.grants(context)))
            return fail("Dostęp do aplikacji wygasł. Nie użyłam zapamiętanych dróg.")
        val caseTools=note83?.tools(context)
        if(note83!=null && (profile.access96!=Access96.DEV || caseTools.isNullOrEmpty() || !profile.supports81 || !profile.selectiveContext ||
                !profile.orchestration71 || resumed!=null))return fail("Dostęp do odczytu wygasł. Nie rozpoczęłam sprawy.")
        val assistantApps95 = if(!profile.owner106 && context !is MilaFrontActivity && Apps60.consented(context) &&
            NavService.current!=null && context.dailyUnlocked())
            Apps60.legacyGrants(context,profile.access96).values.filter{it.assisted95}.map{"app_"+it.alias}.sorted()
            else emptyList()
        val task=if(profile.owner106) {
            if(context !is MilaFrontActivity)Task50(text,emptyList())
            else {
                val refreshed=lookup!=null || runCatching { Broad172.refresh(context,requireNotNull(profile)) }.isSuccess
                if(!session.current(id) || !profileLive106() || !Handoff91.audio.voiceAllowed(audio96))return dismiss()
                // Unavailable discovery cannot authorize old app grants or
                // prevent the owner from revoking broad access.
                val result=if(!refreshed)Task50(text,emptyList()) else
                    Owner106.task(context,profile,text,raw167.takeIf { lookup!=null }) {
                    if(lookup==null)catalogQuestion172=it
                } ?: if(catalogQuestion172!=null && lookup==null)Task50(text,emptyList())
                    else return fail("Nie mam jednoznacznego dostępu do tej aplikacji. Powtórz prośbę z jej nazwą.")
                if(lookup!=null && (result.offered.isEmpty() || Owner106.catalogToken167(context,profile)!=lookup.token ||
                    !context.dailyUnlocked() || SystemClock.elapsedRealtime()>=lookup.until)) {
                    Owner106.finish(result)
                    result.stopResults()
                    return fail("Dostęp się zmienił. Powtórz całą prośbę.")
                }
                result
            }
        }else resumed?.task ?: if(context is MilaFrontActivity)Task50(text,when{
            owner->Apps60.grants(context,Access96.OWNER)
            caseTools!=null->caseTools
            single81->emptyList()
            visit82!=null->listOf("app_"+visit82.grant.alias,"control61")
            access81!=null && profile.access96==Access96.READER->IntegrationHub50.offered(context).filterNot{it.startsWith("app_") || it==Wire100.GMAIL}
            else->conversationOffer()
        }) else if(assistantApps95.isNotEmpty() || profile.processor.openai101)Task50(text,assistantApps95) else null
        if (!profile.owner106 && task != null && resumed == null && task.offered.any { it.startsWith("app_") }) {
            task.applications95 = Registry61.grants(context).filterKeys { "app_"+it in task.offered }
                .mapValues { (_,g) -> Offer95(g,Registry61.namespace82(context,g)) }
        }
        task50=task
        val issued=if(profile.owner106 && task!=null) {
            val paired:MilaProfile=profile
            val options=if(lookup==null && (independent172 || catalogQuestion172!=null))
                OwnerTools172(independent172,catalogQuestion172!=null) else null
            runCatching { OwnerVoice106(task,voices,options){Owner106.current(context,paired,task)} }.getOrNull()
        }else null
        ownerTurn106=issued
        if(profile.owner106 && issued?.current()!=true)return fail("Dostęp do zadania wygasł. Poproś ponownie.")
        val previous = if(profile.owner106)emptyList() else if(profile.selectiveContext) session.takeContext(text) else session.takeContext()
        bookmark.checkAccess(::pausedAllowed)
        if (!dailyAllowed || task?.offered?.any{it=="gmail_read" || it==Wire100.GMAIL} != true) mailContext=false
        val history = if(owner || resumed!=null || single81 || visit82!=null || note83!=null) emptyList() else if (mailContext && dailyAllowed) previous.takeLast(5) +
            MilaExchange("Poczta Gmail.", "Bieżąca wiadomość jest wybierana na telefonie.") else previous
        if(!owner && task!=null && task.applications95.isNotEmpty() && Consent96.enabled(context) &&
            (context as? MilaFrontActivity)?.noMemory80!=true && note83==null && visit82==null && access81==null) {
            // Only user turns in the already disclosed, selective context, never answers.
            task.disclosed96=history.takeWhile{it in previous}.size
            task.turns96=if(resumed==null) listOf(text) else task.turns96+text
        }
        val canResume = !owner && note83==null && visit82==null && !single81 && resumed==null && bookmark.available
        val turn=issued?.turn ?: if(profile.orchestration71 && profile.selectiveContext && task!=null){
            if(resumed!=null) {
                val proof=checkNotNull(detail)
                val follow=JSONObject().put("kind","ask").put("proof",proof).put("answer",text)
                if(profile.processor.openai101){
                    require(details101.size==resumed.seq && details101.size<5)
                    if(details101.isNotEmpty()){
                        val previous=org.json.JSONArray()
                        details101.forEach { (question,answer) ->
                            previous.put(org.json.JSONArray().put(question).put(answer))
                        }
                        follow.put("previous",previous)
                    }
                    details101.add(proof to text)
                }
                Turn71(resumed.seq+1,follow)
            }
            else Turn71(targets=session.targets(history),topics=session.topics(history),
                memoryValid81=access81?.let { access -> { access.valid() && context.dailyUnlocked() } },
                lookupOnly81=access81?.lookupOnly==true,selection93=access81?.selection)
        }else null
        selected71=if(turn!=null) history else emptyList()
        decision71=turn?.sequence ?: 0
        val options = issued?.voices ?: if(owner)listOf("local") else voices
        val call = client(profile)
        if(issued!=null)call.ownerValid105=issued::current
        else if(owner)call.ownerValid105={task!=null && Owner105.current(context,profile,task)}
        if(visit82?.explore==false)call.navigationValid82={visit82.valid(context)}
        request = call
        handler.postDelayed({
            if (session.current(id) && !readingDaily && !playing && !complete && metrics.lastStartMs < 0) {
                speak(id,"Już sprawdzam.", "wait")
            }
        }, 2_650)
        thread(name = "Mila-turn", isDaemon = true) {
            try {
                if(ContactVoice102.TOOL in task?.offered.orEmpty())call.contactValid103={ContactVoice102.offered(context,contactProfile)}
                call.plan(task?.goal ?: text, history, options, canResume, dailyAllowed && !single81 && visit82==null && note83==null,task,turn) { frame -> handler.post { accept(id,frame) } }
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
        if(profile?.owner106==true && ownerTurn106?.accepts(frame)!=true)return dismiss()
        if(access81!=null && (!access81.valid() || !context.dailyUnlocked()))return dismiss()
        try {
            if((visit82!=null || note83!=null) && frame.type !in setOf("navigate","done"))
                return fail("Nie potwierdziłam odczytu w wybranym trybie. Przerwałam działanie.")
            session.event(id,frame,voices,ownerTurn106?.turn?.tools172)?.let { queue.addLast(it) }
            if (frame.type == "done") {
                metrics.lastDecisionMs = SystemClock.elapsedRealtime() - time
                complete = true
                request = null
                val command = session.command(id)
                if(note83!=null && (command?.type!="navigate" || !note83.current(context) || task50?.supports71!=true))
                    return fail("Nie potwierdziłam odczytu z aplikacji. Nie zapisuję sprawy.")
                if(visit82!=null && (command?.type!="navigate" || !visit82.valid(context) ||
                        command.value.substringBefore('|')!=visit82.grant.alias || visit82.explore && '|' in command.value || task50?.supports71!=true))
                    return fail("Nie potwierdziłam celu w wybranej aplikacji. Nie rozpoczęłam nawigacji.")
                if(access81?.selection!=null && !access81.valid())return dismiss()
                if(access81!=null && (single81 && access81.selection?.style!=true || command?.type=="memory")) {
                    if(command?.type!="memory") return fail("Nie udało mi się jednoznacznie rozpoznać prośby o pamięć. Niczego nie zmieniłam.")
                    val job=checkNotNull(task50)
                    require(context is MilaFrontActivity && job.supports71 && decision71==0 &&
                        (!single81 || job.offered.isEmpty()) && access81.valid())
                    val suggestion=access81.selection?.selected(command.value) ?: Request81.parse(command.value,job.goal)
                    val route=Proposals81.route(context,access81,suggestion)
                    teardown()
                    context.startActivity(route)
                    dismiss()
                    return
                }
                require(command?.type!="memory")
                when (command?.type) {
                    OwnerTools172.ASK -> {
                        val token=checkNotNull(catalogQuestion172)
                        if(profile==null || Owner106.catalogToken167(context,profile)!=token)return dismiss()
                        return requestName167(checkNotNull(task50).goal,token)
                    }
                    OwnerTools172.STATUS,OwnerTools172.REVOKE -> {
                        val paired=checkNotNull(profile)
                        val issued=checkNotNull(ownerTurn106)
                        if(!paired.owner106 || !issued.accepts(command) || !Handoff91.audio.voiceAllowed(audio96) ||
                            closed || ending || !context.dailyUnlocked() || !profileLive106())return dismiss()
                        val text=OwnerVoice106.settings172(command.type,
                            { Broad172.enabled(context,paired) },{ Broad172.revoke(context,paired) })
                        if(!session.current(id) || !profileLive106())return dismiss()
                        // Revocation can invalidate the app grants of this very turn.
                        // Retire them before rendering the local receipt.
                        finishTurn106()
                        task50?.stopResults()
                        task50=null
                        localResult=true
                        queue.addLast(text)
                    }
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
                    "agenda_range" -> return daily(id,command.value,true)
                    "calendar_proposal" -> return calendarProposal101(id,command.value)
                    "daily" -> return daily(id,command.value)
                    "bundle" -> return sequence(id,command.value)
                    "ask" -> {
                        require(task50?.supports71==true && (decision71==0 || profile?.processor?.openai101==true && decision71<5) && Guard71.safe(command.value))
                        queue.addLast(command.value)
                    }
                    "link" -> {
                        val reply=FlowWire71.link(command.value)
                        require(task50?.supports71==true && session.link(id,selected71,reply.answer,reply.target,reply.kind))
                        queue.addLast(reply.answer)
                    }
                    "flow" -> return flow(id,command.value)
                    "plan" -> return execute(id, command.value)
                    "read" -> return execute(id, "now." + command.value)
                    "resume" -> {
                        val paused=bookmark.takePrivate(::pausedAllowed)
                        if(paused!=null){
                            protectPrivate(id, paused.grants, pausedCurrent) { resumePrivate104(id,paused) }
                            return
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
            if (frame.type=="done") pendingSpeech101.completed(id)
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
        if(goal==null || service==null || profile==null || Handoff91.blocked || service.handoff91!=null ||
            service.run50!=null || service.run60!=null ||
            "app_"+app !in goal.offered || !profile.owner106 && "app_"+app !in Apps60.grants(context))
            return fail("Nie mogę otworzyć aplikacji. Sprawdź dostęp w integracjach.")
        if(profile.owner106 && (context !is MilaFrontActivity || ownerTurn106?.current()!=true ||
                decision71!=0 || note83!=null || visit82!=null || access81!=null))return dismiss()
        if(profile.owner106 && Registry61.ownerMic(context,profile) &&
            OwnerConsent106.navigation(context,profile)==OwnerConsent106.Navigation.OFF)
            return fail("Android wyłączył dostęp do mikrofonu. W Aplikacjach właściciela cofnij zgodę na mikrofon podczas sterowania lub przywróć uprawnienie w Androidzie.")
        val scope=runCatching{Scope61.parse(route,goal,Registry61.grants(context))}.getOrNull()
            ?:return fail("Nie mogę potwierdzić planu. Sprawdź dostęp do aplikacji.")
        val target=scope.grants[app]?:return fail("Brak dostępu do aplikacji.")
        if(scope.grants.any { (alias,g) -> goal.applications95[alias]?.matches(g,Registry61.namespace82(context,g)) != true })
            return fail("Dostęp do aplikacji się zmienił. Podaj nowe polecenie.")
        if(profile.owner106 && (!scope.grants.values.all(Owner106::eligible) ||
                ownerTurn106?.launch(app,scope,SystemClock.elapsedRealtime())!=true))
            return fail("Nie mogę potwierdzić aktualnego planu i dostępu do aplikacji. Przerwałam działanie.")
        if(target.assisted95) {
            if(note83!=null || visit82!=null || decision71!=0 || scope.planner!=null ||
                !profile.identity90.current || !Registry61.current(context,target))
                return fail("Poproś o oddzielny odczyt w jednej aplikacji.")
            if(!profile.access96.permits(target))return fail("Sprawdź zakres parowania telefonu.")
            val pending=if(!Consent96.enabled(context) || goal.turns96.isEmpty())null else
                Capsule96.create(goal.turns96) ?: Capsule96.create(listOf(""),needsClarification=true)
            ending=true
            teardown()
            val handoff=Handoff91Navigation(service,target,profile.identity90,Long.MAX_VALUE,pending)
            if(handoff.handoff(target.identityScope91())!=IdentityResult63.USER_REQUIRED)dismiss()
            return
        }
        val owner=profile.access96==Access96.OWNER
        if(context !is MilaFrontActivity || !owner && profile.access96!=Access96.DEV ||
            owner && !profile.owner106 && (scope.planner!=null || !Access96.OWNER.permits(target) || note83!=null || visit82!=null))
            return fail("Otwórz Milę i sprawdź dostęp do tej aplikacji.")
        val note=note83?.let{ runCatching { Continuity83.create(context,scope,it) }.getOrNull() ?:return fail("Sprawa lub dostęp się zmieniły. Nie uruchamiam zadania.") }
        ending=true
        // Transfer the existing visit, never mint a second Task50 or renew its budget.
        if(profile.owner106)task50=null
        teardown()
        if(profile.owner106 && (closed || !Owner106.current(context,profile,goal))) {
            Owner106.finish(goal)
            return dismiss()
        }
        val run=Control60(service,goal,profile,app,scope,!owner && !context.noMemory80 && note==null,visit82,note){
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
        val issued=ownerTurn106
        if(profile?.owner106==true && issued?.current()!=true)return dismiss()
        localResult = true
        complete = false
        state("Wykonuję")
        val pending = AtomicBoolean(true)
        lookup = pending
        fun deliver(result: MilaReading?, problem: String) {
            if (!pending.getAndSet(false) || !session.current(id)) return
            if(issued?.current()==false)return dismiss()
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
                    check(pending.get() && issued?.current()!=false)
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

    // Only the canonical plan and unavailable step IDs can leave this device.
    private fun flow(id:Long,raw:String) {
        val task=checkNotNull(task50)
        val online=checkNotNull(profile)
        require(online.orchestration71 && task.supports71 && context.dailyUnlocked())
        val plan=FlowWire71.plan(raw)
        val deadline=SystemClock.elapsedRealtime()+30_000L
        val engine=checkNotNull(Flow71.create(plan,SystemClock::elapsedRealtime,30_000L))
        val next=decision71+1
        val pending=AtomicBoolean(true)
        val call=client(online)
        flow71=engine
        lookup=pending
        request=call
        localResult=true
        complete=false
        state("Obliczam na telefonie")
        fun finish(current:Plan71,result:Report71){
            if(!pending.getAndSet(false) || !session.current(id) || task!==task50 || engine!==flow71)return
            call.stop()
            engine.stop()
            lookup=null
            request=null
            flow71=null
            if(!context.dailyUnlocked() || result.status==Status71.CANCELLED)return dismiss()
            if(waiting && !started)stopSound()
            if(SystemClock.elapsedRealtime()>=deadline || result.status==Status71.EXPIRED)
                queue.addLast("Pomiary straciły ważność. Spróbuj ponownie.")
            else {
                resultUntil71=deadline
                queue.addAll(current.describe(result))
            }
            complete=true
            drain(id)
        }
        val timeout=Runnable { finish(plan,Report71(Status71.EXPIRED)) }
        handler.postDelayed(timeout,30_000L)
        thread(name="Mila-derive",isDaemon=true) {
            var current=plan
            val result=try {
                val measurements=Measurements71(context)
                fun execute()=engine.run(pending::get,{context.dailyUnlocked()},measurements::measure)
                val first=execute()
                val missing=plan.retryable(first)
                if(missing.isEmpty() || !pending.get() || !context.dailyUnlocked() ||
                    task.offered!=conversationOffer() || SystemClock.elapsedRealtime()>=deadline) first
                else {
                    val revision=try {
                        val follow=JSONObject().put("kind","flow").put("proof",raw).put("failed",JSONArray(missing))
                        var proposal:Plan71?=null
                        if(ContactVoice102.TOOL in task.offered)call.contactValid103={ContactVoice102.offered(context,contactProfile)}
                        call.plan(task.goal,emptyList(),listOf("local"),task=task,turn71=Turn71(next,follow)) {
                            if(it.type=="flow") proposal=FlowWire71.plan(it.value,revision=true)
                        }
                        proposal
                    } catch(_:Exception){ null }
                    if(revision!=null && pending.get() && engine.revise(revision)){
                        current=revision
                        execute()
                    } else first
                }
            } catch(_:Exception){ Report71(Status71.FAILED) }
            handler.removeCallbacks(timeout)
            if(pending.get()) handler.post { finish(current,result) }
        }
    }

    private fun sequence(id: Long, raw: String) {
        val task = checkNotNull(task50)
        require(context is MilaFrontActivity && task.supports70 && ReadSequence70.allowed(raw,task.offered))
        val grants = ReadSequence70.grants(raw)
        protectPrivate(id, grants) { readSequence(id, raw, task) }
    }

    private fun readSequence(id: Long, raw: String, task: Task50) {
        val pending=AtomicBoolean(true)
        lookup=pending
        fun finish(result: ReadResults70?, expired: Boolean=false) {
            if (!pending.getAndSet(false) || !session.current(id) || task !== task50) return
            lookup=null
            if (!microphone.ready) return dismiss()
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
                ReadSequence70.run(raw,task.offered,pending::get,{IntegrationHub50.status(context).offered},
                    concurrent=profile?.processor?.openai101==true) { step ->
                    var verified=false
                    val key=step.substringAfter('.')
                    when (step.substringBefore('.')) {
                        "agenda" -> {
                            val day=DailyTask.parse("agenda|"+key).date(today)
                            val text=Day48.agenda(context,day) { verified=true }
                            LocalEvidence70(LocalResult100(Origin100.CALENDAR,text,pending::get).forLocalReading(),verified)
                        }
                        "notifications" -> {
                            val text=Day48.notifications(context,key) { verified=true }
                            LocalEvidence70(LocalResult100(Origin100.NOTIFICATION,text,pending::get).forLocalReading(),verified)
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

    // A paused result stays only in the private RAM slot, with the original account generation.
    private var readingDaily=false
    private var currentPrivate=""
    private var mailInFlight=false
    private var mailContext=false
    private var activeGrants=emptySet<String>()
    private var activeCurrent: () -> Boolean = { false }
    private var pausedCurrent: () -> Boolean = { false }

    private val contactProfile get() = profile.takeIf { contactDisclosure?.current==true }

    private fun conversationOffer() = IntegrationHub50.offered(context,contactProfile)

    private fun privateAllowed(grants:Set<String>) = profile?.identity90?.current == true &&
        access81?.valid() != false && context.dailyUnlocked() && DailyAccess.allowsVoice(context) &&
        grants.isNotEmpty() && IntegrationHub50.status(context,contactProfile).offered.containsAll(grants)

    private fun pausedAllowed(grants: Set<String>) = privateAllowed(grants) && pausedCurrent()

    private fun resumePrivate104(id:Long, paused:MilaBookmark.Local) {
        val mail=task50?.mailSession100
        val pending=AtomicBoolean(true)
        fun checked()=paused.replay104(mail,{pending.get() && microphone.ready}){
            DailyAccess.checkPlayback102(context,it,retainDraft=false)==ReaderCheck102.READY
        }
        fun finish(chunks:List<String>?) {
            if(!pending.getAndSet(false) || !session.current(id))return
            lookup=null
            if(chunks==null || !microphone.ready)return dismiss()
            candidate=paused.reading?.takeIf(memory::current)
            queue.addAll(chunks)
            complete=true
            drain(id)
        }
        if(Wire100.GMAIL !in paused.grants)return finish(checked())
        lookup=pending
        val timeout=Runnable { finish(null) }
        handler.postDelayed(timeout,15_000L)
        thread(name="Mila-Reader",isDaemon=true) {
            val chunks=checked()
            if(pending.get())handler.post{
                handler.removeCallbacks(timeout)
                finish(chunks)
            }
        }
    }

    private fun protectPrivate(id: Long, grants: Set<String>, current: () -> Boolean = { true }, begin: () -> Unit) {
        ++captureId
        captureReady=false
        idle.cancel()
        if (waiting) stopSound()
        activeGrants=grants
        activeCurrent=current
        readingDaily=true
        localResult=true
        complete=false
        state("Wykonuję")
        microphone.protect({ privateAllowed(grants) && current() }) {
            if (!session.current(id) || closed || ending) return@protect dismiss()
            begin()
        }
    }

    private fun finishPrivate(paused: Boolean) {
        activeGrants=emptySet()
        activeCurrent={ false }
        readingDaily=false
        currentPrivate=""
        val reason = if (paused) "Wstrzymałam odczyt." else "Odczyt zakończony."
        val speech = if (profile?.scribe == true) "Dźwięk otrzyma ElevenLabs Scribe. " else ""
        val message = "$reason Mikrofon jest wyłączony. ${speech}Pytanie otrzyma ${profile?.processor?.name}. " +
            "Aby wrócić do rozmowy, dotknij Mów. Stop kończy rozmowę."
        state(if (paused) "Wstrzymano. Mikrofon wyłączony" else "Mikrofon wyłączony")
        microphone.finish(voice, message, armAfterPrivate) {
            audio96 = Handoff91.audio.permit()
            localResult=false
            listen()
        }
    }

    fun pauseDaily() {
        if(!readingDaily || !playing || !started || currentPrivate.isBlank() || !session.current(work))return
        if(!microphone.ready)return dismiss()
        pausedCurrent=activeCurrent
        bookmark.pausePrivate(listOf(currentPrivate)+queue.toList(),activeGrants,candidate)
        interrupt()
        finishPrivate(paused=true)
    }

    private fun calendarProposal101(id: Long, raw: String) {
        val active = checkNotNull(profile)
        require(session.current(id) && active.processor.openai101 && active.identity90.current &&
            context is MilaFrontActivity && context.dailyUnlocked() && DailyAccess.allowsVoice(context))
        require(task50?.offered?.contains("proposal")==true && "proposal" in IntegrationHub50.offered(context))
        val draft = CalendarDraft101.decode(JSONObject(raw))
        val page = CalendarOffer101.intent(context,draft,active.identity90)
        ending = true
        teardown()
        try { context.startActivity(page) } finally { dismiss() }
    }

    private fun daily(id:Long, raw:String,range:Boolean=false) {
        require(context is MilaFrontActivity && context.dailyUnlocked() && DailyAccess.allowsVoice(context))
        val offer=checkNotNull(task50)
        val contact=offer.contactSession102?.takeIf { it.current && (decision71==0 || profile?.offers103==true) && offer.supports71 }
        val task=if(range)DailyTask.agenda101(Agenda101Request.decode(org.json.JSONObject(raw)))
            else DailyTask.parse(raw,profile?.processor?.openai101==true && DailyAccess.bound100(),contact!=null)
        val grant=when(task.kind) {
            "notice"->"notifications"
            "agenda","agenda_range"->"agenda"
            "mail"-> if(DailyAccess.bound100())Wire100.GMAIL else "gmail_read"
            "contact"->ContactVoice102.TOOL
            else->"proposal"
        }
        require(task.mode!="draft" && grant in offer.offered && grant in conversationOffer())
        if(grant==Wire100.GMAIL) require(profile?.integrations100==true && task50?.mailSession100?.current==true)
        if(task.proposal){
            ending=true
            teardown()
            context.startActivity(android.content.Intent(context,DailyActivity::class.java).putExtra("proposal",raw))
            dismiss()
            return
        }
        val mailSession=if(task.kind=="mail")DailyAccess.lease() else null
        val contactSession=contact.takeIf { task.kind=="contact" }
        val zone=java.time.ZoneId.systemDefault()
        protectPrivate(id, setOf(grant), { mailSession?.current != false && contactSession?.current != false &&
            (!range || Day48.agendaSourceCurrent(context, zone)) }) {
            startDaily(id, task, grant, mailSession,contactSession,zone)
        }
    }

    private fun startDaily(id:Long, task:DailyTask, grant:String, mailSession:Epoch90.Lease?,
        contactSession:Epoch90.Lease?, zone:java.time.ZoneId) {
        val pending=AtomicBoolean(true)
        lookup=pending
        val signal=android.os.CancellationSignal()
        providerRead101=signal
        val mail=if(task.kind=="mail")DailyAccess.mailbox() else null
        mailInFlight=mail!=null
        fun finish(result:String, expired:Boolean=false) {
            if(!pending.getAndSet(false) || !session.current(id))return
            lookup=null
            if(expired)signal.cancel()
            if(providerRead101===signal)providerRead101=null
            if(expired && mailInFlight)DailyAccess.clearReader()
            mailInFlight=false
            if(!microphone.ready) return dismiss()
            mailContext=task.kind=="mail" && mail!=null && !expired
            if(task.kind=="mail" && task.mode in setOf("search","more","read","thread","next"))bookmark.forgetPrivate()
            queue.addAll(privateChunks(result))
            complete=true
            drain(id)
        }
        handler.postDelayed({finish("Odczyt trwał za długo. Spróbuj ponownie.",true)},if(grant==Wire100.GMAIL)120_000L else 15_000L)
        thread(name="Mila-private",isDaemon=true) {
            val result=runCatching {
                check(pending.get() && privateAllowed(setOf(grant)) && mailSession?.current!=false && pending.get())
                val host=context as MilaFrontActivity
                ApprovalPort100.during(host, voice, {
                    pending.get() && session.current(id) && microphone.ready && mailSession?.current!=false
                },{ dismiss() }) {
                    val contactAllowed=contactSession?.let { { it.current && ContactVoice102.offered(context,contactProfile) } }
                    readDaily(context,task,mail,signal=signal,agendaZone=zone,contactAllowed=contactAllowed).forLocalReading()
                }
            }.getOrDefault("Nie udało mi się odczytać danych.")
            handler.post{finish(result)}
        }
    }

    private fun settingsReply172(id:Long) = localResult && ownerTurn106==null &&
        session.command(id)?.type in setOf(OwnerTools172.STATUS,OwnerTools172.REVOKE) &&
        Handoff91.audio.voiceAllowed(audio96) && profileLive106()

    private fun drain(id: Long) {
        if(access81!=null && (!access81.valid() || !context.dailyUnlocked()))return dismiss()
        if (!session.current(id) || playing) return
        if(profile?.owner106==true && ownerTurn106?.current()!=true && !settingsReply172(id))return dismiss()
        if(readingDaily && !microphone.ready)return dismiss()
        if(resultUntil71!=0L && queue.isNotEmpty()){
            if(!context.dailyUnlocked())return dismiss()
            if(SystemClock.elapsedRealtime()>=resultUntil71)
                return fail("Pomiary straciły ważność. Spróbuj ponownie.")
        }
        if (queue.isNotEmpty()) return speak(id,queue.removeFirst())
        if (!complete) return
        val selected = pendingVoice
        if (selected!=null && profile?.owner106==true &&
            (ownerTurn106?.output(selected,localResult)!=true || selected !in MilaVoices.available(context)))
            return fail("Nie potwierdziłam dostępu do wybranego głosu. Zachowuję poprzedni.")
        if (selected != null && !MilaVoices.choose(context,selected))
            return fail("Nie udało mi się zmienić głosu. Zachowuję poprzedni.")
        pendingVoice = null
        if(single81) return dismiss()
        val completed = candidate
        val asked=session.command(id)?.takeIf { it.type=="ask" }
        val rememberTurn=profile?.access96!=Access96.OWNER
        check(session.played(id, retain=rememberTurn, remember = decision71==0 && (!localResult || completed?.remember == true),
            measured = completed?.measurements?.keys.orEmpty()))
        if(asked==null)details101.clear()
        if(asked!=null){
            question71=asked.value
            pending71.arm(checkNotNull(task50),decision71,SystemClock.elapsedRealtime())
        }
        selected71=emptyList()
        resultUntil71=0L
        finishTurn106()
        task50?.stopResults()
        task50=null
        if (rememberTurn && completed != null) memory.commit(completed)
        candidate = null
        metrics.completed++
        complete = false
        if(readingDaily) return finishPrivate(paused=false)
        ready()
    }

    private fun speak(id: Long, text: String, cue: String? = null) {
        val n = ++audioId
        playing = true
        started = false
        waiting = cue != null
        var localClip101=false
        fun active() = n == audioId && session.current(id)
        fun audible() {
            if (!active()) return
            if (!profileLive106())return dismiss()
            if (profile?.owner106!=true && !localResult && cue == null && (session.command(id)?.type in listOf(null,"resume","link"))) bookmark.start(text)
            if (readingDaily && !microphone.ready) return dismiss()
            if (!readingDaily) microphone.speaking(text)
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
            if (!profileLive106())return dismiss()
            if (!ok || !started) {
                // A failed output may mean the private route was lost.
                metrics.failures++
                dismiss()
                return
            }
            if (localClip101 && cue==null) metrics.localPlayed++
            bookmark.completed()
            playing = false
            waiting = false
            reading = null
            synth = null
            if (localResult) microphone.shield(false)
            microphone.speaking(null)
            if(!navigationCue.completed()) drain(id)
        }
        if (readingDaily) {
            if (!microphone.ready) return dismiss()
            voice.say(text, if (personal80()) localSpeed80 else 1f, ::audible, ::done)
            return
        }
        val selected = pendingVoice ?: if (!speechOffline101 && !localResult && profile?.externalVoice == true) MilaVoices.selected(context) else "local"
        if(profile?.owner106==true && ownerTurn106?.output(selected,localResult)!=true &&
            !(selected=="local" && cue==null && settingsReply172(id)))return dismiss()
        if (localResult) microphone.shield(true)
        val clip = cue?.let { MilaVoices.clip(context,selected,it) }
        if (selected == "local" || (cue != null && clip == null)) {
            localClip101=true
            voice.say(text, if(cue==null && personal80()) localSpeed80 else 1f, ::audible, ::done)
            return
        }
        val player = MilaVoiceStream(context, ::audible, ::done, voice.currentRoute) { if (active()) level(it) }
        reading = player
        val call = if (clip == null) client(checkNotNull(profile)) else null
        if(profile?.owner106==true && call!=null)call.ownerValid105=::profileLive106
        synth = call
        thread(name = "Mila-voice", isDaemon = true) {
            var received=false
            try {
                if (clip != null) player.write(clip)
                else checkNotNull(call).speech(selected, text) { bytes ->
                    if(bytes.isNotEmpty())received=true
                    player.write(bytes)
                }
                player.finish()
            } catch (problem: Exception) {
                handler.post {
                    if(!active() || closed || ending)return@post
                    fun allowed()=profile?.owner106!=true && clip==null && cue==null && pendingVoice==null && !localResult &&
                        profile?.identity90?.current==true && Handoff91.audio.valid(audio96) &&
                        context.dailyUnlocked() && access81?.valid()!=false
                    if(!localSpeech101(problem,received,started,allowed()))
                        return@post fail("Nie udało mi się pobrać głosu. Sprawdź połączenie.", connection = true)
                    player.stop()
                    reading=null
                    synth=null
                    pendingSpeech101.afterAnswer(id,complete) {
                        if(!active() || closed || ending)return@afterAnswer
                        if(!complete || started || !allowed())return@afterAnswer dismiss()
                        speechOffline101=true
                        localClip101=true
                        metrics.speechFallbacks++
                        state("Czytam głosem telefonu")
                        // Never change the stored preference or retry the rejected request.
                        voice.say(text, if(personal80()) localSpeed80 else 1f, ::audible, ::done)
                    }
                }
            }
        }
    }

    private fun stopSound() {
        pendingSpeech101.cancel()
        ++audioId
        playing = false
        waiting = false
        reading?.stop()
        reading = null
        voice.interruptClip()
        if (localResult) microphone.shield(false)
        microphone.speaking(null)
        synth?.stop()
        synth = null
    }

    private fun interrupt() {
        name167=null
        finishTurn106()
        navigationCue.cancel()
        flow71?.stop()
        flow71=null
        pending71.clear()
        details101.clear()
        question71=null
        selected71=emptyList()
        resultUntil71=0L
        task50?.stopResults()
        task50=null
        session.interrupt()
        bookmark.completed()
        if(mailInFlight)DailyAccess.clearReader()
        mailInFlight=false
        lookup?.set(false)
        providerRead101?.cancel()
        providerRead101=null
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
        activeCurrent={ false }
        pausedCurrent={ false }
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
