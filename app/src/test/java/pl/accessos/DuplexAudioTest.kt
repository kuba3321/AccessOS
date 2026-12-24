package pl.accessos

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

// Real worker threads with controlled devices. No microphone, speaker, network or audio files.
class DuplexAudioTest {
    private class Input : DuplexInput {
        val started = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val samples = LinkedBlockingQueue<ShortArray>()
        var beforeStart: () -> Unit = {}

        override fun start() {
            beforeStart()
            started.countDown()
        }

        override fun read(samples: ShortArray, offset: Int): Int {
            val chunk = this.samples.poll() ?: return 0
            if (chunk.isEmpty()) return -1
            chunk.copyInto(samples, offset)
            return chunk.size
        }

        override fun close() = closed.countDown()
    }

    private class Output(private val writable: Boolean) : DuplexOutput {
        val attempted = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val positions = LinkedBlockingQueue<Long>()
        val written = LinkedBlockingQueue<Short>()
        @Volatile var head = 0L
        override fun start() = Unit
        override fun write(samples: ShortArray, offset: Int, count: Int): Int {
            attempted.countDown()
            if (!writable) return 0
            val n = minOf(count, 2)
            repeat(n) { written.add(samples[offset + it]) }
            return n
        }
        override fun playedFrames(): Long = head.also { positions.add(it) }
        override fun close() = closed.countDown()
    }

    private val mic = Input()
    private val opened = LinkedBlockingQueue<Output>()
    private val pcm = LinkedBlockingQueue<ByteArray>()
    private val events = LinkedBlockingQueue<String>()
    private val failures = AtomicInteger()
    @Volatile private var writable = true
    private val audio = DuplexAudio({ mic }) { Output(writable).also { opened.add(it) } }
    private fun start() = audio.start({ pcm.add(it) }, {
        failures.incrementAndGet()
        events.add("failure")
    })
    private fun CountDownLatch.expect() = assertTrue(await(3, TimeUnit.SECONDS))
    private fun <T> LinkedBlockingQueue<T>.expect(): T = checkNotNull(poll(3, TimeUnit.SECONDS))
    private fun drain(name: String) = audio.drain { events.add(name) }

    @After fun close() = audio.stop()

    @Test fun resultArrivingDuringPromptCannotOverlapOrAcknowledgeThePrompt() {
        start()
        assertTrue(audio.prompt(byteArrayOf(11, 0, 12, 0)))
        val cue = opened.expect()
        assertEquals(11, cue.written.expect().toInt())
        assertEquals(12, cue.written.expect().toInt())
        audio.play(byteArrayOf(15, 0))
        drain("answer")
        cue.head = 1
        while (cue.positions.expect() != 1L) Unit
        assertTrue(opened.isEmpty() && events.isEmpty())
        cue.head = 2
        val result = opened.expect()
        cue.closed.expect()
        assertEquals(15, result.written.expect().toInt())
        assertTrue(events.isEmpty())
        result.head = 1
        assertEquals("answer", events.expect())
        assertTrue(events.isEmpty())
    }

    @Test fun aPageChangeDuringPromptRetiresTheQueuedAnswerBeforeItsFirstSample() {
        start()
        val valid = java.util.concurrent.atomic.AtomicBoolean(true)
        assertTrue(audio.prompt(byteArrayOf(11, 0)))
        val cue = opened.expect()
        cue.written.expect()
        audio.play(byteArrayOf(15, 0), valid::get)
        drain("stale")
        valid.set(false)
        cue.head = 1
        val stale = opened.expect()
        stale.closed.expect()
        assertTrue(stale.written.isEmpty() && events.isEmpty())
        assertEquals(0, failures.get())
    }

    @Test fun cancelFlushesPromptAndQueuedAnswer() {
        start()
        assertTrue(audio.prompt(byteArrayOf(11, 0)))
        val cue = opened.expect()
        cue.written.expect()
        audio.play(byteArrayOf(15, 0))
        drain("stale")
        audio.interrupt()
        cue.closed.expect()
        audio.play(byteArrayOf(20, 0))
        drain("new")
        val next = opened.expect()
        assertEquals(20, next.written.expect().toInt())
        next.head = 1
        assertEquals("new", events.expect())
        assertTrue(events.isEmpty())
    }

    @Test fun localClipsHaveBoundedGainEvenAtTheLargestInputSize() {
        assertEquals(5, waitPhrases.size)
        val pcm = waitPcm(FloatArray(48000 * 5) { if (it == 0) 0.9f else -0.75f }, 48000)
        assertEquals((OUTPUT_RATE * 5 + OUTPUT_RATE / 9) * 2, pcm.size)
        val samples = java.nio.ByteBuffer.wrap(pcm).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        assertTrue(samples.get(0).toInt() in 28998..29000)
        assertTrue(samples.get(2).toInt() in -29000..-20000)
        assertEquals(0, samples.get(samples.limit() - 1).toInt())
    }

    @Test fun captureContinuesDuringPlaybackAndDrainRequiresTheLastFrame() {
        start()
        mic.started.expect()
        audio.play(byteArrayOf(0x34, 0x12, -1, -1, 0, -128))
        drain("end")
        val out = opened.expect()
        assertEquals(listOf(0x1234, -1, -32768), List(3) { out.written.expect().toInt() })
        assertEquals(0L, out.positions.expect())
        out.head = 2
        while (out.positions.expect() != 2L) Unit

        mic.samples.add(ShortArray(300) { 0x1234 })
        mic.samples.add(ShortArray(340) { -32768 })
        val first = pcm.expect()
        assertEquals(1280, first.size)
        assertArrayEquals(byteArrayOf(0x34, 0x12, 0, -128), first.copyOfRange(598, 602))
        mic.samples.add(ShortArray(640))
        assertArrayEquals(ByteArray(1280), pcm.expect())
        assertEquals(0x34, first.first().toInt())
        assertTrue(events.isEmpty())

        out.head = 3
        assertEquals("end", events.expect())
        out.closed.expect()
        assertEquals(0, failures.get())
    }

    @Test fun interruptDiscardsStalledWritesQueuedAudioAndBarriersButKeepsTheMic() {
        writable = false
        start()
        audio.play(ByteArray(960))
        val first = opened.expect()
        first.attempted.expect()
        audio.play(byteArrayOf(1, 2))
        drain("obsolete")
        audio.interrupt()
        first.closed.expect()
        mic.samples.add(ShortArray(640))
        assertEquals(1280, pcm.expect().size)

        writable = true
        audio.play(byteArrayOf(5, 0))
        drain("new")
        val next = opened.expect()
        assertEquals(5, next.written.expect().toInt())
        next.head = 1
        assertEquals("new", events.expect())
        assertTrue(opened.isEmpty())
    }

    @Test fun interruptWhileWaitingForPlaybackInvalidatesTheDrain() {
        start()
        audio.play(ByteArray(4))
        drain("stale")
        val first = opened.expect()
        first.positions.expect()
        audio.interrupt()
        first.head = 2
        first.closed.expect()
        drain("empty")
        assertEquals("empty", events.expect())
        assertTrue(opened.isEmpty())
    }

    @Test fun emptyDrainsCompleteInOrderWithoutOpeningAnOutput() {
        start()
        audio.play(ByteArray(0))
        drain("one")
        drain("two")
        assertEquals(listOf("one", "two"), List(2) { events.expect() })
        assertTrue(opened.isEmpty())
    }

    @Test fun stopIsPermanentEvenIfTheRecorderIsStillStarting() {
        val entered = CountDownLatch(1)
        val resume = CountDownLatch(1)
        mic.beforeStart = { entered.countDown(); resume.expect() }
        mic.samples.add(ShortArray(640))
        start()
        entered.expect()
        try {
            audio.stop()
            audio.stop()
            start()
            audio.play(ByteArray(8))
            drain("obsolete")
        } finally {
            resume.countDown()
        }
        mic.closed.expect()
        assertTrue(pcm.isEmpty() && events.isEmpty() && opened.isEmpty())
    }

    @Test fun stopDuringPlaybackReleasesBothDevicesAndIgnoresLaterProgress() {
        start()
        mic.started.expect()
        audio.play(ByteArray(8))
        drain("obsolete")
        val out = opened.expect()
        out.positions.expect()
        audio.stop()
        out.head = 4
        mic.closed.expect()
        out.closed.expect()
        assertTrue(events.isEmpty())
    }

    @Test fun anInputErrorTerminatesPlaybackAndSignalsOnlyOnce() {
        start()
        audio.play(ByteArray(4))
        drain("obsolete")
        val out = opened.expect()
        out.positions.expect()
        mic.samples.add(ShortArray(0))
        assertEquals("failure", events.expect())
        mic.closed.expect()
        out.closed.expect()
        audio.play(byteArrayOf(1))
        assertEquals(1, failures.get())
    }

    @Test fun backpressureIncludesThePartiallyWrittenPacket() {
        writable = false
        start()
        mic.started.expect()
        audio.play(ByteArray(24 * 24_000 * 2))
        val first = opened.expect()
        first.attempted.expect()
        audio.play(ByteArray(2))
        assertEquals("failure", events.expect())
        first.closed.expect()
        mic.closed.expect()
    }

    @Test fun incompletePcm16SampleIsAnErrorRatherThanAnAudibleAnswer() {
        start()
        mic.started.expect()
        audio.play(byteArrayOf(42))
        drain("obsolete")
        assertEquals("failure", events.expect())
        mic.closed.expect()
        assertTrue(opened.isEmpty() && events.isEmpty())
    }
}
