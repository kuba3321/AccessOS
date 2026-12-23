package pl.accessos

import android.annotation.SuppressLint
import android.content.Context
import android.media.*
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
import java.util.concurrent.atomic.AtomicLong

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
    private val main = Handler(Looper.getMainLooper())
    private val generation = AtomicLong()
    private val model by lazy {
        LibVosk.setLogLevel(LogLevel.WARNINGS)
        Model(context.unpack("listen").path)
    }

    override fun cancel() { generation.incrementAndGet() }

    override fun listen(ready: () -> Unit, result: (Heard) -> Unit) {
        val id = generation.incrementAndGet()
        val limit = Runnable {
            if (generation.compareAndSet(id, id + 1)) result(Heard.Unavailable)
        }
        main.postDelayed(limit, 16_000)
        worker.execute {
            if (generation.get() != id) return@execute
            val heard = runCatching {
                Recognizer(model, RATE.toFloat()).use { recognizer ->
                    capture(id, recognizer, ready)
                }
            }.getOrElse { Heard.Unavailable }
            main.post {
                main.removeCallbacks(limit)
                if (generation.get() == id) result(heard)
            }
        }
    }

    @SuppressLint("MissingPermission") // Requested by MainActivity and checked again by AudioRecord.
    private fun capture(id: Long, recognizer: Recognizer, ready: () -> Unit): Heard {
        if (generation.get() != id) return Heard.Unavailable
        val mono = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val buffer = maxOf(AudioRecord.getMinBufferSize(RATE, mono, encoding), RATE)
        val audio = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, mono, encoding, buffer)
        try {
            audio.startRecording()
            check(audio.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            val chunk = ShortArray(640)
            val deadline = SystemClock.elapsedRealtime() + 8_000
            var started = false
            var loudFrames = 0
            while (generation.get() == id && SystemClock.elapsedRealtime() < deadline) {
                val count = audio.read(chunk, 0, chunk.size)
                if (count < 1) return Heard.Unavailable
                if (!started) {
                    started = true
                    main.post { if (generation.get() == id) ready() }
                }
                var energy = 0L
                for (i in 0 until count) energy += chunk[i].toLong() * chunk[i]
                if (energy > count * 180L * 180) loudFrames++
                if (recognizer.acceptWaveForm(chunk, count)) {
                    val text = JSONObject(recognizer.result).optString("text").trim()
                    if (text.isNotEmpty()) return Heard.Words(text)
                }
            }
            val text = JSONObject(recognizer.finalResult).optString("text").trim()
            return when {
                text.isNotEmpty() -> Heard.Words(text)
                loudFrames >= 6 -> Heard.Unclear
                else -> Heard.Silence
            }
        } finally {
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
    private var track: AudioTrack? = null
    @Volatile private var generation = 0L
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
        generation++
        main.removeCallbacksAndMessages(null)
        track?.let {
            runCatching { it.pause() }
            it.release()
        }
        track = null
    }

    override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
        stop()
        val id = generation
        fun finish(ok: Boolean) {
            if (generation != id) return
            stop()
            done(ok)
        }
        main.postDelayed({ finish(false) }, 20_000)
        worker.execute {
            if (id != generation) return@execute
            val output = runCatching {
                val audio = engine.generate(text, speed = speed)
                check(audio.samples.isNotEmpty() && audio.samples.any { it > 0.001f })
                val pcm = ShortArray(audio.samples.size) {
                    (audio.samples[it].coerceIn(-1f, 1f) * 32767).toInt().toShort()
                }
                pcm to audio.sampleRate
            }
            main.post {
                if (generation != id) return@post
                runCatching {
                    val (data, rate) = output.getOrThrow()
                    val player = AudioTrack.Builder().setAudioAttributes(speechAttributes)
                        .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.size * 2).build()
                    track = player
                    check(player.write(data, 0, data.size) == data.size)
                    player.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                        override fun onMarkerReached(track: AudioTrack) = finish(true)
                        override fun onPeriodicNotification(track: AudioTrack) = Unit
                    }, main)
                    check(player.setNotificationMarkerPosition(data.size - 1) == AudioTrack.SUCCESS)
                    player.play()
                    started()
                }.onFailure { finish(false) }
            }
        }
    }
}

class AccessApp : android.app.Application() {
    val microphone by lazy { PolishMic(this) }
    val voice by lazy { PolishVoice(this) }
}
