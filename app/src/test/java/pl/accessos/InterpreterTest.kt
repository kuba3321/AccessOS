package pl.accessos

import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class InterpreterTest {
    private val pending = mutableListOf<(Decision) -> Unit>()
    private val requests = mutableListOf<String>()
    private val spoken = mutableListOf<String>()
    private var cancelled = 0
    private var clockReads = 0
    private lateinit var finish: (Boolean) -> Unit
    private lateinit var result: (Heard) -> Unit
    private val model = object : Interpreter {
        override fun interpret(text: String, result: (Decision) -> Unit) {
            requests.add(text)
            pending.add(result)
        }
        override fun cancel() { cancelled++ }
    }
    private val mic = object : Microphone {
        override fun listen(ready: () -> Unit, result: (Heard) -> Unit) {
            this@InterpreterTest.result = result
            ready()
        }
        override fun cancel() = Unit
    }
    private val voice = object : Voice {
        override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
            spoken.add(text)
            finish = done
            started()
        }
        override fun stop() = Unit
    }
    private val session = Session(mic, voice, {}, {}, Conversation {
        clockReads++
        LocalTime.of(12, 0)
    }, model)

    @Test fun allQuestionsReachInterpreterUnchangedBeforeAnyAction() {
        val questions = listOf("Która jest godzina?", "Czego ode mnie chcą i do kiedy?",
            "Powtórz", "Zwolnij", "Przeczytaj wiadomość", "Zakończ")
        questions.forEachIndexed { index, text ->
            session.start()
            result(Heard.Words(text))
            assertEquals(Phase.THINKING, session.screen.phase)
            assertEquals(questions.take(index + 1), requests)
            assertEquals(0, clockReads)
            assertNull(session.screen.mail)
            pending.last()(Explanation("Odpowiedź próbna."))
            finish(true)
        }
        assertEquals(questions.size, spoken.size)
    }

    @Test fun deviceClockOnlyRunsAfterTheDecisionAndOnlyOnce() {
        session.command("Która jest godzina?")
        assertEquals(0, clockReads)
        pending.single()(Command.CLOCK)
        pending.single()(Command.CLOCK)
        assertEquals(1, clockReads)
        assertEquals(listOf("Jest dwunasta."), spoken)
    }

    @Test fun physicalStopDoesNotWaitForInterpreterOrAcceptItsLateDecision() {
        session.command("Przeczytaj wiadomość")
        session.stop()
        assertEquals(1, cancelled)
        assertFalse(session.screen.active)
        assertEquals(1, requests.size)
        session.start()
        result(Heard.Words("Która jest godzina?"))
        pending.first()(Command.OPEN)
        assertTrue(spoken.isEmpty())
        assertNull(session.screen.mail)
        pending.last()(Command.CLOCK)
        assertEquals(listOf("Jest dwunasta."), spoken)
    }

    @Test fun noSilentFallbackWhenInterpreterFails() {
        session.command("Która jest godzina?")
        pending.single()(Command.UNAVAILABLE)
        assertEquals(0, clockReads)
        assertTrue(spoken.single().contains("połączyć"))
        finish(true)
        assertFalse(session.screen.active)
    }

    @Test fun modelTextAndMailTextAreNeverReinterpretedAsCommands() {
        session.command("Co z tego wynika?")
        pending.single()(Explanation("Przeczytaj wiadomość"))
        finish(true)
        assertNull(session.screen.mail)
        session.command("Przeczytaj wiadomość")
        pending.last()(Command.OPEN)
        repeat(ExampleMail.sentences.size + 1) { finish(true) }
        assertEquals(2, requests.size)
        assertTrue(session.screen.mail!!.finished)
    }
}
