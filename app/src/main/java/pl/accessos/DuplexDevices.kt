package pl.accessos

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.SystemClock

private const val PCM = AudioFormat.ENCODING_PCM_16BIT

// AudioRecord takes bytes. Only the OCR-gated worker can pause reads for
// five seconds at speech onset. Keep one second of margin in its native ring.
internal fun recorderBytes171(minimum: Int, waitForOcr171: Boolean) =
    maxOf(minimum, if (waitForOcr171) INPUT_RATE * 2 * 6 else INPUT_RATE)

internal class DuplexRecorder(waitForOcr171: Boolean) : MilaInput {
    constructor() : this(false)
    private val recorder = create(waitForOcr171)
    private var echo: AudioEffect? = null
    private var noise: AudioEffect? = null
    override val isolated: Boolean
        get() = runCatching { echo?.enabled == true }.getOrDefault(false)

    @SuppressLint("MissingPermission") // The activity requests RECORD_AUDIO before starting the session.
    private fun create(waitForOcr171: Boolean): AudioRecord {
        val mono = AudioFormat.CHANNEL_IN_MONO
        val minimum = AudioRecord.getMinBufferSize(INPUT_RATE, mono, PCM)
        check(minimum > 0)
        val source = if (AcousticEchoCanceler.isAvailable()) MediaRecorder.AudioSource.VOICE_COMMUNICATION
            else MediaRecorder.AudioSource.VOICE_RECOGNITION
        return AudioRecord(source, INPUT_RATE, mono, PCM, recorderBytes171(minimum, waitForOcr171))
    }

    override fun start() {
        check(recorder.state == AudioRecord.STATE_INITIALIZED)
        val session = recorder.audioSessionId
        echo = enable { if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(session) else null }
        noise = enable { if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(session) else null }
        recorder.startRecording()
        check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
    }

    private fun enable(create: () -> AudioEffect?): AudioEffect? {
        val effect = runCatching(create).getOrNull() ?: return null
        // Some devices already apply these effects for VOICE_COMMUNICATION.
        if (runCatching { effect.enabled || effect.setEnabled(true) == AudioEffect.SUCCESS }.getOrDefault(false))
            return effect
        runCatching { effect.release() }
        return null
    }

    override fun read(samples: ShortArray, offset: Int): Int {
        val count = recorder.read(samples, offset, samples.size - offset, AudioRecord.READ_NON_BLOCKING)
        if (Build.VERSION.SDK_INT >= 29 && count + offset == samples.size) {
            check(recorder.activeRecordingConfiguration?.isClientSilenced != true)
        }
        return count
    }

    override fun halt() {
        runCatching { recorder.stop() }
    }

    override fun close() {
        halt()
        runCatching { echo?.release() }
        runCatching { noise?.release() }
        recorder.release()
    }
}

internal class DuplexPlayer(private val route: TurnRoute) : DuplexOutput {
    private val player = create()
    private var checkedAt = 0L
    private var routeSeen = false
    private var paddingLeft = 0
    private val silence = ShortArray(OUTPUT_RATE / 50)

    private fun create(): AudioTrack {
        val mono = AudioFormat.CHANNEL_OUT_MONO
        val minimum = AudioTrack.getMinBufferSize(OUTPUT_RATE, mono, PCM)
        check(minimum > 0)
        return AudioTrack.Builder().setAudioAttributes(speechAttributes)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(OUTPUT_RATE)
                .setChannelMask(mono).setEncoding(PCM).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minimum, OUTPUT_RATE * 2 / 10)).build()
    }

    override fun start() {
        check(player.state == AudioTrack.STATE_INITIALIZED)
        // A very short final clip must reach the streaming start threshold too.
        paddingLeft = if (Build.VERSION.SDK_INT >= 31) player.setStartThresholdInFrames(1) - 1
            else player.bufferSizeInFrames
        player.play()
    }

    override fun write(samples: ShortArray, offset: Int, count: Int): Int {
        val now = SystemClock.elapsedRealtime()
        if (now - checkedAt >= 20) {
            checkRoute()
            checkedAt = now
        }
        return player.write(samples, offset, count, AudioTrack.WRITE_NON_BLOCKING)
    }

    private fun checkRoute() {
        val routes = if (Build.VERSION.SDK_INT >= 36) player.routedDevices.map { it.id }.toSet()
            else setOfNotNull(player.routedDevice?.id)
        if (routes.isEmpty() && !routeSeen) return
        routeSeen = true
        check(!route.changed(routes))
    }

    override fun playedFrames(): Long {
        checkRoute()
        val position = player.playbackHeadPosition.toLong() and 0xffff_ffffL
        if (position > 0 && route.established) check(routeSeen)
        if (paddingLeft > 0) {
            val n = player.write(silence, 0, minOf(paddingLeft, silence.size), AudioTrack.WRITE_NON_BLOCKING)
            check(n >= 0)
            paddingLeft -= n // Tail silence is never counted towards the requested audio.
        }
        return position
    }

    override fun close() {
        // stop() alone on MODE_STREAM would continue playing the old response.
        runCatching { player.pause() }
        runCatching { player.flush() }
        player.release()
    }
}
