package pl.accessos

import android.annotation.SuppressLint
import android.content.Context
import android.media.*
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.*
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.concurrent.Executors

// Both native libraries need ordinary file paths. Publish only complete copies.
@Synchronized private fun Context.unpack(name: String): File {
    val version = if (name == "voice") 2 else 1
    val dest = File(noBackupFilesDir, "$name-$version")
    if (dest.isDirectory) return dest
    val tmp = File(noBackupFilesDir, "$name.tmp")
    fun copy(asset: String, file: File) {
        val children = assets.list(asset).orEmpty()
        if (children.isEmpty()) {
            assets.open(asset).use { source -> file.outputStream().use { source.copyTo(it) } }
        } else {
            file.mkdirs()
            children.forEach { copy("$asset/$it", File(file, it)) }
        }
    }
    copy(name, tmp)
    check(tmp.renameTo(dest))
    return dest
}

// One instance per owner, shared by successive turns. No recordings are retained.
class PolishMic(private val context: Context) : Microphone {
    // Sample power only. No PCM or history leaves the capture worker.
    @Volatile internal var onLevel: ((Float) -> Unit)? = null
    private val worker = Executors.newSingleThreadExecutor()
    // AudioRecord.stop must not wait behind native speech recognition.
    private val stopper = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    internal val calls = MilaCallbacks(stopper, { main.post(it) }, { main.removeCallbacksAndMessages(null) })
    private val model by lazy {
        LibVosk.setLogLevel(LogLevel.WARNINGS)
        Model(context.unpack("listen").path)
    }

    // Load only the offline decoder. No AudioRecord or listening permission needed.
    internal fun prepareModel() { worker.execute { runCatching { model } } }

    // A barrier on the decoder queue ensures the local AudioRecord has been released.
    internal fun afterDecoder(consumer: Handler, action: () -> Unit) { worker.execute { consumer.post(action) } }

    override fun cancel() = calls.cancel()

    override fun listen(ready: () -> Unit, result: (Heard) -> Unit) = listenInput(null, ready, result)

    internal fun decode(request: Capture, onError: () -> Unit, work: (Recognizer) -> Unit) {
        worker.execute {
            if (request.cancelled) return@execute
            runCatching {
                Recognizer(model, RATE.toFloat()).use {
                    if (!request.cancelled) work(it)
                }
            }.onFailure { calls.dispatch(request, true, onError) }
        }
    }

    internal fun listenInput(pcm: ShortArray?, ready: () -> Unit, result: (Heard) -> Unit) =
        listenInput(pcm, null, ready, result)

    internal fun listenLocal(ticket: Handoff91.Ticket, ready: () -> Unit, result: (Heard) -> Unit) =
        listenInput(null, ticket, ready, result)

    internal fun listenLocalQa(ticket: Handoff91.Ticket, samples: ShortArray, ready: () -> Unit, result: (Heard) -> Unit) {
        check(BuildConfig.BUILD_TYPE == "debug" && Build.HARDWARE in setOf("ranchu", "goldfish") &&
            context.checkSelfPermission(android.Manifest.permission.INTERNET) == android.content.pm.PackageManager.PERMISSION_DENIED)
        listenInput(samples, ticket, ready, result)
    }

    private fun listenInput(pcm: ShortArray?, local: Handoff91.Ticket?, ready: () -> Unit, result: (Heard) -> Unit) {
        if (if (local == null) Handoff91.blocked else !Handoff91.ready(local)) return result(Heard.Unavailable)
        val request = calls.begin(local)
        main.postDelayed({
            if (calls.current(request)) {
                cancel()
                result(Heard.Unavailable)
            }
        }, 16_000)
        decode(request, { result(Heard.Unavailable) }) { recognizer ->
            var cursor = 0
            val heard = if (pcm == null) capture(request, recognizer, ready)
            else recognize(request, recognizer, ready) { data, offset ->
                val read = minOf(data.size - offset, pcm.size - cursor)
                if (read == 0) return@recognize null
                Thread.sleep(read * 1000L / RATE)
                pcm.copyInto(data, offset, cursor, cursor + read)
                cursor += read
                read
            }
            calls.dispatch(request, true) { result(heard) }
        }
    }

    @SuppressLint("MissingPermission") // Requested by MainActivity and checked again by AudioRecord.
    private fun capture(request: Capture, recognizer: Recognizer, ready: () -> Unit): Heard {
        if (request.cancelled) return Heard.Unavailable
        val mono = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minimum = AudioRecord.getMinBufferSize(RATE, mono, encoding)
        if (minimum <= 0) return Heard.Unavailable
        val buffer = maxOf(minimum, RATE)
        request.useRecorder({
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, mono, encoding, buffer)
        }, AudioRecord::release) { audio ->
            check(audio.state == AudioRecord.STATE_INITIALIZED)
            if (!request.start(audio::startRecording, audio::stop)) return Heard.Unavailable
            check(audio.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            var first = true
            return recognize(request, recognizer, ready) { data, offset ->
                val read = audio.read(data, offset, data.size - offset, AudioRecord.READ_NON_BLOCKING)
                if (read > 0 && first) {
                    if (Build.VERSION.SDK_INT >= 29 && audio.activeRecordingConfiguration?.isClientSilenced == true)
                        return@recognize -1
                    first = false
                }
                read
            }
        }
        return Heard.Unavailable
    }

    private fun recognize(request: Capture, recognizer: Recognizer, ready: () -> Unit,
        readSamples: (ShortArray, Int) -> Int?): Heard {
            val chunk = ShortArray(640)
            val deadline = SystemClock.elapsedRealtime() + 8_000
            var started = false
            var loudFrames = 0
            var count = 0
            while (!request.cancelled && SystemClock.elapsedRealtime() < deadline) {
                val read = readSamples(chunk, count) ?: break
                if (request.cancelled || read < 0) return Heard.Unavailable
                if (read == 0) {
                    Thread.sleep(10)
                    continue
                }
                if (!started) {
                    started = true
                    calls.dispatch(request, action = ready)
                }
                count += read
                if (count < chunk.size) continue
                var energy = 0L
                for (i in 0 until count) energy += chunk[i].toLong() * chunk[i]
                onLevel?.invoke((kotlin.math.sqrt(energy.toDouble() / count) / 4800.0).coerceIn(0.0, 1.0).toFloat())
                if (energy > count * 180L * 180) loudFrames++
                if (recognizer.acceptWaveForm(chunk, count)) {
                    val text = JSONObject(recognizer.result).optString("text").trim()
                    if (text.isNotEmpty()) return Heard.Words(text)
                }
                count = 0
            }
            request.stopRecording()
            if (request.cancelled || !started) return Heard.Unavailable
            if (count > 0) recognizer.acceptWaveForm(chunk, count)
            val text = JSONObject(recognizer.finalResult).optString("text").trim()
            return when {
                text.isNotEmpty() -> Heard.Words(text)
                loudFrames >= 6 -> Heard.Unclear
                else -> Heard.Silence
            }
    }

    private companion object { const val RATE = 16000 }
}

val speechAttributes: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()

class PolishVoice(private val context: Context) : Voice {
    // Set only by synthetic mobileQa instrumentation. No input audio or production sink.
    internal var playbackProbe104: ((String,ShortArray,Int)->Unit)? = null
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var current: ClipPlayback? = null
    private var track: AudioTrack? = null
    private var routeListener: AudioRouting.OnRoutingChangedListener? = null
    private val audioManager by lazy { context.getSystemService(AudioManager::class.java) }
    private var deviceListener: AudioDeviceCallback? = null
    private var turnRoute = TurnRoute()
    internal val currentRoute get() = turnRoute
    var onRouteLost: (() -> Unit)? = null
    private val engine by lazy {
        val base = context.unpack("voice")
        val model = File(base, "pl_PL-justyna_wg_glos-medium.onnx")
        check(model.length() > 0)
        check(File(base, "tokens.txt").isFile && File(base, "espeak-ng-data/pl_dict").isFile)
        val vits = OfflineTtsVitsModelConfig(
            model = model.path,
            tokens = "$base/tokens.txt",
            dataDir = "$base/espeak-ng-data"
        )
        OfflineTts(config = OfflineTtsConfig(model = OfflineTtsModelConfig(vits = vits, numThreads = 3)))
    }

    override fun stop() {
        stopClip()
        endTurn()
    }

    // User interrupted a reply. Keep the original route through the next turn.
    internal fun interruptClip() = stopClip()

    // Prepare the five fixed prompts on the same offline worker as the local
    // welcome. Never invoke synthesis from a running task or an audio callback.
    private val waiting = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    private val preparing = java.util.concurrent.atomic.AtomicBoolean()
    internal fun prepareWaiting() {
        if (!preparing.compareAndSet(false, true)) return
        worker.execute {
            try {
                for ((id, text) in waitPhrases) {
                    if (waiting.containsKey(id)) continue
                    val generated = engine.generate(text, speed = 1.12f)
                    waiting[id] = waitPcm(generated.samples, generated.sampleRate)
                }
            } catch (_: Exception) {
                // A missing progress prompt must never stop a working conversation.
                preparing.set(false)
            }
        }
    }

    internal fun prompt(stage: String): ByteArray? = waiting[stage] ?: waiting["check"]

    // Called on return to idle or error. Chained sentences retain the same route.
    fun endTurn() {
        val listener = deviceListener
        deviceListener = null
        turnRoute = TurnRoute()
        if (listener != null) runCatching { audioManager.unregisterAudioDeviceCallback(listener) }
    }

    private fun watchRemovals() {
        if (deviceListener != null) return
        val listener = object : AudioDeviceCallback() {
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
                if (deviceListener === this && removed.any { turnRoute.removed(it.id) }) lostRoute()
            }
        }
        audioManager.registerAudioDeviceCallback(listener, main)
        deviceListener = listener
    }

    private fun lostRoute() {
        stop()
        onRouteLost?.invoke()
    }

    private fun stopClip() {
        current?.cancel()
        current = null
        main.removeCallbacksAndMessages(null)
        track?.let { player ->
            runCatching { player.pause() }
            routeListener?.let { listener -> runCatching { player.removeOnRoutingChangedListener(listener) } }
            runCatching { player.setPlaybackPositionUpdateListener(null) }
            runCatching { player.release() }
        }
        routeListener = null
        track = null
    }

    // Only the fixed public cue can be cached. User speech and readings are never retained.
    private val readyClip by lazy {
        val audio = engine.generate("Słucham.", speed = 1.12f)
        val raw = ShortArray(audio.samples.size) {
            (audio.samples[it].coerceIn(-1f, 1f) * 32767).toInt().toShort()
        }
        val pad = audio.sampleRate / 20
        val last = raw.indexOfLast { it.toInt() !in -60..60 }
        val pcm = raw.copyOfRange((firstSignal(raw)-pad).coerceAtLeast(0),
            (last+pad+1).coerceAtMost(raw.size))
        Clip(pcm,audio.sampleRate,firstSignal(pcm))
    }

    internal fun prepareGreeting() { worker.execute { runCatching { readyClip } } }

    override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) =
        sayChecked(text, speed, started, { true }, done)

    internal fun sayChecked(text: String, speed: Float, started: () -> Unit,
                            permitted: () -> Boolean, done: (Boolean) -> Unit) {
        stopClip()
        val request = ClipPlayback(started, { success ->
            stopClip()
            done(success)
        }, turnRoute)
        current = request
        val synthesisTimeout=Runnable { request.finish(false) }
        main.postDelayed(synthesisTimeout,20_000L)
        worker.execute {
            if (!request.active) return@execute
            val output = runCatching {
                if (text == "Słucham." && speed == 1f) return@runCatching readyClip
                val audio = engine.generate(text, speed = speed)
                if (!request.active) return@execute
                val pcm = ShortArray(audio.samples.size) {
                    (audio.samples[it].coerceIn(-1f, 1f) * 32767).toInt().toShort()
                }
                Clip(pcm, audio.sampleRate, firstSignal(pcm))
            }
            if (!request.active) return@execute
            main.post {
                if (!request.active) return@post
                main.removeCallbacks(synthesisTimeout)
                runCatching {
                    val clip=output.getOrThrow()
                    // Only the AudioTrack end marker represents playback completion.
                    main.postDelayed({ request.finish(false) },localPlaybackDeadline101(clip.pcm.size,clip.rate))
                    play(request, clip, permitted)
                    if (BuildConfig.BUILD_TYPE == "mobileQa")
                        playbackProbe104?.invoke(text,clip.pcm,clip.rate)
                }.onFailure { request.finish(false) }
            }
        }
    }

    private data class Clip(val pcm: ShortArray, val rate: Int, val first: Int)

    private fun play(request: ClipPlayback, clip: Clip, permitted: () -> Boolean) {
        val player = AudioTrack.Builder().setAudioAttributes(speechAttributes)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(clip.rate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(clip.pcm.size * 2).build()
        track = player
        check(player.write(clip.pcm, 0, clip.pcm.size) == clip.pcm.size)

        fun checkRoute() {
            if (!request.active || onRouteLost == null) return
            val outputs = runCatching {
                if (Build.VERSION.SDK_INT >= 36) player.routedDevices.map { it.id }.toSet()
                else setOfNotNull(player.routedDevice?.id)
            }.getOrDefault(emptySet())
            if (request.routeChanged(outputs)) lostRoute()
        }
        fun confirmRoute() {
            checkRoute()
            if (request.active && request.missingRoute) lostRoute()
        }
        if (onRouteLost != null) {
            watchRemovals()
            val listener = AudioRouting.OnRoutingChangedListener { checkRoute() }
            routeListener = listener
            player.addOnRoutingChangedListener(listener, main)
        }
        player.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
            override fun onMarkerReached(track: AudioTrack) {
                request.marker(clip.pcm.size, clip.first, ::confirmRoute)
            }
            override fun onPeriodicNotification(track: AudioTrack) = Unit
        }, main)
        check(player.setNotificationMarkerPosition(clip.pcm.size) == AudioTrack.SUCCESS)
        check(request.active && permitted() && request.active)
        player.play()

        // play() only queues playback. Wait until the head has passed the first
        // signal frame, an estimate of presentation rather than an acoustic measurement.
        fun observeStart() {
            if (!request.active) return
            checkRoute()
            if (!request.active) return
            val head = runCatching { player.playbackHeadPosition }.getOrElse {
                request.finish(false)
                return
            }
            if (head > clip.first && request.missingRoute) return lostRoute()
            request.position(head, clip.first)
            if (request.active && !request.began) main.postDelayed({ observeStart() }, 16)
        }
        observeStart()
    }
}

class AccessApp : android.app.Application(), VoiceEngine {
    override fun onCreate() {
        super.onCreate()
        if(!android.os.Process.isIsolated())Identity90.install(this)
    }
    internal val liveMic by lazy { PolishMic(this) }
    internal val liveVoice by lazy { PolishVoice(this) }
    override val microphone by lazy { PolishMic(this) }
    override val voice by lazy { PolishVoice(this) }
}
