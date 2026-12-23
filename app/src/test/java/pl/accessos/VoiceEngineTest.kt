package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class VoiceEngineTest {
    @Test fun cancelBeforeModelIsReadyCannotOpenRecorder() {
        val capture = Capture { it.run() }
        capture.cancel()
        assertFalse(capture.start({ fail("Opened cancelled microphone") }, {}))
    }

    @Test fun cancellationReachesHardwareWithoutWaitingForDecode() {
        val stopper = Executors.newSingleThreadExecutor()
        try {
            val capture = Capture(stopper)
            val stopped = CountDownLatch(1)
            assertTrue(capture.start({}, stopped::countDown))
            capture.cancel()
            assertTrue(capture.cancelled)
            // The thread owning the capture has not yet reached its finally block.
            assertTrue(stopped.await(2, TimeUnit.SECONDS))
        } finally {
            stopper.shutdownNow()
        }
    }

    @Test fun stopDuringStartClosesOnlyTheCancelledRecorder() {
        val pending = ArrayDeque<Runnable>()
        val first = Capture { pending.addLast(it) }
        val next = Capture { pending.addLast(it) }
        val stopped = mutableListOf<Int>()
        assertFalse(first.start(first::cancel) { stopped.add(1) })
        first.stopRecording()
        assertTrue(next.start({}) { stopped.add(2) })
        pending.removeFirst().run()
        assertEquals(listOf(1), stopped)
        next.stopRecording()
        assertEquals(listOf(1, 2), stopped)
    }

    @Test fun releaseStillPossibleWhenStopFails() {
        val capture = Capture { it.run() }
        var calls = 0
        capture.start({}) { calls++; error("Recorder already stopped") }
        capture.cancel()
        capture.stopRecording()
        assertEquals(1, calls)
    }

    @Test fun startWaitsForPlayedSignalAndOnlyHappensOnce() {
        val events = mutableListOf<String>()
        val playback = ClipPlayback({ events.add("start") }, { events.add("end $it") })
        val first = firstSignal(shortArrayOf(0, 60, -60, -300, 400, 0))
        assertEquals(3, first)
        playback.position(0, first)
        playback.position(first, first)
        assertTrue(events.isEmpty())
        playback.position(first + 1, first)
        playback.position(first + 2, first)
        playback.finish(true)
        playback.finish(false)
        assertEquals(listOf("start", "end true"), events)
    }

    @Test fun emptyOrSilentClipIsAnError() {
        assertThrows(IllegalStateException::class.java) { firstSignal(shortArrayOf()) }
        assertThrows(IllegalStateException::class.java) { firstSignal(shortArrayOf(0, 0, 12, -9)) }
    }

    @Test fun stopBeforePlaybackSuppressesLateStartCompletionFailureAndRouteChange() {
        val playback = ClipPlayback({ fail("late start") }, { fail("late end") })
        playback.routeChanged(setOf(5))
        playback.cancel()
        playback.position(100, 0)
        playback.finish(true)
        playback.finish(false)
        assertFalse(playback.routeChanged(setOf(6)))
    }

    @Test fun stopInsideStartSuppressesTheQueuedEndMarker() {
        lateinit var playback: ClipPlayback
        playback = ClipPlayback({ playback.cancel() }, { fail("late end") })
        playback.position(10, 0)
        playback.finish(true)
        assertFalse(playback.active)
    }

    @Test fun timeoutAndMissingPlaybackProgressCannotAdvanceTheBookmark() {
        for (success in listOf(false, true)) {
            val results = mutableListOf<Boolean>()
            val playback = ClipPlayback({ fail("late start") }, { results.add(it) })
            playback.finish(success)
            playback.position(4, 0)
            playback.finish(true)
            assertEquals(listOf(false), results)
        }
    }

    @Test fun demoCanBeginOnSpeakerButStopsOnLosingChangingOrAddingOutputs() {
        val playback = ClipPlayback({}, {})
        assertFalse(playback.routeChanged(emptySet()))
        assertFalse(playback.routeChanged(setOf(2)))
        assertFalse(playback.routeChanged(setOf(2)))
        assertTrue(playback.routeChanged(setOf(7)))
        assertTrue(playback.routeChanged(emptySet()))
        assertTrue(playback.routeChanged(setOf(2, 7)))
    }

    @Test fun changingOutputsBetweenSentencesDoesNotEstablishANewBaseline() {
        val route = TurnRoute()
        val first = ClipPlayback({}, {}, route)
        assertFalse(first.routeChanged(setOf(7)))
        first.position(20, 0)
        first.finish(true)
        assertFalse(first.routeChanged(setOf(2))) // delayed event from the released track
        assertTrue(route.removed(7)) // removal during the synthesis gap
        assertFalse(route.removed(9))
        val next = ClipPlayback({}, {}, route)
        assertFalse(next.routeChanged(emptySet())) // still waiting for the new track's route
        assertTrue(next.routeChanged(setOf(2)))
        val freshTurn = ClipPlayback({}, {}, TurnRoute())
        assertFalse(freshTurn.routeChanged(setOf(2)))
    }

    @Test fun sameOutputsMayContinueButLossAtTheMarkerMustCancelTheClip() {
        val route = TurnRoute()
        assertFalse(route.changed(setOf(7, 9)))
        val clip = ClipPlayback({ fail("unexpected start") }, { fail("unexpected end") }, route)
        assertFalse(clip.routeChanged(setOf(9, 7)))
        clip.marker(8, 0) { if (clip.routeChanged(setOf(7))) clip.cancel() }
        assertFalse(clip.active)
        clip.marker(8, 0) { fail("late route check") }
    }

    @Test fun shortClipChecksRouteBeforeReportingPlaybackAtTheEndMarker() {
        val log = mutableListOf<String>()
        val clip = ClipPlayback({ log.add("start") }, { log.add("end $it") })
        clip.marker(8, 0) { log.add("route") }
        assertEquals(listOf("route", "start", "end true"), log)
    }
}
