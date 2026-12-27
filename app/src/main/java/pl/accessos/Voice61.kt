package pl.accessos

import android.Manifest
import android.annotation.TargetApi
import android.accounts.AccountManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.VibratorManager
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Separate one-shot QA input. A regular PCM provider cannot supply a resume. */
internal interface QaResume178 : () -> ShortArray? {
    fun resume178():ShortArray?
}

/** Isolated QA only. Takes ownership of one initial clip and up to three
 * paused utterances. The nonblocking readiness probe never supplies audio. */
internal class QaQueue180(first:ShortArray, paused:List<ShortArray>,
                          private val ready:(index:Int)->Boolean) : QaResume178, AutoCloseable {
    private val pending=ArrayList<ShortArray>(4)
    private var next=0

    init {
        require(paused.size in 1..3)
        pending.add(first)
        pending.addAll(paused)
        require(pending.all { it.size in INPUT_RATE/2..INPUT_RATE*15+INPUT_RATE/2 })
        for(i in pending.indices)require((0 until i).none { pending[i].contentEquals(pending[it]) })
    }

    @Synchronized fun hasPaused()=next>0 && pending.isNotEmpty()
    override fun invoke()=pull(false)
    override fun resume178()=pull(true)

    private fun pull(paused:Boolean):ShortArray? {
        val index=synchronized(this) {
            if(pending.isEmpty() || paused!=(next>0))return null
            next
        }
        // STOP may retire the queue while the test checks its phase.
        if(!ready(index))return null
        return synchronized(this) {
            if(index!=next || pending.isEmpty())return null
            next++
            pending.removeAt(0)
        }
    }

    @Synchronized override fun close() {
        pending.forEach { it.fill(0) }
        pending.clear()
    }
}

/** Only the isolated PCM source replaces its idle clock with a new sample.
 * The timestamp is monotonic, includes any silent prefix and never advances. */
internal interface QaTimed178 : MilaInput {
    val clipStartNanos178: Long?
}

/** Pulled only on the single Scribe worker. No recording API. Replacing a
 * window may retire a partial sample, but can never replay it. */
internal class Voice61Pcm106(private val take:()->ShortArray?) {
    companion object {
        fun accepts(input:Voice61Gate.Input?)=input!=null && input.pending==null && !input.paused
        fun allowed(build:String,pkg:String,hardware:String,sdk:Int,denied:Boolean,owner:Boolean,scribe:Boolean)=
            build=="mobileQa" && pkg=="pl.accessos.qa" && hardware=="ranchu" && sdk==36 &&
                denied && owner && scribe
    }
    @Volatile private var consumed=false
    @Volatile private var lastPaused:Voice61Gate.Input?=null
    fun defer179(build:String)=build=="mobileQa" && take is QaResume178
    fun mayOpen179(build:String,input:Voice61Gate.Input,waiting:Boolean,live:()->Boolean)=
        defer179(build) && !consumed && waiting && accepts(input) && live()
    fun canResume178()=take is QaResume178 && consumed &&
        (if(take is QaQueue180)take.hasPaused() else lastPaused==null)
    fun open(gate:Voice61Gate?=null,window:Voice61Gate.Input?=null,current:()->Boolean = { true }):QaTimed178=object:QaTimed178 {
        override val isolated=true
        @Volatile override var clipStartNanos178:Long?=null
            private set
        @Volatile private var halted=false
        private var clip:ShortArray?=null
        private var input=MilaSample(ShortArray(0))
        private val resume=window?.paused==true
        private fun live() = !halted && current() && (window==null || accepts(window) ||
            resume && window.pending==null && gate!=null && consumed && take is QaResume178)
        private fun sample():ShortArray? {
            if(gate==null)return take()
            if(window==null || !gate.beginSample(window))return null
            var supplied=false
            try {
                if(!live())return null
                val pcm=if(resume)(take as QaResume178).resume178() else take()
                return pcm?.also { supplied=true }
            } finally { gate.endSample(window,supplied) }
        }
        override fun start() { check(live()); input.start() }
        override fun halt() { halted=true; input.halt() }
        override fun close() {
            halted=true
            input.close()
            clip?.fill(0)
            clip=null
        }
        override fun read(samples:ShortArray,offset:Int):Int {
            try {
                check(live())
                // Adjacent clips must never be joined, even when the next
                // sample is ready before the previous endpoint is detected.
                val available=if(resume)lastPaused!==window && canResume178() else !consumed
                if(available)sample()?.let { pcm ->
                    if(resume)lastPaused=window else consumed=true
                    clip=pcm
                    // VoiceProbe103 bound plus the test fixture's half-second lead.
                    require(pcm.size in INPUT_RATE/2..INPUT_RATE*15+INPUT_RATE/2)
                    check(live())
                    input=MilaSample(pcm)
                    clipStartNanos178=System.nanoTime()
                    input.start()
                }
                return input.read(samples,offset).also { check(live()) }
            } catch (failure:Exception) {
                samples.fill(0)
                close()
                throw failure
            }
        }
    }
}

/** One local check, including the main queue and the final window observation.
 * The worker never holds the lock while waiting for Android or the inspector. */
internal class VoiceClaim171(private val now:()->Long) {
    companion object { const val TIMEOUT=5_000L }
    private val start=now()
    private val checked=CountDownLatch(1)
    @Volatile private var decision:Boolean?=null

    private fun fresh() = now()-start in 0L until TIMEOUT
    fun pending() = decision==null && fresh()

    @Synchronized fun cancel() {
        decision=false
        checked.countDown()
    }

    fun reply(allowed:Boolean,current:()->Boolean):Boolean {
        val valid=allowed && pending() && runCatching(current).getOrDefault(false)
        return synchronized(this) {
            if (decision!=null) return false
            val accepted=valid && fresh()
            decision=accepted
            checked.countDown()
            accepted
        }
    }

    fun await():Boolean = try {
        val left=TIMEOUT-(now()-start)
        left in 1L..TIMEOUT && checked.await(left,TimeUnit.MILLISECONDS) && decision==true && fresh()
    } finally { cancel() }
}

/** The same public-window checks cover the recorder, buffered frames,
 * the final transcript and any local proposal forwarded for planning. */
internal class VoiceWindow178(private val permitted:()->Boolean,private val current:()->Boolean) {
    fun visible(live:()->Boolean)=runCatching {
        live() && permitted() && current() && live()
    }.getOrDefault(false)

    fun inspect(claim:VoiceClaim171,live:()->Boolean,inspect:((Boolean)->Unit)->Unit,
                post:(()->Unit)->Unit,done:(Boolean)->Unit) {
        fun valid()=claim.pending() && live()
        fun finish(ok:Boolean) {
            if(claim.pending())done(claim.reply(ok){visible(::valid)})
        }
        if(!visible(::valid))return finish(false)
        runCatching { inspect { ok -> post { finish(ok) } } }.onFailure { finish(false) }
    }
}

/** Main-thread owner. The audio worker can only claim the current input and post a freeze. */
@TargetApi(34)
internal class Voice61(
    private val profile: MilaProfile,
    private val valid: () -> Boolean,
    private val freeze: () -> Unit,
    permittedWindow: () -> Boolean,
    private val heard: (Voice61Turn) -> Unit,
    private val stop: () -> Unit,
    private val failure: (String) -> Unit = { stop() },
    qaPcm106: (() -> ShortArray?)? = null,
    private val beforeAudio171: (((Boolean)->Unit)->Unit)? = null,
    private val audioReset178: () -> Unit = {},
    audioCurrent178: () -> Boolean = { true }
) {
    private val window178=VoiceWindow178(permittedWindow,audioCurrent178)
    private val synthetic=qaPcm106?.let {
        require(BuildConfig.BUILD_TYPE=="mobileQa" && profile.owner106 && profile.scribe)
        Voice61Pcm106(it)
    }
    private val qaQueue180=qaPcm106 as? QaQueue180
    internal val syntheticInput get() = synthetic != null
    internal val token = UUID.randomUUID().toString()
    private val session91 = Handoff91.audio.permit()
    private val main = Handler(Looper.getMainLooper())
    private val limits = Voice61Limits(SystemClock::elapsedRealtime)
    private val gate = Voice61Gate(synthetic != null)
    private val tail = Voice62Tail(SystemClock::elapsedRealtime)
    private var cue: Barge62? = null
    private var localResult = false
    private var fragment: ResultPlayback144? = null
    private var proposal: Voice63? = null
    val blocked get() = gate.blocked || cue?.checking == true
    private var host: MilaFrontActivity? = null
    @Volatile private var service: Context? = null
    private var ear: MilaCloudEar? = null
    private val deferredQa179 get() = ear==null && synthetic?.defer179(BuildConfig.BUILD_TYPE)==true
    private var ready: (() -> Unit)? = null
    @Volatile private var current: Voice61Gate.Input? = null
    @Volatile private var closed = false
    @Volatile private var checking171: VoiceClaim171? = null
    private var awaitingWindow = true
    private var recordingRead: Voice61Gate.Input? = null
    private var waitingRead: (() -> Unit)? = null
    // A grant alone does not establish a running, user-started session.
    // Called also from the network writer. Never start, resume or stop hardware here.
    fun heldForLaunch170() = !closed && awaitingWindow
    fun attached168() = !closed && service != null
    fun justListening() = !closed && (awaitingWindow || gate.justListening() || waitingRead != null)

    // Main looper. A read with spoken corrections cannot outrun its own
    // foreground recorder. Never carry the callback across inputs.
    fun whenRecording(action: () -> Unit) {
        val input = current ?: return halt()
        if (!active() || waitingRead != null || input.paused || input.pending != null) return halt()
        if (input === recordingRead) return action()
        waitingRead = action
        // The first windowReady() precedes the image question. Only the
        // post-consent wait for a live recorder starts this QA socket.
        if (deferredQa179) scheduleCapture(input)
    }

    fun speechStarting156(): Boolean = gate.consideringSpeech()
    fun settleRead() = gate.settleRead()
    private var timeout: Runnable? = null

    private fun currentSession() = Handoff91.audio.voiceAllowed(session91) && profile.identity90.current

    private fun inputAllowed(context:Context):Boolean {
        if (profile.owner106) {
            if (!Registry61.ownerMic(context,profile)) return false
        } else if (VoicePrivacy96.local(context)) return false
        val permission=context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
        if(synthetic==null)return permission==PackageManager.PERMISSION_GRANTED
        return BuildConfig.BUILD_TYPE=="mobileQa" &&
            Voice61Pcm106.allowed(BuildConfig.BUILD_TYPE,context.packageName,Build.HARDWARE,Build.VERSION.SDK_INT,
                permission==PackageManager.PERMISSION_DENIED,profile.owner106,profile.scribe) &&
            !Registry61.ownerOverlap(context,profile)
    }

    private fun overlapAllowed(owner:Context) = synthetic == null &&
        (!profile.owner106 || Registry61.ownerOverlap(owner,profile))

    private fun permitted(context: Context, visible: Boolean) = runCatching {
        Voice61Limits.mayOpen(visible, !closed && limits.live() && currentSession() &&
            (!profile.owner106 || OwnerConsent106.current(context,profile)) && valid(),
            inputAllowed(context),
            context.unlocked(), profile.scribe)
    }.getOrDefault(false)

    internal fun canPromote(): Boolean {
        val activity = host ?: return false
        return permitted(activity, !activity.isFinishing && !activity.isDestroyed &&
            activity.hasWindowFocus() && activity.window.decorView.isShown)
    }

    private fun active(): Boolean {
        val owner = service
        if (owner != null && permitted(owner, true) && (host == null || canPromote())) return true
        halt()
        return false
    }

    fun start(host: MilaFrontActivity, onReady: () -> Unit) {
        if (closed || ready != null || service != null) return
        this.host = host
        ready = onReady
        limits.begin()
        if (!canPromote()) return unavailable()
        (host.application as AccessApp).liveMic.prepareModel()
        main.postDelayed(::halt, 150_000L)
        deadline(4_000)
        try {
            if(synthetic==null)Mic61Service.request(host, this)
            else {
                // A PCM fixture cannot start a microphone foreground service.
                check(BuildConfig.BUILD_TYPE=="mobileQa" && AccountManager.get(host).accounts.isEmpty())
                Mic61Service.claim(this)
                attach(host.applicationContext)
            }
        } catch (_: RuntimeException) {
            unavailable()
        }
    }

    internal fun promoted(owner: Mic61Service) {
        if(synthetic!=null)return unavailable()
        attach(owner)
    }

    private fun openEar(owner:Context):MilaCloudEar {
        if(!profile.owner106)return MilaCloudEar(owner,profile)
        val permitted106={
            !closed && profile.scribe && currentSession() &&
                OwnerConsent106.current(owner,profile) && inputAllowed(owner)
        }
        return MilaCloudEar(owner,profile,permitted106,navigation181 = beforeAudio171 != null) {
            // The socket may have waited for readiness after listen().
            // Check the main-thread window before opening any recorder.
            val input = checkNotNull(current)
            check(checkAudio(input, first=false) && permitted106())
            if (synthetic == null) DuplexRecorder(waitForOcr171 = beforeAudio171 != null)
            else synthetic.open(gate,input) { !closed && current === input }
        }
    }

    private fun attach(owner:Context) {
        service = owner
        if (!active()) return
        // Never start a second recorder on top of the original conversation or a local cue.
        deadline(12_000)
        main.postDelayed({
            if (!active()) return@postDelayed
            try {
                if (!deferredQa179) ear=openEar(owner)
                val transfer = ready ?: return@postDelayed halt()
                ready = null
                host = null
                // Launch only after foreground promotion. Leave the recorder off
                // while Android is replacing windows and until a stable safe read.
                transfer()
            } catch (_: RuntimeException) {
                unavailable()
            }
        }, 600)
        watch()
    }

    private fun watch() {
        if (active()) {
            proposal?.current()
            main.postDelayed(::watch, 250)
        }
    }

    fun holdWindow(): Boolean {
        if (closed || waitingRead != null || cue != null || !gate.holdWindow()) return false
        awaitingWindow = true
        current = null
        ear?.muteNavigation()
        deadline(18_000)
        return true
    }

    fun windowReady() {
        if (!awaitingWindow || closed) return
        awaitingWindow = false
        listen()
    }

    /** Invalidate the old input before playing speech or replacing an announced action. */
    fun mute() = muteForSpeech(progress=false)
    fun muteProgress169() = muteForSpeech(progress=true)

    private fun muteForSpeech(progress:Boolean): Boolean {
        // The worker can report onset after the UI checked speechStarting156().
        if (awaitingWindow || waitingRead != null || cue != null || !gate.holdWindow(progress)) return false
        current = null
        ear?.muteNavigation()
        deadline(25_000)
        return true
    }

    /** Final transfer, never a new command. Keep only the foreground lease.
     * Drain AudioRecord before releasing the socket and starting local Vosk. */
    fun detachForResult(ready: () -> Unit) {
        if (!active()) return
        val mic = ear ?: return halt()
        if (synthetic != null || localResult || !mute()) return halt()
        localResult = true
        gate.close()
        recordingRead = null
        deadline(3_000)
        mic.afterNavigationMuted {
            if (closed || ear !== mic) return@afterNavigationMuted
            ear = null
            mic.stop()
            timeout?.let { main.removeCallbacks(it) }
            timeout = null
            if (active()) ready()
        }
    }

    fun readFragment(voice: PolishVoice, text: String, allowed: () -> Boolean,
                     stage: (String) -> Unit, done: (Boolean) -> Unit) {
        if (!localResult || ear != null || fragment != null || !active()) return halt()
        val owner = service ?: return halt()
        val permitted = { !closed && active() && allowed() }
        val playback = ResultPlayback144(
            local = MilaListen(owner), allowed = permitted,
            cut = { voice.interruptClip() },
            play = { words, finished ->
                stage("reading")
                if (!closed) voice.sayChecked(words, 1f, {
                    if (!closed && words == text) android.util.Log.i("MilaAndroid", "resultAudio=playing")
                }, permitted, finished)
            },
            schedule = { delay, run -> main.postDelayed({ run() }, delay) },
            ready = {
                stage("listen")
                if (!closed) {
                    android.util.Log.i("MilaAndroid", "resultAudio=listening")
                    vibrateReady()
                }
            },
            done = { ok ->
                fragment = null
                if (!closed) done(ok)
            }
        )
        fragment = playback
        playback.start(text)
    }

    /** A long private readback uses the visible buttons. Release the old recorder before speech. */
    fun retireAfterMuted(done:()->Unit) {
        val mic=ear ?: return halt()
        mic.afterNavigationMuted {
            if(!active() || current!=null || cue!=null || gate.blocked)return@afterNavigationMuted halt()
            close()
            done()
        }
    }

    /** After mute(), only a fresh local recorder may hear this prompt. */
    fun announce(voice: PolishVoice, text: String, interrupted: () -> Unit, done: (Boolean) -> Unit) =
        announce(voice, text, interrupted, done, { false }, {})

    fun announce(voice: PolishVoice, text: String, interrupted: () -> Unit, done: (Boolean) -> Unit,
        allowOverlap: () -> Boolean, overlap: (Voice61Turn) -> Unit) {
        if (!active()) return
        if (current != null || cue != null || gate.blocked) return halt()
        if (runCatching(audioReset178).isFailure) return halt()
        val mic = ear
        if (mic==null && !deferredQa179) return unavailable()
        val owner = service ?: return unavailable()
        lateinit var prompt: Barge62
        val expiry = Runnable { prompt.timeout() }
        fun retire() {
            main.removeCallbacks(expiry)
            cue = null
            proposal = null
            tail.played()
        }
        val correction = Voice63(text, gate, { overlapAllowed(owner) && allowOverlap() }) { turn ->
            if (cue === prompt && active()) {
                retire()
                forwardProposal178(turn, { overlapAllowed(owner) && allowOverlap() }, overlap)
            }
        }
        proposal = correction
        val local=MilaListen(owner,correction.evidence)
        // The QA correction belongs only to a stable, unmuted Scribe window.
        // A prompt never opens the device microphone or consumes the clip.
        val monitor=if(synthetic==null)local else object:MilaEar by local {
            override fun start(onReady:()->Unit,onPartial:(String)->Unit,onSpeech:()->Unit,
                               onFinal:(String)->Unit,onError:()->Unit) =
                local.startPcm(ShortArray(0),onReady,onPartial,onSpeech,onFinal,onError)
        }
        prompt = Barge62(monitor, cut = {
            voice.interruptClip()
            tail.played()
            freeze()
            // Bound local recognition even if noise prevents a Vosk endpoint.
            main.postDelayed(expiry, if (correction.evidence != null) 4_800L else 1_600L)
        }, interrupted = { stop ->
            retire()
            if (stop) halt() else if (active()) interrupted()
        }, done = { ok ->
            retire()
            // A terminal result can wait for an uncut cue after close().
            // An authorization or a mode change cancels even that continuation.
            if (currentSession()) done(ok)
        }, overlap = correction)
        cue = prompt
        fun watchPrompt() {
            if (cue === prompt && active()) {
                if (!window178.visible { cue === prompt && active() }) halt()
                else if (cue === prompt && active()) prompt.watch(text)
            }
        }
        if (mic!=null) mic.afterNavigationMuted(::watchPrompt)
        else if (!main.post { watchPrompt() }) return halt()
        voice.say(text, 1f, {}, prompt::finish)
    }

    // STOP and a plain pause stay local. An accepted overlap is different:
    // the recognized text may be sent to the planner, so even without Scribe
    // it requires a fresh inspection. Keep dispatch blocked until it finishes.
    private fun forwardProposal178(turn:Voice61Turn,allowed:()->Boolean,deliver:(Voice61Turn)->Unit) {
        val inspect=beforeAudio171
        if(inspect==null) {
            deadline(20_000)
            return deliver(turn)
        }
        if(checking171!=null)return halt()
        val claim=VoiceClaim171(SystemClock::elapsedRealtime)
        checking171=claim
        val expiry=Runnable { if(checking171===claim)halt() }
        main.postDelayed(expiry,VoiceClaim171.TIMEOUT)
        window178.inspect(claim,{
            checking171===claim && !closed && current==null && gate.blocked && active() && allowed()
        },inspect,::onMain178) { ok ->
            main.removeCallbacks(expiry)
            if(checking171!==claim)return@inspect
            checking171=null
            if(!ok)return@inspect halt()
            deadline(20_000)
            deliver(turn)
        }
    }

    private fun onMain178(action:()->Unit) {
        if(Looper.myLooper()===main.looper)action() else check(main.post { action() })
    }

    /** A non-null pending ID belongs only to a prompt that finished playing successfully. */
    fun listen(pending: String? = null, paused: Boolean = false) {
        if (!active()) return
        if (awaitingWindow || localResult) return
        if (cue != null || waitingRead != null) return halt()
        // Only a fresh, explicitly supplied QA clip can enter a paused
        // recorder. A prompt must still be answered on the panel.
        val qaResume=paused && pending==null && synthetic?.canResume178()==true
        if (synthetic != null && paused && !qaResume) return halt()
        val input = gate.arm(pending, paused, qaResume) ?: run {
            if (synthetic != null && pending != null && !gate.blocked && !mute()) halt()
            return
        }
        current = input
        if (runCatching(audioReset178).isFailure) return halt()
        deadline(12_000)
        if (deferredQa179) return
        val mic = ear ?: return unavailable()
        mic.muteNavigation()
        scheduleCapture(input)
    }

    private fun scheduleCapture(input:Voice61Gate.Input) {
        // Do not process the speaker tail or samples queued in a previous recorder.
        val owner = service ?: return unavailable()
        fun startCapture() {
            if (current !== input || !active()) return
            main.postDelayed({
                if (current !== input || !active()) return@postDelayed
                try {
                    if (ear==null) {
                        if (synthetic?.mayOpen179(BuildConfig.BUILD_TYPE,input,waitingRead!=null) {
                                window178.visible { current===input && service===owner && active() }
                            } != true) return@postDelayed halt()
                        ear=openEar(owner)
                    }
                    val mic=ear ?: return@postDelayed unavailable()
                    mic.navigate(
                        onReady = { recording(input) },
                        onset = { high -> gate.onset(input, high) },
                        claim = { gate.detect(input) && checkAudio(input, first = true) },
                        frameAllowed = { checkAudio(input, first = false) },
                        onFinal = { text -> transcript(input, text) },
                        onError = { if (current === input) unavailable() },
                        onStop = { if (current === input && gate.blocked && active()) halt() },
                        preflight171 = profile.owner106 && beforeAudio171!=null,
                        onFrame178 = { gate.checkedFrame(input) }
                    )
                } catch (_: RuntimeException) {
                    unavailable()
                }
            }, tail.remaining())
        }
        (owner.applicationContext as AccessApp).liveMic.afterDecoder(main, ::startCapture)
    }

    // Called once by the Scribe worker while CloudGate still owns the pre-roll.
    // STOP also releases this wait if the inspector never calls back.
    private fun inspect171(input:Voice61Gate.Input,inspect:((Boolean)->Unit)->Unit):Boolean {
        val claim=VoiceClaim171(SystemClock::elapsedRealtime)
        checking171=claim
        try {
            fun live() = current === input && !closed && active()
            if (closed || current !== input || !currentSession()) return false
            if (!main.post {
                if (!claim.pending() || !live()) return@post claim.cancel()
                if (BuildConfig.BUILD_TYPE=="mobileQa") android.util.Log.i("MilaAndroid","navAudio=claimed")
                runCatching {
                    freeze()
                    window178.inspect(claim,::live,inspect,::onMain178) { ok ->
                        if(BuildConfig.BUILD_TYPE=="mobileQa")android.util.Log.i("MilaAndroid","qaSpeechWindow178=$ok")
                        if(ok)deadline(24_000)
                    }
                }.onFailure { claim.cancel() }
            }) return false
            return claim.await() && !closed && current === input && currentSession()
        } finally {
            claim.cancel()
            checking171=null
        }
    }

    // Only the worker waits. Check the live window again on every outbound
    // packet, including each buffered frame and the commit after speech.
    private fun checkAudio(input: Voice61Gate.Input, first: Boolean): Boolean {
        if (!currentSession()) return false
        if (first && beforeAudio171!=null) {
            val allowed=inspect171(input,beforeAudio171)
            if (!allowed) main.post { if(current===input)halt() }
            return allowed
        }
        val checked=CountDownLatch(1)
        val accepted=java.util.concurrent.atomic.AtomicBoolean(false)
        if (!main.post {
            try {
                if (current === input) {
                    if (first) {
                        if(!active())return@post
                        if (BuildConfig.BUILD_TYPE=="mobileQa") android.util.Log.i("MilaAndroid","navAudio=claimed")
                        freeze()
                    }
                    if (window178.visible { current === input && active() }) {
                        if (first) deadline(24_000)
                        if (!first && (!profile.owner106 || beforeAudio171==null)) gate.checkedFrame(input)
                        accepted.set(true)
                    } else if(!closed) halt()
                }
            } finally { checked.countDown() }
        }) return false
        // A public picture can block the looper while the microphone is still
        // gating silence. No bytes leave the recorder here. Every pre-roll
        // packet is checked again after the claim using the short deadline.
        val idle = !first && !gate.blocked && !gate.consideringSpeech() &&
            input.pending==null && !input.paused && profile.owner106
        if (!checked.await(if(idle) 1_800L else 650L,TimeUnit.MILLISECONDS)) {
            if (BuildConfig.BUILD_TYPE=="mobileQa") android.util.Log.i("MilaAndroid","qaAudioTimeout="+
                if(idle)"idle" else if(first)"claim" else "frame")
            main.post { if(current===input)halt() }
            return false
        }
        return accepted.get() && !closed && current === input && currentSession()
    }

    private fun recording(input: Voice61Gate.Input) {
        if (current !== input || !active()) return
        if (BuildConfig.BUILD_TYPE=="mobileQa") android.util.Log.i("MilaAndroid","navAudio=ready")
        deadline(if (input.paused || input.pending != null) 20_000 else 35_000)
        recordingRead = input
        val onReady = waitingRead
        waitingRead = null
        onReady?.invoke()
        if (current !== input || !active()) return
        vibrateReady()
    }

    private fun vibrateReady() {
        runCatching {
            service?.getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 35, 55, 35), -1))
        }
    }

    private fun transcript(input: Voice61Gate.Input, value: String) {
        if (current !== input || !active()) return
        val text = value.trim()
        if (text.length > 500 || text.any { it.isISOControl() }) return unavailable()
        val turn = gate.finish(input, text) ?: return unavailable()
        if (emergencyVoice61(text)) {
            android.util.Log.i("MilaAndroid","voice=stop")
            return halt()
        }
        if (!window178.visible { current === input && active() }) return halt()
        current = null
        deadline(20_000)
        heard(turn)
    }

    internal fun withdraw172(turn:Voice61Turn)=profile.owner106 && !localResult && !awaitingWindow &&
        current==null && cue==null && service!=null && active() && gate.withdraw172(turn)

    fun resolve(turn: Voice61Turn, action: String, accept: (String) -> Unit) {
        if (!active()) return
        if (turn.overlap && service?.let(::overlapAllowed) != true) return halt()
        val allowed = gate.resolve(turn, action) ?: return
        deadline(20_000)
        accept(allowed)
    }

    private fun deadline(ms: Long) {
        timeout?.let { main.removeCallbacks(it) }
        val timer = Runnable { unavailable() }
        timeout = timer
        main.postDelayed(timer, ms)
    }

    internal fun unavailable() {
        if (closed) return
        if (!currentSession()) return halt()
        if(BuildConfig.BUILD_TYPE=="mobileQa")android.util.Log.i("MilaAndroid","qaUnavailable178="+
            Throwable().stackTrace.getOrNull(1)?.lineNumber)
        close()
        failure("Przerwałam sterowanie. Sprawdź mikrofon, zgodę na Scribe i połączenie. Uruchom Milę ponownie.")
    }

    internal fun halt() {
        if (closed) return
        close()
        stop()
    }

    fun close() {
        if (closed) return
        closed = true
        checking171?.cancel()
        checking171=null
        fragment?.close()
        fragment = null
        gate.close()
        qaQueue180?.close()
        cue?.close()
        cue = null
        proposal = null
        current = null
        recordingRead = null
        waitingRead = null
        ready = null
        host = null
        main.removeCallbacksAndMessages(null)
        Mic61Service.release(this)
        runCatching { ear?.stop() }
        ear = null
        runCatching { (service as? Mic61Service)?.retire(this) }
        service = null
    }
}
