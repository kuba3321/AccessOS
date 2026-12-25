package pl.accessos

import android.Manifest
import android.annotation.TargetApi
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.VibratorManager
import java.util.UUID

/** Main-thread owner. The audio worker can only claim the current input and post a freeze. */
@TargetApi(34)
internal class Voice61(
    private val profile: MilaProfile,
    private val valid: () -> Boolean,
    private val freeze: () -> Unit,
    private val permittedWindow: () -> Boolean,
    private val heard: (Voice61Turn) -> Unit,
    private val stop: () -> Unit,
    private val failure: (String) -> Unit = { stop() }
) {
    internal val token = UUID.randomUUID().toString()
    private val main = Handler(Looper.getMainLooper())
    private val limits = Voice61Limits(SystemClock::elapsedRealtime)
    private val gate = Voice61Gate()
    private val tail = Voice62Tail(SystemClock::elapsedRealtime)
    private var cue: Barge62? = null
    val blocked get() = gate.blocked || cue?.checking == true
    private var host: MilaFrontActivity? = null
    private var service: Mic61Service? = null
    private var ear: MilaCloudEar? = null
    private var ready: (() -> Unit)? = null
    private var current: Voice61Gate.Input? = null
    private var closed = false
    private var timeout: Runnable? = null

    private fun permitted(context: Context, visible: Boolean) = runCatching {
        Voice61Limits.mayOpen(visible, !closed && limits.live() && valid(),
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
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
            Mic61Service.request(host, this)
        } catch (_: RuntimeException) {
            unavailable()
        }
    }

    internal fun promoted(owner: Mic61Service) {
        service = owner
        if (!active()) return
        // Never start a second recorder on top of the original conversation or a local cue.
        deadline(12_000)
        main.postDelayed({
            if (!active()) return@postDelayed
            try {
                ear = MilaCloudEar(owner, profile)
                listen()
            } catch (_: RuntimeException) {
                unavailable()
            }
        }, 600)
        watch()
    }

    private fun watch() {
        if (active()) main.postDelayed(::watch, 250)
    }

    /** Invalidate the old input before playing speech or replacing an announced action. */
    fun mute(): Boolean {
        if (cue != null || !gate.mute()) return false
        current = null
        ear?.muteNavigation()
        deadline(25_000)
        return true
    }

    /** After mute(), only a fresh local recorder may hear this prompt. */
    fun announce(voice: PolishVoice, text: String, interrupted: () -> Unit, done: (Boolean) -> Unit) =
        announce(voice, text, interrupted, done, { false }, {})

    fun announce(voice: PolishVoice, text: String, interrupted: () -> Unit, done: (Boolean) -> Unit,
        allowOverlap: () -> Boolean, overlap: (Voice61Turn) -> Unit) {
        if (!active()) return
        if (current != null || cue != null || gate.blocked) return halt()
        val mic = ear ?: return unavailable()
        val owner = service ?: return unavailable()
        lateinit var prompt: Barge62
        val expiry = Runnable { prompt.timeout() }
        fun retire() {
            main.removeCallbacks(expiry)
            cue = null
            tail.played()
        }
        val proposal = Voice63(text, gate, allowOverlap) { turn ->
            if (cue === prompt && active()) {
                retire()
                deadline(20_000)
                overlap(turn)
            }
        }
        prompt = Barge62(MilaListen(owner, proposal.evidence), cut = {
            voice.interruptClip()
            tail.played()
            freeze()
            // Bound local recognition even if noise prevents a Vosk endpoint.
            main.postDelayed(expiry, if (proposal.evidence != null) 4_800L else 1_600L)
        }, interrupted = { stop ->
            retire()
            if (stop) halt() else if (active()) interrupted()
        }, done = { ok ->
            retire()
            done(ok)
        }, overlap = proposal)
        cue = prompt
        mic.afterNavigationMuted {
            if (cue === prompt && active()) prompt.watch(text)
        }
        voice.say(text, 1f, {}, prompt::finish)
    }

    /** A non-null pending ID belongs only to a prompt that finished playing successfully. */
    fun listen(pending: String? = null, paused: Boolean = false) {
        if (!active()) return
        if (cue != null) return halt()
        val input = gate.arm(pending, paused) ?: return
        current = input
        val mic = ear ?: return unavailable()
        mic.muteNavigation()
        deadline(12_000)
        // Do not process the speaker tail or samples queued in a previous recorder.
        val owner = service ?: return unavailable()
        fun startCapture() {
            if (current !== input || !active()) return
            main.postDelayed({
                if (current !== input || !active()) return@postDelayed
                try {
                    mic.navigate(
                        onReady = { recording(input) },
                        claim = { claimAudio(input) },
                        onFinal = { text -> transcript(input, text) },
                        onError = { if (current === input) unavailable() },
                        onStop = { if (current === input && gate.blocked && active()) halt() }
                    )
                } catch (_: RuntimeException) {
                    unavailable()
                }
            }, tail.remaining())
        }
        // Initial cloud capture must not wait for the local decoder to preload.
        if (host != null) startCapture()
        else (owner.application as AccessApp).liveMic.afterDecoder(main, ::startCapture)
    }

    // The recorder claims STOP synchronously. Only the worker waits for the UI's
    // fresh, local window check before the first byte (including pre-roll).
    private fun claimAudio(input: Voice61Gate.Input): Boolean {
        if (!gate.detect(input)) return false
        val checked=java.util.concurrent.CountDownLatch(1)
        val accepted=java.util.concurrent.atomic.AtomicBoolean(false)
        if (!main.post {
            try {
                if (current === input && active()) {
                    freeze()
                    if (runCatching(permittedWindow).getOrDefault(false) && current === input && active()) {
                        deadline(24_000)
                        accepted.set(true)
                    } else if(!closed) halt()
                }
            } finally { checked.countDown() }
        }) return false
        if (!checked.await(650,java.util.concurrent.TimeUnit.MILLISECONDS)) {
            main.post { if(current===input)halt() }
            return false
        }
        return accepted.get()
    }

    private fun recording(input: Voice61Gate.Input) {
        if (current !== input || !active()) return
        val launch = ready
        ready = null
        host = null
        deadline(if (input.paused || input.pending != null) 20_000 else 35_000)
        runCatching {
            service?.getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 35, 55, 35), -1))
        }
        launch?.invoke()
    }

    private fun transcript(input: Voice61Gate.Input, value: String) {
        if (current !== input || !active()) return
        val text = value.trim()
        if (text.length > 500 || text.any { it.isISOControl() }) return unavailable()
        val turn = gate.finish(input, text) ?: return unavailable()
        current = null
        if (emergencyVoice61(text)) {
            android.util.Log.i("MilaAndroid","voice=stop")
            return halt()
        }
        deadline(20_000)
        heard(turn)
    }

    fun resolve(turn: Voice61Turn, action: String, accept: (String) -> Unit) {
        if (!active()) return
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
        gate.close()
        cue?.close()
        cue = null
        current = null
        ready = null
        host = null
        main.removeCallbacksAndMessages(null)
        Mic61Service.release(this)
        runCatching { ear?.stop() }
        ear = null
        runCatching { service?.retire(this) }
        service = null
    }
}
