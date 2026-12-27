package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Voice61GateTest {
    private val gate = Voice61Gate()

    private fun hear(input: Voice61Gate.Input, words: String): Voice61Turn {
        assertTrue(gate.detect(input))
        return requireNotNull(gate.finish(input, words))
    }

    @Test fun correctionsWhilePausedCannotResumeOrApproveTheRevisedQuestion() {
        val first = hear(requireNotNull(gate.arm("old", false)), "Jednak jutro")
        assertEquals("correct", gate.resolve(first, "correct"))
        val paused = requireNotNull(gate.arm(null, true))
        val second = hear(paused, "Pojutrze rano")
        assertNull(gate.resolve(first, "resume"))
        assertTrue(gate.blocked)
        assertEquals("correct", gate.resolve(second, "correct"))
        assertNull(gate.resolve(second, "resume"))
        val resume = hear(requireNotNull(gate.arm(null, true)), "Wznów")
        assertEquals("resume", gate.resolve(resume, "resume"))
        val fresh = requireNotNull(gate.arm("new", false))
        assertNull(gate.arm("old", false))
        assertFalse(gate.detect(paused))
        val answer = hear(fresh, "Tak")
        for (old in listOf(first, second, resume)) assertNull(gate.resolve(old, "confirm"))
        assertTrue(gate.blocked)
        assertEquals("confirm", gate.resolve(answer, "confirm"))
        assertNull(gate.arm("new", false))
    }

    @Test fun statusKeepsOnlyTheSameUninterruptedQuestionOpen() {
        val status = hear(requireNotNull(gate.arm("first", false)), "Co teraz?")
        assertEquals("status", gate.resolve(status, "status"))
        val repeated = requireNotNull(gate.arm("first", false))
        assertTrue(gate.mute())
        val prompt = requireNotNull(gate.beginPrompt())
        val correction = requireNotNull(gate.propose(prompt, "Wybierz jutro"))
        assertEquals("correct", gate.resolve(correction, "correct"))
        assertNull(gate.arm("first", false))
        val next = requireNotNull(gate.arm("second", false))
        assertNull(gate.propose(prompt, "Wznów"))
        assertFalse(gate.detect(repeated))
        assertNull(gate.resolve(correction, "confirm"))
        assertEquals("reject", gate.resolve(hear(next, "Nie"), "reject"))
    }

    @Test fun contradictoryQuestionAndPauseCannotAuthorizeEitherAction() {
        for (op in listOf("resume", "confirm")) {
            val turn = hear(requireNotNull(gate.arm(op, true)), "Tak")
            assertFalse(gate.withdraw172(turn))
            assertEquals("unclear", gate.resolve(turn, op))
        }
    }
}
