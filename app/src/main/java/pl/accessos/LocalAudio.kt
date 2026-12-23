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
private fun Context.unpack(name: String): File {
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

// One instance for the process. No recordings or transcripts are retained.
class PolishMic(private val context: Context) : Microphone {
    private val worker = Executors.newSingleThreadExecutor()
    // AudioRecord.stop must not wait behind native speech recognition.
    private val stopper = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var current: Capture? = null
    private val model by lazy {
        LibVosk.setLogLevel(LogLevel.WARNINGS)
        Model(context.unpack("listen").path)
    }

    override fun cancel() {
        current?.cancel()
        current = null
        main.removeCallbacksAndMessages(null)
    }

    override fun listen(ready: () -> Unit, result: (Heard) -> Unit) {
        cancel()
        val request = Capture(stopper)
        current = request
        main.postDelayed({
            if (current === request) {
                cancel()
                result(Heard.Unavailable)
            }
        }, 16_000)
        worker.execute {
            if (request.cancelled) return@execute
            val heard = runCatching {
                Recognizer(model, RATE.toFloat()).use { recognizer ->
                    capture(request, recognizer, ready)
                }
            }.getOrElse { Heard.Unavailable }
            if (request.cancelled) return@execute
            main.post {
                if (current !== request) return@post
                current = null
                main.removeCallbacksAndMessages(null)
                result(heard)
            }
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
        val audio = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, mono, encoding, buffer)
        try {
            check(audio.state == AudioRecord.STATE_INITIALIZED)
            if (!request.start(audio::startRecording, audio::stop)) return Heard.Unavailable
            check(audio.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            val chunk = ShortArray(640)
            val deadline = SystemClock.elapsedRealtime() + 8_000
            var started = false
            var loudFrames = 0
            var count = 0
            while (!request.cancelled && SystemClock.elapsedRealtime() < deadline) {
                val read = audio.read(chunk, count, chunk.size - count, AudioRecord.READ_NON_BLOCKING)
                if (request.cancelled || read < 0) return Heard.Unavailable
                if (read == 0) {
                    Thread.sleep(10)
                    continue
                }
                if (!started) {
                    if (Build.VERSION.SDK_INT >= 29 && audio.activeRecordingConfiguration?.isClientSilenced == true)
                        return Heard.Unavailable
                    started = true
                    main.post { if (current === request) ready() }
                }
                count += read
                if (count < chunk.size) continue
                var energy = 0L
                for (i in 0 until count) energy += chunk[i].toLong() * chunk[i]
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
        } finally {
            request.stopRecording()
            audio.release()
        }
    }

    private companion object { const val RATE = 16000 }
}

val speechAttributes: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()

class PolishVoice(private val context: Context) : Voice {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var current: ClipPlayback? = null
    private var track: AudioTrack? = null
    private var routeListener: AudioRouting.OnRoutingChangedListener? = null
    private val audioManager by lazy { context.getSystemService(AudioManager::class.java) }
    private var deviceListener: AudioDeviceCallback? = null
    private var turnRoute = TurnRoute()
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

    override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
        stopClip()
        val request = ClipPlayback(started, { success ->
            stopClip()
            done(success)
        }, turnRoute)
        current = request
        main.postDelayed({ request.finish(false) }, 20_000)
        worker.execute {
            if (!request.active) return@execute
            val output = runCatching {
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
                runCatching { play(request, output.getOrThrow()) }.onFailure { request.finish(false) }
            }
        }
    }

    private data class Clip(val pcm: ShortArray, val rate: Int, val first: Int)

    private fun play(request: ClipPlayback, clip: Clip) {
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
    override val microphone by lazy { PolishMic(this) }
    override val voice by lazy { PolishVoice(this) }
}
