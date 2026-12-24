package pl.accessos

import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.SystemClock
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

// Real AudioTrack with synthetic silent PCM. The injected input never opens AudioRecord.
class DuplexChecks {
    companion object {
        lateinit var target: android.content.Context
        // A platform capability does not establish that an effect works on a given route.
        fun effects(): String {
            val aec = runCatching { AcousticEchoCanceler.isAvailable() }.getOrNull()
            val ns = runCatching { NoiseSuppressor.isAvailable() }.getOrNull()
            return "aecAvailable=$aec nsAvailable=$ns"
        }
    }

    private val inputClosed = CountDownLatch(1)
    private val captures = LinkedBlockingQueue<Int>()
    private val started = LinkedBlockingQueue<Boolean>()
    private val releasedAt = LinkedBlockingQueue<Long>()
    private val events = LinkedBlockingQueue<String>()
    private val synthetic = object : DuplexInput {
        private var next = 0L
        override fun start() = Unit
        override fun read(samples: ShortArray, offset: Int): Int {
            val now = SystemClock.elapsedRealtime()
            if (now < next) return 0
            next = now + 40
            samples.fill(0)
            return samples.size - offset
        }
        override fun close() = inputClosed.countDown()
    }
    private val audio = DuplexAudio({ synthetic }) { route ->
        val device = DuplexPlayer(route)
        object : DuplexOutput by device {
            private var first = true
            private var head = 0L
            override fun write(samples: ShortArray, offset: Int, count: Int): Int {
                val n = device.write(samples, offset, count)
                if (first && n > 0) {
                    first = false
                    started.add(true)
                }
                return n
            }
            override fun playedFrames(): Long = device.playedFrames().also { head = it }
            override fun close() {
                device.close()
                releasedAt.add(head)
            }
        }
    }

    private fun <T> LinkedBlockingQueue<T>.next(): T = checkNotNull(poll(5, TimeUnit.SECONDS))
    private fun start() {
        audio.start({ captures.add(it.size) }, { events.add("failure") })
        assertEquals(1280, captures.next())
    }

    @After fun stop() = audio.stop()

    @Test fun fiveLocalPromptsAndAQueuedResultOnActualAudioTrack() {
        val voice = (target.applicationContext as AccessApp).voice
        voice.prepareWaiting()
        val until = SystemClock.elapsedRealtime() + 30000
        while (waitPhrases.keys.mapNotNull(voice::prompt).distinct().size < 5) {
            check(SystemClock.elapsedRealtime() < until)
            SystemClock.sleep(40)
        }
        start()
        for (stage in waitPhrases.keys) {
            val cue = checkNotNull(voice.prompt(stage))
            assertTrue(audio.prompt(cue))
            started.next()
            // A second stream is ready in the middle of the announcement.
            // Its silence marks the boundary without introducing another voice.
            audio.play(ByteArray(4800))
            audio.drain { events.add(stage) }
            assertEquals(stage, events.next())
            assertTrue(releasedAt.next() >= cue.size / 2)
            started.next()
            assertTrue(releasedAt.next() >= 2400)
        }
        assertTrue(events.isEmpty())
    }

    @Test fun realOutputDrainsOnlyAfterTheLastFrameIncludingShortClips() {
        start()
        for (frames in listOf(4_800, 120)) {
            audio.play(ByteArray(frames * 2))
            audio.drain { events.add("drained") }
            assertEquals("drained", events.next())
            assertTrue(releasedAt.next() >= frames)
        }
        assertTrue(events.isEmpty())
    }

    @Test fun localInterruptAndStopReleaseStreamingTracksWithoutFinishingOldAnswers() {
        start()
        fun beginLongClip() {
            audio.play(ByteArray(24_000 * 2 * 6))
            audio.drain { events.add("obsolete") }
            started.next()
        }
        beginLongClip()
        audio.interrupt()
        releasedAt.next()
        captures.clear()
        assertEquals(1280, captures.next())
        audio.drain { events.add("empty") }
        assertEquals("empty", events.next())

        beginLongClip()
        audio.stop()
        releasedAt.next()
        assertTrue(inputClosed.await(5, TimeUnit.SECONDS))
        assertTrue(events.isEmpty())
    }
}
