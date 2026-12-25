package pl.accessos

import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/** Reject any extra words, including an earlier segment such as a negation.
 * No partial recognition result is a command. Keep no transcript. */
internal class Voice62Endpoint {
    private var stopped=false
    private var invalid=false
    fun segment(words:String){
        if(words.isBlank())return
        if(stopped || !emergencyVoice61(words))invalid=true else stopped=true
    }
    fun finish(words:String):Boolean{
        segment(words)
        val cancel=stopped && !invalid
        invalid=true
        return cancel
    }
}

/** Optional local control detector for one overlapping utterance.
 * The network capture worker must never wait for the offline decoder. */
internal class Voice48Control(mic: PolishMic, capture: Capture, private val onStop: (() -> Unit)? = null) : AutoCloseable {
    private val frames = ArrayBlockingQueue<ByteArray>(12)
    private val hints = ArrayBlockingQueue<String>(6)
    @Volatile private var closed = false

    init {
        mic.decode(capture, ::close) { recognizer ->
            val samples = ShortArray(INPUT_RATE / 25)
            var poll = false
            val endpoint = if (onStop != null) Voice62Endpoint() else null
            var count = 0
            while (!closed && !capture.cancelled) {
                val frame = frames.poll(100, TimeUnit.MILLISECONDS) ?: continue
                if (endpoint != null) {
                    if (frame.isEmpty()) {
                        val stop = endpoint.finish(JSONObject(recognizer.finalResult).optString("text"))
                        if (stop && !closed && !capture.cancelled) onStop?.invoke()
                        break
                    }
                    if (++count > 65) break // never truncate a longer request to an emergency word
                    ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
                    if (recognizer.acceptWaveForm(samples, samples.size))
                        endpoint.segment(JSONObject(recognizer.result).optString("text"))
                    continue
                }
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

    fun completeNavigation() {
        if (onStop != null) offer(ByteArray(0))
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