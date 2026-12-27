package pl.accessos

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import okhttp3.*
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

// The worker may wait for a socket or an earlier capture. Check the original
// navigation input inside the recorder lease, before constructing AudioRecord.
internal fun devRecorder169(open: () -> MilaInput, navigation: Boolean, allowed: () -> Boolean): () -> MilaInput {
    if (!navigation) return open
    return {
        check(allowed())
        open()
    }
}

/** Gate silence locally, keep a short pre-roll so quiet initial consonants survive. */
internal class CloudGate(
    private val longTurn: Boolean = false,
    private val frameAllowed: () -> Boolean = { true },
    private val onset: (Boolean) -> Unit = {},
    private val beforeSend: () -> Boolean = { true }
) {
    private var revoked = false
    private fun revoke(): Boolean {
        onset(false)
        revoked = true
        sending = false
        pre.clear()
        return false
    }
    private val pre = ArrayDeque<ByteArray>()
    private var voiced = 0
    private var quiet = 0
    private var noise = 45.0
    private var sent = 0
    var sending = false
        private set
    fun frame(rms: Double, privateAudio: Boolean, pcm: ByteArray, send: (ByteArray)->Unit): Boolean {
        if (revoked) return false
        if (privateAudio) {
            if (!sending && voiced > 0) onset(false)
            // A revoked session must not commit or restart even for an in-flight utterance.
            if (!frameAllowed()) return revoke()
            pre.clear()
            voiced = 0
            quiet = 0
            return sending
        }
        fun transmit(bytes: ByteArray) {
            check(!longTurn || sent++ < VOICE_TURN_FRAMES101)
            send(bytes)
        }
        val high = rms > maxOf(150.0,noise*2.8)
        if (!high) noise += (rms.coerceAtMost(240.0)-noise)*0.06
        if (!sending) {
            // Share only the boundary with navigation, before its main-thread
            // permission check. This callback cannot send audio or claim a turn.
            if (high != (voiced > 0)) onset(high)
            // Silence may already contain the start of a protected utterance.
            if (!frameAllowed()) return revoke()
            if (pre.size == 6) pre.removeFirst()
            pre.addLast(pcm)
            voiced = if (high) voiced+1 else 0
            if (voiced < 3) return false
            // Atomically claim this utterance before transmitting even the pre-roll.
            if (!beforeSend()) return revoke()
            sending = true
            while (pre.isNotEmpty()) {
                if (!frameAllowed()) return revoke()
                transmit(pre.removeFirst())
            }
        } else {
            if (!frameAllowed()) return revoke()
            transmit(pcm)
            if (high) { voiced++; quiet=0 } else quiet++
        }
        // 40 ms frames. Keep room for a correction after a longer question.
        val standardPause = when {
            // A long utterance may continue after a sentence break. Preserve a
            // restriction in the next clause even with 1–3 frames of jitter.
            voiced >= 60 -> 24
            voiced >= 24 -> 21
            voiced >= 16 -> 14
            else -> 10
        }
        return quiet >= maxOf(standardPause, if (longTurn) dictationPause101(voiced) else 0)
    }
}

internal const val VOICE_TURN_FRAMES101 = 3000 // 120 seconds of 40 ms frames
internal const val VOICE_TURN_CHARS101 = 2000
private val invalidTranscript101 = Regex("""[\p{Cc}\p{Cf}\p{Cs}\p{Zl}\p{Zp}]""")

internal fun transcriptFits101(text: String, longTurn: Boolean) =
    text.length <= (if (longTurn) VOICE_TURN_CHARS101 else 500) && !invalidTranscript101.containsMatchIn(text)

internal fun dictationPause101(voiced: Int) = when {
    voiced >= 500 -> 60
    voiced >= 250 -> 46
    voiced >= 100 -> 38
    else -> 0
}

// AudioRecord holds six seconds for preflight. Keep its backlog in that
// ring, never in another PCM queue. Throttle BEFORE the live window check.
internal class CloudPace178(private val idleSince:Long, private val now:()->Long,
                           private val sleep:(Long)->Unit, private val queued:()->Long) {
    private var frameAt:Long?=null
    private var tick:Long?=null
    private var wakingUntil=0L
    private var clipBound178=false

    // A test fixture replaces its synthetic silence source with a new
    // recording. A real AudioRecord has one uninterrupted clock.
    fun qaClip178(ageMs:Long) {
        check(!clipBound178 && tick==null && ageMs>=0)
        clipBound178=true
        frameAt=now()-ageMs
    }

    fun frame(sending:Boolean) {
        val at=now()
        frameAt=frameAt?.plus(40L) ?: at
        val last=tick
        if (sending && last!=null) {
            // Navigation 181 can start or park Scribe between turns.
            // Legacy sessions can park after 11 seconds of silence.
            // At most six pre-roll packets plus 40 more fit its 50 slots.
            val wait=last+(if(last<wakingUntil) 50L else 20L)-at
            if (wait>0) sleep(wait)
            // Bound transient socket pressure without replaying a failed
            // write or turning a stalled connection into unbounded delay.
            while (queued()>=6L*1280) {
                check(now()-at<240L)
                sleep(10L)
            }
            tick=now()
        } else tick=null
        checkFresh()
    }

    fun sent(coldStart:Boolean=false) {
        if (tick!=null) return
        val at=now()
        tick=at
        wakingUntil=if(coldStart || at-idleSince>=10_000L) at+2000L else at
    }

    // Drop the turn rather than commit a possibly truncated command.
    fun checkFresh() { check(now()-checkNotNull(frameAt)<5800L) }
}

/** A stop during construction marks the attempt closed. The opening thread
 * keeps the lease until it can cancel the socket or the factory has failed. */
internal class CloudTransport123(private val gate: Privacy91, private val permit: Any?) {
    @Volatile var closed = false
        private set
    private var started = false
    private var cleanup: (() -> Unit)? = null

    fun <T : Any> open(create: () -> T, cancel: (T) -> Unit, stopped: () -> Unit): T {
        synchronized(this) {
            check(!started && !closed)
            started = true
        }
        var lease: Privacy91.Lease? = null
        var created: T? = null
        var published = false
        fun release() {
            lease?.released(runCatching { created?.let(cancel) }.isSuccess)
            stopped()
        }
        try {
            lease = gate.reserve(permit, ::close) ?: error("Audio permission expired")
            check(!closed && gate.valid(permit))
            val socket = create()
            created = socket
            val current = gate.valid(permit)
            synchronized(this) {
                check(!closed && current)
                cleanup = ::release
                published = true
            }
            return socket
        } finally {
            if (!published) {
                closed = true
                release()
            }
        }
    }

    fun close() {
        val release = synchronized(this) {
            closed = true
            cleanup.also { cleanup = null }
        }
        release?.invoke()
    }
}

internal fun listenHeaders181(recipient: Recipient70, scribe: Boolean,
    ownerMic: OwnerProtocol106.Microphone?, navigation: Boolean = false): Map<String, String> {
    if (ownerMic != null) return ownerMic.headers(recipient, scribe, navigation)
    if (!recipient.openai101) return emptyMap()
    return mapOf("X-Mila-Features-Client" to "101", "X-Mila-Recipient" to recipient.wire,
        "X-Mila-Voice" to "stt101")
}

/** One consented foreground session and one socket. A commit must finish before the next utterance. */
internal class MilaCloudEar(context: Context, private val profile: MilaProfile,
    ownerValid105: (() -> Boolean)?,
    private val navigation181: Boolean = false,
    private val openRecorder: () -> MilaInput = ::DuplexRecorder) : MilaEar {
    // Keep legacy positional recorder references and trailing lambdas intact.
    constructor(context:Context,profile:MilaProfile,openRecorder:()->MilaInput=::DuplexRecorder):
        this(context,profile,null,openRecorder = openRecorder)
    init { require(profile.scribe) }
    private val ownerMic=if(profile.owner106)OwnerProtocol106.Microphone(ownerValid105) else null
    init { check(ownerMic?.permitted()!=false) }
    private val mic = (context.applicationContext as AccessApp).liveMic
    private val ui = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val stopper = Executors.newSingleThreadExecutor()
    private val events = ArrayBlockingQueue<String>(64)
    private var active: Capture? = null
    @Volatile private var output: String? = null
    @Volatile private var privateEpoch = 0L
    @Volatile private var privateUntil = 0L
    @Volatile private var failed = false
    private var connected = false
    private var longTurn = false
    private val request101 = profile.processor.openai101
    private var warming = false
    private val session91 = Handoff91.audio.permit()
    private val transport = CloudTransport123(Handoff91.audio,session91)
    private val closed get() = transport.closed
    private var revoked106:(()->Unit)?=null
    private fun current() = !closed && profile.identity90.current && Handoff91.audio.valid(session91)
    private fun permitted():Boolean {
        if(!current())return false
        if(ownerMic?.permitted()!=false)return true
        ui.post {
            if(!closed){
                val notify=revoked106
                stop()
                notify?.invoke()
            }
        }
        return false
    }
    init { check(current()) }

    private var idleSince178=SystemClock.elapsedRealtime()
    private val socket = transport.open(::connect, WebSocket::cancel, ::stopped)

    private fun connect(): WebSocket {
        val request = Request.Builder()
            .url(profile.origin + "/v3/listen")
            .apply {
                listenHeaders181(profile.processor, profile.scribe, ownerMic, navigation181)
                    .forEach { (name, value) -> header(name, value) }
            }
            .header("Authorization","Bearer " + profile.bearer).build()
        check(ownerMic?.permitted() != false && current())
        return http.newWebSocket(request, object: WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (permitted() && (text.length > 4096 || !events.offer(text))) failStream()
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if(response?.code==401 && permitted())Identity90.unauthorized(profile)
                failStream()
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000,null)
                failStream()
            }
        })
    }

    private fun failStream() { failed = true; events.offer("{}") }

    override fun speaking(text: String?) { output = text }
    fun shield(playing: Boolean) {
        privateUntil = if (playing) Long.MAX_VALUE else SystemClock.elapsedRealtime()+600
        privateEpoch++
    }
    override fun stop() = transport.close()

    private fun stopped() {
        revoked106 = null
        active?.cancel()
        active = null
        events.clear()
        worker.shutdownNow()
        stopper.shutdown()
        ui.removeCallbacksAndMessages(null)
    }

    override fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
        onFinal: (String) -> Unit, onError: () -> Unit) =
        listen(onReady, onPartial, onSpeech, onFinal, onError, null)

    // Called only when the navigation gate has proved no utterance is in flight.
    // Retire the recorder and its queued PCM. Keep this single consented socket.
    fun muteNavigation() {
        revoked106 = null
        active?.cancel()
        active = null
    }

    // The local prompt monitor may take the microphone only after readMila has
    // released the previous AudioRecord. Never wait for the worker on the UI.
    fun afterNavigationMuted(action: () -> Unit) {
        if (!permitted()) return
        worker.execute { ui.post { if (permitted() && active == null) action() } }
    }

    fun navigate(onReady: () -> Unit, claim: () -> Boolean, frameAllowed: () -> Boolean,
        onset: (Boolean) -> Unit,
        onFinal: (String) -> Unit, onError: () -> Unit, onStop: () -> Unit, preflight171:Boolean=false, onFrame178:()->Unit={}) =
        listen(onReady, {}, {}, onFinal, onError, claim, onStop, frameAllowed, onset, preflight171,onFrame178)

    private fun listen(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
        onFinal: (String) -> Unit, onError: () -> Unit, claim: (() -> Boolean)?, onStop: (() -> Unit)? = null,
        frameAllowed: () -> Boolean = { true }, onset: (Boolean) -> Unit = {}, preflight171:Boolean=false,onFrame178:()->Unit={}) {
        if(ownerMic!=null && !closed)revoked106=onError
        if (!permitted()) return
        active?.cancel()
        val capture = Capture(stopper)
        active = capture
        fun post(action: () -> Unit) {
            ui.post { if (permitted() && active === capture && !capture.cancelled) action() }
        }
        worker.execute {
            var control: Voice48Control? = null
            var batch:SpeechBatch178?=null
            try {
                check(!failed && permitted())
                if (!connected) {
                    val ready = JSONObject(events.poll(10,TimeUnit.SECONDS) ?: error("timeout"))
                    check(ready.getString("type") == "ready")
                    if (ready.has("maxChars")) {
                        check(request101 && ready.get("maxChars") == VOICE_TURN_CHARS101)
                        longTurn = true
                    }
                    if(ownerMic!=null)check(longTurn && permitted())
                    connected = true
                }
                var answer: String? = null
                fun canSend() = permitted() && !capture.cancelled && frameAllowed()
                // Navigation keeps its shorter pause and must not extend an existing action window.
                val batched=preflight171 && ownerMic!=null && claim!=null
                val nav=if(batched) checkNotNull(NavService.current) else null
                val connection=NavService.connection106
                fun pin():Long? = nav?.takeIf {
                    NavService.current===it && NavService.connection106===connection && connection!=null &&
                        !closed && !capture.cancelled && !failed && current() && !Handoff91.blocked
                }?.revision60
                var claimed=false
                var idleChecked:Long?=null
                var idleAt=0L
                fun frameLive():Boolean {
                    if(!batched)return canSend()
                    val at=checkNotNull(pin())
                    // No upload on this path. An onset always forces a new
                    // local inspection; a pending batch has its own live pin.
                    if(claimed)return true
                    if(idleChecked==at && SystemClock.elapsedRealtime()-idleAt in 0L..160L)return true
                    check(canSend() && pin()==at)
                    idleChecked=at
                    idleAt=SystemClock.elapsedRealtime()
                    return true
                }
                fun newGate() = CloudGate(longTurn = longTurn && claim == null, frameAllowed = ::frameLive,
                    onset = onset, beforeSend = {
                        (claim?.invoke() ?: true).also { claimed=it }
                    })
                fun transcript(message: JSONObject): String {
                    val text = message.get("text") as? String ?: error("Invalid transcript")
                    check(transcriptFits101(text, longTurn))
                    return text
                }
                var gate = newGate()
                val epoch = privateEpoch
                val pace=if(preflight171 && ownerMic!=null && claim!=null)
                    CloudPace178(idleSince178,SystemClock::elapsedRealtime,Thread::sleep,socket::queueSize) else null
                fun forward(action: () -> Unit) = post { if (epoch == privateEpoch) action() }
                fun newDialog() = MilaDialog({ forward { onPartial(it) } }, { forward(onSpeech) }).apply { cloudMode=true }
                var dialog = newDialog()
                fun send(bytes: ByteArray) {
                    if(ownerMic!=null)check(permitted())
                    pace?.checkFresh()
                    check(Handoff91.audio.send(session91) {
                        !failed && !closed && ownerMic?.revoked!=true && !capture.cancelled && profile.identity90.current &&
                            (pace==null || epoch==privateEpoch && SystemClock.elapsedRealtime()>=privateUntil) &&
                            socket.queueSize() < 64000 && socket.send(bytes.toByteString())
                    })
                    pace?.sent(coldStart=navigation181)
                }
                if(batched)batch=SpeechBatch178(::pin,::canSend,::send)
                if (!permitted() || capture.cancelled) return@execute
                // Voice61 already guards the OWNER factory, including isolated QA PCM.
                var fixture:QaTimed178?=null
                val recorder = if (ownerMic != null) ({
                    openRecorder().also {
                        if(BuildConfig.BUILD_TYPE=="mobileQa" && pace!=null)fixture=it as? QaTimed178
                    }
                }) else devRecorder169(openRecorder, claim != null, ::canSend)
                readMila(capture, recorder, { post(onReady) }) { samples, isolated ->
                    fixture?.clipStartNanos178?.let { started ->
                        pace?.qaClip178(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started))
                        fixture=null
                    }
                    pace?.frame(gate.sending)
                    check(!failed && !capture.cancelled && permitted())
                    val rms = milaRms(samples)
                    val clip = output
                    val shield = SystemClock.elapsedRealtime() < privateUntil || epoch != privateEpoch
                    if (clip == null && !shield) mic.onLevel?.let { cb -> post { cb((rms / 4800).coerceAtMost(1.0).toFloat()) } }
                    val bytes = ByteArray(samples.size * 2)
                    ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples)
                    val opening = !gate.sending && !shield && clip != null
                    val commit = gate.frame(rms,shield,bytes) {
                        if (control == null && onStop != null)
                            control = Voice48Control(mic,capture) { forward(onStop) }
                        else if (opening && control == null) control = Voice48Control(mic,capture)
                        val group=batch
                        if(group!=null) {
                            control?.offer(it.copyOf())
                            group.offer(it)
                        } else {
                            send(it)
                            control?.offer(it)
                        }
                    }
                    if(batched)onFrame178()
                    if (shield && !commit && SystemClock.elapsedRealtime() >= privateUntil) {
                        // Never resume the same recorder after a private clip.
                        // A stalled worker can still have old PCM in the driver.
                        post { start(onReady,onPartial,onSpeech,onFinal,onError) }
                        return@readMila true
                    }
                    var partial: String? = null
                    while (true) {
                        val msg = JSONObject(events.poll() ?: break)
                        check(msg.getString("type") == "partial")
                        partial = transcript(msg)
                    }
                    if (!shield) {
                        dialog.frame(rms,clip,isolated,partial,false,{ "" })
                        if (clip != null) control?.drain(dialog)
                    }
                    if (shield || onStop == null && (commit || clip == null || partial != null)) {
                        control?.close()
                        control = null
                    }
                    if (commit) {
                        control?.completeNavigation()
                        batch?.flush()
                        check(canSend())
                        pace?.checkFresh()
                        check(Handoff91.audio.send(session91) {
                            (pace==null || epoch==privateEpoch && SystemClock.elapsedRealtime()>=privateUntil) &&
                            !failed && !closed && ownerMic?.revoked!=true && !capture.cancelled && profile.identity90.current && socket.send("commit")
                        })
                        idleSince178=SystemClock.elapsedRealtime()
                        val until=SystemClock.elapsedRealtime()+6000
                        var text: String
                        while(true) {
                            val msg = JSONObject(events.poll((until-SystemClock.elapsedRealtime()).coerceAtLeast(1),TimeUnit.MILLISECONDS)
                                ?: error("asr timeout"))
                            val type = msg.getString("type")
                            if (type=="final") { text=transcript(msg).trim(); break }
                            check(type=="partial" && permitted() && SystemClock.elapsedRealtime()<until)
                            transcript(msg)
                        }
                        if (shield || epoch != privateEpoch || SystemClock.elapsedRealtime() < privateUntil) {
                            // Drop queued AudioRecord buffers that could include a protected system reading.
                            post { start(onReady,onPartial,onSpeech,onFinal,onError) }
                            return@readMila true
                        }
                        answer = dialog.cloudFinal(text)
                        if (answer==null) {
                            gate=newGate()
                            dialog=newDialog()
                        }
                    }
                    answer != null
                }
                answer?.let { text ->
                    post {
                        if (epoch == privateEpoch) onFinal(text)
                        else start(onReady,onPartial,onSpeech,onFinal,onError)
                    }
                    if (claim == null && !warming && !closed && !milaStop(text)) {
                        warming = true
                        mic.prepareModel()
                    }
                }
            } catch (fault: Exception) {
                if (BuildConfig.BUILD_TYPE=="mobileQa" && preflight171 && !capture.cancelled) {
                    // Record only app-owned source positions, never the message or bytes.
                    val lines=fault.stackTrace.filter { it.className.startsWith("pl.accessos.") }
                        .take(3).joinToString("_"){ it.lineNumber.toString() }
                    android.util.Log.i("MilaAndroid","qaCapture178=$lines")
                }
                post(onError)
            }
            finally { batch?.close(); control?.close() }
        }
    }

    private companion object {
        val http = OkHttpClient.Builder().connectTimeout(6,TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
            .pingInterval(10,TimeUnit.SECONDS).build()
    }
}
