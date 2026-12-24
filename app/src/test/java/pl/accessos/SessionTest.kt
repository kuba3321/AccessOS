package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalTime

class SessionTest {
    private val signals = mutableListOf<Signal>()
    private val readings = mutableListOf<String>()
    private val completions = mutableListOf<(Boolean) -> Unit>()
    private val ready = mutableListOf<() -> Unit>()
    private val input = mutableListOf<(Heard) -> Unit>()
    private var stopped = 0
    private var cancelled = 0
    private val mic = object : Microphone {
        override fun listen(ready: () -> Unit, result: (Heard) -> Unit) {
            this@SessionTest.ready.add(ready)
            input.add(result)
        }
        override fun cancel() { cancelled++ }
    }
    private val voice = object : Voice {
        override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
            readings.add(text)
            started()
            completions.add(done)
        }
        override fun stop() { stopped++ }
    }
    private val session = Session(mic, voice, {}, { signals.add(it) }, Conversation { LocalTime.of(9, 0) })

    @Test fun stopDropsPendingDiagnosticEvenDuringNextRead() {
        lateinit var stale: (String) -> Unit
        session.diagnostic("Sieć") { stale = it }
        assertEquals(Phase.THINKING, session.screen.phase)
        session.stop()
        session.diagnostic("Dźwięk") { done -> done("Dzwonek jest wyciszony.") }
        stale("Stary wynik")
        assertEquals(listOf("Dzwonek jest wyciszony."), readings)
    }

    @Test fun readyMeansRealMicrophoneStarted() {
        session.start()
        assertEquals(listOf(Signal.PRESS), signals)
        assertEquals(Phase.STARTING, session.screen.phase)
        ready.first()()
        assertEquals(Signal.READY, signals.last())
        assertEquals(Phase.LISTENING, session.screen.phase)
    }

    @Test fun voiceAndTestButtonHaveSameResult() {
        session.start()
        ready.first()()
        input.first()(Heard.Words("Która jest godzina?"))
        completions.first()(true)
        session.command("godzina")
        assertEquals(listOf("Jest dziewiąta.", "Jest dziewiąta."), readings)
    }

    @Test fun stopBeforeReadyRejectsLateAudioAndSignals() {
        session.start()
        session.stop()
        ready.first()()
        input.first()(Heard.Words("czytaj"))
        assertEquals(1, cancelled)
        assertEquals(Signal.STOP, signals.last())
        assertEquals("Zatrzymano", session.screen.title)
        assertTrue(readings.isEmpty())
    }

    @Test fun oldResultsCannotAffectNewListeningSession() {
        session.start()
        ready.first()()
        session.stop()
        session.start()
        ready.last()()
        input.first()(Heard.Words("czytaj"))
        input.first()(Heard.Unavailable)
        assertEquals(Phase.LISTENING, session.screen.phase)
        assertTrue(readings.isEmpty())
        input.last()(Heard.Words("godzina"))
        assertEquals(listOf("Jest dziewiąta."), readings)
    }

    @Test fun stoppedReadingCannotQueueNextSentenceOrInterruptNewSpeech() {
        session.command("czytaj")
        session.stop()
        assertEquals(1, stopped)
        session.command("godzina")
        completions.first()(true)
        completions.first()(false)
        assertEquals(2, readings.size)
        assertEquals("09:00", session.screen.title)
        assertEquals(Phase.SPEAKING, session.screen.phase)
        assertFalse(Signal.FAULT in signals)
    }

    @Test fun onlyCompletedSentenceMayStartTheNextOne() {
        session.command("czytaj")
        assertEquals(1, readings.size)
        completions.first()(true)
        completions.first()(true)
        assertEquals(2, readings.size)
        for (i in 1..ExampleMail.sentences.size) completions[i](true)
        assertEquals(ExampleMail.sentences + "Koniec wiadomości.", readings)
        assertFalse(session.screen.active)
    }

    @Test fun leavingClearsMemoryAndCancelsWork() {
        session.command("czytaj")
        session.stop(background = true)
        completions.first()(true)
        session.command("powtórz")
        assertTrue(readings.last().contains("Nie mam"))
        assertEquals(2, readings.size)
    }

    @Test fun silenceUnclearAndUnavailableOfferRecovery() {
        listOf(Heard.Silence, Heard.Unclear, Heard.Unavailable).forEach {
            session.start()
            ready.last()()
            input.last()(it)
            completions.last()(true)
            assertEquals(Phase.ERROR, session.screen.phase)
            assertFalse(session.screen.active)
        }
        assertEquals(3, readings.distinct().size)
        session.start()
        assertEquals(Phase.STARTING, session.screen.phase)
    }

    @Test fun denialLinksToPermissionSettings() {
        session.denied()
        completions.last()(true)
        assertTrue(session.screen.settings)
        assertEquals(0, input.size)
    }

    @Test fun failedVoiceDoesNotRetryUsingTheBrokenEngine() {
        session.command("czytaj")
        completions.first()(false)
        assertEquals(Signal.FAULT, signals.last())
        assertEquals(1, readings.size)
        assertFalse(session.screen.active)
        session.start()
        assertEquals(Phase.STARTING, session.screen.phase)
    }

    @Test fun pressingDuringIntroStopsIt() {
        session.welcome()
        session.start()
        completions.first()(true)
        assertEquals("Zatrzymano", session.screen.title)
        assertTrue(input.isEmpty())
    }
}
