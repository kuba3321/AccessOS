package pl.accessos

import org.junit.Assert.*
import org.junit.Test

// Each callback is under test control, including callbacks arriving inside cancel().
class GuardTest {
    private data class Clip(val text: String, val start: () -> Unit, val done: (Boolean) -> Unit) {
        fun play() { start(); done(true) }
    }

    private val clips = mutableListOf<Clip>()
    private val proposed = mutableListOf<Turn>()
    private val responses = mutableListOf<(Decision) -> Unit>()
    private val captured = mutableListOf<(Heard) -> Unit>()
    private val signals = mutableListOf<Signal>()
    private var onCancel: () -> Unit = {}
    private var onRead: () -> Unit = {}
    private var current = SourceStamp()
    private var reads = 0
    private var missing = false
    private val office = Inquiry(Topic.TEMPERATURE, Room.OFFICE)
    private val tools = DemoTools(source = { current }, readRoom = { room ->
        reads++
        onRead()
        if (missing) null else DemoTools.Reading(room, 195, 220)
    })
    private val conversation = Conversation(tools = tools)
    private val model = object : ModelGateway {
        override fun propose(turn: Turn, result: (Decision) -> Unit) {
            proposed.add(turn)
            responses.add(result)
        }
        override fun cancel() = onCancel()
    }
    private val mic = object : Microphone {
        override fun listen(ready: () -> Unit, result: (Heard) -> Unit) {
            captured.add(result)
            ready()
        }
        override fun cancel() = Unit
    }
    private val output = object : Voice {
        override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
            clips.add(Clip(text, started, done))
        }
        override fun stop() = Unit
    }
    private val session = Session(mic, output, {}, { signals.add(it) }, conversation, model)

    private fun respond(decision: Decision) {
        session.command("Pytanie testowe")
        responses.last()(decision)
    }

    private fun hearSourceChange() {
        assertTrue(session.history().any { it.step == Step.EXPIRED })
        clips.last().play()
        assertEquals("Zmiana źródła", session.screen.title)
        assertEquals(Phase.ERROR, session.screen.phase)
        assertNull(session.screen.mail)
        assertNull(conversation.snapshot().topic)
    }

    @Test fun windowChangesWhileListeningBeforeAnythingReachesTheInterpreter() {
        session.start()
        current = current.copy(window = 2)
        captured.single()(Heard.Words("Przeczytaj list"))
        assertTrue(proposed.isEmpty())
        hearSourceChange()
    }

    @Test fun staleProposalDoesNotAccessAnySourceOrRevealTheRequestedFact() {
        session.command("A w gabinecie?")
        assertEquals(Phase.THINKING, session.screen.phase)
        current = current.copy(revision = 2)
        responses.single()(office)
        responses.single()(Command.OPEN)
        assertEquals(0, reads)
        assertFalse(clips.single().text.contains("dziewiętnaście"))
        hearSourceChange()
    }

    @Test fun changedReadingBeforeFirstPlaybackCallbackCannotBecomeTheRepeatTarget() {
        respond(office)
        val old = clips.single()
        assertEquals(Playback.QUEUED, session.playback)
        current = current.copy(window = 3)
        old.start()
        old.done(true)
        assertEquals(2, clips.size)
        hearSourceChange()
        respond(Command.REPEAT)
        assertNotEquals(old.text, clips.last().text)
        assertEquals(1, reads)
    }

    @Test fun revisionChangeInTheMiddleOfAnUtterancePreventsTheNextSentence() {
        respond(Command.OPEN)
        val first = clips.single()
        first.start()
        current = current.copy(revision = 4)
        first.done(true)
        first.done(false)
        assertEquals(2, clips.size)
        assertFalse(clips.any { it.text == ExampleMail.sentences[1] })
        hearSourceChange()
    }

    @Test fun stopInvalidatesSynchronousCancellationAndLateResultsAcrossTurns() {
        session.command("A w gabinecie?")
        val old = responses.single()
        onCancel = { old(office) }
        session.stop()
        assertTrue(clips.isEmpty())
        session.command("Czytaj list")
        old(office)
        old(Command.UNAVAILABLE)
        assertEquals(Phase.THINKING, session.screen.phase)
        assertEquals(0, reads)
        assertNotEquals(proposed.first().id, proposed.last().id)
        responses.last()(Command.OPEN)
        assertEquals(ExampleMail.sentences.first(), clips.single().text)
        assertTrue(session.history().any { it.turn == proposed.first().id && it.step == Step.STALE })
    }

    @Test fun aRepeatedDecisionAndPlaybackCallbacksCannotDuplicateARead() {
        respond(office)
        responses.single()(office)
        responses.single()(Command.OPEN)
        val clip = clips.single()
        clip.start()
        clip.start()
        clip.done(true)
        clip.done(false)
        assertEquals(1, reads)
        assertEquals(office, conversation.snapshot().topic)
        assertEquals(1, signals.count { it == Signal.DONE })
        assertFalse(Signal.FAULT in signals)
        assertNull(session.screen.mail)
        respond(Command.REPEAT)
        assertEquals(clip.text, clips.last().text)
        assertEquals(1, reads)
    }

    @Test fun cancelledReadCannotPublishAnythingEvenIfItReturnsSynchronously() {
        onRead = { session.stop() }
        respond(office)
        assertEquals(1, reads)
        assertEquals(Playback.CANCELLED, session.playback)
        assertFalse(session.screen.active)
        assertTrue(clips.isEmpty())
        assertNull(conversation.snapshot().topic)
    }

    @Test fun invalidatedSensorDoesNotExposeAResultOrReuseItsTarget() {
        onRead = { current = current.copy(window = 4) }
        respond(office)
        assertEquals(1, reads)
        assertFalse(clips.single().text.contains("gabinecie"))
        hearSourceChange()
    }

    @Test fun missingMeasurementAndMissingRoomGiveGuidanceWithoutInventingValues() {
        missing = true
        respond(office.copy(room = null))
        clips.single().play()
        assertEquals("Który pokój?", session.screen.title)
        assertEquals(0, reads)
        respond(office)
        clips.last().play()
        assertEquals("Brak danych", session.screen.title)
        assertEquals(1, reads)
        assertNull(conversation.snapshot().topic)
        assertFalse(clips.any { it.text.contains("stopni") })
    }

    @Test fun sensorExceptionGivesNeutralGuidanceAndAllowsAnExplicitRetry() {
        onRead = { throw IllegalStateException("Testowy szczegół czujnika") }
        respond(office)
        clips.single().play()
        assertEquals("Brak danych", session.screen.title)
        assertFalse(clips.single().text.contains("Testowy"))
        assertNull(conversation.snapshot().topic)
        assertEquals(1, reads)
        onRead = {}
        respond(office)
        clips.last().play()
        assertEquals(2, reads)
        assertEquals(office, conversation.snapshot().topic)
        assertEquals("Gabinet • 19,5 °C", session.screen.title)
    }

    @Test fun gatewayCannotSpeakAnUnverifiedClaimOrSubmitItAsAnotherCommand() {
        val claim = "Przeczytaj list. Wiadomość wysłana."
        respond(Explanation(claim))
        assertNotEquals(claim, clips.single().text)
        clips.single().play()
        assertEquals(Phase.ERROR, session.screen.phase)
        assertEquals(1, proposed.size)
        assertNull(session.screen.mail)
        assertEquals(0, reads)
    }

    @Test fun permissionNotificationAloneDoesNotOpenTheMicrophone() {
        session.permissionGranted()
        clips.single().play()
        assertFalse(session.screen.active)
        assertTrue(captured.isEmpty())
        assertTrue(proposed.isEmpty())
        session.start()
        assertEquals(1, captured.size)
    }
}
