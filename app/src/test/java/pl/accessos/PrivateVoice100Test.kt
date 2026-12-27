package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PrivateVoice100Test {
    @Test fun revokingPermissionDuringSpeechDoesNotCommitOrReuseTheStream() {
        var allowed = true
        val gate = CloudGate(frameAllowed = { allowed })
        val sent = mutableListOf<Int>()
        fun tick(value: Byte, privateAudio: Boolean) =
            gate.frame(820.0, privateAudio, byteArrayOf(value)) { sent += it.single().toInt() }

        repeat(3) { tick(1, false) }
        assertTrue(gate.sending)
        allowed = false
        assertFalse("Do not commit a revoked utterance", tick(2, true))
        assertFalse(gate.sending)
        allowed = true
        repeat(4) { tick(3, false) }
        assertEquals(listOf(1, 1, 1), sent)
    }

    private class Ear(private val gate: Privacy91, private val cloud: Boolean) : MilaEar {
        var starts = 0
        var live = false
        lateinit var ready: () -> Unit
        lateinit var late: () -> Unit
        lateinit var recorder: Privacy91.Lease
        private var transport: Privacy91.Lease? = null
        override fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
            onFinal: (String) -> Unit, onError: () -> Unit) {
            starts++
            live = true
            val epoch = gate.permit()
            if (cloud) transport = checkNotNull(gate.reserve(epoch, ::stop))
            recorder = checkNotNull(gate.reserve(epoch, ::stop))
            ready = onReady
            late = { onReady(); onPartial("fragment"); onSpeech(); onFinal("spóźniona odpowiedź"); onError() }
        }
        override fun speaking(text: String?) { assertNull("Private text in microphone loop", text) }
        override fun stop() {
            live = false
            transport?.released()
            transport = null
        }
    }

    private class Fixture(cloud: Boolean) {
        val gate = Privacy91()
        val before = Ear(gate, cloud)
        val after = Ear(gate, cloud)
        var now = 0L
        val pending = ArrayDeque<() -> Unit>()
        var aborted = 0
        var current = true
        var reads = 0
        var callbacks = 0
        var opened = 0
        var returned = 0
        var tap: (() -> Unit)? = null
        var prompt: ((Boolean) -> Unit)? = null
        var audible = true
        var unavailable = false
        val local = object : Voice {
            override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
                if (unavailable) error("No audio route")
                if (audible) started()
                prompt = done
            }
            override fun stop() = Unit
        }
        val input = PrivateVoice100(gate, before, { opened++; after }, { now },
            { _, action -> pending.addLast(action) }, { aborted++ })

        fun start() = input.start({ callbacks++ }, { callbacks++ }, { callbacks++ },
            { callbacks++ }, { callbacks++ })
        fun protect() = input.protect({ current }) { reads++ }
        fun finish() = input.finish(local, "Mikrofon wyłączony.", { tap = it }) { returned++; start() }
        fun release() {
            assertTrue("Recorder still live during private step", !before.live && gate.permit() == null)
            before.recorder.released()
            assertTrue("A pending release must be checked", pending.isNotEmpty())
            pending.removeFirst()()
        }
        fun awaitTap() {
            start()
            protect()
            release()
            finish()
            checkNotNull(prompt)(true)
        }
    }

    @Test fun privateReadWaitsForReleaseAndOnlyNewTapReopensEitherRecorder() {
        for (cloud in listOf(false, true)) with(Fixture(cloud)) {
            start()
            val old = gate.permit()
            protect()
            assertFalse(before.live)
            assertFalse(gate.send(old) { fail("old PCM"); true })
            assertNull(gate.permit())
            before.late()
            assertEquals(0, reads)
            release()
            assertEquals(1, reads)
            input.speaking("Prywatna lektura")
            finish()
            assertNull(tap)
            checkNotNull(prompt)(true)
            now = 5_000L
            pending.toList().forEach { it() }
            start()
            before.late()
            assertEquals(0, callbacks)
            assertNull(gate.permit())
            assertEquals(1, before.starts)
            assertEquals(0, opened)
            val press = checkNotNull(tap)
            press()
            press()
            before.late()
            assertEquals(0, callbacks)
            assertEquals(1, opened)
            assertEquals(1, returned)
            assertEquals(1, after.starts)
            after.ready()
            assertEquals(1, callbacks)
            assertFalse(gate.valid(old))
            assertEquals(0, aborted)
        }
    }

    @Test fun stopAndRevocationInvalidateDelayedReleasePromptAndConfirmation() {
        for (stop in listOf(false, true)) for (stage in 0..2) with(Fixture(true)) {
            start()
            protect()
            if (stage > 0) { release(); finish() }
            if (stage > 1) checkNotNull(prompt)(true)
            if (stop) input.stop() else current = false
            if (stage == 0) release()
            prompt?.invoke(true)
            tap?.invoke()
            before.late()
            pending.toList().forEach { it() }
            assertEquals(if (stage == 0) 0 else 1, reads)
            assertEquals(0, callbacks)
            assertEquals(0, opened)
            assertEquals(0, returned)
            if (stop) assertNotNull(gate.permit()) else assertEquals(1, aborted)
        }
    }

    @Test fun timeoutAndFailedPromptNeverResumeOrOpenTheMicrophone() {
        with(Fixture(false)) {
            start()
            protect()
            now += 3_000
            release()
            assertEquals(1, aborted)
            assertEquals(0, reads)
        }
        with(Fixture(true)) {
            start()
            protect()
            release()
            finish()
            checkNotNull(prompt)(false)
            checkNotNull(prompt)(true)
            assertNull(tap)
            assertEquals(1, aborted)
            assertEquals(0, opened)
        }
    }

    @Test fun aTapFromAnEarlierReadCannotAuthorizeALaterRead() {
        with(Fixture(true)) {
            awaitTap()
            val old = checkNotNull(tap)
            old()
            protect()
            after.recorder.released()
            pending.toList().forEach { it() }
            finish()
            checkNotNull(prompt)(true)
            old()
            assertNull(gate.permit())
            assertEquals(1, opened)
            assertEquals(1, returned)
        }
    }

    @Test fun delayedTransportAndAccountChangeDuringReading() {
        with(Fixture(true)) {
            val account = Epoch90()
            val original = account.now()
            val socket = checkNotNull(gate.reserve(gate.permit()) {})
            start()
            input.protect({ original.current }) { reads++ }
            release()
            assertEquals(0, reads)
            socket.released()
            pending.removeFirst()()
            assertEquals(1, reads)
            assertTrue(input.ready)
            account.advance()
            assertFalse(input.ready)
            pending.removeFirst()()
            assertEquals(1, aborted)
            finish()
            assertNull(prompt)
            assertNull(tap)
            assertEquals(0, opened)
        }
    }

    @Test fun failureAfterAsynchronousReleaseClosesWithoutStartingAnotherInput() {
        with(Fixture(false)) {
            start()
            input.protect({ true }) { error("Unavailable reader") }
            val result = runCatching { release() }
            assertTrue("A reader failure must not escape onto the UI thread", result.isSuccess)
            assertEquals(1, aborted)
            assertNotNull(gate.permit())
            assertEquals(0, opened)
            assertEquals(0, returned)
        }
    }

    @Test fun pausedMcpSpeechRequiresLiveReaderBeforeChunksReturnToPlayback() {
        val epoch=Epoch90()
        val mail=epoch.now()
        val chunks=listOf("Fikcyjna poczta.")
        val paused=MilaBookmark.Local(chunks,setOf(Wire100.GMAIL),null)
        var current=true
        var calls=0
        fun replay(reader:()->Boolean)=paused.replay104(mail,{current}) {
            assertSame(mail,it)
            calls++
            reader()
        }
        assertNull(paused.replay104(null,{true}){error("no grant")})
        assertNull(replay{false})
        assertNull(replay{throw java.io.IOException()})
        assertEquals(chunks,replay{true})
        assertNull(replay{current=false;true})
        assertNull(replay{error("stopped")})
        current=true
        assertNull(replay{epoch.advance();true})
        assertNull(replay{error("expired")})
        assertEquals(5,calls)
        val local=MilaBookmark.Local(chunks,setOf("agenda"),null)
        assertEquals(chunks,local.replay104(null,{true}){error("local")})
    }

    @Test fun privateReadAndMixedDeviceResultKeepPrivateContentsOutOfHistoryAndMeasurements() {
        val mailbox = "próba poczty z fikcyjnym nadawcą"
        val session = MilaSession(online = true)
        val id = session.begin("Co przyszło?")
        session.event(id, MilaFrame("daily", "mail|search|0|test"), listOf("local"))
        session.event(id, MilaFrame("done"), listOf("local"))
        val bookmark = MilaBookmark()
        bookmark.pausePrivate(listOf(mailbox), setOf("gmail_read"), null)
        assertTrue(bookmark.take().isEmpty())
        assertNull(bookmark.takePrivate { false })
        assertNull(bookmark.takePrivate { true })
        assertTrue(session.played(id))
        assertTrue(session.history.isEmpty())
        val phone = MilaMemory()
        val native = phone.prepare("now.time") { "Jest szósta." }
        val mixed = ReadResults70(listOf(LocalEvidence70(mailbox, true),
            LocalEvidence70("Jest szósta.", true, native)))
        val candidate = checkNotNull(mixed.measurements())
        assertEquals(mapOf("time" to "Jest szósta."), candidate.measurements)
        assertTrue(candidate.speech.isEmpty())
    }

    @Test fun noGestureBeforeAudibleNoticeOrWhenLocalVoiceFailsToStart() {
        for (error in listOf(false, true)) with(Fixture(true)) {
            start()
            protect()
            release()
            unavailable = error
            audible = false
            val result = runCatching { finish() }
            assertTrue("Local voice failure must close the conversation", result.isSuccess)
            prompt?.invoke(true)
            assertNull(tap)
            assertEquals(1, aborted)
            assertEquals(0, opened)
        }
    }
}
