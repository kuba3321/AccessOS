package pl.accessos

import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/** Optional local control detector for one overlapping utterance.
 * The network capture worker must never wait for the offline decoder. */
internal class Voice48Control(mic: PolishMic, capture: Capture) : AutoCloseable {
    private val frames = ArrayBlockingQueue<ByteArray>(12)
    private val hints = ArrayBlockingQueue<String>(6)
    @Volatile private var closed = false

    init {
        mic.decode(capture, ::close) { recognizer ->
            val samples = ShortArray(INPUT_RATE / 25)
            var poll = false
            while (!closed && !capture.cancelled) {
                val frame = frames.poll(100, TimeUnit.MILLISECONDS) ?: continue
                ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
                // Don't lose a prefix such as "nie" by restarting after a segment.
                if (recognizer.acceptWaveForm(samples, samples.size)) break
                poll = !poll
                if (poll) {
                    val words = JSONObject(recognizer.partialResult).optString("partial").trim()
                    if (!hints.offer(words)) break
                }
            }
            close()
        }
    }

    fun offer(bytes: ByteArray) {
        // A dropped frame could change the meaning. Abandon this accelerator.
        if (!closed && !frames.offer(bytes)) close()
    }

    fun drain(dialog: MilaDialog) {
        while (!closed) dialog.localHint(hints.poll() ?: break)
    }

    override fun close() {
        closed = true
        frames.clear()
        hints.clear()
    }
}
