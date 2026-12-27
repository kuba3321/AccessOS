package pl.accessos

import android.annotation.TargetApi
import android.content.*
import android.media.*
import android.os.*
import android.util.Log
import kotlin.concurrent.thread

private val logOps60=setOf("done","click","long","toggle","set_text","progress","up","down","left","right","back","home","wait","open","abort","tap","tap_image","hold_image","read_image","vision","read_local","defer","split","drag_slider","read_chart",
    "swipe_up","swipe_down","swipe_left","swipe_right")

// A full, synchronous microphone-window inspection also counts as an idle
// watchdog poll. This clock stores no window, content or permission. Neither
// audio, dispatch nor playback can use it in place of their own fresh checks.
internal class AudioWatch137 {
    private var request:java.lang.ref.WeakReference<Any>?=null
    private var epoch=0
    private var revision=0L
    private var checkedAt=0L
    // Only coalesce the idle poll. A new request for the same window,
    // a different screen or a changed revision cannot borrow this check.
    fun capture(token:Revision179.Window?,accepted:View60?,checked:View60?) =
        token?.takeIf { checked!=null && checked==accepted && it.matches(checked) }

    fun inspected(now:Long,call:Any,generation:Int,view:Long) {
        if(request?.get()!==call)request=java.lang.ref.WeakReference(call)
        epoch=generation
        revision=view
        checkedAt=now
    }
    fun next(now:Long,call:Any?,generation:Int,view:Long):Long {
        if(call==null || request?.get()!==call || generation!=epoch || view!=revision)return 0L
        val age=now-checkedAt
        return if(age in 0L until PERIOD) PERIOD-age else 0L
    }
    companion object { const val PERIOD=350L }
}

// Returning a completed task is not a request for another conversation.
// The foreground entry would replay the provider notice or, after a change
// to offline mode, could start listening without a fresh gesture.
internal const val SHOW_HOME60 = "pl.accessos.action.SHOW_HOME"
internal fun returnFromControl60(context: Context): Intent =
    Intent(context, MainActivity::class.java).setAction(SHOW_HOME60)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)

internal fun visionQuestion178(label:String,readOnly:Boolean):String {
    val scope=if(readOnly)"Tylko odczyt." else "W ramach nawigacji."
    return "Czy w tym zadaniu wysyłać do OpenAI, do Terry lub Sola, pełny obraz i opis okna „$label”? "+
        "Mogą zawierać dane osobiste. $scope Przy logowaniu wstrzymuję głos i obraz."
}

/** One user-initiated run. All decisions and service actions serialize on the main looper. */
@TargetApi(34)
internal class Control60(
    private val service:NavService, private val task:Task50, private val profile:MilaProfile,
    private var app:String, private val scope:Scope61, private val useMemory82:Boolean, private val visit82:Visit82?, private val note:Continuity83?,
    private val client: (MilaProfile) -> MilaClient = ::MilaClient,
    private val playedReading: ((String) -> Unit)? = null,
    private val qaDecision104: ((Int, View60, Move60) -> Unit)? = null,
    qaPcm106:(()->ShortArray?)?=null,
    private val dismiss:()->Unit
) {
    private enum class StopReason {
        EXTERNAL, PANEL, AUDIO_FOCUS, AUDIO_ROUTE, PLAYBACK, DEADLINE, DEVICE_EVENT,
        WINDOW, INACTIVE, UNSTABLE_OFFER, READING_CHANGED, RESULT_PLAYED
    }

    private enum class ObservationUse { GUARD, OFFER, OPERATOR, DISPATCH, AUDIO }

    private val owner106=profile.owner106
    private val owner105=profile.access96==Access96.OWNER && !owner106
    private var browse:Browse106?=null
    private var localReading:LocalReading104?=null
    @Volatile private var acceptedImage:View60?=null
    private var gestureCanvas127:View60?=null
    private fun releaseOwner(){
        if(owner106){ Owner106.finish(task); task.stopResults() }
    }
    private fun decline(){releaseOwner();dismiss()}
    private fun currentOwner():Boolean = !protected && (!owner106 || Owner106.current(service,profile,task))
    private fun editsAllowed()=owner106 && planner==null && !issued && correction.isBlank() &&
        Owner106.edit(service,profile,grant) && currentOwner()

    private fun ownerControls()=owner106 && planner==null && note==null && visit82==null &&
        currentOwner() && Owner106.controls(service,profile,grant)
    private fun controlsOffered()=!issued && ownerControls()
    private fun canReadPixels()=!issued && pixelSession()
    private var captionTerminal=false
    private var captionSilence:Privacy91.CaptionSilence?=null
    private var captionView:View60?=null
    // Legacy canvas modes always veto a microphone grant. Only a separate, live OWNER hybrid grant can combine the channels.
    private fun pixelSession()=commands==null && !Registry61.anyMic(service) && pixelScope()
    private fun pixelScope()=active() && !protected && !paused && !commandSpeaking &&
        planner==null && note==null &&
        visit82==null && correction.isBlank() && !grant.network && !grant.autoTabs &&
        profile.processor.openai101 && scope.control101!=null

    private fun spokenCaptionAllowed()=owner106 && !issued && !syntheticInput && commands!=null &&
        pixelScope() && microphoneAllowed() && !Registry61.microphone(service) &&
        Owner106.voiceLocal(service,profile,grant) && Owner106.localRead(service,profile,grant)
    // An offer can be made while listening. Capture and playback require a separate, live hold.
    fun silentCaption123(view:View60,g:Grant61):Boolean = captionTerminal && view==captionView &&
        g==grant && view.pkg==pkg && captionSilence?.current()==true && spokenCaptionAllowed()
    private fun localAllowed()=spokenCaptionAllowed() || canReadPixels() && (owner106 && Owner106.localRead(service,profile,grant) ||
        profile.access96==Access96.DEV && grant.mode==Access61.VISUAL)

    private var lastPicture149:String?=null
    private var waitWindow170:Resume169?=null
    private var waitedOnSame170=false
    private class Scroll177(val view:View60,val move:Move60,val epoch:Int,val grant:Grant61)
    private var scroll177:Scroll177?=null
    private var nextRead177:Resume169?=null
    private var readOnly177=false
    private val hybridSession149=OwnerProtocol106.HybridSession()
    // Only explicit task-scoped approvals. A return to A after visiting B
    // still requires A's live grant, current session, fresh window and a new frame.
    private val approvedImages158=java.util.concurrent.ConcurrentHashMap.newKeySet<Grant61>()
    @Volatile private var hybridPermit149:Grant61?=null
    // This marker is never a user reply. Keep the standing permission live
    // through capture, network writes, the second frame and dispatch.
    @Volatile private var broadImage172:Grant61?=null
    private fun broad172(g:Grant61)=owner106 && g==grant && Broad172.active(service,profile,g)
    private fun imageConsent172(g:Grant61)=g in approvedImages158 || broadImage172==g && broad172(g)
    // The local receipt for voice is distinct from the per-task image consent.
    // Never switch an in-flight image between a silent and a listening visit.
    private fun voiceWindow168(v:View60,g:Grant61)=owner106 && transferred && !ending && !protected &&
        commands?.attached168()==true && microphoneAllowed() && g==grant && v.pkg==g.pkg &&
        v.omitted161.isEmpty() && !v.dialog && Privacy91.windowAllowed(g.pkg,v) &&
        ImageGate104.public149(v,hybrid149=true) && Owner106.voiceImage168(service,profile,g)
    internal fun liveImageVoice168(view:View60,g:Grant61):Boolean =
        captionSilence==null && hybridPermit149==g && imageConsent172(g) &&
            running && service.run60===this && NavService.current===service &&
            Handoff91.audio.valid(session91) && profile.identity90.current && service.dailyUnlocked() &&
            SystemClock.elapsedRealtime()<deadline && currentOwner() && voiceWindow168(view,g)
    private fun hybridAudio168(v:View60,g:Grant61)=if(commands==null)
        captionSilence?.current()==true && !Registry61.anyMic(service) &&
            (broadImage172==null || broadImage172==g && broad172(g)) else liveImageVoice168(v,g)
    private fun permitted149(g:Grant61,v:View60,requireSession:Boolean=false)=owner106 && g==grant && v.pkg==pkg &&
        !issued && !ending && !protected && !frozen() &&
        (if(requireSession)hybridAudio168(v,g)
         else if(commands==null)!Registry61.anyMic(service) else voiceWindow168(v,g)) &&
        scope.control101!=null && note==null && visit82==null &&
        (correction.isBlank() || revisedImage169(g,v)) && task.goal.isNotBlank() && profile.processor.openai101 && LocalFrame106.publicText(task.goal) &&
        !VoicePrivacy96.secret(task.goal) && active() && Owner106.hybrid(service,profile,g) &&
        ImageGate104.eligible(profile.access96,g,v,hybrid149=true)
    private fun imageAllowed(g:Grant61,v:View60)=if(hybridPermit149!=null)
        hybridPermit149==g && acceptedImage==v && permitted149(g,v,requireSession=true)
    else g==grant && ImageGate104.eligible(profile.access96,g,v) &&
        acceptedImage==v && !ending && !frozen() && canReadPixels() &&
        (owner106 && Owner106.image(service,profile,g) || profile.access96==Access96.DEV)

    // A grant can expose an option. No gesture is dispatched from the offer.
    private fun gestureRight(g:Grant61,titled:Boolean)=if(titled)
        Owner106.titledGesture(service,profile,g) else Owner106.gesture(service,profile,g)

    private fun gestureScope127(g:Grant61,source:View60)=owner106 && Owner106.gestureLab() &&
        task.supports63 && !task.planning104 && g==grant && !ending && !frozen() && pixelSession() &&
        OwnerSurface133.eligible(g,source) && currentOwner() &&
        Owner106.image(service,profile,g) && gestureRight(g,source.items.isNotEmpty())

    private fun gestureLive127(g:Grant61,source:View60)=gestureCanvas127==source && acceptedImage==source &&
        gestureScope127(g,source)

    // A coordinate action is neither a native tap nor a navigation grant.
    // Bind the actuator to one approved movement, only for the synchronous dispatch.
    private var dispatch174:Grant61?=null
    private var report174=false
    private fun gestureScope174(g:Grant61,source:View60)=owner106 && task.supports63 &&
        !task.planning104 && active() && currentOwner() && !ending && !protected && !frozen() &&
        planner==null && note==null && visit82==null && correction.isBlank() && revisedWindow169==null &&
        broadImage172==g && hybridPermit149==g && acceptedImage==source && g==grant &&
        Broad172.gestures174(service,profile,g) && hybridAudio168(source,g) &&
        OwnerSurface133.eligible174(g,source)
    private fun visualPermitted(source:View60,move:Move60)=if(hybridPermit149!=null)
        gestureScope174(grant,source) && OwnerSurface133.permits174(grant,source,move)
    else if(owner106)
        OwnerSurface133.permits(grant,source,move) && gestureLive127(grant,source)
    else profile.access96==Access96.DEV && grant.mode==Access61.VISUAL && grant.allows(move.op)

    private var searched152:SearchResult152?=null
    private var searchWaits152=0
    // A native search is a one-way narrowing for this task. Loss of the
    // additional grant cannot fall back to a screenshot or a general editor.
    private var searching176=false
    private var pendingSearch176:SearchResult152?=null
    private var retry176=false
    private fun searchRight176(g:Grant61=grant)=owner106 && planner==null && note==null && visit82==null &&
        !task.planning104 && task.supports70 && task.supports71 && task.controlCeiling101!=null &&
        g==grant && g.mode==Access61.NAV && !protected && currentOwner() &&
        Broad172.search176(service,profile,g)
    // A recorder permission is not proof of capture. A voice-started search
    // must first drain its worker and obtain exclusive local silence.
    @Volatile private var queryMuted176=false
    private fun querySilent176()=if(commands==null)!Registry61.anyMic(service)
        else queryMuted176 && captionSilence?.current()==true && !commands.attached168()
    private fun searchLive176()=searchRight176() && active() && !ending && !frozen() &&
        querySilent176() && correction.isBlank() && revisedWindow169==null
    private fun write176(v:View60,m:Move60):Boolean {
        if(!searching176 || m.op!="set_text" || !searchLive176())return false
        val prev=searched152
        return if(prev==null)!issued && Controller106.permitsSearch176(grant,v,m,browse,task.goal)
        else retry176 && prev.current(grant,v) && Search152.permits(grant,v,m,task.goal,grant.network,prev)
    }
    private fun dispatchQuery176(v:View60,m:Move60):Boolean {
        val pending=pendingSearch176 ?:return false
        return searching176 && searchLive176() && runtime.dispatchSearch176(v,m,pending)
    }
    private fun searchAccess152()=owner106 && planner==null && note==null && visit82==null &&
        (if(searching176) searchRight176() else !grant.network && currentOwner() && Owner106.search(service,profile,grant))
    private fun offersSearch152()=!searching176 && !issued && searched152==null && searchAccess152() && correction.isBlank()
    // A picture-only reader has no Browse106. The same public WebView
    // policy must apply to the offer and the final proof, even after the
    // JPEG has been discarded. This never grants navigation.
    private fun imageSession157(v:View60)=hybridPermit149==grant &&
        permitted149(grant,v,requireSession=true)
    private fun decision106(v:View60,m:Move60):Decision60 {
        if(searching176 && m.op=="set_text")return if(write176(v,m))Decision60.AUTO else Decision60.DENY
        val result=searched152
        if(result!=null)return if(m.op=="done" && m==Move60("done",m.id) && searchAccess152() &&
            result.citable(grant,v,m.id))Decision60.AUTO else Decision60.DENY
        if(m.op=="set_text" && browse?.restoredDown166(v)!=null)return Decision60.DENY
        if(m.op=="set_text" && offersSearch152())
            return if(Search152.permits(grant,v,m,task.goal))Decision60.AUTO else Decision60.DENY
        return Controller106.decision(grant,v,m,browse,
        m.op=="set_text" && editsAllowed(),(m.op in setOf("toggle","progress") || browse!=null && v.items.any { it.slider!=null }) && controlsOffered(),
        m.op=="done" && v.items.size>1 && localAllowed(),imageSession157=grant.network && imageSession157(v))
    }

    private val scroll105=Owner105.Scroll()
    private var experience:Experience82?=null
    private val explore=visit82?.takeIf{it.explore}?.let{
        Explore83(it.grant,networkApproved=it.grant.network,listOnly=it.listOnly,extended=it.extended,steps=scope.steps,discover105=it.discover105)
    }
    private var exploring:Pair<View60,Move60>?=null
    var qaDiscovery106: ((View60, Move60?, Boolean) -> Unit)? = null
    // Mobile QA sees only the proposed action and a local change bit.
    var qaStroke170: ((Move60, Boolean) -> Unit)? = null
    var qaScroll106: ((android.view.accessibility.AccessibilityEvent,Long)->Unit)? = null
    fun scroll106(event:android.view.accessibility.AccessibilityEvent, revision:Long) {
        if(owner106){
            if(browse!=null && active() && !ending && !protected && !frozen() && event.packageName?.toString()==pkg) {
                browse?.scroll(event,revision)
                if (BuildConfig.BUILD_TYPE=="mobileQa" && !grant.network) qaScroll106?.invoke(event,revision)
            }
            return
        }
        if (explore==null && qaScroll106==null) return
        if (!active() || ending || protected || frozen() || grant.network ||
            profile.access96!=Access96.DEV || event.packageName?.toString()!=pkg) return
        if (BuildConfig.BUILD_TYPE=="mobileQa") qaScroll106?.invoke(event,revision)
        if(exploring?.second?.op in setOf("down","up")) explore?.scroll106(event,revision)
    }
    private val main=Handler(Looper.getMainLooper())
    private val voice=(service.application as AccessApp).liveVoice
    private val panel=ControlPanel50(service){stop(StopReason.PANEL)}
    private var frameDeadline=Long.MAX_VALUE
    private fun partialObservation161() = !ending && partialAccess173()
    private fun partialAccess173() = owner106 && planner==null && !issued &&
        !protected && !frozen() && commands==null && !Registry61.anyMic(service) && scope.control101!=null &&
        note==null && visit82==null && correction.isBlank() && profile.processor.openai101 &&
        active() && currentOwner() && Owner106.hybrid(service,profile,grant)
    internal fun webTabs165(g:Grant61)=owner106 && g==grant && active() && currentOwner() &&
        !protected && !ending && !frozen() && note==null && visit82==null &&
        Owner106.webTabs165(service,profile,g)
    // Observation may precede the first image approval. No operation leaves the
    // phone until a task, a fresh hybrid frame and the current OWNER grant agree.
    internal fun webScroll175(g:Grant61):Boolean = owner106 && g==grant && g.network &&
        g.mode==Access61.NAV && !g.assisted95 && !g.publicOnly157 && !g.autoTabs &&
        !protected && !ending && !frozen() && !issued && note==null && visit82==null &&
        active() && currentOwner() && Broad172.webScroll175(service,profile,g)
    private fun webScope175(g:Grant61)=broadImage172==g && hybridPermit149==g &&
        correction.isBlank() && revisedWindow169==null && webScroll175(g)
    private val driver=Hands60(service,{active()&&!ending&&!frozen()&&SystemClock.uptimeMillis()<=frameDeadline},
        extendedEditor=::longEditor101,browse106=owner106,linkedControls138=::ownerControls,localCaption={ view ->
            view.pkg==pkg && localAllowed() && LocalVision104.offer(profile.access96,view,grant,task.goal,::localAllowed)
        },publicNetwork157={ owner106 && grant.network },partial161=::partialObservation161,
        window162={owner106 && active() && Owner106.hybrid(service,profile,grant)},
        webTabs165={webTabs165(grant)},visual174={dispatch174},webScroll175={webScroll175(grant)},
        search176={grant.takeIf { searchRight176(it) }},replace176=::dispatchQuery176){service.revision60}
    private val observer:Observation60=driver
    private val actuator:Actuator60=driver
    private val vision:Vision60=Vision60(service,imageAllowed={a,g,v->
        a==profile.access96 && imageAllowed(g,v)
    },ownerGesture127=::gestureLive127,ownerGesture174=::gestureScope174,observeHybrid170={g ->
        // The same observer handles privacy handoff, including a transient
        // change that disappears before the capture callback.
        if (g==grant && owner106) read() else null
    },onSecureWindow={
        // Revoke pending text, voice, gestures and model requests synchronously.
        // A secure surface by itself does not prove that login is requested.
        protected=true
        stop(StopReason.WINDOW)
    },qaFailure={ cause ->
        if(BuildConfig.BUILD_TYPE=="mobileQa")Log.i("MilaAndroid","qaCapture="+cause.name)
    })
    private val screenOcr105=ScreenOcr105(service)
    private val audio=service.getSystemService(AudioManager::class.java)
    private val focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(speechAttributes)
        .setOnAudioFocusChangeListener{if(it<0)stop(StopReason.AUDIO_FOCUS)}.build()
    val settling=Settling60()
    private val runtime=Runtime60(scope.steps,scope.timeout,control101=scope.control101,owner106=owner106,now=SystemClock::elapsedRealtime)
    private var next=1
    @Volatile private var running=false
    @Volatile private var transferred=false
    @Volatile private var ending=false
    private val session91 = Handoff91.audio.permit()
    private var attempts=0
    private var deadline=0L
    private var speaking=false
    private var afterCue:(()->Unit)?=null
    private var call:MilaClient?=null
    private var mutation:Pair<View60,Move60>?=null
    @Volatile private var held:Photo60?=null
    private var evidence:View60?=null
    private var readingEvidence:ScreenReading60?=null
    private var controlResult153=false
    private var gestureReport=false
    private var titledReport=false
    private var readArea:Box60?=null
    private fun stillVisible(v:View60,fresh:View60?):Boolean {
        if(fresh==null)return false
        return readArea?.let{Ground60.sameRegion(v,fresh,it)}?:Guard60.sameRead(v,fresh)
    }
    private fun resultVisible(v:View60,fresh:View60?)=
        (!controlResult153 || fresh==v && ownerControls()) &&
        (searched152==null || fresh!=null && searchAccess152() && searched152?.current(grant,fresh)==true) &&
            (!gestureReport || fresh==v && if(report174)
                broadImage172==grant && Broad172.gestures174(service,profile,grant)
            else pixelSession() && gestureRight(grant,titledReport)) &&
            (localReading?.current(fresh,grant)?:readingEvidence?.let{it.read(fresh)!=null}?:stillVisible(v,fresh))
    private val pkg get()=scope.grants.getValue(app).pkg
    private val grant get()=scope.grants.getValue(app)
    private val planner get()=scope.planner
    private val adaptive104 get()=task.planning104 && scope.control101!=null && planner!=null &&
        note==null && visit82==null && (profile.access96==Access96.DEV || owner106) && profile.processor.openai101
    private var paused=false
    private var commandSpeaking=false
    private var statusSpeaking=false
    private val refusalAfterStatus = ControlHandoff50()
    @Volatile private var generation=0
    private var nextNeedsPhoto=false
    private var priorTerminal=false
    private val interruptedRead=ReadInterrupt129()
    @Volatile private var reviseRead=false
    private var waitingForTranscript129=false
    private var readSlotConsumed=false
    private var terminalImage168=false
    private val finalRead179=Revision179.FinalRead()

    private fun revisableRead()=owner106 && task.readAvailable129 && profile.scribe && commands!=null &&
        microphoneAllowed() && currentOwner() && !issued && !protected && !ending && active() &&
        !grant.network && !grant.autoTabs && !grant.assisted95 && grant.mode==Access61.READ &&
        grant.pkg !in Apps60.packages.values && scope.grants.size==1 && scope.control101!=null &&
        planner==null && note==null && visit82==null && !localCorrection && !captionTerminal &&
        !task.planning104 && !awaitingConsent && pending==null && held==null && visualEffect==null &&
        task.goal.length in 1..500 && OwnerProtocol106.public129(task.goal)

    // Keep only the coordinates of an unissued step. No image, movement or
    // old confirmation may be carried into a fresh offer after resuming.
    private class Resume169(val grant:Grant61,val seq:Int,val window:Int)
    private var resumeImage169:Resume169?=null
    private var capturing179:Revision179.Window?=null
    private var pausedWindow179:Revision179.Window?=null
    private var frozenKey179:String?=null
    private var acknowledgedPause179=false
    private val revisions179=Corrections179()
    private var unsubmitted178:Photo60?=null
    private var resumeUnsubmitted178=false
    private var revisedWindow169:Resume169?=null
    private var waitingCommand169:((Boolean)->Unit)?=null
    private fun revisedImage169(g:Grant61,v:View60):Boolean {
        val at=revisedWindow169 ?:return false
        return at.grant==g && v.window==at.window && planner==null && !issued &&
            commands!=null && scope.correctHybrid169(correction,app) && voiceWindow168(v,g)
    }
    private fun pauseTask(unissued:Boolean=false,spoken169:Boolean=false):Boolean{
        if(paused)return true
        if(exploring!=null)return false
        if(hybridPermit149!=null && held==null && capturing179!=null) {
            // Frozen between permission and first capture. There is no model
            // result to consume or retry, but the original surface still binds.
            if(!spoken169 || issued || mutation!=null || visualEffect!=null || call!=null)return false
            pausedWindow179=capturing179
            capturing179=null
        }
        if(hybridPermit149!=null && held!=null) {
            val view=acceptedImage ?:return false
            if(!spoken169 || priorTerminal || issued || call!=null || mutation!=null || visualEffect!=null ||
                !liveImageVoice168(view,grant) || !exact(view) || resumeImage169!=null ||
                next>scope.steps || revisedWindow169!=null)return false
            pausedWindow179=Revision179.Window(view)
            resumeUnsubmitted178=unsubmitted178===held
            resumeImage169=Resume169(grant,next,view.window)
        }
        if(!runtime.pause(unissued=unissued||awaitingConsent,remaining=planner?.remaining ?: 1,
                sameImageWindow=nextRead177!=null && nextRead177===waitWindow170)||planner?.pause()==false)return false
        ++generation
        paused=true
        scroll177=null
        unsubmitted178=null
        vision.cancelLocal106()
        acceptedImage=null; gestureCanvas127=null
        screenOcr105.cancel()
        experience?.abandon()
        deferred=null
        invalidateQuestion()
        // A spoken pause cannot widen a pending wait into a new window
        // or reset the one-shot repeat barrier for the same pixels.
        if(waitWindow170==null && !waitedOnSame170)lastPicture149=null
        held?.jpeg?.fill(0)
        held=null
        if(visualEffect!=null)return false
        return true
    }
    private fun resumeTask():Boolean{
        if(!paused || call!=null && resumeImage169!=null)return false
        pausedWindow179?.let { surface ->
            val fresh=read() ?:return false
            if(!surface.matches(fresh) || !voiceWindow168(fresh,grant))return false
        }
        if(correction.isNotEmpty() && revisions179.current(scope.correctionKey179(app))!=correction)return false
        waitWindow170?.let { at ->
            val fresh=read() ?:return false
            if(issued || at.grant!=grant || next!=at.seq || fresh.window!=at.window ||
                !voiceWindow168(fresh,grant))return false
        }
        resumeImage169?.let { at ->
            val fresh=read() ?:return false
            if(issued || at.grant!=grant || next!=at.seq || fresh.window!=at.window || !voiceWindow168(fresh,grant) ||
                !resumeUnsubmitted178 && !hybridSession149.permitResume169(task.id,app,next,SystemClock.uptimeMillis()))return false
            resumeUnsubmitted178=false
            resumeImage169=null
        }
        if(!runtime.resume()||planner?.resume(app)==false)return false
        // Keep the pin across playback of the resume announcement and the
        // subsequent settling interval, until a fresh frame is attached.
        paused=false
        acknowledgedPause179=false
        if(call==null)deferred=::freshDecision
        return true
    }
    private fun freshDecision(){
        // A terminal read can be superseded only by the already pending
        // spoken correction on this same device and task. No other retry.
        if(reviseRead && (!priorTerminal || !interruptedRead.ready() || !revisableRead()))
            return fail("Nie mogę bezpiecznie poprawić tego odczytu. Powtórz prośbę.")
        if(priorTerminal && !reviseRead)return fail("Zakończyłam poprzedni odczyt bez potwierdzenia. Poproś o nowy.")
        if(!nextNeedsPhoto)return awaitView(delay=100)
        if(note!=null || explore!=null)return stop()
        val v=read()?:return fail()
        if(v.dialog||grant.mode!=Access61.VISUAL||!runtime.prepareCapture(v))return fail()
        if(!imageAllowed(grant,v))return fail("Wznów odczyt obrazu nowym poleceniem.")
        val epoch=generation
        vision.capture(v,{generation==epoch&&exact(v)&&!frozen()}){pic->
            if(epoch!=generation||!active()||ending){pic?.jpeg?.fill(0);return@capture}
            if(pic==null)return@capture fail()
            held=pic
            gate{decide(v,pic)}
        }
    }
    private var deferred:(()->Unit)?=null
    private var awaitingConsent=false
    private var pending:String?=null
    private var accept:(()->Unit)?=null
    private var repeatQuestion:(()->Unit)?=null
    private var commandCall:MilaClient?=null
    private var localEditorReview101=false
    private var controls=0
    private var correction=""
    private fun corrected96(text:String,key:String?):Boolean{
        if(key==null || key!=scope.correctionKey179(app) || !revisions179.record(key,text))return false
        approvedImages158.clear()
        broadImage172=null
        correction=revisions179.current(key)
        return true
    }
    private var localCorrection=false
    // A profile may use only its own disclosure. A synthetic source is
    // accepted exclusively by the isolated mobileQa transport, with RECORD_AUDIO denied.
    private val syntheticInput=qaPcm106!=null
    private fun microphoneAllowed():Boolean {
        if(owner105 || !profile.scribe)return false
        if(!owner106)return !syntheticInput && Registry61.microphone(service)
        val granted=service.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        return Registry61.ownerMic(service,profile) &&
            (if(syntheticInput) BuildConfig.BUILD_TYPE=="mobileQa" && !granted else granted)
    }
    private fun consent63()=task.supports63 && if(owner106)
        !syntheticInput && Registry61.ownerOverlap(service,profile) else Registry61.overlap(service)
    private fun mayCapture63()=consent63() && !issued && !ending && !awaitingConsent && pending==null &&
        visualEffect==null && mutation==null && !priorTerminal && afterCue==null && active()
    private var visualEffect:VisualReceipt?=null
    private var issued=false
    private var localPlayback=false
    private val speechWindow178=SpeechWindow178()
    private var audioSample178:View60?=null
    private fun audioReset178(){
        audioSample178=null
        speechWindow178.reset()
    }
    private fun audioPermitted178():Boolean {
        audioSample178=null
        if(!transferred || vision.protectedWindow170)return false
        val sample=read(ObservationUse.AUDIO) ?:return false
        if(owner106 && !speechWindow178.sample(sample,grant,generation))return false
        audioSample178=sample
        return true
    }
    private fun audioCurrent178():Boolean {
        if(vision.protectedWindow170)return false
        val seen=audioSample178 ?:return false
        return !owner106 || seen.revision==service.revision60 && speechWindow178.sample(seen,grant,generation)
    }
    private fun beforeAudio171(done:(Boolean)->Unit) {
        if (!owner106) return done(true)
        val pinned = grant
        val view = read(ObservationUse.AUDIO) ?: return done(false)
        val epoch = generation
        if(!speechWindow178.sample(view,pinned,epoch))return done(false)
        if (!Owner106.hybrid(service,profile,pinned))
            return done(speechWindow178.approve(view,pinned,epoch))
        // Vision60 checks the active window for both captures. Keep the
        // repeated inner predicate cheap, then inspect the full tree again.
        fun valid() = !protected && transferred && generation == epoch && pinned == grant &&
            running && service.run60 === this && currentOwner() && profile.identity90.current &&
            Handoff91.audio.valid(session91) && voiceWindow168(view,pinned) &&
            service.revision60==view.revision
        vision.beforeAudio171(view,::valid,held?.takeIf { hybridPermit149==pinned }) { approved ->
            val same = approved && valid() && read(ObservationUse.AUDIO)==view &&
                speechWindow178.approve(view,pinned,epoch)
            if (!same && epoch == generation && running && !protected) privateWindow(ObservationUse.AUDIO)
            done(same)
        }
    }

    private val commands:Voice61?=if(microphoneAllowed())Voice61(profile,
        valid={active() && !protected && !vision.protectedWindow170 && (!ending || localPlayback) && microphoneAllowed()},
        // A packet or speech commit always needs an uninterrupted private-window check.
        // Never retry a failed audio check or reuse a previous observation.
        permittedWindow=::audioPermitted178,
        freeze={frozenKey179=scope.correctionKey179(app);panel.confirmation(null);panel.stage("listen")},heard=::heard,stop=::stop,
        failure={msg->if(!ending)fail(msg) else if(localPlayback)stop()},qaPcm106=qaPcm106,
        beforeAudio171=if(owner106)::beforeAudio171 else null,
        audioReset178=::audioReset178,audioCurrent178=::audioCurrent178
    ) else null
    private fun frozen()=paused || commandSpeaking || (!localEditorReview101 && captionSilence==null && commands?.blocked==true)
    private fun longEditor101()=scope.control101!=null && profile.processor.openai101 && (profile.access96==Access96.DEV || editsAllowed()) &&
        task.supports70 && !grant.network && planner==null && note==null && visit82==null && correction.isBlank()
    // Exactly one continuation. No unverified execution while the user is speaking.
    private fun gate(action:()->Unit){
        if(!active()||ending)return
        // A spoken progress update owns the local interruption monitor.
        // Do not reserve a movement until it retires. pauseTask() and STOP
        // invalidate this same one-shot continuation, including on barge-in.
        val finishingCue=speaking && commands!=null && browse!=null
        if(frozen() || finishingCue){
            if(deferred!=null)return stop()
            val stamp=generation
            deferred=if(finishingCue) ({
                if(stamp!=generation || protected || ending || !active() || frozen())stop()
                else action()
            }) else action
        }else action()
    }
    private fun resumeFlow(){
        if(!active()||ending)return
        val askAgain=repeatQuestion
        if(!paused && askAgain!=null){
            invalidateQuestion()
            askAgain()
            return
        }
        // The server grants exactly one voice intervention for a passive read.
        // Do not open a second cloud recorder while the replacement is pending.
        if(!readSlotConsumed && !terminalImage168 && !finalRead179.spent)commands?.listen(paused=paused)
        if(paused)return
        val action=deferred
        deferred=null
        action?.invoke()
    }
    private fun invalidateQuestion(){
        panel.confirmation(null)
        awaitingConsent=false
        pending=null
        accept=null
        repeatQuestion=null
    }
    private fun heard(turn:Voice61Turn){
        if(!active()||ending||protected)return
        val source=read(ObservationUse.AUDIO) ?:return lostWindow()
        if(turn.overlap && (!paused || !mayCapture63() || turn.pending!=null))return stop()
        if(turn.pending!=null && (turn.pending!=pending || !awaitingConsent || accept==null))return stop()
        if(Guard60.privateText(turn.text))return fail("Przerwałam działanie, żeby chronić dane logowania.")
        if(turn.text.isEmpty())return command(turn,"unclear")
        if(owner106 && !speechWindow178.current(source,grant,generation))return stop()
        val goalKey=if(turn.overlap)scope.correctionKey179(app) else frozenKey179
        if(!revisions179.safeBeforeOperator(goalKey,turn.text))
            return fail("Przerwałam działanie, żeby chronić prywatne dane.")
        if(revisedWindow169!=null && !paused) {
            val asking=turn.pending!=null
            val submitted=task.revision179 && held!=null && held!==unsubmitted178 && hybridPermit149==grant
            if(!finalRead179.accepts(asking,submitted) || !asking && !finalRead179.consume())
                return fail("Przerwałam odczyt. Poproś o ponowne sprawdzenie widoku.")
        }
        val client=client(profile)
        if(!microphoneAllowed())return stop()
        commandCall=client
        val seq=++controls
        val read129=seq==1 && !turn.overlap && !turn.paused && turn.pending==null &&
            (waitingForTranscript129 || call?.read129==true) && revisableRead() && interruptedRead.intercept()
        if(waitingForTranscript129){
            waitingForTranscript129=false
            if(!read129)return stop()
            interruptedRead.finishRead(true)
        }
        if(read129){
            readSlotConsumed=true
            progress.close()
        }
        client.read129=read129
        val pinned=grant
        val epoch=generation
        val finalRevision=revisedWindow169!=null && !paused
        val revokeOffered=owner106 && !finalRevision && !read129 && !turn.overlap && turn.pending==null &&
            !awaitingConsent && pending==null && paused==turn.paused && broad172(pinned)
        client.broad172=revokeOffered
        val sentFrame=!finalRevision && planner==null && !read129 && !awaitingConsent && pending==null &&
            !issued && !terminalImage168 && !priorTerminal && next>1 && !resumeUnsubmitted178 &&
            (turn.paused && acknowledgedPause179 && resumeImage169!=null || !turn.paused && held!=null &&
                held!==unsubmitted178 && hybridPermit149==pinned)
        val revise=Revision179.offer(turn,task.revision179 && owner106,sentFrame,paused)
        client.revision179=revise
        if(owner106)client.ownerValid105={currentOwner() && microphoneAllowed() && !protected && running && !ending &&
            generation==epoch && grant==pinned && service.revision60==source.revision &&
            profile.identity90.current && Handoff91.audio.valid(session91) &&
            (!revokeOffered || broad172(pinned))}
        thread(name="Mila-goal",isDaemon=true){
            val result=runCatching{
                require(!turn.overlap || consent63())
                client.next60(turn.packet(task.id,seq))
            }.getOrNull()
            main.post{
                if(!active()||ending||protected||client!==commandCall)return@post
                if(!microphoneAllowed())return@post stop()
                commandCall=null
                val current=read(ObservationUse.AUDIO) ?:return@post lostWindow()
                if(owner106 && (generation!=epoch || pinned!=grant || source!=current ||
                    !speechWindow178.current(current,grant,epoch)))return@post stop()
                if(turn.overlap && (!paused || !mayCapture63()))return@post stop()
                if(result=="broad_revoke172") {
                    // The client also verifies the echoed contract. Consume the
                    // utterance exactly once, with dispatch blocked until STOP.
                    if(!revokeOffered || epoch!=generation || current!=source || turn.paused!=paused ||
                        awaitingConsent || pending!=null || !broad172(pinned) ||
                        commands?.withdraw172(turn)!=true)return@post stop()
                    return@post revoke172()
                }
                if(result==null)fail("Nie rozpoznałam dalszego polecenia. Przerwałam działanie.")
                else command(turn,result,read129,revise,goalKey)
            }
        }
    }
    private fun revoke172(){
        // Revocation normally stops this controller synchronously. A failed
        // write must also retire the in-flight response and all continuations.
        val revoked=try { runCatching { Broad172.revoke(service,profile) }.getOrDefault(false) }
            finally { stop() }
        if(!profile.identity90.current || !service.dailyUnlocked() || service.run60!=null)return
        val message=if(revoked)"Cofnęłam szeroki dostęp. Zadanie zatrzymane."
            else "Zatrzymałam zadanie. Nie potwierdziłam cofnięcia dostępu. Sprawdź ustawienia."
        runCatching { android.widget.Toast.makeText(service,message,android.widget.Toast.LENGTH_LONG).show() }
        if(revoked)runCatching {
            service.getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(
                VibrationEffect.createOneShot(95,VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
    private fun command(turn:Voice61Turn,action:String,read129:Boolean=false,
                        revise179:Boolean=false,key:String?=null){
        // Voice61 already blocked dispatch before the first frame left the
        // phone. Wait only for the in-flight receipt, never for a new call.
        // STOP, cancel and revocation always bypass this short handoff.
        if (hybridPermit149!=null && held!=null && call!=null &&
            action in setOf("pause","correct","unclear")) {
            if(waitingCommand169!=null || commands?.blocked!=true)return stop()
            val client=call
            val epoch=generation
            waitingCommand169={ canContinue ->
                if(!canContinue || epoch!=generation || !active() || protected || ending || !microphoneAllowed())
                    fail("Przerwałam działanie. Poproś o nowy odczyt aktualnego widoku.")
                else command(turn,action,read129,revise179,key)
            }
            main.postDelayed({
                if(call===client && waitingCommand169!=null && epoch==generation && active() && !ending){
                    waitingCommand169=null
                    stop()
                }
            },5_000L)
            return
        }
        commands?.resolve(turn,action){op->
            if(!active()||ending)return@resolve
            Log.i("MilaAndroid","voice=$op")
            if(read129 && op!="correct")interruptedRead.stop()
            if((read129 || waitingForTranscript129 || call?.read129==true) && op in setOf("pause","unclear"))
                return@resolve fail(if(op=="pause")"Zatrzymałam odczyt. Aby wrócić, poproś o niego ponownie."
                    else "Nie dosłyszałam zmiany. Zatrzymałam odczyt. Powtórz prośbę.")
            if(revisedWindow169!=null && !paused && !finalRead179.permits(op,turn.pending!=null))
                return@resolve fail("Nie potwierdziłam zgody na poprawiony odczyt. Zadanie zakończone.")
            if(terminalImage168 && op !in setOf("cancel","status"))
                return@resolve fail("Przerwałam odczyt. Powtórz prośbę, żeby sprawdzić aktualny widok.")
            if(captionTerminal && op !in setOf("cancel","reject","confirm","status"))
                return@resolve fail("Zakończyłam pytanie o odczyt. Możesz rozpocząć nowe zadanie.")
            when(op){
                "cancel","reject"->{ if(visit82!=null)return@resolve stop();experience?.close(); experience=null; return@resolve fail("Anulowałam dalsze działania.") }
                "confirm"->{
                    if(turn.pending==null||turn.pending!=pending||paused||syntheticInput||!microphoneAllowed())return@resolve stop()
                    val go=accept?:return@resolve stop()
                    invalidateQuestion()
                    if(!captionTerminal)commands.listen()
                    return@resolve go()
                }
                "pause","unclear"->{
                    if(!pauseTask(spoken169=op=="pause"))
                        return@resolve fail("Zatrzymałam działanie. Żeby wrócić, poproś o nowy odczyt.")
                    if(revise179 && op=="pause")acknowledgedPause179=true
                }
                "resume"->if(!resumeTask())return@resolve fail()
                "correct"->{
                    val picture=hybridPermit149!=null || owner106 && Owner106.hybrid(service,profile,grant)
                    if(key==null || key!=scope.correctionKey179(app) || paused!=turn.paused)
                        return@resolve fail("Zmienił się etap zadania. Powtórz prośbę.")
                    val pinnedResume=revise179 && turn.paused && resumeImage169?.let { at ->
                        !resumeUnsubmitted178 && at.grant==grant && at.seq==next &&
                            pausedWindow179?.matches(read() ?:return@resolve fail())==true
                    }==true
                    if(picture && (turn.overlap || turn.pending!=null || awaitingConsent ||
                        !pinnedResume && (turn.paused || held==null || unsubmitted178===held || revisedWindow169!=null) ||
                        !scope.correctHybrid169(turn.text,app)))
                        return@resolve fail("Zatrzymałam analizę obrazu. Powtórz zmieniony cel, żeby wybrać aktualne okno.")
                    if(explore!=null || note!=null)return@resolve fail("Wstrzymałam pracę. Podaj zmieniony cel jako nowe zadanie.")
                    if(read129) {
                        if(!revisableRead() || !OwnerProtocol106.public129(turn.text) ||
                            !interruptedRead.corrected())return@resolve fail("Nie mogę już poprawić tego odczytu.")
                        reviseRead=true
                    }
                    // A correction never repeats an earlier gesture or authorizes a new app.
                    if(issued||!scope.correct(turn.text,adaptive104)||!pauseTask(spoken169=picture))
                        return@resolve fail("Zatrzymałam poprzedni plan. Podaj nowy cel po powrocie do Mili.")
                    if(!turn.overlap){
                        if(picture){
                            revisedWindow169=resumeImage169 ?:return@resolve fail()
                            if(revise179)acknowledgedPause179=true
                            hybridPermit149=null
                        }
                        if(!corrected96(turn.text,key))return@resolve fail("Nie mogę bezpiecznie zapisać poprawki. Powtórz cel.")
                        localCorrection=false
                        // A revision made while paused never means resume. The
                        // new image contract also pauses on the first revision.
                        if(!revise179 && !turn.paused && !resumeTask())return@resolve fail()
                    }
                }
            }
            val msg=when(op){
                "pause"->if(syntheticInput)"Wstrzymałam zadanie." else "Wstrzymałam zadanie. Możesz je wznowić."
                "resume"->"Wznawiam."
                "status"->controlStatus50(grant.label,scope.completed,paused,
                    pending!=null || awaitingConsent,mutation!=null || visualEffect!=null,
                    browse?.spokenProgress() ?: progress.currentStatus156())
                "correct"->if(turn.overlap || paused)"Usłyszałam poprawkę. ${turn.text}. Zadanie wstrzymane. Poproś o wznowienie lub popraw." else "Uwzględnię poprawkę."
                else->"Nie zrozumiałam. Wstrzymuję działanie.".also{paused=true}
            }
            if(!commands.mute())return@resolve stop()
            commandSpeaking=true
            statusSpeaking=op=="status"
            announce(msg){ok->
                commandSpeaking=false
                val wasStatus=statusSpeaking
                statusSpeaking=false
                if(!ok||!active()||ending||protected)return@announce stop()
                if(wasStatus && BuildConfig.BUILD_TYPE=="mobileQa")Log.i("MilaAndroid","voice=status_played")
                if(read129 && op=="correct" && BuildConfig.BUILD_TYPE=="mobileQa")
                    Log.i("MilaAndroid","voice=correct_played")
                if(refusalAfterStatus.completed())return@announce
                if(turn.overlap && op=="correct"){
                    if(!paused || !mayCapture63() || read()==null)return@announce lostWindow()
                    // Commit only after the user heard the complete proposed correction.
                    localCorrection=true
                    if(!corrected96(turn.text,key))return@announce stop()
                }
                resumeFlow()
            }
        }
    }
    // During announcements, an opt-in local transcript can propose a correction.
    // It may never grant permission or resume execution.
    private fun announce(text:String,unissued:Boolean=false,done:(Boolean)->Unit){
        val input=commands?:return voice.say(text,1f,{},done)
        val commandReading=commandSpeaking && paused && !unissued
        fun interrupt(turn:Voice61Turn?){
            val waitingForQuestion=afterCue!=null && !ending
            speaking=false
            afterCue=null
            commandSpeaking=false
            statusSpeaking=false
            if(!active() || ending || commandReading || readSlotConsumed || terminalImage168 || finalRead179.spent || refusalAfterStatus.waiting)stop()
            else {
                val local=if(turn!=null && owner106)
                    read(ObservationUse.AUDIO)?.takeIf { speechWindow178.current(it,grant,generation) }
                        ?:return stop() else null
                if(!pauseTask(unissued || waitingForQuestion))return fail("Nie mogę bezpiecznie wznowić tej czynności.")
                if(local!=null) {
                    if(read(ObservationUse.AUDIO)!=local)return stop()
                    audioReset178()
                    if(!speechWindow178.approve(local,grant,generation))return stop()
                }
                panel.stage("listen")
                if(turn==null)input.listen(paused=true) else heard(turn)
            }
        }
        input.announce(voice,text,interrupted={interrupt(null)},done=done,
            allowOverlap={ !unissued && !commandReading && mayCapture63() },overlap={interrupt(it)})
    }
    private val receiver=object:BroadcastReceiver(){
        override fun onReceive(context:Context,intent:Intent){stop(StopReason.DEVICE_EVENT)}
    }
    private val progress:ControlProgress50=ControlProgress50.duringNavigation({commands?.justListening()==true}){msg->
        if(active() && !ending && !speaking && !terminalImage168 && !finalRead179.spent && !frozen() && pending==null &&
            !(commands!=null && hybridPermit149!=null && (held!=null || acceptedImage!=null)) &&
            commands?.muteProgress169()!=false){
            speaking=true
            announce(msg){ok->
                speaking=false
                val pending=afterCue
                afterCue=null
                when {
                    !ok -> stop(StopReason.PLAYBACK)
                    !active() -> stop()
                    pending!=null -> pending()
                    ending || readSlotConsumed || terminalImage168 || finalRead179.spent -> Unit
                    browse!=null && commands!=null && deferred!=null -> resumeFlow()
                    else -> commands?.listen()
                }
            }
        }
    }

    private fun active(closingNotice:Boolean=false)=running && !protected && Handoff91.audio.valid(session91) &&
        !VoicePrivacy96.local(service) && !Handoff91.blocked &&
        captionSilence?.current()!=false && profile.identity90.current && SystemClock.elapsedRealtime()<deadline && service.run60===this && NavService.current===service &&
        (if(ending && visit82!=null)experience?.currentVisit(grant)==true else visit82?.valid(service)!=false) && note?.current(ending || closingNotice)!=false && (!localCorrection || consent63()) && service.dailyUnlocked() && panel.ready && Apps60.consented(service) &&
        (if(owner106) Owner106.currentScope(service,profile,task,scope.grants) &&
            broadImage172?.let(::broad172)!=false else scope.current(service))
    private fun allowed(alias:String)=active() && "app_"+alias in task.offered && alias in scope.grants
    @Volatile private var protected=false
    private fun privateWindow(use: ObservationUse) {
        if (protected || !running || service.run60 !== this) return
        protected = true
        if (BuildConfig.BUILD_TYPE == "mobileQa")
            Log.i("MilaAndroid", "windowFailure=${driver.observationFailure?.name ?: "UNAVAILABLE"}:${use.name}")
        // Freeze before Handoff91 stops the planner. Ordinary navigation never
        // inherits assisted read scope or a permit to replay a previous action.
        val capsule=if(task.turns96.isEmpty() || !Consent96.enabled(service))null else {
            val turns=task.turns96+revisions179.history(scope.correctionKey179(app))
            (if(planner!=null)planner?.capsule96(turns,issued)
             else Capsule96.create(turns,needsClarification=issued))
                ?: Capsule96.create(listOf(""),needsClarification=true)
        }
        Handoff91Navigation(service, grant, profile.identity90, deadline, capsule).handoff(grant.identityScope91())
        stop()
    }
    private val audioWatch=AudioWatch137()
    private fun idleRequest(checked:View60?=acceptedImage):Any? {
        if(!owner106 || commands==null || ending || protected || issued || held!=null ||
            pending!=null || evidence!=null || frozen() || speaking || grant.network)return null
        return call ?: if(hybridPermit149==grant)
            audioWatch.capture(capturing179,acceptedImage,checked) else null
    }
    private fun read(use: ObservationUse = ObservationUse.OPERATOR):View60?{
        // Voice61 brackets this synchronous AUDIO call with active() on the
        // main looper. That includes this controller's active() both times.
        if(protected || (use!=ObservationUse.AUDIO && !active()))return null
        // During playback only the same local evidence may be re-read.
        // Never re-enable the actuator, planner, microphone or image export.
        val expected=evidence?.takeIf { ending && it.omitted161.isNotEmpty() }
        val screen=if(expected==null)observer.observe(pkg) else {
            fun live() = ending && evidence===expected && readArea!=null &&
                service.revision60==expected.revision && partialAccess173() && Partial161.verified173(expected)
            if(!live())return null
            val check=Hands60(service,::live,browse106=true,publicNetwork157={grant.network},
                partial161=::live,window162=::live){service.revision60}
            val actual=check.observe(pkg)
            if(check.handoffRequired || !Privacy91.windowAllowed(pkg,actual)) {
                privateWindow(use)
                return null
            }
            if(actual!=expected || !live())return null
            actual
        }
        if(driver.handoffRequired || !Privacy91.windowAllowed(pkg, screen)){
            privateWindow(use)
            return null
        }
        // Keep the pin through the two full observations, including the
        // quiet interval after surface-only monitoring has already stopped.
        if (screen != null && (pendingPublicWindow?.let { it != screen.window } == true ||
                pausedWindow179?.matches(screen)==false)) {
            privateWindow(use)
            return null
        }
        // Every audio packet is checked against the current public app window,
        // including the question before the first image is captured.
        if (use==ObservationUse.AUDIO && screen!=null && owner106 &&
            (hybridPermit149!=null || Owner106.hybrid(service,profile,grant)) &&
            !voiceWindow168(screen,grant)) {
            privateWindow(use)
            return null
        }
        if(use==ObservationUse.AUDIO && screen!=null)idleRequest(screen)?.let {
            audioWatch.inspected(SystemClock.elapsedRealtime(),it,generation,screen.revision)
        }
        // The live audio guard still verifies the original window, without
        // turning microphone permission into a new source of observations.
        return if(screen!=null && owner106 && use!=ObservationUse.AUDIO && planner==null &&
            note==null && visit82==null && grant.mode==Access61.READ &&
            screen.items.any { '\n' in it.text } && !Owner106.localRead(service,profile,grant) &&
            !Owner106.hybrid(service,profile,grant))
            ReadingLines.project(grant,screen) else screen
    }
    private fun exact(view:View60)=active() && read()==view
    private fun current(v:View60,m:Move60,fresh:View60?=read()):Boolean {
        if(fresh==null)return false
        val bound=owner106 && m.op in setOf("set_text","progress","toggle") || searched152!=null
        val valid=fresh==v || (!bound && !longWrite101(m) && m.id.isNotEmpty() && HandsPolicy60.permits(v,fresh,m))
        if(!valid)Log.i("MilaAndroid","stale rev=${fresh.revision!=v.revision} count=${v.items.size!=fresh.items.size} labels=${fresh.items.map{it.text}!=v.items.map{it.text}} bounds=${fresh.items.map{it.box}!=v.items.map{it.box}}")
        return valid
    }
    private fun stage(id:String,dispatching:Boolean=false){
        panel.stage(id)
        progress.stage(id,dispatching)
        Log.i("MilaAndroid","stage=$id")
    }
    fun start(announced:Boolean,host:MilaFrontActivity){
        if (!Handoff91.audio.valid(session91) || !profile.identity90.current ||
            scope.grants.values.any { it.assisted95 }) return decline()
        if ((syntheticInput || owner106 && Registry61.ownerMic(service,profile)) && commands==null) return decline()
        if (visit82?.discover105==true && profile.access96!=Access96.DEV)return decline()
        if (owner105 && (useMemory82 || note!=null || visit82!=null || planner!=null ||
            scope.grants.size!=1 || !Owner105.eligible(grant) || scope.control101!=null))return decline()
        if (owner106 && (useMemory82 || note!=null || visit82!=null || !currentOwner() ||
            scope.control101==null || task.planning104!=(planner!=null) || !task.supports71 ||
            scope.grants.values.any{!Owner106.eligible(it)}))return decline()
        val now = SystemClock.elapsedRealtime()
        val budget = scope.control101?.let { cap ->
            if (!profile.processor.openai101 || (profile.access96!=Access96.DEV && !owner106) || !task.supports70) return decline()
            val started = task.controlStarted101 ?: return decline()
            cap.remainingTime(started, now)
        } ?: scope.timeout
        if (budget <= 0) return decline()
        deadline = now + budget
        service.run60=this
        running=true
        try{
            val f=IntentFilter(Intent.ACTION_SCREEN_OFF).apply{addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)}
            service.registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED)
            if(!panel.show())return stop()
        }catch(_:RuntimeException){return stop()}
        fun arm(n:Int){
            if(!running)return
            if(!panel.ready && n>0){main.postDelayed({arm(n-1)},50);return}
            if(!allowed(app))return stop()
            fun transfer(){
            if(!launch(app))return fail("Nie otworzyłam aplikacji. Uruchom zadanie ponownie.")
            transferred=true
            dismiss()
            if(!running || audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)return stop(StopReason.AUDIO_FOCUS)
            voice.onRouteLost={stop(StopReason.AUDIO_ROUTE)}
            progress.start(announced)
            progress.stage("open")
            watch()
            }
            fun begin(){ if(commands==null)transfer() else commands.start(host,::transfer) }
            if(note==null)begin() else note.checkpoint(0,{active()&&!ending}){
                if(it)begin() else caseNotice("Nie potwierdziłam zapisu sprawy. Nie otwieram aplikacji.")
            }
        }
        if(!useMemory82)main.postDelayed({arm(20)},120) else Memory80.load(service){ result->
            val state=result.getOrNull()
            if(running && state?.learning==true)experience=Experience82(service,state,scope.grants.values,visit82,planner)
            state?.clearBuffers()
            if(!running)return@load
            if(visit82!=null && experience?.visitOK(grant)!=true)return@load stop()
            main.postDelayed({arm(20)},120)
        }
        main.postDelayed({stop(StopReason.DEADLINE)},(deadline-SystemClock.elapsedRealtime()).coerceAtLeast(0))
    }
    private fun launch(alias:String):Boolean {
        if(!allowed(alias)||frozen())return false
        return runCatching {
            val name=scope.grants.getValue(alias).pkg
            val intent=checkNotNull(Apps60.launch(service.packageManager,name))
            require(intent.component?.packageName==name)
            driver.form.clear()
            driver.pinDeparture(initial=!transferred)
            service.scope60(name)
            require(!service.isCacheEnabled && service.serviceInfo.packageNames?.singleOrNull()==name)
            require(allowed(alias)&&!frozen())
            require(commands?.holdWindow() != false)
            service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            app=alias
            // Session approval is local to the app, even inside a multi-app plan.
            hybridPermit149=null
            broadImage172=null
            acceptedImage=null
            lastPicture149=null
            waitWindow170=null; waitedOnSame170=false; scroll177=null; nextRead177=null; readOnly177=false
            browse?.stop()
            browse=if(owner106 && Owner106.browse(service,profile,grant))Browse106(
                grant,true,hybrid149=Owner106.hybrid(service,profile,grant),
                webScroll175={webScroll175(grant)},
                // next has advanced before the offer. Keep one final observation per unfinished goal.
                actions159=if(scope.control101!=null) ({scope.steps - (next - 2) - (planner?.remaining ?: 1)}) else null
            ) else null
            pendingPublicWindow=null
            settling.launching(SystemClock.elapsedRealtime())
            awaitView(58,360)
            true
        }.getOrDefault(false)
    }
    private fun lostWindow(){
        if(!protected)fail("Nie widzę dozwolonego okna. Przerwałam działanie.")
    }
    private var pendingPublicWindow:Int?=null
    // Captures only the replacement view and its grant. Never a dispatch callback.
    private var pendingWithdrawal:((View60)->Boolean)?=null
    private fun windowInTransition(now: Long):Boolean {
        // A pane animation may postpone inspection of its children. Even when
        // busy, a pinned navigation must keep the original public window.
        if(settling.busy(now)) {
            pendingPublicWindow?.let { window ->
                if(!driver.sameSurface104(pkg,window))privateWindow(ObservationUse.GUARD)
            }
            return true
        }
        if(settling.waitingForApp(now) {
            val muted=owner106 && !issued && held==null && pendingPublicWindow==null &&
                call==null && pending==null && !protected && (commands?.heldForLaunch170() ?: true)
            driver.stillDeparting(pkg.takeIf { muted })
        })return true
        // Microphone is held from dispatch until two complete samples in awaitView.
        val monitor=settling.surfaceOnly106(now,call!=null && commands==null && !frozen() &&
            !issued && held==null && pending==null && !protected && adaptive104)
        if(monitor!=null){
            if(!driver.sameSurface104(pkg,monitor))privateWindow(ObservationUse.GUARD)
            return true
        }
        val expected=pendingPublicWindow
        val awaitingNotice = expected!=null && settling.waitForNotice106(now, driver.transientStatusVisible)
        if(awaitingNotice || (expected!=null || scope.control101!=null && !grant.network) && settling.changingPage104(now)){
            // The window can still be translated by the launch animation. Nothing can
            // read or act on it while the microphone is held for the first stable view.
            val launchOnly = expected==null && !issued && held==null && call==null &&
                pending==null && (commands?.heldForLaunch170() ?: true)
            if(!driver.sameSurface104(pkg,expected,launchOnly))privateWindow(ObservationUse.GUARD)
            return true
        }
        // Preserve the window binding while the stable samples are collected.
        // The first complete sample may expose a pending live announcement.
        return false
    }
    private fun watch(){
        if(!active())return stop(StopReason.INACTIVE)
        if(evidence?.let{!resultVisible(it,read(ObservationUse.GUARD))}==true)return stop(StopReason.READING_CHANGED)
        var interval=AudioWatch137.PERIOD
        if(!ending && transferred && !windowInTransition(SystemClock.elapsedRealtime())){
            val remaining=audioWatch.next(SystemClock.elapsedRealtime(),idleRequest(),generation,service.revision60)
            if(remaining>0L) interval=remaining
            else if(read(ObservationUse.GUARD)==null)return lostWindow()
        }
        main.postDelayed(::watch,interval)
    }

    // Only re-read; never replay an operation if an acknowledgement is missing.
    private fun awaitView(left:Int=48,delay:Long=185,last:View60?=null,stable:Int=0){
        val epoch=generation
        main.postDelayed({
            if(!active() || ending || epoch!=generation)return@postDelayed
            if(frozen()){gate{awaitView(left,100)};return@postDelayed}
            val now=SystemClock.elapsedRealtime()
            // The watchdog still inspects the full, authorised window. Avoid a
            // second traversal while it waits for the notice and layout to settle.
            val observed = if (windowInTransition(now) || settling.awaitingOffer(now, driver.transientStatusVisible))
                null else read(ObservationUse.OFFER)
            val v = observed?.takeUnless { settling.awaitingOffer(now, driver.transientStatusVisible) }
            val matches=if(v!=null && (v==last || adaptive104 && !issued &&
                Planning104.settled(last,v)))stable+1 else 0
            val settlingPane=v!=null && (v.dialog || v.items.none{it.text.isNotBlank() || it.ops.isNotEmpty()} ||
                v.items.any{it.role=="ProgressBar" && it.slider==null})
            if(protected || !running)return@postDelayed
            if(v!=null && matches >= (if(settlingPane) 6 else 1)){
                if (active() && !ending) decide(v,null,retryObservation={
                    if (left > 0) awaitView(left - 1, 145)
                    else fail("Nie widzę stabilnego, dozwolonego okna. Przerwałam działanie.")
                })
            }
            else if(left>0)awaitView(left-1,145,v,matches)
            else fail("Nie widzę stabilnego, dozwolonego okna. Przerwałam działanie.")
        },delay)
    }
    // A silent visit takes an exclusive lease. With VOICE_IMAGE168 we keep
    // the already active command channel only on a complete public screen.
    private fun capture149(v:View60,replaced:Boolean){
        val g=grant
        waitWindow170?.let { at ->
            if(replaced || at.grant!=g || next!=at.seq || v.window!=at.window)
                return fail("Zmieniło się okno. Przerwałam odczyt.")
        }
        val epoch=generation
        fun valid()=generation==epoch && permitted149(g,v) && read()==v
        fun begin(){
            if(!valid())return stop()
            if(commands==null) {
                if(captionSilence==null)captionSilence=Handoff91.audio.silenceForCaption(session91) ?:return stop()
            } else if (captionSilence!=null || !imageConsent172(g) || !voiceWindow168(v,g))return stop()
            if(hybridPermit149!=null && hybridPermit149!=g)return stop()
            hybridPermit149=g
            acceptedImage=v
            capturing179=Revision179.Window(v)
            stage("verify")
            // Vision60 re-observes the exact window and calls imageAllowed through
            // ImageGate104 on each live boundary. Keep this outer check to the
            // request identity, so audio can revalidate between frame operations.
            vision.capture(v,{generation==epoch && running && !protected && !frozen()},
                hybrid149={hybridPermit149==g && acceptedImage==v}) { img ->
                if(epoch==generation && !frozen())capturing179=null
                if(BuildConfig.BUILD_TYPE=="mobileQa")Log.i("MilaAndroid","qaFrame="+(img!=null))
                if(epoch==generation && active() && !ending && !protected && frozen() &&
                    !paused && !issued && held==null && commands!=null && !replaced) {
                    // A status request froze sampling before any packet was sent.
                    // Discard the candidate, then start with a new pair of captures.
                    img?.jpeg?.fill(0)
                    acceptedImage=null
                    return@capture gate {
                        begin() // rechecks the grant and exact view before capture
                    }
                }
                if(img==null || epoch!=generation || !running || protected || frozen()){
                    img?.jpeg?.fill(0)
                    if(epoch==generation && active() && !ending)fail(
                        if(vision.protectedWindow170)"Aplikacja chroni ten ekran przed zrzutami. Nie mogę odczytać tego obrazu."
                        else "Nie mogę bezpiecznie odczytać obrazu. Widok mógł się zmienić.")
                    return@capture
                }
                val same=lastPicture149==img.stamp
                val afterWait=waitWindow170?.window==v.window && !replaced
                readOnly177=same && afterWait && nextRead177!=null && nextRead177===waitWindow170
                nextRead177=null
                waitWindow170=null
                if(same && !afterWait){
                    img.jpeg.fill(0)
                    acceptedImage=null
                    fail("Widok się nie zmienił. Nie powtarzam poprzedniego kroku.")
                    return@capture
                }
                waitedOnSame170=same
                lastPicture149=img.stamp
                held=img
                unsubmitted178=img
                // Shot60 just completed live checks. Yield for audio and STOP.
                // decide() checks the window and grant again before preparing the offer.
                if(!main.post {
                    if (generation!=epoch || held!==img || !running || ending || protected) {
                        img.jpeg.fill(0)
                    } else gate { decide(v,img,checkedAgain=true,replaced149=replaced) }
                }) {
                    img.jpeg.fill(0)
                    stop()
                }
            }
        }
        if(!valid())return fail("Nie mogę bezpiecznie użyć obrazu w tym oknie.")
        if(broadImage172!=null && (broadImage172!=g || !broad172(g)))return stop()
        if(revisedWindow169==null && hybridPermit149==null && g !in approvedImages158 && broad172(g)) {
            broadImage172=g
            if(commands==null)begin() else commands.whenRecording { begin() }
            return
        }
        if(hybridPermit149==g || g in approvedImages158 || commands==null && Owner106.repeatImage155(service,profile,g))return begin()
        ask(v,Move60("vision"),visionQuestion178(g.label,g.mode==Access61.READ || revisedWindow169!=null)) {
            if(!valid())return@ask stop()
            approvedImages158.add(g)
            // A consent prompt disarms the previous recorder. Wait for the new
            // input before spending time in OCR or sending a picture. begin()
            // checks the same window and grant again, including spoken STOP.
            if(commands==null)begin() else commands.whenRecording { begin() }
        }
    }

    private fun decide(v:View60,photo:Photo60?,checkedAgain:Boolean=false,retryObservation:(()->Unit)?=null,replaced149:Boolean=false){
        if(pausedWindow179?.matches(v)==false)return stop()
        if((note!=null || explore!=null) && (photo!=null || v.dialog))return fail("W tym trybie nie odczytuję okien dialogowych ani zdjęć.")
        if(!checkedAgain && photo==null && experience?.unchanged(v)==true){
            val stamp=generation
            main.postDelayed({
                if(active() && !ending && generation==stamp)gate{
                    if(exact(v))decide(v,null,true,retryObservation) else {experience?.clear();awaitView()}
                }
            },650)
            return
        }
        if(!allowed(app))return stop()
        val current = read(if (retryObservation == null) ObservationUse.OPERATOR else ObservationUse.OFFER)
        if (current != v) {
            // Before an offer is sent, a complete public sample of the same
            // window may change. Acquire a new stable sample, never reuse it.
            if (retryObservation != null && Guard60.sameObservationWindow(v, current)) {
                if (BuildConfig.BUILD_TYPE == "mobileQa") Log.i("MilaAndroid", "offer=changed_before_send")
                retryObservation()
                return
            }
            return stop(StopReason.UNSTABLE_OFFER)
        }
        val replacing=pendingWithdrawal!=null || replaced149
        pendingWithdrawal?.let { matches ->
            if(retryObservation==null || photo!=null || !matches(v))return stop(StopReason.UNSTABLE_OFFER)
            pendingWithdrawal=null
        }
        if (commands!=null && !queryMuted176 && !issued && !searching176 && photo==null && !replacing &&
            v.items.any { it.nativeSearch152 } && searchRight176()) {
            val epoch=generation
            val access=grant
            if (captionSilence!=null || commandCall!=null || awaitingConsent || frozen() ||
                !commands.holdWindow())return stop()
            commands.retireAfterMuted {
                if(!running || ending || epoch!=generation || protected || !searchRight176(access))
                    return@retireAfterMuted stop()
                captionSilence=Handoff91.audio.silenceForCaption(session91) ?:return@retireAfterMuted stop()
                queryMuted176=true
                if(!exact(v) || !searchLive176())return@retireAfterMuted stop()
                decide(v,null,true,retryObservation)
            }
            return
        }
        if (retryObservation != null) {
            pendingPublicWindow=null
            settling.observationReady()
            // Never arm a recorder on a sample which the final offer check
            // rejected. A subsequent tick can safely open the same window.
            if(!queryMuted176)commands?.windowReady()
            if(!active() || ending)return
        }
        mutation?.let { (before,op)->
            mutation=null
            val applied=if(searching176)searchRight176() && searched152?.applied176(grant,before,v,op)==true
                else Guard60.applied(before,v,op,longWrite101(op))
            if(!applied)return fail("Nie potwierdziłam zmiany. Sprawdź stan przed ponowną próbą.")
            if(owner106 && op.op in setOf("toggle","progress")){
                if(!Controller106.applied(grant,before,v,op,ownerControls()) || !exact(v))
                    return fail("Nie potwierdziłam nowego stanu. Nie powtarzam zmiany.")
                val result=ControlSpeech153.result(before,v,op)
                    ?:return fail("Nie potwierdziłam nowego stanu. Nie powtarzam zmiany.")
                controlResult153=true
                return finish(result,v)
            }
            if(longWrite101(op))return finish("Potwierdziłam wpisanie odsłuchanego tekstu do pola.",v)
            if(op.op=="set_text"){
                if(searched152!=null){
                    if(!searchAccess152())return stop()
                    if(searched152?.current(grant,v)!=true){
                        // Some lists filter asynchronously. Observe only, never dispatch a second edit.
                        if(searchWaits152<3 && !frozen() && Guard60.sameObservationWindow(before,v) &&
                            Mask62.allowed(v) && v.items.singleOrNull { it.id==op.id }?.nativeSearch152==true &&
                            !v.dialog && exact(v)){
                            searchWaits152++
                            mutation=before to op
                            return awaitView(left=4,delay=180L*searchWaits152)
                        }
                        if(searching176 && searchWaits152>=3 && next<scope.steps && searchLive176() && exact(v) &&
                            searched152?.canCorrect176(grant,v,task.goal,grant.network)==true) {
                            retry176=true
                            return decide(v,null)
                        }
                        if(searched152?.ambiguousRows176()==true)
                            return fail("Widzę pozycje na liście, ale nie mogę potwierdzić, które są wynikami. Nie zmieniam zapytania.")
                        return fail("Wpisałam zapytanie, ale nie potwierdziłam nowych wyników. Nie ponawiam wpisu.")
                    }
                    return decide(v,null)
                }
                driver.form.accepted(before,op)
                return decide(driver.form.observe(v),null)
            }
        }
        visualEffect?.let { return checkVisualResult(it,v) }
        if(owner105 && (v.dialog || photo!=null || !Owner105.eligible(grant)))
            return fail("To okno wykracza poza publiczny odczyt. Przerwałam działanie.")
        if(owner106 && (v.dialog || !Owner106.eligible(grant) || photo!=null && !imageAllowed(grant,v)))
            return fail("Nie mam dostępu do tego widoku.")
        if(pausedWindow179==null && !searching176 && photo==null && !issued && !replacing && v.items.any { it.nativeSearch152 } &&
            searchRight176()) {
            if(!searchLive176() || next>=scope.steps ||
                !Controller106.observeSearch176(grant,v,browse,::searchLive176))
                return fail("Nie potwierdziłam bezpiecznego pola wyszukiwania.")
            searching176=true
        }
        val textSearch=searching176
        if(textSearch && (photo!=null || replacing || !searchLive176()))return stop()
        val hybrid=!textSearch && owner106 && Owner106.hybrid(service,profile,grant)
        if(v.omitted161.isNotEmpty() && (!hybrid || !partialObservation161() || !Partial161.verified173(v) || next!=1 || replacing))
            return fail("Nie widzę całego okna. Nie potwierdzę wykonania kroku.")
        scroll177?.let { sent ->
            scroll177=null
            if (sent.epoch!=generation || sent.grant!=grant || replacing || issued || textSearch ||
                photo!=null || v.revision<sent.view.revision) return stop()
            if (sent.view.copy(revision=v.revision)==v && runtime.alternative177(sent.view,v,
                    sent.move,Dispatch60.ACCEPTED,planner?.remaining ?: 1,browse ?: return stop()) && hybrid) {
                if (!hybridSession149.afterScroll177(task.id,app,next,SystemClock.uptimeMillis(),sent.move))
                    return fail("Nie potwierdziłam postępu. Nie powtarzam ruchu.")
                waitWindow170=Resume169(grant,next,v.window)
            }
        }
        if(pausedWindow179!=null && !hybrid)return stop()
        if(hybrid && photo==null)return capture149(v,replacing)
        if(!scope.observe(app,v,runtime))return fail()
        if(hybrid && (photo==null || !runtime.attachFrame149(v,grant,photo){imageAllowed(grant,v)}))return stop()
        if(hybrid)pausedWindow179=null
        if(textSearch) {
            val result=searched152
            if(result!=null && !runtime.resultSearch176(v,result,::searchLive176))return stop()
            if((result==null || retry176) && !runtime.offerSearch176(v,task.goal,result,::searchLive176))return stop()
        }
        val imageEligible=!textSearch && owner106 && task.goal.isNotBlank() && canReadPixels() && (photo!=null || next<scope.steps) &&
            ImageGate104.eligible(profile.access96,grant,v) && Owner106.image(service,profile,grant) &&
            LocalFrame106.publicText(task.goal) && !VoicePrivacy96.secret(task.goal) &&
            (photo!=null || v.items.none{it.ops.isNotEmpty()})
        // Both existing grants can overlap on one passive public canvas. The
        // proposal contains no pixels. "vision" only opens a second local prompt.
        val askImage:(()->Boolean)?=if(!imageEligible || photo!=null || v.items.size>1 ||
            task.planning104 || !Owner106.gestureLab()) null else ({
                canReadPixels() && Owner106.image(service,profile,grant) && currentOwner()
            })
        val local106=!textSearch && photo==null && localAllowed() &&
            runtime.offerLocal106(profile.access96,v,task.goal,askImage,::localAllowed)
        val choice125=local106 && askImage!=null && runtime.allows(v,Move60("vision"))
        val image106=hybrid || imageEligible && (!local106 || choice125)
        if(photo!=null && owner106 && !image106)return stop()
        // The enclosing scroll container may be masked by its editor. If this
        // is the untouched first view, narrow to the owner's separate native
        // search grant. Never substitute for a pending page transition.
        if(photo==null && !replacing && next==1 && offersSearch152() && browse?.initialObservation==true &&
            v.items.singleOrNull { it.nativeSearch152 }?.let { Search152.offer(grant,v,it) }==true &&
            BrowsePage106.read(grant,v)==null){
            browse?.stop()
            browse=null
        }
        if(!textSearch && (hybrid || photo==null) && !Controller106.observe(grant,v,browse,local106,image106,controlsOffered()))
            return fail("Nie potwierdziłam przejścia w aplikacji. Zatrzymuję działanie.")
        if(replacing) {
            val root=browse ?: return stop(StopReason.UNSTABLE_OFFER)
            if(!runtime.reobserved(v,root))return stop(StopReason.UNSTABLE_OFFER)
            if(BuildConfig.BUILD_TYPE=="mobileQa")Log.i("MilaAndroid","repair=observed_new_root")
        }
        if(visit82!=null && experience?.visitOK(grant)!=true)return stop()
        if(explore!=null){
            val learning=experience?:return stop()
            if(planner!=null || photo!=null || issued || frozen() || !exact(v))return stop()
            exploring?.let{ (before,m)->
                if(v.revision<=before.revision || !explore.confirmed(before,v,m))
                    return fail(if(m.op=="up") "Potwierdziłam przewinięcie listy, ale nie potwierdziłam powrotu."
                        else "Nie potwierdziłam zmiany widoku. Przerwałam poznawanie.")
                learning.observed(grant,v,false)
                exploring=null
            }
            val candidates=explore.options(v).filter{runtime.allows(v,it)}
            val move=explore.next(v,candidates,learning.known(grant,v,candidates),deadline-SystemClock.elapsedRealtime())
            if(BuildConfig.BUILD_TYPE=="mobileQa") qaDiscovery106?.invoke(v,move,explore.verified())
            if(move==null)return if(explore.verified())finish(explore.summary(),v,true) else fail(explore.summary())
            val item=v.items.singleOrNull { it.id==move.id }?:return fail()
            val returning = move.op=="up" && visit82?.discover105 == true && !grant.network &&
                profile.access96==Access96.DEV
            if(move !in candidates || !returning && move.op !in setOf("click","down") ||
                move.op=="click" && !Guard60.distinct(v,item) ||
                Guard60.classify(item,move.op,grant,v)!=Decision60.AUTO || !exact(v))return stop()
            runtime.sent(v,move)
            exploring=v to move
            return execute(v,move)
        }
        val helper=planner?.helper104==true
        if(helper && (!adaptive104 || grant.network || v.dialog || photo!=null || issued))return fail()
        if(photo==null && !issued && !helper){
            experience?.observed(grant,v,checkedAgain)
            experience?.seen(grant,v)
        }else experience?.abandon()
        if(held!==photo)held?.jpeg?.fill(0)
        held=photo
        Log.i("MilaAndroid","view nodes=${v.items.size} labels=${v.items.count{it.text.isNotEmpty()}}")
        if (scope.control101 != null && next > scope.steps) return fail("Osiągnęłam limit kroków dla tego zadania.")
        unsubmitted178=null
        val seq=next++
        val client=client(profile)
        val alias=app
        val lastOffer101 = scope.control101 != null && seq == scope.steps
        if(hybrid && !lastOffer101 && webScope175(grant)) {
            val current=grant
            browse?.let { page ->
                runtime.offerWebScroll175(v,page) { browse===page && webScope175(current) }
            }
        }
        val available=runtime.available(v).let { view ->
            when {
                lastOffer101 -> view.copy(items = view.items.map { it.copy(ops = emptyList()) })
                correction.isNotBlank() -> view.copy(items=view.items.map { it.copy(ops=it.ops-"set_text") })
                else -> view
            }
        }
        val completedSearch=searched152
        val offer=when {
            textSearch && completedSearch==null -> Controller106.offerSearch176(grant,read(),available,browse)
                ?:return stop()
            textSearch && retry176 -> {
                val field=available.items.singleOrNull { it.nativeSearch152 && "set_text" in it.ops } ?:return stop()
                v.copy(items=listOf(field.copy(ops=listOf("set_text"))))
            }
            completedSearch!=null -> {
                if(!searchAccess152())return stop()
                completedSearch.offer(grant,v,available)?.takeIf { it.items.isNotEmpty() }
                    ?: return fail("Wpisałam zapytanie, ale nie potwierdziłam nowych wyników.")
            }
            hybrid && (readOnly177 || grant.mode==Access61.READ || revisedWindow169!=null) ->
                available.copy(items=available.items.map { it.copy(ops=emptyList()) })
            hybrid -> Controller106.offer(grant,v,available,browse,false,scroll105,false,
                imageSession157=grant.network && imageSession157(v)).let { permitted ->
                permitted.copy(items=permitted.items.map { i ->
                    i.copy(ops=i.ops.filter { it in setOf("click","down","up","left","right") &&
                        decision106(v,Move60(it,i.id))!=Decision60.DENY })
                })
            }
            local106 || image106 -> available.copy(items=available.items.map { it.copy(ops=emptyList()) })
            owner105 -> Owner105.offer(grant,v,available,scroll105)
            helper -> Planning104.readOffer(grant,v,available)
            owner106 -> {
                val base=Controller106.offer(grant,v,available,browse,editsAllowed(),scroll105,controlsOffered())
                val field=if(!lastOffer101 && browse?.restoredDown166(v)==null && offersSearch152())v.items.singleOrNull { i ->
                    available.items.any { it.id==i.id && "set_text" in it.ops } && Search152.offer(grant,v,i)
                } else null
                if(field==null)base else base.copy(items=base.items.filterNot { it.id==field.id }+
                    field.copy(ops=listOf("set_text")))
            }
            note!=null -> Continuity83.offer(grant,v,available)
            else -> available
        }
        val epoch=generation
        client.plannedStep104=adaptive104
        val allowShift = !hybrid && !textSearch && task.supportsDefer && !lastOffer101 && !helper
        val choices = allowShift && adaptive104 && task.choices163 && photo==null && !v.dialog &&
            !image106 && !local106 && !reviseRead && offer.items.none { node ->
                owner106 && node.ops.any { it=="toggle" || it=="progress" }
            } &&
            correction.isBlank() && !issued
        client.choices163=choices
        if(correction.isNotEmpty() && revisions179.current(scope.correctionKey179(app))!=correction)return stop()
        val phase=scope.phase(correction,runtime,adaptive104,choices).also{
            if(textSearch) it.put("context",org.json.JSONArray()).put("next","")
            if(!allowShift || task.choices163 && !choices) {
                it.remove("defer")
                it.remove("ready163")
            }
            val plan=planner
            if(adaptive104 && !lastOffer101 && photo==null && !issued && correction.isBlank() &&
                !grant.network && plan?.canSplit104==true && runtime.canSplit104(v,plan.remaining+1))
                it.put("split104",true)
        }
        val global=Wire60.operations(v,grant.mode,photo!=null,task.supports63,planner==null && correction.isBlank()).toSet()
        val gesture127=!hybrid && image106 && if(photo==null)
            seq==1 && scope.steps>=3 && runtime.offerGesture127(v) { gestureScope127(grant,v) }
        else gestureCanvas127!=null
        if(gesture127 && photo!=null && (seq!=2 || !gestureLive127(grant,v)))return stop()
        client.gesture127=gesture127
        if(hybrid){
            client.hybrid149=true
            client.hybridSession149=hybridSession149
        }
        val pixels174=hybrid && seq==1 && !lastOffer101 && photo!=null &&
            !replacing && phase.getJSONArray("context").length()==0 && phase.getString("next").isEmpty() &&
            !issued && gestureScope174(grant,v) && runtime.offerPixels174(v){ gestureScope174(grant,v) }
        val ops=when {
            textSearch || completedSearch!=null -> emptySet()
            hybrid && (readOnly177 || v.omitted161.isNotEmpty() || revisedWindow169!=null) -> emptySet()
            hybrid -> buildSet {
                if(!lastOffer101){
                    if(!waitedOnSame170 && decision106(v,Move60("wait"))==Decision60.AUTO)add("wait")
                    if(browse?.operations(v,setOf("back"))?.contains("back")==true &&
                        decision106(v,Move60("back"))==Decision60.AUTO)add("back")
                }
                if(task.supports63 && phase.getJSONArray("context").length()==0 &&
                    phase.getString("next").isEmpty())add("read_chart")
                if(pixels174)addAll(OwnerProtocol106.PIXELS174)
            }
            choice125 || local106 && v.items.size<=1 && profile.access96==Access96.DEV && !lastOffer101 ->
                linkedSetOf("read_local","vision")
            local106 -> setOf("read_local")
            image106 && photo==null -> setOf("vision")
            gesture127 -> OwnerProtocol106.GESTURES127.toSet()
            image106 -> if(task.supports63)setOf("read_chart") else emptySet()
            owner105 -> global.intersect(setOf("wait"))
            lastOffer101 -> global.intersect(setOf("read_chart"))
            helper -> global.intersect(setOf("wait"))
            owner106 -> browse?.operations(v,global) ?: global.intersect(setOf("wait"))
            note==null -> global
            else -> global.intersect(setOf("wait"))
        }.let { ceiling ->
            val canOfferImage="vision" in ceiling && canReadPixels() &&
                ImageGate104.eligible(profile.access96,grant,v)
            val permitted=runtime.availableOps(v,if(canOfferImage)ceiling else ceiling-"vision",offer)
            // Treat a region as an alternative pointer to an already offered
            // native destination. Never grant a coordinate gesture through it.
            if(pixels174) {
                if(!permitted.containsAll(OwnerProtocol106.PIXELS174))return stop()
                (permitted - OwnerProtocol106.PIXELS174.toSet()).toCollection(linkedSetOf()).apply {
                    addAll(OwnerProtocol106.PIXELS174)
                }
            } else if(hybrid && !readOnly177 && revisedWindow169==null && !lastOffer101 && browse?.hybrid149==true &&
                HybridTarget151.supports(v) && offer.items.any { HybridTarget151.candidate(v,it) })permitted+"tap" else permitted
        }
        val read129=if(reviseRead) {
            if(seq!=2 || !revisableRead() || photo!=null || image106 || local106 ||
                correction.isBlank() || !scope.correct(correction) || !interruptedRead.consumeRead(v,grant,offer))
                return fail("Widok się zmienił. Nie użyłam poprzedniej odpowiedzi.")
            reviseRead=false
            if(BuildConfig.BUILD_TYPE=="mobileQa")Log.i("MilaAndroid","read129=consumed")
            true
        }else if(!textSearch && seq==1 && controls==0 && photo==null && !image106 && !local106 &&
            correction.isEmpty() && revisableRead()){
            // A refused projection is never permission to resend the source
            // over a less restrictive protocol, even for an all-numeric page.
            if(!interruptedRead.openRead(v,grant,offer))
                return fail("Nie mogę bezpiecznie odczytać tego widoku. Niczego nie wysłałam z ekranu.")
            true
        }else false
        client.read129=read129
        if (read129) client.readUpload129 = {
            running && !ending && !protected &&
                ReadInterrupt129.currentUpload(seq, epoch, generation, reviseRead, v.revision, service.revision60)
        }
        val hint=if(photo==null && visit82!=null && task.supports71 && profile.supports81 && !issued)
            experience?.hint(grant,v,offer) else null
        val history=if(textSearch || completedSearch!=null)emptyList() else runtime.history(includeTab=photo==null && !grant.network).let {
            if(owner105)scroll105.history(v,offer,it) else it
        }
        if(visit82!=null)client.navigationValid82={visit82.valid(service)}
        val progress=if(task.supports70) runtime.progress70(planner?.remaining ?: 1,scope.completed) else null
        if (BuildConfig.BUILD_TYPE=="mobileQa" && adaptive104)
            Log.i("MilaAndroid","planning=104 seq=$seq progress=$progress helper=$helper")
        val snapshotGrant=grant
        if(owner105)client.ownerValid105={Owner105.current(service,profile,task) &&
            Registry61.current(service,snapshotGrant) &&
            task.applications95[snapshotGrant.alias]?.matches(snapshotGrant,Registry61.namespace82(service,snapshotGrant))==true}
        val speechOffer=local106 && spokenCaptionAllowed()
        client.voiceCaption123=speechOffer
        val searchGate:(()->Boolean)?=if(!textSearch)null else ({
            running && !ending && !protected && generation==epoch && service.revision60==v.revision &&
                Handoff91.audio.valid(session91) && profile.identity90.current && service.dailyUnlocked() &&
                SystemClock.elapsedRealtime()<deadline && querySilent176() &&
                searchRight176(snapshotGrant)
        })
        if(owner106)client.ownerValid105=searchGate ?: if(completedSearch!=null)({
            currentOwner() && running && !ending && !protected && generation==epoch &&
                service.revision60==v.revision && Owner106.search(service,profile,snapshotGrant)
        })else if(!read129)::currentOwner else ({
            running && !ending && !protected && currentOwner() && microphoneAllowed() &&
                Handoff91.audio.valid(session91) && SystemClock.elapsedRealtime()<deadline
        })
        val scrollGate:(()->Boolean)?=if(!hybrid || browse?.hybrid149!=true ||
            offer.items.none { it.role=="WebView" && it.ops.isNotEmpty() }) null
            // The wire runs off the main thread. Recheck the task and policy
            // without touching the overlay. Dispatch rechecks panel.ready on main.
            else ({
                generation==epoch && running && !protected && !ending && !issued &&
                    service.revision60==v.revision && service.run60===this &&
                    broadImage172==snapshotGrant && hybridPermit149==snapshotGrant &&
                    Handoff91.audio.valid(session91) && currentOwner() &&
                    Broad172.webScroll175(service,profile,snapshotGrant)
            })
        val imageGate:(()->Boolean)?=if(!image106)null else ({
            (scrollGate==null || scrollGate()) &&
            running && !ending && !protected && generation==epoch && service.revision60==v.revision &&
                currentOwner() && profile.identity90.current &&
                (if(hybrid) hybridPermit149==snapshotGrant && hybridAudio168(v,snapshotGrant) &&
                    Owner106.hybrid(service,profile,snapshotGrant) else Owner106.image(service,profile,snapshotGrant)) &&
                (!choice125 || Owner106.localRead(service,profile,snapshotGrant)) &&
                (!gesture127 || gestureRight(snapshotGrant,v.items.isNotEmpty())) &&
                (!pixels174 || Broad172.gestures174(service,profile,snapshotGrant)) &&
                SystemClock.elapsedRealtime()<deadline && Registry61.current(service,snapshotGrant) &&
                Apps60.consented(service) && (hybrid || !Registry61.anyMic(service)) && Handoff91.audio.valid(session91) &&
                (photo==null || acceptedImage==v && held===photo && vision.exportable171(photo))
        })
        val devFrame:(()->Boolean)?=if(photo==null || image106)null else ({
            running && !ending && !protected && generation==epoch && service.revision60==v.revision &&
                profile.access96==Access96.DEV && profile.identity90.current && Handoff91.audio.valid(session91) &&
                SystemClock.elapsedRealtime()<deadline && !Registry61.anyMic(service) &&
                Apps60.consented(service) && Registry61.current(service,snapshotGrant) &&
                acceptedImage==v && held===photo && vision.exportable171(photo)
        })
        val editorRanges=!textSearch && completedSearch==null && !offersSearch152() && longEditor101() && photo==null && !local106 && !image106
        val needsConsent=localCorrection
        if(adaptive104 && photo==null && commands==null && !issued && held==null && pending==null)
            settling.holdProposal106(grant,v,SystemClock.elapsedRealtime())
        call=client
        stage("search")
        var quoted176:Item60?=null
        val operator=thread(name="Mila-operator",isDaemon=true,start=false){
            var stage="packet"
            val result=runCatching{
                val passive=if(read129)requireNotNull(ReadInterrupt129.visible(offer)) else null
                val body=Wire60.packet(task,seq,alias,passive?:v,if(read129 || completedSearch!=null || revisedWindow169!=null)emptyList() else history,photo,snapshotGrant,
                    phase,passive?:offer,if(read129)emptySet() else ops,editorRanges101=editorRanges,
                    localRead106=local106,ownerImage106=imageGate,gesture127=gesture127,hybrid149=hybrid,
                    publicNetwork149=owner106 && snapshotGrant.network && !hybrid && !textSearch,webScroll175=scrollGate,
                    search176=searchGate,prior176=completedSearch.takeIf{ textSearch })
                if(read129)require(body.getJSONObject("screen").getJSONArray("nodes").length()==v.items.size)
                if(BuildConfig.BUILD_TYPE=="mobileQa" && (replacing || withdrawals166>0 || seq>=3 && browse!=null && photo==null)) {
                    val nodes=body.getJSONObject("screen").getJSONArray("nodes")
                    val actions=(0 until nodes.length()).flatMap { i ->
                        val choices=nodes.getJSONObject(i).getJSONArray("ops")
                        (0 until choices.length()).map { choices.getString(it) }
                    }.filter { it in setOf("left","right","up","down","click") }.distinct().sorted()
                    val why=if(replacing)"fresh" else "later"
                    Log.i("MilaAndroid","offer=$why seq=$seq ops=${actions.joinToString("+")} state=$progress")
                }
                if(hint!=null){
                    val nodes=body.getJSONObject("screen").getJSONArray("nodes")
                    client.hint82=hint.takeIf{ line->line.split('|').filter{it.isNotBlank()}.all { item->
                        (0 until nodes.length()).any{ i->
                            val n=nodes.getJSONObject(i)
                            val actions=n.getJSONArray("ops")
                            n.getString("id")==item.substringAfter(' ') &&
                                (0 until actions.length()).any{ actions.getString(it)==item.substringBefore(' ') }
                        }
                    } }
                }
                require(!needsConsent || consent63())
                stage="exchange"
                val reply=client.next60(body,progress,
                    ownerImage106=imageGate,imageCapturedAt106=photo?.capturedAt,devFrame=devFrame)
                stage="proposal"
                Shape63.measure(Wire60.authorized(reply,v,body.getJSONObject("screen"),
                    goal101=task.goal.takeIf{editorRanges || textSearch},localGoal106=task.goal.takeIf{local106},ownerImage106=image106,gesture127=gesture127,
                    canvasGrant133=snapshotGrant.takeIf { gesture127 || hybrid || textSearch },hybrid149=hybrid,choices163=choices,
                    search176=searchGate,prior176=completedSearch.takeIf{ textSearch },webScroll175=scrollGate),photo,hybrid149=hybrid,gesture174=pixels174).also { decision ->
                    if(hybrid && scrollGate!=null && decision.op=="read_image" && decision.track==null) {
                        val sent=body.getJSONObject("screen").getJSONArray("nodes")
                        val ids=(0 until sent.length()).map { sent.getJSONObject(it).getString("id") }.toSet()
                        val subset=offer.copy(items=offer.items.filter { it.id in ids })
                        quoted176=decision.box?.let { WebFind176.corroborate(snapshotGrant,v,subset,decision.value,it) }
                    }
                    if(passive!=null)require(decision.op=="abort" ||
                        decision.op=="done" && ReadInterrupt129.citable(passive,decision.id))
                    // A separate QA actor may change the real window before dispatch.
                    // Never give it credentials, pictures or mutable observation lists.
                    if(BuildConfig.BUILD_TYPE=="mobileQa" && (photo==null || (gesture127 || pixels174) && qaStroke170!=null) && qaDecision104!=null) {
                        stage="probe_"+(decision.op.takeIf { it in logOps60 } ?: "other")
                        qaDecision104.invoke(seq,v.copy(items=v.items.map { it.copy(ops=it.ops.toList()) }),decision)
                    }
                }
            }
            if (BuildConfig.BUILD_TYPE == "mobileQa") result.exceptionOrNull()?.let { problem ->
                val category = when (problem) {
                    is MilaHttpFailure -> "http_${problem.code}"
                    is java.net.SocketTimeoutException -> "timeout"
                    is java.io.IOException -> "io"
                    else -> "discarded_$stage"
                }
                Log.i("MilaAndroid", "operatorError=$seq:$category")
            }
            val deliver: () -> Unit = post@{
                if(!active() || ending || protected || call!==client)return@post
                settling.endProposal106()
                call=null
                val move=result.getOrNull()
                if(read129){
                    val terminal=move?.op=="done" && move==Move60("done",move.id) &&
                        ScreenReading60.capture(v,move.id)!=null
                    if(seq==1){
                        // detect() already froze this turn on the audio thread, but
                        // its final transcript can arrive after the server reply.
                        waitingForTranscript129=terminal && controls==0 && commands?.blocked==true &&
                            !speaking && !paused && !commandSpeaking
                        if(!waitingForTranscript129)interruptedRead.finishRead(terminal)
                    }
                    if(move!=null && !terminal)return@post fail("Nie mogę potwierdzić tego odczytu.")
                }
                if(speechOffer && move?.op!="done"){
                    captionTerminal=true
                    this@Control60.progress.close()
                }
                Log.i("MilaAndroid","seq=$seq image=${photo!=null} op=${move?.op?.takeIf{it in logOps60}?:"refused"}")
                waitingCommand169?.let { consume ->
                    waitingCommand169=null
                    val safe=hybrid && !issued && !terminalImage168 && epoch==generation &&
                        move?.op in setOf("click","back","up","down","left","right","wait") &&
                        imageGate?.invoke()==true && exact(v)
                    consume(safe)
                    return@post
                }
                // A pause discards the pixels, never authorizes or replays their action.
                // Keep the command channel for resume. Terminal or uncertain replies
                // cannot reopen a closed backend task.
                if (hybrid && epoch!=generation && move!=null && !issued &&
                    move.op in setOf("click","back","up","down","left","right","wait")) {
                    if(!paused)gate(::freshDecision)
                    return@post
                }
                if(imageGate!=null && !imageGate() || devFrame!=null && !devFrame())return@post stop()
                if(move==null){
                    val reason=(result.exceptionOrNull() as? MilaHttpFailure)?.hint
                        ?:if(issued) "Nie potwierdziłam skutku. Nie powtarzam czynności."
                        else "Nie otrzymałam bezpiecznej odpowiedzi. Spróbuj ponownie."
                    // A refusal is terminal. Only its local notice can wait for an
                    // audible status, never a new observation, retry or permission.
                    val wait=statusSpeaking && commandSpeaking && !paused && !issued &&
                        generation==epoch && deferred==null && result.exceptionOrNull() !is MilaHttpFailure
                    return@post refusalAfterStatus.offer(wait) {
                        if(active() && !ending && !protected)fail(reason) else stop()
                    }
                }
                if(note!=null && !Continuity83.safe(snapshotGrant,v,move))return@post fail("Tego działania nie wykonam w trybie odczytu.")
                nextNeedsPhoto=move.op=="vision"
                priorTerminal=move.op=="read_local" || longWrite101(move) || move.op in setOf("home","abort","done","read_image","read_chart","open","defer")
                if(epoch!=generation){
                    if(!paused)gate(::freshDecision)
                }else gate{
                    if(adaptive104 && photo==null && !issued && held==null && move.op=="click" &&
                        Planning104.guard(grant,v,move) && service.revision60>v.revision){
                        val wait=settling.beforeTab104(SystemClock.elapsedRealtime(),v.revision,service.revision60)
                        if(wait>0){
                            if(commands?.holdWindow()==false)return@gate stop()
                            pendingPublicWindow=v.window
                            if(!driver.sameSurface104(pkg,v.window))return@gate privateWindow(ObservationUse.OPERATOR)
                            // No previous decision can run after this transition. Recheck
                            // the grant, the deadline and the full window before replanning.
                            main.postDelayed({
                                if(epoch!=generation || !active() || ending || protected)return@postDelayed
                                if(!allowed(app) || frozen() || issued || held!=null)return@postDelayed stop()
                                changed(v,move)
                            },wait)
                            return@gate
                        }
                    }
                    if(epoch!=generation || app!=alias || grant!=snapshotGrant)return@gate stop()
                    // Wire60.authorized checked the reply's advance against this exact phase.
                    // An empty next app means the server closed the task, even for a stale read.
                    val advance=if(move.op=="done" || hybrid && move.op=="read_image")phase.getString("next") else ""
                    if(hybrid)return@gate resolve149(v,photo?:return@gate stop(),move,advance,quote=quoted176)
                    handle(v,photo,move,advance,gesture127)
                }
            }
            main.post {
                if (!active() || ending || protected || call !== client) return@post
                // After a terminal public-image read, only an utterance already
                // under way may obtain a single status or cancel the result.
                terminalImage168=hybrid && commands!=null && phase.optString("next").isEmpty() &&
                    result.getOrNull()?.op in setOf("done","read_image","read_chart")
                if (terminalImage168 || read129 && seq == 1 && controls == 0 && result.getOrNull()?.op == "done") {
                    // Only the utterance that began before the reply can still
                    // claim it. No extra wait for silence or already detected speech.
                    val until = SystemClock.elapsedRealtime() + 650
                    fun settle() {
                        if (!active() || ending || protected || call !== client) return
                        if (SystemClock.elapsedRealtime() >= until) return stop()
                        if (commands?.settleRead() != false) return deliver()
                        main.postDelayed(::settle, 20)
                    }
                    settle()
                } else if (commands?.speechStarting156()==true && !read129 && !issued &&
                    (hybrid || photo==null && result.getOrNull()?.op in setOf("click","set_text","progress","toggle","back",
                        "down","up","left","right","open","long","wait"))) {
                    // A speech onset is not yet a transcript. Let the existing
                    // recording win the race with a proposed action. Once VAD
                    // claims it, gate() holds the action for that command.
                    val cutoff=SystemClock.elapsedRealtime()+650L
                    fun yieldToSpeech(){
                        if(!active() || ending || protected || call!==client)return
                        if(epoch!=generation || commands?.speechStarting156()!=true)return deliver()
                        if(SystemClock.elapsedRealtime()>=cutoff)return stop()
                        main.postDelayed(::yieldToSpeech,20)
                    }
                    yieldToSpeech()
                } else deliver()
            }
        }
        if (read129 && seq == 1) {
            val mic = commands ?: return stop()
            mic.whenRecording {
                if (!active() || ending || protected || call !== client) return@whenRecording
                // The socket may have taken time to open. Never send an offer
                // collected before another window, session or grant took over.
                if (epoch != generation || !revisableRead() || !exact(v)) stop()
                else operator.start()
            }
        } else operator.start()
    }
    // A validated reply can become stale between decoding and dispatch. Only a
    // fresh, public page of the SAME window can replace it. The original move,
    // picture and callback are dropped. No recovery on error, ACK or consent.
    // Withdraw only pre-dispatch decisions, never repeat a submitted move.
    private var withdrawals166=0
    private fun replaceHybrid154(epoch:Int,v:View60,img:Photo60,m:Move60):Boolean {
        val root=browse ?:return false
        val access=grant
        fun eligible()=epoch==generation && !ending && !protected && !issued && !frozen() &&
            !awaitingConsent && pending==null && mutation==null && visualEffect==null && call==null &&
            next<=scope.steps && allowed(app) && root===browse && root.hybrid149 && root.covers(access) &&
            hybridPermit149==access && hybridAudio168(v,access) && imageAllowed(access,v) &&
            Owner106.browse(service,profile,access) && driver.sameSurface104(pkg,v.window)
        if(withdrawals166>=2 || pendingWithdrawal!=null || m.op !in setOf("click","up","down","left","right") ||
            held!==img || !eligible() || decision106(v,m)!=Decision60.AUTO)return false
        val fresh=read(ObservationUse.GUARD) ?:return false
        if(fresh.revision<=v.revision || fresh.items==v.items || !Guard60.sameObservationWindow(v,fresh) ||
            !permitted149(access,fresh) || !eligible() ||
            !runtime.withdrawFrame154(v,fresh,m,planner?.remaining ?: 1,root))return false
        withdrawals166++
        img.jpeg.fill(0)
        held=null
        acceptedImage=null
        pendingPublicWindow=v.window
        pendingWithdrawal={ stable ->
            epoch==generation && !ending && !protected && !issued && pendingPublicWindow==v.window &&
                hybridPermit149==access && hybridAudio168(stable,access) && held==null &&
                root===browse && root.covers(access) && next<=scope.steps && allowed(app) &&
                Owner106.browse(service,profile,access) && permitted149(access,stable) &&
                Guard60.sameObservationWindow(fresh,stable) && stable.items==fresh.items
        }
        experience?.abandon()
        awaitView()
        return true
    }

    private fun routine172(g:Grant61,v:View60,m:Move60)=broadImage172==g && hybridPermit149==g &&
        broad172(g) && !issued && !ending && !protected && correction.isBlank() && revisedWindow169==null &&
        Owner106.browse(service,profile,g) && Owner106.hybrid(service,profile,g) &&
        Controller106.routine172(g,v,m,browse)

    private fun resolve149(v:View60,img:Photo60,m:Move60,advance:String,confirmed:Boolean=false,quote:Item60?=null){
        val epoch=generation
        val g=grant
        fun live()=epoch==generation && held===img && imageAllowed(g,v) && exact(v)
        if(readOnly177 && (confirmed || advance.isNotEmpty() || m.op !in setOf("read_image","abort")))return stop()
        if(revisedWindow169!=null && (advance.isNotEmpty() || !revisedImage169(g,v) ||
            m.op !in setOf("read_image","done","abort")))return stop()
        if(v.omitted161.isNotEmpty() && (m.op!="read_image" || advance.isNotEmpty() || confirmed))return fail()
        if(m.op=="abort" || !runtime.allows(v,m))return fail()
        if(!live()){
            if(!confirmed && replaceHybrid154(epoch,v,img,m))return
            return fail()
        }
        if(m.op=="done" && v.items.singleOrNull { it.id==m.id }?.let { item ->
                item in Pixel63.exposed(img) || planner==null && advance.isEmpty() && !issued &&
                    revisedWindow169==null && Wire60.localLine170(g,v,item)
            }!=true)return fail("Nie mogę bezpiecznie odczytać tego napisu.")
        if(m.op=="click" && v.items.singleOrNull { it.id==m.id }?.let {
                it in Pixel63.exposed(img) && Pixel63.clear(img,it.box)
            }!=true)return fail("Nie potwierdziłam widoczności przycisku.")
        if(m.op in OwnerProtocol106.PIXELS174) {
            if(confirmed || advance.isNotEmpty() || issued || !visualPermitted(v,m) ||
                !Pixel63.clear(img,m.box ?: return fail()))return fail()
            val prompt=Visual61.question174(v,m) ?: return fail("Nie mogę bezpiecznie wskazać tej kontrolki.")
            return ask(v,m,prompt) {
                if(!live() || issued || !visualPermitted(v,m))stop() else visualGesture(v,img,m)
            }
        }
        val routine=!confirmed && m.op=="click" && routine172(g,v,m)
        if(m.op=="click" && decision106(v,m)==Decision60.ASK && !confirmed && !routine){
            val node=v.items.singleOrNull { it.id==m.id } ?:return fail()
            if(node !in Pixel63.exposed(img) || !Guard60.distinct(v,node) ||
                node.text.isBlank() || Visual61.risky(node.text))return fail()
            // Bind the choice to the pending move, task, window and original
            // picture. The check AFTER confirmation samples the pixels again.
            return ask(v,m,"Widzę pozycję „${node.text}”. Otworzyć ją?"){
                if(!live() || decision106(v,m)!=Decision60.ASK)stop()
                else resolve149(v,img,m,advance,true)
            }
        }
        stage("verify")
        vision.match149(img,{epoch==generation && held===img && running && !protected && !frozen()},
            {hybridPermit149==g && acceptedImage==v}) { recent ->
            val until=recent?.let { Visual61.validThrough(img,it) }
            recent?.jpeg?.fill(0)
            if(!confirmed && epoch==generation && held===img && !issued && !paused && !ending &&
                !protected && frozen() && commands!=null && active()) {
                return@match149 gate {
                    if(!live())stop() else resolve149(v,img,m,advance,quote=quote)
                }
            }
            if(!live() || until==null || SystemClock.uptimeMillis()>until){
                if(!confirmed && epoch==generation && service.revision60!=v.revision &&
                    replaceHybrid154(epoch,v,img,m))return@match149
                if(epoch==generation && active() && !ending)fail("Widok się zmienił. Nie użyłam poprzedniej odpowiedzi.")
                return@match149
            }
            frameDeadline=until
            try {
                if(m.op=="read_image" || m.op=="read_chart"){
                    val area=m.box ?:return@match149 fail()
                    if(!Visual61.readable173(img,area))return@match149 fail()
                    val text=if(m.op=="read_chart")Visual61.hybridChart149(img,m) else Visual61.hybridRead149(img,m)
                    if(text.isNullOrBlank())return@match149 fail("Nie rozpoznaję pewnie tego fragmentu.")
                    if(quote!=null && m.op=="read_image" && planner==null && advance.isEmpty() &&
                        webScope175(g) && quote in Pixel63.exposed(img) &&
                        decision106(v,Move60("done",quote.id))==Decision60.AUTO) {
                        val proof=ScreenReading60.capture(v,quote.id)
                        if(proof!=null && proof.read(read())==quote.text && live())
                            return@match149 complete(v,m,v,quote.text,true,proof)
                    }
                    readArea=area
                    // A model's interpretation is not proof of a milestone.
                    if(planner!=null){
                        val (literal,verified)=Visual61.read(v,m) ?:return@match149 fail("Brak niezależnego potwierdzenia treści.")
                        if(!verified || literal.isBlank())return@match149 fail("Nie mogę potwierdzić tego odczytu w planie.")
                        complete(v,m,v,literal,true)
                    }else complete(v,m,v,text,false)
                }else {
                    if(m.op !in setOf("done","click","back","up","down","left","right","wait"))
                        return@match149 fail()
                    if(confirmed || routine){
                        if(m.op!="click" || decision106(v,m)!=Decision60.ASK)return@match149 fail()
                        if(routine && !routine172(g,v,m))return@match149 stop()
                    }else if(decision106(v,m)!=Decision60.AUTO)return@match149 fail()
                    if(WebScroll175.permits(v,m)) {
                        if(confirmed || routine || !webScope175(g))return@match149 stop()
                        held=null
                        try { handle(v,null,m,advance,false) }
                        finally {
                            img.jpeg.fill(0)
                            if(acceptedImage===v)acceptedImage=null
                        }
                        return@match149
                    }
                    img.jpeg.fill(0)
                    held=null
                    acceptedImage=null
                    if(confirmed || routine){
                        runtime.sent(v,m)
                        execute(v,m,routineRow172=routine)
                    }else handle(v,null,m,advance,false)
                }
            } finally { frameDeadline=Long.MAX_VALUE }
        }
    }

    private fun handle(v:View60,photo:Photo60?,m:Move60,advance:String,gesture127:Boolean){
        if(!allowed(app) || visit82?.valid(service)==false)return stop()
        if(searching176 && m==Move60("abort") && searched152!=null &&
            searchLive176() && exact(v) && searched152?.current(grant,v)==true)
            return fail("Wpisałam zapytanie, ale nie potrafię wskazać właściwego wyniku. Nie zmieniam wpisu.")
        if(note!=null && !Continuity83.safe(grant,v,m))
            return fail("W sprawie dopuszczam tylko odczyt i bezpieczną nawigację. Nic więcej nie wykonam.")
        if(owner105 && (photo!=null || !Owner105.permits(grant,v,m)))return fail("Ta czynność wykracza poza publiczny odczyt.")
        if(planner?.helper104==true && (!adaptive104 || !Planning104.guard(grant,v,m)))return fail()
        if(m.op=="split"){
            val plan=planner ?: return fail()
            if(!adaptive104 || issued || photo!=null || correction.isNotBlank() || grant.network ||
                frozen() || !exact(v) || m!=Move60("split",value=m.value) || plan.current?.app!=app ||
                !plan.split104(m.value){count -> runtime.split104(v,count)})
                return fail("Nie mogę bezpiecznie rozszerzyć odczytu.")
            experience?.abandon()
            return nextMilestone(app)
        }
        if(m.op=="defer"){
            experience?.abandon()
            if(!task.supportsDefer || correction.isNotBlank() || m!=Move60("defer",value=m.value) ||
                m.value.isNotEmpty() && (!task.choices163 || !adaptive104 || photo!=null || issued) ||
                frozen() || !exact(v) || !scope.defer(app,v,runtime,m.value))return fail()
            return nextMilestone(planner?.current?.app?:return fail())
        }
        if(m.op=="read_local") {
            if(photo!=null || !localAllowed() || !runtime.allows(v,m) || !exact(v) ||
                (commands!=null && !captionTerminal))return fail()
            val epoch=generation
            val selected=grant
            val label=LocalVision104.headingId(v)?.takeIf { LocalVision104.heading(v)!=null }
            fun capture() {
                if(generation!=epoch || grant!=selected || ending || frozen() || !localAllowed() ||
                    commands!=null && !silentCaption123(v,selected) || !runtime.allows(v,m) || !exact(v))return stop()
                runtime.sent(v,m)
                stage("verify")
                vision.readRequested104(profile.access96,v,grant,task.goal,m,::localAllowed,
                    {epoch==generation && !ending && exact(v)},announced=label) { reading->
                    if(!running || ending || epoch!=generation)return@readRequested104
                    val text=reading?.take(read(),grant) ?:return@readRequested104 fail("Nie potwierdziłam tekstu na obrazie.")
                    localReading=reading
                    finish(text,v,confirmed=false)
                }
            }
            val question=if(commands==null)"Odczytać napis z obrazu tylko na telefonie?"
                else "Wyłączyć mikrofon i odczytać napis tylko na telefonie? Podczas odczytu Stop będzie dostępny na pasku."
            val orientation=if(label==null)"" else " Jeśli nie znajdę napisu, podam etykietę panelu."
            return ask(v,m,question+orientation) {
                val input=commands ?: return@ask capture()
                if(generation!=epoch || ending || !spokenCaptionAllowed() || !exact(v) ||
                    commandCall!=null || !input.mute())return@ask stop()
                input.retireAfterMuted {
                    if(generation!=epoch || ending || grant!=selected || !spokenCaptionAllowed() ||
                        captionSilence!=null)return@retireAfterMuted stop()
                    captionSilence=Handoff91.audio.silenceForCaption(session91) ?:return@retireAfterMuted stop()
                    captionView=v
                    capture()
                }
            }
        }
        val picture=owner106 && (photo!=null || m.op=="vision")
        if(gesture127 && (!picture || !gestureScope127(grant,v)))return stop()
        if(picture){
            if(!canReadPixels() || !ImageGate104.eligible(profile.access96,grant,v) ||
                !Owner106.image(service,profile,grant) || !exact(v) ||
                (if(photo==null)m!=Move60("vision") else !imageAllowed(grant,v) ||
                    m.op !in setOf("read_image","read_chart","abort") &&
                        !(gesture127 && visualPermitted(v,m))))return fail()
        }else if(!grant.allows(m.op) && !write176(v,m) || owner106 && decision106(v,m)==Decision60.DENY)return fail()
        if(m.box!=null && (photo==null || !Pixel63.clear(photo,m.box)))return fail("Ten obszar może zawierać dane prywatne.")
        if(!picture && m.id.isEmpty()&&m.op !in setOf("abort","read_image")&&
            m.op !in Wire60.operations(v,grant.mode,photo!=null,task.supports63,planner==null && correction.isBlank()))return fail()
        if(m.op=="read_chart" || m.op=="read_image" || m.op=="done" || m.op=="abort"){
            if(m.op=="abort" || !runtime.allows(v,m))return fail()
            // A final answer closes the task. An intermediate read may still
            // have an authorized continuation in the same application.
            val needsProof = m == Move60("done", m.id) && photo == null && (!grant.network || owner106) &&
                (!issued || searched152!=null) && note == null && visit82 == null
            val proof = if (needsProof) ScreenReading60.capture(v, m.id)
                ?: return fail("Nie potwierdziłam źródła odczytu.") else null
            val fresh = read()
            var rejection: ScreenReading60.Rejection? = null
            val reading = proof?.read(fresh) { rejection = it }
            readArea=if(m.op=="read_image"||m.op=="read_chart")m.box else null
            val current = if (proof == null) stillVisible(v,fresh) else reading != null
            if (fresh == null || !current) {
                if (BuildConfig.BUILD_TYPE == "mobileQa" && m.op == "done") {
                    val target = if (Navigation61.selected(v)?.id == m.id) "page" else "node"
                    Log.i("MilaAndroid", "readProof=${rejection?.name ?: "NO_PROOF"}:$target")
                }
                Log.i("MilaAndroid","read=stale sameWindow=${fresh?.window==v.window} sameLayout=${fresh?.items?.map{it.box}==v.items.map{it.box}}")
                if (fresh!=null && proof!=null && rejection in setOf(ScreenReading60.Rejection.CITATION,
                        ScreenReading60.Rejection.NEIGHBORHOOD, ScreenReading60.Rejection.TEXT) &&
                    discardChangedRead(v,fresh,m,advance)) return
                return fail("Ekran się zmienił. Nie potwierdzę wyniku.")
            }
            Log.i("MilaAndroid","read=stable")
            if(m.op=="done"){
                if (proof != null && reading != null) return complete(v,m,fresh,reading,true,proof)
                val node=fresh.items.singleOrNull{it.id==m.id}?:return fail()
                if(Navigation61.requiresGroup104(fresh,node))return fail("Nie potwierdziłam pełnej wartości.")
                val selected=node==Navigation61.selected(fresh)
                if(selected && (photo!=null || grant.network) && planner!=null)return fail()
                val reading=if(selected && photo==null && !grant.network)Navigation61.describe(fresh) else Guard60.spoken(node)
                return complete(v,m,fresh,reading.ifBlank{return fail()},true)
            }
            val img=photo?:return fail()
            val box=m.box?:return fail()
            if(fresh.dialog || m.value.isBlank())return fail()
            if(m.op=="read_chart"){
                val chart=m.chart?:return fail("Nie widzę wyraźnych słupków o wspólnej podstawie.")
                return checkPixels(fresh,img,box,false){complete(v,m,fresh,chart,false)}
            }
            val (text,verified)=Visual61.read(fresh,m)?:return fail()
            if(verified){
                val proof=Ground60.reading(fresh,m.value,box)?:return fail()
                if(proof !in Pixel63.exposed(img) || proof==Navigation61.selected(fresh))return fail()
                return checkPixels(fresh,img,proof.box,false,entireFrame=true){complete(v,m,fresh,text,true)}
            }
            if(planner==null && note==null && visit82==null && !issued && !grant.network &&
                grant.mode==Access61.VISUAL && profile.access96==Access96.DEV) {
                val stamp=generation
                fun sameReading()=stamp==generation && active() && !ending && !frozen() && held===img &&
                    allowed(app) && exact(v)
                return screenOcr105.read(profile.access96,grant,img,m,::sameReading) { spoken ->
                    if(stamp!=generation || ending || !running)return@read
                    if(!sameReading())return@read fail("Widok się zmienił. Nie potwierdzę odczytu.")
                    checkPixels(fresh,img,box,false,entireFrame=spoken!=null) {
                        if(spoken!=null && BuildConfig.BUILD_TYPE=="mobileQa")Log.i("MilaAndroid","localLine=consistent")
                        // OCR can improve speech, never complete a planning step.
                        complete(v,m,fresh,spoken ?: text,false)
                    }
                }
            }
            return checkPixels(fresh,img,box,false){complete(v,m,fresh,text,verified)}
        }
        val observed=read() ?: return lostWindow()
        if(!current(v,m,observed)){
            if(longWrite101(m) || m.op in listOf("vision","open","home"))return fail("Ekran się zmienił. Spróbuj ponownie.")
            return changed(v,m,observed)
        }
        if(!runtime.allows(v,m)){
            if(!longWrite101(m) && runtime.replan(v,m))return awaitView()
            return fail("Nie widzę postępu. Zatrzymuję działanie.")
        }
        if(!runtime.reserve175(v,m))return stop()
        when(m.op){
            "wait"->{
                if (hybridPermit149==grant && lastPicture149!=null) {
                    if(waitedOnSame170 || !hybridSession149.afterWait170(task.id,app,next,
                            SystemClock.uptimeMillis(),m)) return fail("Widok się nie zmienił.")
                    waitWindow170=Resume169(grant,next,v.window)
                }
                stage("wait")
                awaitView(delay=750)
            }
            "vision"->{
                if(photo!=null || !canReadPixels() || !ImageGate104.eligible(profile.access96,grant,v) ||
                    !exact(v))return fail("Nie mogę bezpiecznie użyć obrazu.")
                val question=if(gesture127 && v.items.isNotEmpty())
                    "Przekazać obraz do OpenAI? Mogę zaproponować jeden gest poniżej nazwy aplikacji. Przed nim zapytam osobno."
                else if(gesture127)
                    "Przekazać obraz do OpenAI? Mila może zaproponować jeden gest. Przed nim zapytam osobno."
                else "Przekazać ten obraz do OpenAI do jednorazowego odczytu?"
                ask(v,m,question) {
                    if(gesture127 && !gestureScope127(grant,v))return@ask stop()
                    acceptedImage=v
                    gestureCanvas127=v.takeIf { gesture127 }
                    if(!imageAllowed(grant,v) || !exact(v))return@ask stop()
                    stage("verify")
                    val epoch=generation
                    vision.capture(v,{epoch==generation && imageAllowed(grant,v) && exact(v)}){img->
                        if(epoch!=generation || !active() || ending){img?.jpeg?.fill(0);return@capture}
                        if(img==null)fail("Nie mogę bezpiecznie pobrać obrazu tego okna.")
                        else {held=img;gate{decide(v,img)}}
                    }
                }
            }
            "drag_slider"->{
                val img=photo?:return fail()
                val prompt=Shape63.question(v,m)?:return fail("Nie widzę jednoznacznego uchwytu suwaka.")
                ask(v,m,prompt){visualGesture(v,img,m)}
            }
            "tap","swipe_left","swipe_right","swipe_up","swipe_down"->{
                val img=photo?:return fail()
                val box=m.box?:return fail()
                if(v.dialog)return fail()
                val hit=Ground60.match(v,box)
                if(hit==null){
                    val prompt=Visual61.question(v,m)?:return fail("Nie mogę bezpiecznie wskazać tej kontrolki.")
                    return ask(v,m,prompt){visualGesture(v,img,m)}
                }
                if(m.op!="tap" || hit !in Pixel63.exposed(img))return fail()
                if(Guard60.classify(hit,"click",grant,v)==Decision60.DENY)return fail()
                if(hit.text.isBlank()){
                    val prompt=Visual61.iconQuestion(v,m)?:return fail("Nie mogę potwierdzić znaczenia tego elementu.")
                    return ask(v,m,prompt){
                        checkPixels(v,img,hit.box,true,entireFrame=true,effect=m){
                            execute(v,Move60("click",hit.id),VisualReceipt(img,m,generation,SystemClock.elapsedRealtime()))
                        }
                    }
                }
                val target=hit.text
                if(!Guard60.distinct(v,hit))return fail("Kilka elementów ma ten opis. Nie naciskam.")
                ask(v,m,"Nacisnąć element $target?"){
                    checkPixels(v,img,box,true){execute(v,Move60("click",hit.id))}
                }
            }
            "back"->execute(v,m)
            else->{
                val item=v.items.singleOrNull{it.id==m.id}?:return fail()
                if(m.op=="click"&&!Guard60.distinct(v,item))return fail("Nie mogę jednoznacznie wskazać przycisku.")
                if(longWrite101(m)){
                    if(!longEditor101() || photo!=null || item.searchField ||
                        Guard60.classify(item,m.op,grant,v)!=Decision60.ASK || !Fields63.fromGoal101(m.value,task.goal))
                        return fail("Nie potwierdziłam pola albo pełnego tekstu z Twojej prośby.")
                    return askLongEditor101(v,m,item)
                }
                if(m.op=="set_text" && (correction.isNotBlank() || !Fields63.fromGoal(m.value,task.goal)))
                    return fail("Nie znalazłam takiego tekstu w Twoim poleceniu. Nie wpisuję go.")
                if(m.op=="progress" && !Slider62.permits(item,m.value))
                    return fail("Nie potwierdziłam zakresu lub zmiany wartości suwaka.")
                when(if(owner106)decision106(v,m) else Guard60.classify(item,m.op,grant,v)){
                    Decision60.DENY->fail()
                    Decision60.AUTO->{
                        Log.i("MilaAndroid","automatic=${m.op}")
                        execute(v,m,searchOnly152=owner106 && m.op=="set_text")
                    }
                    Decision60.ASK->{
                        if(owner106 && m.op in setOf("progress","toggle")){
                            if(!Guard60.distinct(v,item))return fail("Nie mogę rozpoznać elementu.")
                            val spoken=ControlSpeech153.question(v,m)
                                ?:return fail("Nie mogę wiarygodnie podać obecnej i nowej wartości.")
                            return ask(v,m,spoken){
                                if(!exact(v) || ControlSpeech153.question(v,m)!=spoken ||
                                    owner106 && decision106(v,m)!=Decision60.ASK)stop()
                                else execute(v,m)
                            }
                        }
                        val verb=when(m.op){
                            "progress"->"Zmienić wartość z ${item.slider?.current} na ${m.value} na suwaku"
                            "toggle"->when(item.state.split(' ').singleOrNull { it.startsWith("checked=") }){
                                "checked=true"->"Wyłączyć"
                                "checked=false"->"Włączyć"
                                else->return fail("Nie potwierdziłam stanu przełącznika.")
                            }
                            "long"->"Przytrzymać"
                            "set_text"->if(item.searchField)"Wpisać „${m.value}” w wyszukiwarce" else "Wpisać tekst ${m.value} w pustym polu"
                            else->"Nacisnąć"
                        }
                        if(!Guard60.distinct(v,item))return fail("Nie mogę rozpoznać elementu.")
                        ask(v,m,"$verb ${item.text}?"){execute(v,m)}
                    }
                }
            }
        }
    }
    private fun complete(v:View60,m:Move60,fresh:View60,text:String,verified:Boolean,proof:ScreenReading60?=null){
        if(!active()||ending||frozen())return fail("Stan się zmienił. Nie potwierdzę wyniku.")
        val current = read()
        val knownText = if (proof != null) proof.read(current) else text.takeIf { stillVisible(v,current) }
        if (knownText == null)return fail("Stan się zmienił. Nie potwierdzę wyniku.")
        // Preserve the pixel stamp through checkpointing, learning and the speech queue.
        val until=frameDeadline
        val plan=planner
        if(plan==null){
            if(note==null || !verified)return finish(knownText,fresh,verified,proof=proof,until=until)
            return checkpoint83(1,fresh){finish(knownText,fresh,true,until=until)}
        }
        val completed177=plan.current
        val supporting=plan.helper104
        if(!plan.verify(app,v,fresh,m,m.op=="read_image" && verified,cited=proof!=null))return fail("Nie potwierdziłam odczytu w tym kroku.")
        if(supporting){
            experience?.abandon()
            if(!adaptive104 || !verified || proof==null || plan.current?.app!=app ||
                !runtime.advance(v,m))return fail()
            priorTerminal=false
            nextNeedsPhoto=false
            // Keep a correction on the parent. Evidence of the intervening read
            // cannot be used to pronounce the requested milestone complete.
            return awaitView(delay=120)
        }
        if(m.op=="done" && verified && !issued)experience?.verified(grant,fresh) else experience?.abandon()
        correction=""
        localCorrection=false
        val target=plan.current
        Log.i("MilaAndroid","milestone=${scope.completed} complete=${target==null}")
        checkpoint83(plan.completed83,fresh){
            if(target==null)finish(plan.report(),fresh,proof=proof,until=until)
            else if(!runtime.advance(v,m))fail()
            else {
                if(owner106 && verified && !issued && m.op=="done" && target.app!=app &&
                    v.pkg==grant.pkg && scope.grants[target.app]?.pkg!=v.pkg && allowed(target.app))
                    hybridSession149.verifiedReturn(task.id,app,target.app,next,SystemClock.uptimeMillis())
                if(owner106 && verified && !issued && !readOnly177 && m.op=="read_image" &&
                    completed177!=null && completed177.app==app && target.app==app && v==fresh &&
                    grant==hybridPermit149 && allowed(app) && scope.grants[app]==grant &&
                    hybridSession149.afterRead177(task.id,app,next,SystemClock.uptimeMillis(),completed177.id,target.id)) {
                    nextRead177=Resume169(grant,next,fresh.window)
                    waitWindow170=nextRead177
                }
                nextMilestone(target.app)
            }
        }
    }
    private fun checkpoint83(completed:Int,fresh:View60,advance:()->Unit){
        val continuity=note?:return advance()
        val stamp=generation
        continuity.checkpoint(completed,{active() && !ending && !frozen() && stamp==generation && exact(fresh)}){ok->
            if(!ok || !active() || stamp!=generation || !exact(fresh)){
                if(stamp==generation && !frozen())caseNotice("Nie potwierdziłam zapisu postępu. Sprawdź sprawę przed kolejną prośbą.")
                else stop()
            }else gate(advance)
        }
    }
    private fun nextMilestone(target:String){
        readArea=null
        priorTerminal=false
        nextNeedsPhoto=false
        correction=""
        held?.jpeg?.fill(0)
        held=null
        if(target==app)awaitView(delay=120) else if(!launch(target))fail()
    }
    private fun checkVisualResult(prior:VisualReceipt,v:View60){
        val hybrid=hybridPermit149!=null
        fun current()=visualEffect===prior && issued && prior.matches(generation,held,v) &&
            acceptedImage==prior.frame.view && !ending && !frozen() &&
            visualPermitted(prior.frame.view,prior.move) && grant.pkg==v.pkg && exact(v) &&
            if(hybrid) hybridAudio168(v,grant) && OwnerSurface133.eligible174(grant,v)
            else pixelSession() && ImageGate104.eligible(profile.access96,grant,v)
        if(!prior.begin() || !current())return fail("Nie potwierdziłam wyniku. Nie powtarzam czynności.")
        vision.verifyEffect(prior.frame,prior.move,v,::current){until->
            if(visualEffect!==prior || !active() || ending)return@verifyEffect
            val validThrough=until?.takeIf { current() }
            prior.close()
            visualEffect=null
            held=null
            acceptedImage=null; gestureCanvas127=null
            gestureReport=owner106 && validThrough!=null
            report174=gestureReport && hybrid
            titledReport=gestureReport && prior.frame.view.items.isNotEmpty()
            if(validThrough==null)fail("Nie potwierdziłam zmiany po geście. Nie powtarzam go.")
            else if(owner106 && prior.move.op=="drag_slider")
                finish("Po przesunięciu widzę uchwyt w pobliżu "+prior.move.percent+" procent długości suwaka.",v,confirmed=false,until=validThrough)
            else if(owner106) {
                val proof=LocalVision104.afterGesture(prior.frame.view,v,grant)
                val title=proof?.read(read())
                if(title==null)fail("Po geście obraz się zmienił, ale nie potrafię potwierdzić wyniku. Nie powtarzam czynności.")
                else finish("Nie potwierdziłam całego zadania, ale nowy nagłówek brzmi „$title”.",v,
                    confirmed=false,proof=proof,until=validThrough)
            }
            else if(Disclosure62.exposed(v).none { it.text.isNotBlank() || it.state.isNotBlank() })
                fail("Po geście obraz się zmienił, ale nie potrafię potwierdzić wyniku. Nie powtarzam czynności.")
            else gate{decide(v,null)} // The changed region alone does not establish the goal.
        }
    }

    private fun visualGesture(v:View60,img:Photo60,m:Move60){
        if(!active()||ending||frozen()||!exact(v)||held!==img)return fail()
        val epoch=generation
        fun authorized()=epoch==generation && held===img && !frozen() && !ending &&
            visualPermitted(v,m) && exact(v)
        vision.capture(v,::authorized,effect=img to m){fresh->
            val probe=BuildConfig.BUILD_TYPE=="mobileQa" && owner106 && qaStroke170!=null && (gestureCanvas127==v || hybridPermit149==grant && visualPermitted(v,m))
            if(probe && fresh!=null) {
                val scheduled=main.postDelayed({
                    if(!authorized()) {
                        fresh.jpeg.fill(0)
                        if(epoch==generation && active() && !ending)stop()
                    } else dispatchVisual(v,img,m,epoch,fresh,::authorized)
                },vision.qaDelay170())
                if(!scheduled){ fresh.jpeg.fill(0); stop() }
            }else dispatchVisual(v,img,m,epoch,fresh,::authorized)
        }
    }

    private fun dispatchVisual(v:View60,img:Photo60,m:Move60,epoch:Int,latest:Photo60?,authorized:()->Boolean) {
        if(epoch!=generation || held!==img || !active() || ending){latest?.jpeg?.fill(0);return}
        if(latest==null)return fail("Nie potwierdziłam aktualności obrazu.")
        if (commands?.holdWindow() == false) {
            latest.jpeg.fill(0)
            return stop()
        }
        val hybrid=hybridPermit149!=null
        val receipt=VisualReceipt(img,m,epoch,SystemClock.elapsedRealtime())
        val result=try {
            val until=Visual61.validThrough(img,latest)
            if(hybrid) {
                if(!authorized() || issued || until==null || SystemClock.uptimeMillis() !in latest.capturedAt..until ||
                    !runtime.commitPixels174(v,m))return stop()
                dispatch174=grant
            }
            actuator.performVisual(img,latest,m,observed={completed->
                main.post {
                    if(visualEffect!==receipt || generation!=epoch || !active() || ending)return@post
                    if(!receipt.complete(completed,SystemClock.elapsedRealtime()))
                        return@post fail("Gest przerwany. Nie powtarzam go.")
                    if(BuildConfig.BUILD_TYPE=="mobileQa" && qaStroke170!=null)Log.i("MilaAndroid","stroke170=completed")
                    settling.opened(SystemClock.elapsedRealtime())
                    awaitView(58,185)
                }
            }){
                until!=null && authorized() && !frozen() &&
                    SystemClock.uptimeMillis() in latest.capturedAt..until
            }
        }finally{dispatch174=null;latest.jpeg.fill(0)}
        if (driver.handoffRequired) return privateWindow(ObservationUse.DISPATCH)
        Log.i("MilaAndroid","gesture=$result")
        if(result!=Dispatch60.ACCEPTED)return fail("Nie potwierdziłam gestu. Nie powtarzam go.")
        if(!hybrid)runtime.accepted(v,m)
        issued=true
        visualEffect=receipt
        if(BuildConfig.BUILD_TYPE=="mobileQa" && owner106 && (gestureCanvas127==v || hybrid && gestureScope174(grant,v)) && qaStroke170!=null) {
            vision.qaStroke170(img,m,{ visualEffect===receipt && issued && authorized() }) { mark ->
                Log.i("MilaAndroid","mark170=$mark")
                if(visualEffect===receipt && issued && authorized())qaStroke170?.invoke(m,mark)
            }
        }
        main.postDelayed({
            if(visualEffect===receipt && receipt.timeout() && active() && !ending)
                fail("Nie potwierdziłam zakończenia gestu. Nie powtarzam go.")
        },VisualReceipt.TIMEOUT)
    }
    // A changed intermediate fact must be resolved from a new observation.
    // Do not advance the plan, checkpoint the answer or repeat an action.
    private fun discardChangedRead(v:View60,fresh:View60,m:Move60,advance:String):Boolean {
        val plan=planner ?: return false
        if(!adaptive104 || advance.isEmpty() || advance!=app || plan.nextApp!=advance ||
            plan.current?.app!=app || correction.isNotBlank() || localCorrection ||
            issued || held!=null || mutation!=null || visualEffect!=null || awaitingConsent ||
            pending!=null || ending || protected || frozen() || !allowed(app) ||
            next>scope.steps || !runtime.staleRead104(v,fresh,m,plan.remaining,advance))return false
        if(commands?.holdWindow()==false || !driver.sameSurface104(pkg,v.window)){
            stop()
            return true
        }
        pendingPublicWindow=v.window
        experience?.abandon()
        priorTerminal=false
        if(BuildConfig.BUILD_TYPE=="mobileQa")Log.i("MilaAndroid","repair=discarded_intermediate_read")
        awaitView()
        return true
    }

    private fun changed(v:View60,m:Move60,observed:View60?=null,reserved:Dispatch60?=null){
        val repairSingle=owner106 && planner==null && !grant.network && !issued && held==null &&
            !awaitingConsent && pending==null && m.op in setOf("click","up","down","left","right","back","wait")
        // The last two native freshness checks happen after runtime.sent().
        // Only ordinary AUTO navigation can still be abandoned at that point.
        if(reserved!=null && (observed==null || reserved!=Dispatch60.STALE || !repairSingle || browse==null ||
            visit82!=null || note!=null || protected || ending || driver.handoffRequired ||
            correction.isNotBlank() || localCorrection || mutation!=null || visualEffect!=null ||
            pendingWithdrawal!=null || !allowed(app) || decision106(v,m)!=Decision60.AUTO))return stop()
        if(adaptive104 || repairSingle){
            val live=observed ?: read() ?: return lostWindow()
            if(!active() || frozen() || issued || held!=null ||
                !runtime.stale104(v,live,m,planner?.remaining ?: 1,reserved))
                return fail("Nie potwierdziłam bezpiecznej drogi po zmianie ekranu.")
            val root=browse
            if(repairSingle && root!=null && live.items!=v.items) {
                val stamp=generation
                val access=grant
                fun eligible()=generation==stamp && browse===root && grant==access &&
                    pendingPublicWindow==v.window && !ending && !protected && !issued && held==null &&
                    !awaitingConsent && pending==null && mutation==null && visualEffect==null &&
                    !localCorrection && correction.isBlank() && !frozen() && next<=scope.steps &&
                    allowed(app) && root.covers(access) && Owner106.browse(service,profile,access)
                if(pendingWithdrawal!=null || commands?.holdWindow()==false ||
                    !driver.sameSurface104(pkg,v.window))return stop()
                pendingPublicWindow=v.window
                if(!eligible() || !root.withdrawUnissued(v,live,m))
                    return fail("Nie potwierdziłam bezpiecznej drogi po zmianie ekranu.")
                pendingWithdrawal={ stable -> eligible() && Guard60.sameObservationWindow(live,stable) &&
                    stable.items==live.items }
            }
            experience?.abandon()
            if(BuildConfig.BUILD_TYPE=="mobileQa")Log.i("MilaAndroid","repair=discarded_before_dispatch")
            return awaitView()
        }
        if(++attempts>2 || read()?.window!=v.window)return fail("Ekran się zmienił. Przerwałam działanie.")
        // A stale proposal is consumed but never executed.
        if(!runtime.allows(v,Move60("wait")))return fail()
        runtime.sent(v,Move60("wait"))
        awaitView()
    }
    private fun checkPixels(v:View60,img:Photo60,box:Box60,node:Boolean,entireFrame:Boolean=false,effect:Move60?=null,perform:()->Unit){
        stage("verify")
        val epoch=generation
        fun authorized()=epoch==generation && held===img && active() && !ending
        fun currentArea()=authorized() && (if(node)exact(v) else stillVisible(v,read()))
        vision.capture(v,{currentArea()},effect=effect?.let { img to it }){latest->
            if(!authorized()){latest?.jpeg?.fill(0);return@capture}
            if(latest==null)return@capture fail()
            thread(name="Mila-region",isDaemon=true){
                val until=runCatching{
                    when{
                        !Pixel63.clear(img,box) || !Pixel63.clear(latest,box) -> null
                        entireFrame -> Visual61.validThrough(img,latest)
                        node -> if(Ground60.sameTarget(img,latest,box))Visual61.regionThrough(img,latest) else null
                        else -> if(Ground60.samePixels(img,latest,box))Visual61.regionThrough(img,latest) else null
                    }
                }.getOrNull()
                latest.jpeg.fill(0)
                main.post{
                    if(authorized()){
                        if(until!=null && !frozen() && currentArea() && SystemClock.uptimeMillis() in latest.capturedAt..until){
                            Log.i("MilaAndroid","pixels=stable")
                            frameDeadline=until
                            try { perform() } finally { frameDeadline=Long.MAX_VALUE }
                        }else fail("Obraz się zmienił. Nie potwierdzę wyniku.")
                    }
                }
            }
        }
    }
    private fun execute(v:View60,m:Move60,icon:VisualReceipt?=null,searchOnly152:Boolean=false,
                        routineRow172:Boolean=false){
        if(!allowed(app))return stop()
        val autoBrowse=owner106 && browse!=null && icon==null && planner==null && !grant.network &&
            m.op in setOf("click","up","down","left","right") && browse?.decision(v,m)==Decision60.AUTO
        if(owner106) {
            if(!searching176 && browse?.hybrid149==true && (!Owner106.hybrid(service,profile,grant) || hybridPermit149!=grant ||
                !hybridAudio168(v,grant) || !ImageGate104.public149(v,hybrid149=true)))return stop()
            if(decision106(v,m)==Decision60.DENY || browse==null && !scroll105.allows(v,m))return stop()
            if(browse!=null || m.op in setOf("set_text","progress","toggle")) {
                val checked=read() ?: return stop()
                if(checked!=v) {
                    if(autoBrowse)return changed(v,m,checked,Dispatch60.STALE)
                    return stop()
                }
            }
        }
        if(owner105 && (!Owner105.permits(grant,v,m) || !scroll105.allows(v,m)))return stop()
        if(explore!=null && (!exact(v) || exploring!=(v to m) || m !in explore.options(v)))return stop()
        stage(if(m.op=="back")"back" else "verify",dispatching=commands!=null)
        if(frozen() || !grant.allows(m.op) && !write176(v,m))return fail()
        val observed=read() ?: return fail()
        if(!current(v,m,observed)){
            if(autoBrowse)return changed(v,m,observed,Dispatch60.STALE)
            return fail()
        }
        if(frozen() || visit82?.valid(service)==false)return fail()
        if(routineRow172 && (observed!=v || !routine172(grant,v,m)))return stop()
        if (longWrite101(m) && (!localEditorReview101 || !longEditor101() || !Fields63.fromGoal101(m.value,task.goal)))return stop()
        if (!localEditorReview101 && !queryMuted176 && commands?.holdWindow() == false) return stop()
        val search=if(searchOnly152 && write176(v,m)) {
            val prior=searched152
            if(prior==null)SearchResult152(v,m,grant.network)
            else prior.correct176(grant,v,m,task.goal,grant.network)
        } else if(searchOnly152 && owner106 && m.op=="set_text" && offersSearch152() && Search152.permits(grant,v,m,task.goal))
            SearchResult152(v,m) else null
        if(searchOnly152 && search==null)return stop()
        if(owner106 && m.op=="set_text" && !searchOnly152 && !editsAllowed())return stop()
        if(owner106 && WebScroll175.permits(v,m) &&
            (observed!=v || !webScope175(grant) || !WebScroll175.permits(observed,m)))return stop()
        val sentAt106=SystemClock.uptimeMillis()
        var rejected:View60?=null
        pendingSearch176=search.takeIf { searching176 }
        val dispatch = try { actuator.perform(v,m,if(autoBrowse) { first -> rejected=first } else null) }
            finally { pendingSearch176=null }
        if (driver.handoffRequired) return privateWindow(ObservationUse.DISPATCH)
        when(dispatch){
            Dispatch60.STALE->{
                if(autoBrowse && rejected!=null)return changed(v,m,rejected,dispatch)
                return fail("Widok się zmienił. Nie wykonałam gestu.")
            }
            Dispatch60.UNSUPPORTED->return fail("Android nie udostępnia tej czynności.")
            Dispatch60.UNKNOWN->return fail("Nie potwierdziłam działania. Nie powtarzam go.")
            Dispatch60.ACCEPTED->Log.i("MilaAndroid","dispatch=accepted")
        }
        runtime.accepted(v,m)
        if(icon!=null){
            // ACTION_CLICK is synchronous. Still require local visual evidence of the effect.
            issued=true
            if(!icon.complete(true,SystemClock.elapsedRealtime()))return fail("Nie potwierdziłam zmiany ikony.")
            visualEffect=icon
        }
        if (m.op in setOf("down","up")) explore?.accepted106(v,m,sentAt106)
        if(owner105 || owner106 && browse==null)scroll105.accepted(v,m)
        val navigated=browse!=null && m.op in setOf("click","up","down","left","right","back")
        if(navigated && browse?.accepted(v,m,sentAt106)!=true)return stop()
        scroll177=if(navigated && owner106 && !issued && m.op in setOf("down","up"))
            Scroll177(v,m,generation,grant) else null
        if(m.op=="set_text"){browse?.stop();browse=null;searched152=search;retry176=false;searchWaits152=0}
        val automaticTab=m.op=="click" && v.items.singleOrNull{it.id==m.id}?.let{
            Guard60.classify(it,"click",grant,v)==Decision60.AUTO
        }==true
        if(planner?.helper104!=true && !issued && held==null && (automaticTab || m.op in setOf("up","down","left","right")))
            experience?.sent(grant,v,m)
        if(!automaticTab && !navigated && m.op !in setOf("up","down","left","right","back"))issued=true
        if(m.op in listOf("toggle","set_text","progress"))mutation=v to m
        val pageTurn = navigated && m.op in setOf("left","right") && Guard60.pager106(v)
        pendingPublicWindow=if(pageTurn || (automaticTab && adaptive104 && !issued && !grant.network))v.window else null
        if(pageTurn)settling.turningPage(SystemClock.elapsedRealtime())
        if(m.op in listOf("click","back","long"))settling.opened(SystemClock.elapsedRealtime(),automaticTab)
        awaitView(58,delay=if(scroll177==null)185 else 420)
    }
    private fun afterSpeech(f:()->Unit){
        progress.close()
        if(speaking)afterCue=f else f()
    }
    private fun longWrite101(m:Move60)=m.op=="set_text" && m.value.length>Fields63.LEGACY_LIMIT

    private fun askLongEditor101(v:View60,m:Move60,item:Item60){
        awaitingConsent=true
        val epoch=generation
        afterSpeech {
            if(epoch!=generation)return@afterSpeech
            if(!exact(v) || !longEditor101())return@afterSpeech fail("Pole zmieniło się przed odsłuchem.")
            if(frozen())return@afterSpeech gate{if(epoch==generation)askLongEditor101(v,m,item) else stop()}
            if(commands?.mute()==false)return@afterSpeech stop()
            fun play(){
                if(epoch!=generation || !active() || ending)return
                localEditorReview101=true
                panel.stage("verify")
                val parts=listOf("Pole ${item.text}. Odczytam cały tekst do wpisania.") +
                    speechParts(m.value) + "Jeśli treść jest zgodna, potwierdź przyciskiem na dolnym pasku. Stop przerwie zadanie."
                fun verifiedWindow():Boolean {
                    if(epoch!=generation || !active() || ending)return false
                    if(!longEditor101() || frozen() || !exact(v)){
                        fail("Pole zmieniło się podczas odsłuchu. Przerwałam działanie.")
                        return false
                    }
                    return true
                }
                playField101(parts,voice,::verifiedWindow){ok->
                    if(!ok)return@playField101 fail("Odsłuch nie został ukończony. Nie wpisałam tekstu.")
                    if(!verifiedWindow())return@playField101
                    val ticket=java.util.UUID.randomUUID().toString()
                    pending=ticket
                    panel.confirmation{
                        if(pending==ticket && verifiedWindow()){
                            invalidateQuestion()
                            execute(v,m)
                        }
                    }
                }
            }
            val input=commands
            if(input==null)play() else input.retireAfterMuted(::play)
        }
    }

    private fun ask(v:View60,m:Move60,question:String,act:()->Unit){
        if(question.length>240)return fail()
        awaitingConsent=true
        val epoch=generation
        val selected=grant
        val origin=app
        fun sameQuestion()=epoch==generation && !protected && !ending && active() &&
            app==origin && grant==selected && (if(owner106)exact(v) else current(v,m))
        afterSpeech {
            if(epoch!=generation)return@afterSpeech
            if(!sameQuestion())return@afterSpeech fail()
            if(frozen())return@afterSpeech gate{if(sameQuestion())ask(v,m,question,act) else stop()}
            if(commands?.mute()==false) {
                val cutoff=SystemClock.elapsedRealtime()+650L
                fun finishSpeech169(){
                    if(epoch!=generation || ending || !active())return
                    when {
                        !sameQuestion() -> stop()
                        frozen() -> gate { if(sameQuestion())ask(v,m,question,act) else stop() }
                        commands.speechStarting156() && SystemClock.elapsedRealtime()<cutoff ->
                            main.postDelayed(::finishSpeech169,20L)
                        commands.speechStarting156() -> stop()
                        else -> ask(v,m,question,act)
                    }
                }
                if(commands.blocked || commands.speechStarting156())finishSpeech169() else stop()
                return@afterSpeech
            }
            panel.stage("verify")
            val prompt=if(commands==null || syntheticInput)"Potwierdź po lewej na dolnym pasku albo dotknij Stop."
                else "Odpowiedz po dwóch wibracjach."
            announce("$question $prompt",unissued=true){ok->
                if(!ok||!active()||ending)stop()
                else if(!sameQuestion())fail("Okno zmieniło się przed zgodą.")
                else {
                    val ticket=java.util.UUID.randomUUID().toString()
                    pending=ticket
                    accept={
                        if(!frozen() && sameQuestion() && commands?.speechStarting156()!=true)act()
                        else fail("Zgoda nie dotyczy już bieżącego widoku. Nie wykonałam działania.")
                    }
                    repeatQuestion={
                        if(sameQuestion())ask(v,m,question,act)
                        else fail("Widok się zmienił. Poprzednie pytanie jest już nieaktualne.")
                    }
                    panel.confirmation{
                        if(pending==ticket && !frozen() && commands?.speechStarting156()!=true){
                            val go=accept
                            invalidateQuestion()
                            if(!captionTerminal)commands?.listen()
                            go?.invoke()
                        }
                    }
                    Log.i("MilaAndroid","question=ready")
                    commands?.listen(pending=ticket)
                }
            }
        }
    }
    private fun fail(msg:String=if(issued) "Nie potwierdziłam skutku. Nie powtarzam czynności."
        else "Nie potrafię potwierdzić wyniku. Spróbuj ponownie."){
        if(BuildConfig.BUILD_TYPE=="mobileQa")Log.i("MilaAndroid","qaFailure="+
            Throwable().stackTrace.firstOrNull { it.className.startsWith(Control60::class.java.name) && !it.methodName.startsWith("fail") }?.lineNumber)
        val partial=if(!protected && scope.completed>0&&active())planner?.report().orEmpty() else ""
        finish((msg+" "+partial).trim(),null)
    }
    private fun caseNotice(message:String){
        if(note==null || ending || !active(closingNotice=true))return stop()
        finish(message,null,closingNotice=true)
    }
    private fun finish(msg:String,v:View60?,confirmed:Boolean=v!=null,closingNotice:Boolean=false,proof:ScreenReading60?=null,until:Long=Long.MAX_VALUE){
        if(!active(closingNotice)||ending)return
        // Only a cited public tree result within an already active microphone
        // session. Never carry voice across a handoff, OCR, an edit or a grant.
        localPlayback=confirmed && proof!=null && v!=null && !closingNotice && !protected &&
            hybridPermit149==null && !issued && !gestureReport && localReading==null && !captionTerminal && captionSilence==null &&
            !grant.network && !grant.assisted95 && note==null && visit82==null &&
            planner==null && mutation==null && !paused && !awaitingConsent && pending==null &&
            !syntheticInput && transferred && commands!=null && microphoneAllowed()
        ending=true
        // End transport now, even when a local announcement will play next.
        cancelRequests()
        if(localReading==null)vision.cancelLocal106()
        screenOcr105.cancel()
        held?.jpeg?.fill(0)
        held=null
        acceptedImage=null; gestureCanvas127=null
        visualEffect?.close()
        visualEffect=null
        if(!localPlayback)commands?.close()
        invalidateQuestion()
        evidence=v
        readingEvidence=proof
        panel.stage(if(v==null)"error" else "verify")
        Log.i("MilaAndroid","evidence=$confirmed")
        val learning=experience
        if(learning!=null && !protected && !issued && !paused && confirmed && v!=null) {
            learning.flush({active() && ending && !protected && stillVisible(v,read())}){saved->
                if(!active() || !saved && visit82!=null)stop()
                else speakResult(if(saved)msg else "$msg Nie mogę potwierdzić zapisu drogi.",v,until)
            }
        } else speakResult(msg,v,until)
    }
    private fun speakResult(msg:String,v:View60?,until:Long){
        val clips = if (scope.control101 != null) privateChunks(msg) else listOf(msg)
        afterSpeech{
            fun done(ok: Boolean) {
                if(!active())return
                val back=ok && read()?.let{v==null || resultVisible(v,it)}==true
                Log.i("MilaAndroid","played=$ok return=$back")
                if (back && v != null && localReading==null && !gestureReport) playedReading?.invoke(msg)
                stop(if(ok) StopReason.RESULT_PLAYED else StopReason.PLAYBACK)
                if(back && !captionTerminal)runCatching{
                    service.startActivity(returnFromControl60(service))
                    service.getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(
                        VibrationEffect.createOneShot(95, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
            fun play(index: Int) {
                if(!active())return stop(StopReason.INACTIVE)
                if(v!=null && !resultVisible(v,read()))return stop(StopReason.READING_CHANGED)
                if(index==clips.size) return done(true)
                val allowed={
                    // A fresh native citation remains independently checkable
                    // for each clip. A visual description never inherits it.
                    val deadline=if(index>0 && readingEvidence!=null && readArea==null && hybridPermit149!=null)
                        Long.MAX_VALUE else until
                    Visual61.allowStart(deadline,SystemClock::uptimeMillis) {
                        active() && ending && (v==null || resultVisible(v,read())) &&
                            (index!=0 || localReading?.canStart(read(),grant)!=false)
                    }
                }
                val next={ ok:Boolean ->
                    if(ok && index+1<clips.size) play(index+1) else done(ok)
                }
                if(localPlayback && commands!=null)
                    commands.readFragment(voice,clips[index],allowed,panel::stage,next)
                else voice.sayChecked(clips[index],1f,{},allowed,next)
            }
            if(localPlayback && commands!=null)commands.detachForResult{play(0)}
            else play(0)
        }
    }
    fun stop() = stop(StopReason.EXTERNAL)

    private fun stop(reason: StopReason){
        if(!running)return
        if (BuildConfig.BUILD_TYPE == "mobileQa") {
            val cause = if (protected) StopReason.WINDOW else reason
            Log.i("MilaAndroid", "stopReason=${cause.name}")
            if (cause==StopReason.EXTERNAL) {
                val callers=Throwable().stackTrace.filter { it.className=="pl.accessos.Control60" ||
                    it.className=="pl.accessos.Voice61" }.take(6).joinToString(","){it.lineNumber.toString()}
                Log.i("MilaAndroid","qaStopSites="+callers)
            }
        }
        running=false
        captionView=null
        val silence=captionSilence
        captionSilence=null
        try { releaseControl() } finally { silence?.close() }
    }

    private fun cancelRequests(){
        waitingCommand169=null
        commandCall?.stop()
        commandCall=null
        call?.stop()
        call=null
    }

    private fun releaseControl(){
        lastPicture149=null
        waitWindow170=null; waitedOnSame170=false; scroll177=null; nextRead177=null; readOnly177=false
        searched152=null
        pendingSearch176=null
        queryMuted176=false
        retry176=false
        searching176=false
        approvedImages158.clear()
        broadImage172=null
        cancelRequests()
        resumeImage169=null
        revisedWindow169=null
        unsubmitted178=null
        audioReset178()
        hybridSession149.close()
        hybridPermit149=null
        statusSpeaking=false
        refusalAfterStatus.cancel()
        interruptedRead.stop()
        ++generation
        releaseOwner()
        pendingWithdrawal=null
        browse?.stop()
        browse=null
        localReading=null
        acceptedImage=null; gestureCanvas127=null
        vision.cancelLocal106()
        screenOcr105.cancel()
        evidence=null
        readingEvidence=null
        exploring=null
        qaScroll106=null
        qaStroke170=null
        qaDiscovery106=null
        explore?.stop()
        readArea=null
        correction=""
        frozenKey179=null
        acknowledgedPause179=false
        pausedWindow179=null
        capturing179=null
        revisions179.clear()
        visualEffect?.close()
        visualEffect=null
        experience?.close()
        experience=null
        driver.form.clear()
        driver.clearLongWrite()
        mutation=null
        invalidateQuestion()
        commands?.close()
        planner?.stop()
        deferred=null
        held?.jpeg?.fill(0)
        held=null
        runtime.stop()
        settling.endProposal106()
        afterCue=null
        main.removeCallbacksAndMessages(null)
        progress.close()
        runCatching{service.unregisterReceiver(receiver)}
        runCatching{service.scope60(null)}
        if(service.run60===this)service.run60=null
        panel.close()
        if(transferred){
            voice.onRouteLost=null
            voice.stop()
            audio.abandonAudioFocusRequest(focus)
        }else dismiss()
        Log.i("MilaAndroid","stopped")
    }
}
