package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Handoff91Test {
    @Test fun privateLocalRecorderNeverReopensTheCloudPermit() {
        val gate = Privacy91()
        val old = gate.permit()
        val ticket = gate.block()!!
        assertNull(gate.reserveLocal(ticket) {})
        assertTrue(gate.confirm(ticket))
        var stopped = false
        val local = requireNotNull(gate.reserveLocal(ticket) { stopped = true })
        assertFalse(gate.ready(ticket))
        assertNull(gate.permit())
        assertFalse(gate.send(old) { error("Remote audio accepted") })
        assertNull(gate.reserveLocal(ticket) {})
        assertTrue(gate.end(ticket))
        assertTrue(stopped)
        assertNull(gate.permit())
        local.released()
        assertNotNull(gate.permit())
        assertNull(gate.reserveLocal(ticket) {})
    }

    @Test fun localRecorderMustBeReleasedBeforePrivatePlayback() {
        val gate = Privacy91()
        val ticket = gate.block()!!
        assertTrue(gate.confirm(ticket))
        val local = requireNotNull(gate.reserveLocal(ticket) {})
        assertFalse(gate.ready(ticket))
        local.released()
        assertTrue(gate.ready(ticket))
        assertNull(gate.permit())
    }
    @Test fun failedWindowClaimCannotReopenTheSameUtteranceWhenAnotherWindowAppears() {
        var allowed = false
        var packets = 0
        val gate = CloudGate { allowed }
        repeat(3) { gate.frame(800.0, false, byteArrayOf(1)) { packets++ } }
        allowed = true
        repeat(6) { gate.frame(800.0, false, byteArrayOf(2)) { packets++ } }
        assertEquals(0, packets)
    }

    @Test fun revokedWindowCutsPendingPreRollAsWellAsSpeech() {
        for (limit in listOf(1, 5)) {
            var packets = 0
            val gate = CloudGate(frameAllowed = { packets < limit })
            repeat(30) {
                val commit = gate.frame(800.0, false, byteArrayOf(1)) { packets++ }
                assertFalse(commit)
            }
            assertEquals(limit, packets)
            assertFalse(gate.sending)
        }
    }

    @Test fun blockingRevokesQueuedCaptureAndDeniesAudioUntilActualRelease() {
        val barrier = Privacy91()
        val permit = barrier.permit()
        var stops = 0
        val open = barrier.reserve(permit) { stops++ }!!
        val ticket = barrier.block()!!
        assertEquals(1, stops)
        assertFalse(barrier.send(permit) { fail("old PCM"); true })
        assertNull(barrier.permit())
        assertNull(barrier.reserve(permit) { fail() })
        assertNull(barrier.block())
        assertFalse(barrier.confirm(ticket))
        open.released()
        assertTrue(barrier.confirm(ticket))
        assertTrue(barrier.ready(ticket))
        assertNull(barrier.reserve(barrier.permit()) { fail() })
        assertTrue(barrier.end(ticket))
        assertFalse(barrier.ready(ticket))
        assertFalse(barrier.send(permit) { fail("reused old microphone"); true })
        assertTrue(barrier.send(barrier.permit()) { true })
    }

    @Test fun releaseOfTheWrongOwnerOrAStopRequestIsNotAHardwareAcknowledgement() {
        val barrier = Privacy91()
        val old = barrier.block()!!
        assertTrue(barrier.end(old))
        val one = barrier.reserve(barrier.permit()) {}!!
        val two = barrier.reserve(barrier.permit()) {}!!
        val fresh = barrier.block()!!
        one.released()
        one.released()
        assertFalse(barrier.confirm(fresh))
        assertFalse(barrier.end(old))
        assertFalse(barrier.confirm(old))
        assertNull(barrier.permit())
        two.released()
        assertTrue(barrier.confirm(fresh))
    }

    @Test fun failureToReleasePermanentlyBlocksAdmissionAndNewAudioInThisProcess() {
        val barrier = Privacy91()
        val handle = barrier.reserve(barrier.permit()) {}!!
        val ticket = barrier.block()!!
        handle.released(false)
        assertFalse(barrier.confirm(ticket))
        assertFalse(barrier.ready(ticket))
        assertTrue(barrier.end(ticket))
        assertNull(barrier.permit())
        assertNull(barrier.block())
    }

    @Test fun noRestartWhileCancelledRecorderIsStillBeingReleased() {
        val barrier = Privacy91()
        val handle = barrier.reserve(barrier.permit()) {}!!
        val cancelled = barrier.block()!!
        assertTrue(barrier.end(cancelled))
        assertFalse(barrier.confirm(cancelled))
        assertNull(barrier.permit())
        handle.released()
        assertFalse(barrier.confirm(cancelled))
        assertNotNull(barrier.permit())
    }

    @Test fun noLateTranscriptOrLateCaptureAfterABriefPrivateStep() {
        val ui = ArrayDeque<Runnable>()
        val calls = MilaCallbacks({ it.run() }, { ui.add(it) }, { ui.clear() })
        val request = calls.begin()
        calls.dispatch(request, terminal = true) { fail("stale transcript") }
        val ticket = Handoff91.audio.block()!!
        try {
            assertFalse(request.start({ fail("microphone opened") }, {}))
            assertTrue(request.cancelled)
        } finally {
            Handoff91.audio.end(ticket)
        }
        assertFalse(request.start({ fail("stale microphone") }, {}))
        ui.removeFirst().run()
    }

    @Test fun aBlockedStepStopsActiveHardwareAndWaitsForCloseEvenWhenHaltIsImmediate() {
        var halted = 0
        lateinit var ticket: Handoff91.Ticket
        val input = object : MilaInput {
            override val isolated = true
            override fun start() = Unit
            override fun read(samples: ShortArray, offset: Int): Int {
                ticket = Handoff91.audio.block()!!
                assertEquals(1, halted)
                assertFalse(Handoff91.audio.confirm(ticket))
                return samples.size
            }
            override fun halt() { halted++ }
            override fun close() { assertFalse(Handoff91.audio.confirm(ticket)) }
        }
        readMila(Capture { it.run() }, { input }, { fail("late ready") }) { _, _ -> fail("late PCM"); true }
        try {
            assertTrue(Handoff91.audio.confirm(ticket))
        } finally {
            Handoff91.audio.end(ticket)
        }
    }

    @Test fun previousDuplexStreamMustNotDeliverPcmAndMustReleaseBeforeApproval() {
        val gate = Handoff91.audio
        val entered = java.util.concurrent.CountDownLatch(1)
        val leave = java.util.concurrent.CountDownLatch(1)
        val closed = java.util.concurrent.CountDownLatch(1)
        val sent = java.util.concurrent.atomic.AtomicInteger()
        val input = object : DuplexInput {
            override fun start() = Unit
            override fun read(samples: ShortArray, offset: Int): Int {
                entered.countDown()
                leave.await(2, java.util.concurrent.TimeUnit.SECONDS)
                return samples.size
            }
            override fun close() { closed.countDown() }
        }
        val stream = DuplexAudio({ input }) { error("no playback") }
        stream.start({ sent.incrementAndGet() }, {})
        assertTrue(entered.await(2, java.util.concurrent.TimeUnit.SECONDS))
        val ticket = gate.block()!!
        try {
            assertFalse(gate.confirm(ticket))
            leave.countDown()
            assertTrue(closed.await(2, java.util.concurrent.TimeUnit.SECONDS))
            val until = System.nanoTime() + 1_000_000_000
            while (!gate.confirm(ticket) && System.nanoTime() < until) Thread.yield()
            assertTrue(gate.ready(ticket))
            assertEquals(0, sent.get())
        } finally {
            stream.stop()
            leave.countDown()
            gate.end(ticket)
        }
    }

    private val scope = IdentityScope63("pl.demo", "test-signer", 10L)
    private val item = Item60("n01", "Mapa", "TextView", "", Box60(1,1,80,40), emptyList())
    private val public = View60(scope.pkg, 1, 23, 100, 100, listOf(item))

    @Test fun unknownPasswordAndForeignWindowsAreNeverEligible() {
        for (window in listOf(null, public.copy(pkg = "pl.other"), public.copy(window = -1),
                public.copy(items = listOf(item.copy(text = "Wpisz kod SMS"))),
                public.copy(items = listOf(item.copy(text = "Hasło"))))) {
            assertFalse(Privacy91.windowAllowed(scope.pkg, window))
        }
        assertTrue(Privacy91.windowAllowed(scope.pkg, public))
    }

    @Test fun aFreshReadIsLocalAndOneUseAndCannotApproveAnyAction() {
        val check = Handoff91Check(scope, 100L, 500L)
        assertEquals(IdentityResult63.NEW_TASK_REQUIRED, check.take(scope, 350L, { true }) { public })
        assertEquals(IdentityResult63.CANCELLED, check.take(scope, 360L, { true }) { error("second read") })
    }

    @Test fun differentAuthorityExpiryOrRevocationBurnsTheCheckWithoutARead() {
        for (current in listOf(scope.copy(pkg = "pl.other"), scope.copy(signer = "new"),
                scope.copy(version = 11L), null)) {
            val check = Handoff91Check(scope, 100L, 500L)
            assertEquals(IdentityResult63.CANCELLED, check.take(current, 301L, { true }) { error("unauthorised") })
            assertEquals(IdentityResult63.CANCELLED, check.take(scope, 302L, { true }) { error("replay") })
        }
        for (time in listOf(99L,500L)) {
            val check = Handoff91Check(scope, 100L, 500L)
            assertEquals(IdentityResult63.CANCELLED, check.take(scope, time, { true }) { error("expired") })
        }
        val check = Handoff91Check(scope, 100L, 500L)
        assertEquals(IdentityResult63.CANCELLED, check.take(scope, 400L, { false }) { error("revoked") })
    }

    @Test fun staleResultOrAProtectedDialogAfterReturnCannotClaimSuccess() {
        for (window in listOf(null, public.copy(pkg = "other"), public.copy(dialog = true),
                public.copy(items = emptyList()), public.copy(items = listOf(item.copy(text = "Hasło"))))) {
            val check = Handoff91Check(scope, 100L, 500L)
            assertEquals(IdentityResult63.CANCELLED, check.take(scope, 400L, { true }) { window })
        }
        var allowed = true
        val check = Handoff91Check(scope, 100L, 500L)
        assertEquals(IdentityResult63.CANCELLED, check.take(scope, 400L, { allowed }) {
            allowed = false
            public
        })
    }

    @Test fun unknownWindowDuringSilenceInvalidatesEntirePreRollBeforeSpeech() {
        var visible = false
        val gate = CloudGate(frameAllowed = { visible })
        gate.frame(10.0, false, byteArrayOf(9)) { fail("unexpected silence") }
        visible = true
        repeat(5) { gate.frame(800.0, false, byteArrayOf(2)) { fail("stale pre-roll") } }
    }

    @Test fun aRecorderStillBeingConstructedMustCloseBeforeAuthorization() {
        var ticket: Handoff91.Ticket? = null
        val gate = Handoff91.audio
        var released = false
        try {
            Capture { it.run() }.useRecorder({
                ticket = gate.block()!!
                assertFalse(gate.confirm(ticket!!))
                Unit
            }, { released = true }) { fail("private recording started") }
            assertTrue(released)
            assertTrue(gate.confirm(ticket!!))
        } finally { gate.end(ticket) }
    }
}
