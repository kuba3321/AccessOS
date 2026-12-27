package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class MilaListenTest {
    private val capture = Capture { it.run() }
    private val events = mutableListOf<String>()
    private lateinit var delivered: (Boolean) -> Unit
    private val voice = object : Voice {
        override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
            events += text
            delivered = done
        }
        override fun stop() = Unit
    }

    @Test fun afterTheOfflineClipSpeakOnlyTheActionAndWaitForItBeforeClosing() {
        offlineExit(voice, clipPlayed = true) { events += "closed" }
        assertTrue(events.single().contains("Rozmawiaj bez internetu"))
        assertFalse(events.single().contains("Nie mam połączenia"))
        delivered(true)
        assertEquals("closed", events.last())
    }

    @Test fun withoutTheOfflineClipExplainBothTheFailureAndHowToResume() {
        offlineExit(voice, clipPlayed = null) { events += "closed" }
        assertTrue(events.single().contains("Nie mam połączenia"))
        assertTrue(events.single().contains("Rozmawiaj bez internetu"))
        delivered(true)
        assertEquals("closed", events.last())
    }

    @Test fun failedOfflineClipCannotTriggerAnotherVoiceOnAnUnknownRoute() {
        offlineExit(voice, clipPlayed = false) { events += "closed" }
        assertEquals(listOf("closed"), events)
    }

    private var alarm: (() -> Unit)? = null
    private val idle = MilaIdle(Deadline { delay, fire ->
        assertEquals(15_000L, delay)
        alarm = fire
        return@Deadline { alarm = null }
    }, { events += "ready" }, { events += "expired" })

    @Test fun delayedMicrophoneReadinessDoesNotConsumeTheQuestionWindow() {
        idle.ready(captureReady = false)
        assertNull(alarm)
        assertTrue(events.isEmpty())
        idle.ready(captureReady = true)
        checkNotNull(alarm)()
        assertEquals(listOf("ready", "expired"), events)
    }

    @Test fun queuedTimeoutCannotCloseAnActiveOrSubsequentQuestion() {
        idle.ready(captureReady = true)
        val late = checkNotNull(alarm)
        idle.cancel()
        late()
        idle.ready(captureReady = true)
        late()
        checkNotNull(alarm)()
        assertEquals(listOf("ready", "ready", "expired"), events)
    }

    private val input = object : MilaInput {
        override val isolated = false
        override fun start() { events += "start" }
        override fun read(samples: ShortArray, offset: Int): Int {
            events += "read $offset"
            samples.fill(Short.MAX_VALUE, offset, offset + 320)
            return 320
        }
        override fun halt() { events += "halt" }
        override fun close() { events += "close" }
    }

    @Test fun splitReadsYieldOneReadyAndCompleteFrameAndStopBeforeRelease() {
        readMila(capture, { input }, { events += "ready" }) { samples, _ ->
            assertEquals(640, samples.size)
            assertTrue(samples.all { it == Short.MAX_VALUE })
            assertEquals(32767.0, milaRms(samples), 0.1)
            events += "frame"
            true
        }
        assertEquals(listOf("start", "read 0", "read 320", "ready", "frame", "halt", "close"), events)
    }

    @Test fun shortReadFollowedByFailureDoesNotAnnounceAWorkingMicrophone() {
        val broken = object : MilaInput by input {
            override fun read(samples: ShortArray, offset: Int) = if (offset == 0) 320 else -3
        }
        assertThrows(IllegalStateException::class.java) {
            readMila(capture, { broken }, { events += "ready" }) { _, _ -> fail("incomplete frame"); true }
        }
        assertEquals(listOf("start", "halt", "close"), events)
    }

    @Test fun stopInFirstReadDropsThatFrameAndAllFutureEvents() {
        val cancelled = object : MilaInput by input {
            override fun read(samples: ShortArray, offset: Int): Int {
                capture.cancel()
                return samples.size
            }
        }
        readMila(capture, { cancelled }, { fail("late ready") }) { _, _ -> fail("late PCM"); false }
        assertEquals(listOf("start", "halt", "close"), events)
    }

    @Test fun audioErrorIsNotReportedAsSilenceOrIgnored() {
        val broken = object : MilaInput by input {
            override fun read(samples: ShortArray, offset: Int) = -3
        }
        assertThrows(IllegalStateException::class.java) {
            readMila(capture, { broken }, { fail("ready") }) { _, _ -> fail("PCM"); true }
        }
        assertEquals(listOf("start", "halt", "close"), events)
    }

    @Test fun stopBeforeInitializationNeverStartsTheDevice() {
        capture.cancel()
        readMila(capture, { input }, { fail("ready") }) { _, _ -> fail("PCM"); true }
        assertEquals(listOf("close"), events)
    }

    private val ui = ArrayDeque<Runnable>()
    private val calls = MilaCallbacks({ it.run() }, { ui.add(it) }, { ui.clear() })
    private fun drain() { while (ui.isNotEmpty()) ui.removeFirst().run() }

    @Test fun stopFromSpeechEventSuppressesQueuedHypothesesAndFinal() {
        val first = calls.begin()
        calls.dispatch(first) {
            events += "speech"
            calls.cancel(first)
        }
        calls.dispatch(first) { events += "partial" }
        calls.dispatch(first, true) { events += "final" }
        drain()
        assertEquals(listOf("speech"), events)
        assertTrue(first.cancelled)
    }

    @Test fun restartInsideFinalSurvivesLateStopAndEventsFromTheOldRequest() {
        val first = calls.begin()
        calls.dispatch(first, true) {
            events += "final"
            val next = calls.begin()
            calls.dispatch(next) { events += "ready2" }
            calls.cancel(first)
            calls.dispatch(first, true) { events += "late error" }
            calls.dispatch(next, true) { events += "final2" }
        }
        calls.dispatch(first) { events += "stale" }
        drain()
        assertEquals(listOf("final", "ready2", "final2"), events)
    }

    @Test fun callbackAlreadyRemovedFromQueueIsStillInvalidAfterStop() {
        val first = calls.begin()
        calls.dispatch(first) { events += "ready1" }
        val late = ui.removeFirst()
        calls.cancel(first)
        val second = calls.begin()
        calls.dispatch(second) { events += "ready2" }
        late.run()
        drain()
        assertEquals(listOf("ready2"), events)
    }

    @Test fun directPcmUsesAudioTimelineAndPadsTheLastFrameAndTrailingSilence() {
        val deadlines = mutableListOf<Long>()
        val input = MilaSample(ShortArray(660) { 900 }) { deadlines += it }
        val pcm = ShortArray(640)
        input.start()
        assertEquals(640, input.read(pcm, 0))
        assertTrue(pcm.all { it.toInt() == 900 })
        input.read(pcm, 0)
        assertEquals(20, pcm.count { it.toInt() == 900 })
        assertEquals(620, pcm.count { it.toInt() == 0 })
        input.read(pcm, 0)
        assertTrue(pcm.all { it.toInt() == 0 })
        assertEquals(listOf(40_000_000L, 40_000_000L), deadlines.zipWithNext { a, b -> b - a })
    }
}
