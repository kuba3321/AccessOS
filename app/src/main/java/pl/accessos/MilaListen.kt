package pl.accessos

import android.content.Context
import org.json.JSONObject
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

// Only dispatch crosses threads. Invalidate before invoking user code, which
// may stop or immediately restart recording from inside a callback.
internal class MilaCallbacks(
    private val stopper: Executor, private val ui: Executor, private val clear: () -> Unit
) {
    private var active: Capture? = null

    fun begin(): Capture {
        cancel()
        return Capture(stopper).also { active = it }
    }

    fun cancel(request: Capture? = active) {
        if (active !== request) return
        active = null
        request?.cancel()
        clear()
    }

    fun current(request: Capture) = active === request && !request.cancelled

    fun dispatch(request: Capture, terminal: Boolean = false, action: () -> Unit) {
        if (request.cancelled) return
        ui.execute {
            if (!current(request)) return@execute
            if (terminal) {
                active = null
                clear()
            }
            action()
        }
    }
}

// Main-thread entry points. The existing Live microphone owns the model,
// worker, callback generation and independent hardware STOP for both modes.
internal class MilaListen(context: Context, private val overlap: Voice63.Evidence? = null) : MilaEar {
    private val mic = (context.applicationContext as AccessApp).liveMic
    @Volatile private var output: String? = null
    private var active: Capture? = null

    override fun speaking(text: String?) { output = text }

    override fun stop() {
        active?.let { mic.calls.cancel(it) }
        active = null
        output = null
    }

    override fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
        onFinal: (String) -> Unit, onError: () -> Unit) =
        listen(::DuplexRecorder, onReady, onPartial, onSpeech, onFinal, onError)

    fun startPcm(pcm: ShortArray, onReady: () -> Unit, onPartial: (String) -> Unit,
        onSpeech: () -> Unit, onFinal: (String) -> Unit, onError: () -> Unit) =
        listen({ MilaSample(pcm) }, onReady, onPartial, onSpeech, onFinal, onError)

    private fun listen(open: () -> MilaInput, onReady: () -> Unit, onPartial: (String) -> Unit,
        onSpeech: () -> Unit, onFinal: (String) -> Unit, onError: () -> Unit) {
        val request = mic.calls.begin()
        active = request
        fun post(action: () -> Unit) = mic.calls.dispatch(request, action = action)
        mic.decode(request, onError) { recognizer ->
            val dialog = MilaDialog({ text -> post { onPartial(text) } }, { post(onSpeech) }, overlap)
            var poll = false
            var final: String? = null
            val input = open()
            readMila(request, input, { post(onReady) }) { samples ->
                val playing = output
                val isolated = input.isolated
                val rms = milaRms(samples)
                mic.onLevel?.let { callback -> post { callback((rms / 4800).coerceAtMost(1.0).toFloat()) } }
                val endpoint = recognizer.acceptWaveForm(samples, samples.size)
                poll = !poll
                val words = when {
                    endpoint -> JSONObject(recognizer.result).getString("text").trim()
                    poll -> JSONObject(recognizer.partialResult).optString("partial").trim()
                    else -> null
                }
                final = dialog.frame(rms, playing, isolated, words, endpoint) {
                    JSONObject(recognizer.finalResult).getString("text").trim()
                }
                final != null
            }
            final?.let { text -> mic.calls.dispatch(request, true) { onFinal(text) } }
        }
    }
}

internal interface MilaInput : DuplexInput {
    // A microphone with active AEC, or direct PCM with no acoustic path.
    val isolated: Boolean
    fun halt()
}

internal fun readMila(capture: Capture, input: MilaInput, ready: () -> Unit,
    onFrame: (ShortArray) -> Boolean) {
    input.use {
        try {
            if (!capture.start(input::start, input::halt)) return
            val samples = ShortArray(INPUT_RATE / 25)
            var used = 0
            var first = true
            var lastRead = System.nanoTime()
            while (!capture.cancelled) {
                val n = input.read(samples, used)
                if (capture.cancelled) return
                check(n in 0..samples.size - used)
                if (n == 0) {
                    // This is a stalled driver. Captured silence returns samples.
                    check(System.nanoTime() - lastRead < 2_000_000_000L)
                    Thread.sleep(6)
                    continue
                }
                lastRead = System.nanoTime()
                used += n
                if (used == samples.size) {
                    // A short read can precede a failure or a silenced recorder.
                    // The input checks for system silencing on a complete frame.
                    if (first) {
                        first = false
                        ready()
                    }
                    if (capture.cancelled || onFrame(samples)) return
                    used = 0
                }
            }
        } finally {
            capture.stopRecording()
        }
    }
}

internal fun milaRms(samples: ShortArray): Double {
    var power = 0L
    for (sample in samples) power += sample.toLong() * sample
    return sqrt(power.toDouble() / samples.size)
}

// One-way input used by the existing isolated emulator lab. Silence after
// the sample tests the real endpointer and never falls through to a mic.
internal class MilaSample(
    private val pcm: ShortArray,
    private val waitUntil: (Long) -> Unit = { TimeUnit.NANOSECONDS.sleep(it - System.nanoTime()) }
) : MilaInput {
    override val isolated = true
    private var cursor = 0
    private var deadline = 0L
    override fun start() { deadline = System.nanoTime() }
    override fun halt() = Unit
    override fun close() = Unit
    override fun read(samples: ShortArray, offset: Int): Int {
        val size = samples.size - offset
        // Never add the previous frame's decoding cost to every 40 ms interval.
        deadline += size * 1_000_000_000L / INPUT_RATE
        waitUntil(deadline)
        val n = minOf(size, pcm.size - cursor)
        pcm.copyInto(samples, offset, cursor, cursor + n)
        cursor += n
        samples.fill(0, offset + n)
        return size
    }
}
