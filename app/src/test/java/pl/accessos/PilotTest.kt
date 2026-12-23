package pl.accessos

import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class PilotTest {
    private data class Clip(val text: String, val start: () -> Unit, val done: (Boolean) -> Unit) {
        fun play() { start(); done(true) }
    }
    private val clips = mutableListOf<Clip>()
    private val signals = mutableListOf<Signal>()
    private var opened = 0
    private var closed = 0
    private var brokenStop = false
    private var brokenVoice = false
    private var voiceStops = 0
    private var brokenMic = false
    private var onRender: (Screen) -> Unit = {}
    private var onFeedback: (Signal) -> Unit = {}
    private val mic = object : Microphone {
        override fun listen(ready: () -> Unit, result: (Heard) -> Unit) {
            opened++
            if (brokenMic) error("test")
            ready()
        }
        override fun cancel() { closed++ }
    }
    private val voice = object : Voice {
        override fun stop() { voiceStops++; if (brokenStop) error("test") }
        override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
            if (brokenVoice) error("test")
            clips.add(Clip(text, started, done))
        }
    }
    private val proposals = mutableListOf<(Decision) -> Unit>()
    private val alarms = mutableListOf<() -> Unit>()
    private var disarmed = 0
    private var cancelled = 0
    private var brokenGateway = false
    private val gateway = object : ModelGateway {
        override fun propose(turn: Turn, result: (Decision) -> Unit) {
            if (brokenGateway) error("test")
            proposals.add(result)
        }
        override fun cancel() { cancelled++ }
    }
    private val deadline = Deadline { delay, expire ->
        assertEquals(8000L, delay)
        alarms.add(expire)
        return@Deadline { disarmed++ }
    }
    private var minutes = 0
    private fun create(engine: Interpreter = LocalPlanner) = Session(
        mic, voice, { onRender(it) }, { signals.add(it); onFeedback(it) },
        Conversation { LocalTime.of(12, minutes++) }, engine, deadline
    )

    @Test fun ambiguousNegationAsksWhereToResumeAndWaitsForANewTurn() {
        val session = create()
        session.command("czytaj")
        clips.single().play()
        session.stop()
        session.command("Nie, od początku.")
        clips.last().play()
        assertEquals("Od którego miejsca?", session.screen.title)
        assertFalse(session.screen.active)
        assertEquals(1, session.screen.mail!!.next)
        session.command("dalej")
        assertEquals(ExampleMail.sentences[1], clips.last().text)
    }

    @Test fun aNewClipMustConfirmAnEstablishedRouteBeforeAcknowledgement() {
        val route = TurnRoute()
        route.changed(setOf(5))
        val clip = ClipPlayback({ fail("bad start") }, { fail("bad finish") }, route)
        clip.routeChanged(emptySet())
        assertTrue(clip.missingRoute)
        clip.marker(8, 0) { if (clip.missingRoute) clip.cancel() }
        assertFalse(clip.active)
        val next = ClipPlayback({}, {}, route)
        assertFalse(next.routeChanged(setOf(5)))
        assertFalse(next.missingRoute)
    }

    @Test fun caseInflectionAndPronounOrderDoNotChangeTheRequestedOperation() {
        fun decision(words: String): Decision {
            val results = mutableListOf<Decision>()
            LocalPlanner.interpret(words) { results.add(it) }
            return results.single()
        }
        assertEquals(Command.RESTART, decision("Zacznij od początku tej wiadomości."))
        assertEquals(Command.SLOW, decision("Mogłabyś to przeczytać wolniej?"))
        assertEquals(Command.CLOCK, decision("Która teraz będzie godzina?"))
        assertEquals(Command.UNKNOWN, decision("Która będzie godzina za dwie godziny?"))
        assertEquals(Command.UNKNOWN, decision("Czytaj od początku tej wiadomości i ją prześlij."))
    }

    @Test fun queuedOrPartialAnswerIsNeverRepeatedEvenAfterLateCompletion() {
        val session = create()
        session.command("godzina")
        val first = clips.single()
        assertEquals(Playback.QUEUED, session.playback)
        session.stop()
        first.play()
        session.command("Powtórz")
        assertTrue(clips.last().text.contains("Nie mam"))
        clips.last().play()
        session.command("godzina")
        val previous = clips.last()
        previous.play()
        assertEquals(Playback.COMPLETED, session.playback)
        session.command("godzina")
        val interrupted = clips.last()
        interrupted.start()
        assertEquals(Playback.STARTED, session.playback)
        session.stop()
        interrupted.done(true)
        session.command("Powtórz")
        assertEquals(previous.text, clips.last().text)
        assertNotEquals(interrupted.text, clips.last().text)
        assertEquals(3, minutes)
    }

    @Test fun lateAlarmDoesNotInterruptNewTurnAndTimeoutDoesNotExecuteLateRead() {
        val session = create(gateway)
        session.command("Przeczytaj list")
        session.stop()
        session.command("Która jest godzina?")
        alarms.first()()
        proposals.first()(Command.OPEN)
        assertTrue(clips.isEmpty())
        alarms.last()()
        proposals.last()(Command.CLOCK)
        assertEquals(0, minutes)
        assertEquals(2, disarmed)
        assertEquals(2, cancelled)
        assertTrue(session.history().any { it.step == Step.TIMEOUT })
        clips.single().play()
        assertEquals("Brak odpowiedzi", session.screen.title)
        session.command("godzina")
        proposals.last()(Command.CLOCK)
        alarms.last()()
        assertEquals(1, minutes)
        assertEquals(3, disarmed)
    }

    @Test fun failuresNeverTriggerAnotherInterpreterAndDoNotLosePlace() {
        val session = create(gateway)
        session.command("czytaj")
        proposals.single()(Command.OPEN)
        clips.first().play()
        session.stop()
        brokenGateway = true
        session.command("godzina")
        clips.last().play()
        assertEquals(0, minutes)
        assertEquals(1, session.screen.mail!!.next)
        assertTrue(session.history().any { it.step == Step.FAULT })
        brokenGateway = false
        session.command("dalej")
        proposals.last()(Command.RESUME)
        assertEquals(ExampleMail.sentences[1], clips.last().text)
    }

    @Test fun permissionResultDoesNotStartCaptureOrInterruptAnExistingTurn() {
        val session = create()
        session.permissionGranted()
        assertEquals(0, opened)
        clips.single().play()
        session.start()
        session.permissionGranted()
        session.denied()
        assertEquals(Phase.LISTENING, session.screen.phase)
        assertEquals(1, opened)
        assertEquals(1, clips.size)
    }

    @Test fun stopInTheMiddleOfAnAdapterCallWins() {
        val session = create()
        onFeedback = { if (it == Signal.PRESS) session.stop() }
        session.start()
        onFeedback = {}
        onRender = { if (it.phase == Phase.STARTING) session.stop() }
        session.start()
        assertEquals(0, opened)
        onRender = { if (it.phase == Phase.LISTENING) session.stop() }
        session.start()
        assertFalse(Signal.READY in signals)
        onRender = { if (it.phase == Phase.THINKING) session.stop() }
        session.command("Przeczytaj wiadomość")
        assertTrue(clips.isEmpty())
        assertNull(session.screen.mail)
        onRender = { if (it.phase == Phase.ERROR) session.stop() }
        session.command("godzina")
        clips.single().done(false)
        assertFalse(Signal.FAULT in signals)
    }

    @Test fun failureOfAnAdapterDoesNotPreventCancellationOfOthers() {
        val session = create()
        brokenMic = true
        session.start()
        clips.single().play()
        assertEquals(1, opened)
        assertEquals(1, closed)
        assertEquals("Brak mikrofonu", session.screen.title)
        brokenVoice = true
        session.command("godzina")
        assertEquals(1, voiceStops)
        assertEquals(Playback.FAILED, session.playback)
        assertTrue(Signal.FAULT in signals)
        brokenStop = true
        val before = closed
        session.stop(true)
        assertEquals(before+1, closed)
        assertEquals(Screen(), session.screen)
        assertTrue(session.history().isEmpty())
    }

    @Test fun traceIsBoundedAndLateCallbacksCannotRepopulateItAfterLeaving() {
        val session = create(gateway)
        repeat(40) {
            session.command("Dane testowe")
            proposals.last()(Command.CLOCK)
            clips.last().play()
        }
        assertEquals(96, session.history().size)
        assertEquals(listOf(Step.INPUT, Step.PROPOSE, Step.DECISION, Step.QUEUE, Step.PLAY, Step.END),
            session.history().takeLast(6).map { it.step })
        assertFalse(session.history().toString().contains("Dane testowe"))
        session.stop(true)
        proposals.last()(Command.OPEN)
        assertTrue(session.history().isEmpty())
    }
}
