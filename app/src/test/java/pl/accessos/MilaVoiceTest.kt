package pl.accessos

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class MilaVoiceTest {
    @Test fun afterRestartKeepTheChoiceAndUpdateOnlyWhenTheServerConfirmsTheVoice() {
        val saved = MilaVoices.saved("ada")
        val map = MilaVoiceMap()
        val snapshots = mutableListOf<List<String>>()
        val previews = setOf("ada")
        map.observe { snapshots.add(map.catalog(previews).available) }
        assertTrue(map.catalog(previews).unconfirmed)
        assertEquals(listOf("local"), map.catalog(previews).available)
        map.update(listOf("local", "ada", "ewa"))
        assertFalse(map.catalog(previews).unconfirmed)
        assertTrue(saved in map.catalog(previews).available)
        map.update(emptyList())
        assertFalse(saved in map.catalog(previews).available)
        assertFalse(map.catalog(previews).unconfirmed)
        map.observe(null)
        map.update(listOf("ada"))
        assertEquals(listOf(listOf("local", "ada"), listOf("local")), snapshots)
    }

    @Test fun onlyOriginalPreviewsMappedByTheServerCanBeChosen() {
        val catalog = MilaVoiceCatalog(setOf("ola", "ewa", "unknown"), setOf("ada", "ewa", "unknown"))
        assertEquals(listOf("local", "ewa"), catalog.available)
        assertTrue(catalog.canPreview("ola"))
        assertFalse(catalog.canPreview("ada"))
        assertFalse(catalog.canPreview("unknown"))
        assertEquals(listOf("local"), MilaVoiceCatalog(emptySet(), emptySet()).available)
    }

    @Test fun anUnavailableSavedChoiceIsNeverSilentlyReplaced() {
        assertEquals("local", MilaVoices.saved(null))
        assertEquals("local", MilaVoices.saved("../ola"))
        assertEquals("iga", MilaVoices.saved("iga"))
        assertEquals("Iga", MilaVoices.name("iga"))
    }

    @Test fun clipsAreBoundedAndOnlyReadFromKnownVoiceAndCuePaths() {
        val opened = mutableListOf<String>()
        val pcm = ByteArray(24000) { 42 }
        val assets = { path: String -> opened.add(path); pcm.inputStream() }
        assertNull(MilaVoices.read("ada", "../preview", assets))
        assertNull(MilaVoices.read("../ada", "listen", assets))
        assertNull(MilaVoices.read("local", "listen", assets))
        assertTrue(opened.isEmpty())
        assertArrayEquals(pcm, MilaVoices.read("ada", "listen", assets))
        assertEquals(listOf("mila42/ada/listen.pcm"), opened)
        for (invalid in listOf(ByteArray(24000), ByteArray(24001) { 9 }, ByteArray(480001) { 10 })) {
            assertNull(MilaVoices.read("zosia", "cancel") { invalid.inputStream() })
        }
        assertNull(MilaVoices.read("iga", "offline") { throw java.io.IOException() })
    }

    private val callbacks = LinkedBlockingQueue<() -> Unit>()
    private val events = mutableListOf<String>()
    private val writes = LinkedBlockingQueue<Short>()
    private val closed = CountDownLatch(1)
    private val writeAttempted = CountDownLatch(1)
    @Volatile private var head = 0L
    @Volatile private var writable = true
    @Volatile private var routeLost = false

    @Volatile private var outputIds = setOf(7)
    private val route = TurnRoute()
    private val stream = player()

    private fun player() = MilaVoiceStream({
        object : MilaVoiceOutput {
            override fun outputs() = outputIds
            override fun start() = Unit
            override fun write(samples: ShortArray, offset: Int, count: Int): Int {
                writeAttempted.countDown()
                if (!writable) return 0
                writes.add(samples[offset])
                return 1
            }
            override fun endInput() = Unit
            override fun playedFrames(): Long {
                check(!routeLost)
                return head
            }
            override fun close() = closed.countDown()
        }
    }, { callbacks.add(it) }, { events.add("started") }, { events.add("done=$it") }, route)

    private fun <T> LinkedBlockingQueue<T>.next(): T = checkNotNull(poll(3, TimeUnit.SECONDS))
    @After fun close() { stream.stop() }

    @Test fun changingOutputsBetweenSentencesBlocksTheSecondBeforeAnySpeech() {
        stream.write(byteArrayOf(9, 2))
        stream.finish()
        assertEquals(521, writes.next().toInt())
        head = 1
        callbacks.next()()
        callbacks.next()()
        assertEquals(listOf("started", "done=true"), events)
        val second = player()
        try {
            outputIds = setOf(8)
            second.write(byteArrayOf(10, 2))
            second.finish()
            callbacks.next()()
            assertTrue(writes.isEmpty())
            assertEquals(listOf("started", "done=true", "done=false"), events)
        } finally { second.stop() }
    }

    @Test fun whenTheRouteIsInitiallyUnknownOnlyPaddingCanBeQueued() {
        outputIds = emptySet()
        stream.write(byteArrayOf(9, 2))
        stream.finish()
        assertEquals(0, writes.next().toInt())
        outputIds = setOf(7)
        var frames = 1
        while (writes.next().toInt() == 0) frames++
        head = frames.toLong()
        assertNull(callbacks.poll(30, TimeUnit.MILLISECONDS))
        head++
        callbacks.next()()
        callbacks.next()()
        assertEquals(listOf("started", "done=true"), events)
    }

    @Test fun unplugDuringInitialSilenceCannotExposeSpeechOrReportSuccess() {
        route.changed(setOf(7))
        outputIds = emptySet()
        stream.write(byteArrayOf(9, 2))
        assertEquals(0, writes.next().toInt())
        outputIds = setOf(7, 8)
        callbacks.next()()
        assertTrue(writes.all { it.toInt() == 0 })
        assertEquals(listOf("done=false"), events)
    }

    @Test fun firstSignalAndLastSampleAreBasedOnPresentationAndCanSpanNetworkReads() {
        stream.write(byteArrayOf(0, 0, 3))
        stream.write(byteArrayOf(1, -1, -1))
        assertEquals(listOf(0, 259, -1), List(3) { writes.next().toInt() })
        assertTrue(callbacks.isEmpty())
        head = 2
        callbacks.next()()
        assertEquals(listOf("started"), events)
        stream.finish()
        assertFalse(closed.await(30, TimeUnit.MILLISECONDS))
        head = 3
        assertTrue(closed.await(3, TimeUnit.SECONDS))
        callbacks.next()()
        assertEquals(listOf("started", "done=true"), events)
    }

    @Test fun stopDuringBackpressureDoesNotDependOnAnotherPacket() {
        writable = false
        stream.write(byteArrayOf(1, 7))
        assertTrue(writeAttempted.await(3, TimeUnit.SECONDS))
        stream.stop()
        assertTrue(closed.await(3, TimeUnit.SECONDS))
        stream.write(byteArrayOf(1, 7))
        stream.finish()
        assertTrue(callbacks.isEmpty() && writes.isEmpty())
    }

    @Test fun stopDropsAlreadyPostedStartAndDone() {
        stream.write(byteArrayOf(4, 6))
        stream.finish()
        writes.next()
        head = 1
        val start = callbacks.next()
        val end = callbacks.next()
        stream.stop()
        start()
        end()
        assertTrue(events.isEmpty())
    }

    @Test fun lostRouteDuringNetworkGapIsAFailure() {
        stream.write(byteArrayOf(3, 5))
        writes.next()
        routeLost = true
        callbacks.next()()
        assertTrue(closed.await(3, TimeUnit.SECONDS))
        assertEquals(listOf("done=false"), events)
    }

    @Test fun truncatedSampleCannotBeAcknowledged() {
        stream.write(byteArrayOf(7))
        stream.finish()
        callbacks.next()()
        assertEquals(listOf("done=false"), events)
    }

    @Test fun silenceCannotBeAcknowledged() {
        stream.write(byteArrayOf(0, 0))
        writes.next()
        head = 1
        stream.finish()
        callbacks.next()()
        assertEquals(listOf("done=false"), events)
    }
}
