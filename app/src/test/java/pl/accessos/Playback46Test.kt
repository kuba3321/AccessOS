package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class Playback46Test {
    private val callbacks = LinkedBlockingQueue<() -> Unit>()
    private var accepted = CountDownLatch(1)
    private var closed = CountDownLatch(1)
    private val results = mutableListOf<String>()
    @Volatile private var head = 0L
    private fun player(stalled: Boolean = false) = MilaVoiceStream({
        object : MilaVoiceOutput {
            override fun outputs() = setOf(1)
            override fun start() = Unit
            override fun endInput() = Unit
            override fun write(samples: ShortArray, offset: Int, count: Int): Int {
                accepted.countDown()
                return if (stalled) 0 else minOf(17, count)
            }
            override fun playedFrames() = head
            override fun close() = closed.countDown()
        }
    }, { callbacks.add(it) }, { results += "start" }, { results += "end:$it" },
        onLevel = { results += "level:$it" })

    @Test fun meterUsesPresentedPcmIncludingShortWritesAndDropsQueuedUpdatesOnStop() {
        for (cancel in listOf(false, true)) {
            val p = player()
            try {
                // PCM16: 2400, followed by one frame of silence, each 40 ms.
                p.write(ByteArray(1920) { if (it % 2 == 0) 96 else 9 } + ByteArray(1920))
                p.finish()
                assertTrue(accepted.await(2, TimeUnit.SECONDS))
                assertNull(callbacks.poll(50, TimeUnit.MILLISECONDS))
                head = 960
                val start = checkNotNull(callbacks.poll(2, TimeUnit.SECONDS))
                val level = checkNotNull(callbacks.poll(2, TimeUnit.SECONDS))
                head = 1920
                assertTrue(closed.await(2, TimeUnit.SECONDS))
                val silence = checkNotNull(callbacks.poll(2, TimeUnit.SECONDS))
                val end = checkNotNull(callbacks.poll(2, TimeUnit.SECONDS))
                if (cancel) p.stop()
                listOf(start, level, silence, end).forEach { it() }
                if (cancel) assertTrue(results.isEmpty())
                else assertEquals(listOf("start", "level:0.5", "level:0.0", "end:true"), results)
            } finally { p.stop() }
            accepted = CountDownLatch(1)
            closed = CountDownLatch(1)
            head = 0
            results.clear()
        }
    }

    @Test fun anUnwritableTrackFailsWithoutWaitingForTheNetworkTimeout() {
        val p = player(stalled = true)
        try {
            p.write(byteArrayOf(1, 1))
            p.finish()
            assertTrue(closed.await(5, TimeUnit.SECONDS))
            checkNotNull(callbacks.poll(2, TimeUnit.SECONDS))()
            assertEquals(listOf("end:false"), results)
        } finally { p.stop() }
    }
}
