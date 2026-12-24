package pl.accessos

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

internal interface MilaVoiceOutput : DuplexOutput {
    fun outputs(): Set<Int>
    fun endInput()
}

// One producer off the UI thread, one AudioTrack owner. No microphone or persistent queue.
// The UI owns STOP. All callbacks recheck it even after posting to the main looper.
internal class MilaVoiceStream(
    private val open: () -> MilaVoiceOutput,
    private val post: (() -> Unit) -> Unit,
    private val started: () -> Unit,
    private val done: (Boolean) -> Unit,
    private val route: TurnRoute = TurnRoute()
) {
    constructor(context: Context, started: () -> Unit, done: (Boolean) -> Unit, route: TurnRoute = TurnRoute()) : this(
        outputFactory(context), mainDispatcher(), started, done, route
    )

    private val queue = ArrayBlockingQueue<ByteArray>(12)
    private val end = ByteArray(0)
    @Volatile private var stopped = false
    @Volatile private var retired = false
    private var finished = false
    private var launched = false

    fun write(pcm: ByteArray) {
        if (finished || stopped || retired) return
        var offset = 0
        while (offset < pcm.size && !stopped && !retired) {
            val to = offset + minOf(8192, pcm.size - offset)
            enqueue(pcm.copyOfRange(offset, to))
            offset = to
        }
    }

    fun finish() {
        if (finished || stopped || retired) return
        finished = true
        enqueue(end)
    }

    private fun enqueue(item: ByteArray) {
        if (!launched) {
            launched = true
            thread(name = "Mila-play", isDaemon = true) {
                val ok = runCatching { render() }.getOrDefault(false)
                retired = true
                queue.clear()
                if (!stopped) post { if (!stopped) done(ok) }
            }
        }
        while (!stopped && !retired && !queue.offer(item, 10, TimeUnit.MILLISECONDS)) Unit
    }

    fun stop() {
        stopped = true
        queue.clear()
    }

    // AudioTrack can report an empty route until playback actually starts.
    // Prime it only with zeroes, and include those frames in both presentation markers.
    private fun establish(output: MilaVoiceOutput): Long {
        val deadline = System.nanoTime() + 1_000_000_000L
        val silence = ShortArray(OUTPUT_RATE / 200)
        var frames = 0L
        while (!stopped) {
            val outputs = output.outputs()
            if (outputs.isNotEmpty()) {
                check(!route.changed(outputs))
                return frames
            }
            check(System.nanoTime() < deadline)
            if (frames < OUTPUT_RATE / 4) {
                val n = output.write(silence, 0, silence.size)
                check(n in 0..silence.size)
                frames += n
            }
            Thread.sleep(4)
        }
        return frames
    }

    private fun render(): Boolean {
        if (stopped) return false
        open().use { output ->
            if (stopped) return false
            output.start()
            var frames = establish(output)
            var head = 0L
            var first = Long.MAX_VALUE
            var began = false
            var pending: Byte? = null
            var progressed = System.nanoTime()

            fun observe() {
                check(!route.changed(output.outputs()))
                val position = output.playedFrames()
                check(position >= head)
                if (position != head) progressed = System.nanoTime()
                head = position
                if (!began && head > first && !stopped) {
                    began = true
                    post { if (!stopped) started() }
                }
                check(System.nanoTime() - progressed < if (head < frames) 3_000_000_000L else 30_000_000_000L)
            }

            while (!stopped) {
                val chunk = queue.poll(5, TimeUnit.MILLISECONDS)
                if (stopped) return false
                if (chunk == null) {
                    observe()
                    continue
                }
                if (chunk === end) {
                    if (pending != null || first == Long.MAX_VALUE) return false
                    output.endInput()
                    while (!stopped && head < frames) {
                        observe()
                        if (head < frames) Thread.sleep(4)
                    }
                    return !stopped && began
                }
                val bytes = pending?.let { byteArrayOf(it) + chunk } ?: chunk
                pending = if (bytes.size % 2 == 0) null else bytes.last()
                val pcm = ShortArray(bytes.size / 2)
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm)
                if (first == Long.MAX_VALUE) {
                    val index = pcm.indexOfFirst { it.toInt() !in -60..60 }
                    if (index >= 0) first = frames + index
                }
                var offset = 0
                while (!stopped && offset < pcm.size) {
                    val count = minOf(OUTPUT_RATE / 50, pcm.size - offset)
                    check(!route.changed(output.outputs()))
                    if (stopped) return false
                    val n = output.write(pcm, offset, count)
                    check(n in 0..count)
                    if (n > 0) {
                        if (head >= frames) progressed = System.nanoTime()
                        frames += n
                        offset += n
                    }
                    observe()
                    if (n == 0) Thread.sleep(4)
                }
            }
            return false
        }
    }
}

private fun mainDispatcher(): (() -> Unit) -> Unit {
    val handler = Handler(Looper.getMainLooper())
    return { callback -> handler.post(callback) }
}

private fun outputFactory(context: Context): () -> MilaVoiceOutput {
    val manager = context.getSystemService(AudioManager::class.java)
    fun outputs() = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.id }.toSet()
    val initial = outputs()
    return {
        check(outputs() == initial)
        MilaVoiceTrack()
    }
}

private class MilaVoiceTrack : MilaVoiceOutput {
    private val mono = AudioFormat.CHANNEL_OUT_MONO
    private val format = AudioFormat.ENCODING_PCM_16BIT
    private val minimum = AudioTrack.getMinBufferSize(OUTPUT_RATE, mono, format).also { check(it > 0) }
    private val player = AudioTrack.Builder().setAudioAttributes(speechAttributes)
        .setAudioFormat(AudioFormat.Builder().setSampleRate(OUTPUT_RATE).setChannelMask(mono)
            .setEncoding(format).build()).setTransferMode(AudioTrack.MODE_STREAM)
        .setBufferSizeInBytes(maxOf(minimum, OUTPUT_RATE * 2 / 10)).build()
    private var padding = 0
    private val tail = ShortArray(OUTPUT_RATE / 50)

    override fun start() {
        check(player.state == AudioTrack.STATE_INITIALIZED)
        if (Build.VERSION.SDK_INT >= 31) player.setStartThresholdInFrames(1)
        player.play()
    }

    override fun write(samples: ShortArray, offset: Int, count: Int) =
        player.write(samples, offset, count, AudioTrack.WRITE_NON_BLOCKING)

    override fun endInput() {
        // On older devices short clips may not reach the start threshold.
        if (Build.VERSION.SDK_INT < 31) padding = player.bufferSizeInFrames
    }

    override fun outputs(): Set<Int> =
        if (Build.VERSION.SDK_INT >= 36) player.routedDevices.map { it.id }.toSet()
        else setOfNotNull(player.routedDevice?.id)

    override fun playedFrames(): Long {
        val head = player.playbackHeadPosition.toLong() and 0xffff_ffffL
        if (padding > 0) {
            val n = write(tail, 0, minOf(padding, tail.size))
            check(n >= 0)
            padding -= n
        }
        return head
    }

    override fun close() {
        runCatching { player.pause() }
        runCatching { player.flush() }
        player.release()
    }
}
