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

/** Gate silence locally, keep a short pre-roll so quiet initial consonants survive. */
internal class CloudGate(private val beforeSend: () -> Boolean = { true }) {
    private val pre = ArrayDeque<ByteArray>()
    private var voiced = 0
    private var quiet = 0
    private var noise = 45.0
    var sending = false
        private set
    fun frame(rms: Double, privateAudio: Boolean, pcm: ByteArray, send: (ByteArray)->Unit): Boolean {
        if (privateAudio) {
            pre.clear()
            voiced = 0
            quiet = 0
            return sending
        }
        val high = rms > maxOf(150.0,noise*2.8)
        if (!high) noise += (rms.coerceAtMost(240.0)-noise)*0.06
        if (!sending) {
            if (pre.size == 6) pre.removeFirst()
            pre.addLast(pcm)
            voiced = if (high) voiced+1 else 0
            if (voiced < 3) return false
            // Atomically claim this utterance before transmitting even the pre-roll.
            if (!beforeSend()) {
                pre.clear()
                voiced = 0
                return false
            }
            sending = true
            while(pre.isNotEmpty()) send(pre.removeFirst())
        } else {
            send(pcm)
            if (high) { voiced++; quiet=0 } else quiet++
        }
        // 40 ms frames. Keep room for a correction after a longer question.
        return quiet >= when {
            // A long utterance may continue after a sentence break. Preserve a
            // restriction in the next clause even with 1–3 frames of jitter.
            voiced >= 60 -> 24
            voiced >= 24 -> 21
            voiced >= 16 -> 14
            else -> 10
        }
    }
}

/** One consented foreground session and one socket. A commit must finish before the next utterance. */
internal class MilaCloudEar(context: Context, private val profile: MilaProfile) : MilaEar {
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
    @Volatile private var closed = false
    private var connected = false
    private var warming = false
    private val socket = http.newWebSocket(Request.Builder()
        .url(profile.origin + "/v3/listen")
        .header("Authorization","Bearer " + profile.bearer).build(), object: WebSocketListener() {
        override fun onMessage(webSocket: WebSocket, text: String) {
            if (!closed && (text.length > 4096 || !events.offer(text))) failStream()
        }
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = failStream()
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000,null)
            failStream()
        }
    })
    private fun failStream() { failed = true; events.offer("{}") }

    override fun speaking(text: String?) { output = text }
    fun shield(playing: Boolean) {
        privateUntil = if (playing) Long.MAX_VALUE else SystemClock.elapsedRealtime()+600
        privateEpoch++
    }
    override fun stop() {
        if (closed) return
        closed = true
        active?.cancel()
        active = null
        socket.cancel()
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
        active?.cancel()
        active = null
    }

    // The local prompt monitor may take the microphone only after readMila has
    // released the previous AudioRecord. Never wait for the worker on the UI.
    fun afterNavigationMuted(action: () -> Unit) {
        if (closed) return
        worker.execute { ui.post { if (!closed && active == null) action() } }
    }

    fun navigate(onReady: () -> Unit, claim: () -> Boolean,
        onFinal: (String) -> Unit, onError: () -> Unit, onStop: () -> Unit) =
        listen(onReady, {}, {}, onFinal, onError, claim, onStop)

    private fun listen(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
        onFinal: (String) -> Unit, onError: () -> Unit, claim: (() -> Boolean)?, onStop: (() -> Unit)? = null) {
        if (closed) return
        active?.cancel()
        val capture = Capture(stopper)
        active = capture
        fun post(action: () -> Unit) {
            ui.post { if (!closed && active === capture && !capture.cancelled) action() }
        }
        worker.execute {
            var control: Voice48Control? = null
            try {
                check(!failed && !closed)
                if (!connected) {
                    check(JSONObject(events.poll(10,TimeUnit.SECONDS) ?: error("timeout")).getString("type") == "ready")
                    connected = true
                }
                var answer: String? = null
                val input = DuplexRecorder()
                fun newGate() = if (claim == null) CloudGate() else CloudGate(claim)
                var gate = newGate()
                val epoch = privateEpoch
                fun forward(action: () -> Unit) = post { if (epoch == privateEpoch) action() }
                fun newDialog() = MilaDialog({ forward { onPartial(it) } }, { forward(onSpeech) }).apply { cloudMode=true }
                var dialog = newDialog()
                fun send(bytes: ByteArray) {
                    check(!closed && !failed && !capture.cancelled && socket.queueSize()<64000 && socket.send(bytes.toByteString()))
                    control?.offer(bytes)
                }
                readMila(capture,input,{ post(onReady) }) { samples ->
                    check(!failed && !closed)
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
                        send(it)
                    }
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
                        partial = msg.getString("text")
                    }
                    if (!shield) {
                        dialog.frame(rms,clip,input.isolated,partial,false,{ "" })
                        if (clip != null) control?.drain(dialog)
                    }
                    if (shield || onStop == null && (commit || clip == null || partial != null)) {
                        control?.close()
                        control = null
                    }
                    if (commit) {
                        control?.completeNavigation()
                        check(!closed && socket.send("commit"))
                        val until=SystemClock.elapsedRealtime()+6000
                        var text: String
                        while(true) {
                            val msg = JSONObject(events.poll((until-SystemClock.elapsedRealtime()).coerceAtLeast(1),TimeUnit.MILLISECONDS)
                                ?: error("asr timeout"))
                            val type = msg.getString("type")
                            if (type=="final") { text=msg.getString("text").trim(); break }
                            check(type=="partial" && !closed && SystemClock.elapsedRealtime()<until)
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
            } catch (_: Exception) { post(onError) }
            finally { control?.close() }
        }
    }

    private companion object {
        val http = OkHttpClient.Builder().connectTimeout(6,TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
            .pingInterval(10,TimeUnit.SECONDS).build()
    }
}