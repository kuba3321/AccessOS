package pl.accessos

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

// Each device has a single owner thread. No device call, join or callback under the UI lock.
internal interface DuplexInput : AutoCloseable {
    fun start()
    fun read(samples: ShortArray, offset: Int): Int
}

internal interface DuplexOutput : AutoCloseable {
    fun start()
    fun write(samples: ShortArray, offset: Int, count: Int): Int
    fun playedFrames(): Long
}

internal const val INPUT_RATE = 16_000
internal const val OUTPUT_RATE = 24_000

internal class DuplexAudio(
    private val openInput: () -> DuplexInput = { DuplexRecorder() },
    private val openOutput: (TurnRoute) -> DuplexOutput = { DuplexPlayer(it) }
) {
    private sealed interface Work
    private class Pcm(val bytes: ByteArray, val cue: Boolean = false, val current: (() -> Boolean)? = null) : Work
    private class Drain(val done: () -> Unit) : Work

    private val session91 = Handoff91.audio.permit()
    private val gate = Object()
    private val queue = ArrayDeque<Work>()
    private var queuedBytes = 0
    private var cueQueued = false
    private var failure: (() -> Unit)? = null
    @Volatile private var closed = false
    @Volatile private var generation = 0L

    // The transport must enqueue promptly and invalidate its own in-flight writes on STOP.
    fun start(onPcm: (ByteArray) -> Unit, onFailure: () -> Unit) {
        synchronized(gate) {
            if (closed || failure != null) return
            failure = onFailure
        }
        if (!Handoff91.audio.valid(session91)) return stop()
        try {
            thread(name = "Duplex-out", isDaemon = true) { outputLoop() }
            thread(name = "Duplex-in", isDaemon = true) { capture(onPcm) }
        } catch (_: Exception) {
            finish(failed = true)
        }
    }

    fun play(bytes: ByteArray, current: (() -> Boolean)? = null) {
        if (bytes.isEmpty()) return
        enqueue(bytes.size) { Pcm(bytes.copyOf(), current = current) }
    }

    // At most one bounded local prompt, with its own allowance. Do not
    // weaken the network backpressure limit for a delayed reply.
    fun prompt(bytes: ByteArray): Boolean = synchronized(gate) {
        if (closed || failure == null || cueQueued || queue.size > MAX_ITEMS - 2 ||
            bytes.isEmpty() || bytes.size % 2 != 0 || bytes.size > OUTPUT_RATE * 12) return false
        cueQueued = true
        queue.addLast(Pcm(bytes, true))
        // A task can outlive its cue by many seconds. Release the stream
        // after the last prompt sample, with no logical answer acknowledgement.
        queue.addLast(Drain {})
        gate.notifyAll()
        true
    }

    // A barrier in the same FIFO as PCM. Only a completed playback head can pass it.
    fun drain(onDrained: () -> Unit) = enqueue(0) { Drain(onDrained) }

    private inline fun enqueue(size: Int, item: () -> Work) {
        synchronized(gate) {
            if (closed || failure == null) return
            if (size % 2 == 0 && size <= MAX_BYTES - queuedBytes && queue.size < MAX_ITEMS) {
                queuedBytes += size
                queue.addLast(item())
                gate.notifyAll()
                return
            }
        }
        // Never acknowledge truncated or dropped audio as a completed answer.
        finish(failed = true)
    }

    fun interrupt() {
        synchronized(gate) {
            if (!closed) invalidateOutput()
        }
    }

    fun stop() = finish(failed = false)

    private fun invalidateOutput() {
        generation++
        queue.clear()
        cueQueued = false
        queuedBytes = 0
        gate.notifyAll()
    }

    private fun finish(failed: Boolean) {
        val notify = synchronized(gate) {
            if (closed) return
            closed = true
            invalidateOutput()
            failure.also { failure = null }
        }
        if (failed) notify?.invoke()
    }

    private fun capture(onPcm: (ByteArray) -> Unit) {
        if (closed) return
        val lease = Handoff91.audio.reserve(session91, ::stop) ?: return stop()
        var released = true
        try {
            val input = openInput()
            try {
                if (closed || !Handoff91.audio.valid(session91)) return
                input.start()
                val samples = ShortArray(INPUT_RATE / 25) // 40 ms
                var used = 0
                var lastRead = System.nanoTime()
                while (!closed) {
                    val n = input.read(samples, used)
                    if (closed) return
                    check(n in 0..samples.size - used)
                    if (n == 0) {
                        waitForProgress(lastRead)
                        continue
                    }
                    lastRead = System.nanoTime()
                    used += n
                    if (used == samples.size) {
                        val pcm = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                        pcm.asShortBuffer().put(samples)
                        if (!closed && Handoff91.audio.valid(session91)) onPcm(pcm.array())
                        used = 0
                    }
                }
            } finally {
                released = runCatching { input.close() }.isSuccess
                check(released)
            }
        } catch (_: Exception) {
            finish(failed = true)
        } finally { lease.released(released) }
    }

    private fun active(id: Long) = !closed && id == generation

    private fun next(id: Long): Work? = synchronized(gate) {
        while (active(id) && queue.isEmpty()) gate.wait()
        if (active(id)) queue.removeFirst() else null
    }

    private fun outputLoop() {
        val route = TurnRoute()
        while (!closed) {
            val id = generation
            try {
                val first = next(id) ?: continue
                if (first is Drain) {
                    if (active(id)) first.done()
                    continue
                }
                if (!active(id)) continue
                val barrier = openOutput(route).use { output ->
                    if (!active(id)) return@use null
                    output.start()
                    render(id, output, first)
                }
                if (active(id)) barrier?.done()
            } catch (_: Exception) {
                if (active(id)) finish(failed = true)
            }
        }
    }

    private fun render(id: Long, output: DuplexOutput, first: Work): Drain? {
        var frames = 0L
        var work = first
        while (active(id)) {
            when (work) {
                is Pcm -> {
                    val bytes = work.bytes
                    val samples = ShortArray(bytes.size / 2)
                    ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
                    var offset = 0
                    var lastWrite = System.nanoTime()
                    while (active(id) && offset < samples.size) {
                        if (work.current?.invoke() == false) {
                            synchronized(gate) { if (active(id)) invalidateOutput() }
                            return null
                        }
                        val count = minOf(OUTPUT_RATE / 50, samples.size - offset)
                        val n = output.write(samples, offset, count)
                        check(n in 0..count)
                        if (n == 0) waitForProgress(lastWrite)
                        else {
                            lastWrite = System.nanoTime()
                            offset += n
                            frames += n
                        }
                    }
                    synchronized(gate) {
                        if (active(id)) {
                            if (work.cue) cueQueued = false else queuedBytes -= bytes.size
                        }
                    }
                }
                is Drain -> {
                    var head = 0L
                    var progressed = System.nanoTime()
                    while (active(id)) {
                        val position = output.playedFrames()
                        check(position >= head)
                        if (position >= frames) return work
                        if (position != head) progressed = System.nanoTime()
                        head = position
                        waitForProgress(progressed)
                    }
                    return null
                }
            }
            work = next(id) ?: return null
        }
        return null
    }

    private fun waitForProgress(since: Long) {
        check(System.nanoTime() - since < 3_000_000_000L)
        Thread.sleep(4)
    }

    private companion object {
        const val MAX_BYTES = OUTPUT_RATE * 2 * 24 // 24 seconds of mono PCM16, including an in-flight packet
        const val MAX_ITEMS = 2048
    }
}
