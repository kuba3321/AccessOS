package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Voice61Prompt169Test {
    @Test fun onsetAfterAnIdleCheckWinsOverPromptAndRepeatedQuestion() {
        val gate=Voice61Gate()
        for(ticket in listOf(null,"first","again")) {
            val input=requireNotNull(gate.arm(ticket,false))
            repeat(28) { gate.checkedFrame(input) }
            assertFalse(gate.consideringSpeech())
            gate.onset(input,true)
            assertFalse(gate.holdWindow(progress=true))
            assertFalse(gate.holdWindow())
            assertNull(gate.arm("replacement",false))
            assertTrue(gate.detect(input))
            val heard=requireNotNull(gate.finish(input,"Co teraz?"))
            assertEquals(ticket,heard.pending)
            assertEquals("status",gate.resolve(heard,"status"))
            assertNull(gate.resolve(heard,"confirm"))
            assertTrue(gate.holdWindow())
            assertFalse(gate.detect(input))
        }
    }

    @Test fun anEarlierUtteranceCannotAnswerTheNextQuestionOrResumeAfterStop() {
        val gate=Voice61Gate()
        val prior=requireNotNull(gate.arm(null,false))
        gate.onset(prior,true)
        assertFalse(gate.holdWindow())
        assertTrue(gate.detect(prior))
        val early=requireNotNull(gate.finish(prior,"Tak"))
        assertEquals("unclear",gate.resolve(early,"confirm"))
        val paused=requireNotNull(gate.arm(null,true))
        assertTrue(gate.detect(paused))
        val resume=requireNotNull(gate.finish(paused,"Wznów"))
        assertEquals("resume",gate.resolve(resume,"resume"))
        val fresh=requireNotNull(gate.arm("new",false))
        assertNull(gate.resolve(early,"confirm"))
        assertTrue(gate.detect(fresh))
        val stop=requireNotNull(gate.finish(fresh,"Stop!"))
        assertTrue(emergencyVoice61(stop.text))
        gate.close()
        assertNull(gate.resolve(stop,"confirm"))
        assertNull(gate.arm("new",false))
    }

    @Test fun silenceBeforeQaClipDoesNotConsumeItsProgressGraceOrCreateSpeech() {
        val gate=Voice61Gate(synthetic=true)
        val input=requireNotNull(gate.arm(null,false))
        repeat(40) { gate.checkedFrame(input) }
        assertFalse(gate.justListening())
        assertTrue(gate.beginSample(input))
        assertFalse(gate.holdWindow(progress=true))
        gate.endSample(input,false)
        assertFalse(gate.justListening())
        assertTrue(gate.beginSample(input))
        gate.endSample(input,true)
        repeat(27) { gate.checkedFrame(input) }
        assertFalse(gate.holdWindow(progress=true))
        assertFalse(gate.consideringSpeech())
        gate.checkedFrame(input)
        assertTrue(gate.holdWindow(progress=true))
        assertFalse(gate.beginSample(input))
        assertFalse(gate.detect(input))
    }

    @Test fun qaSampleCannotHoldAWindowOpenOrClaimATerminalRead() {
        val gate=Voice61Gate(synthetic=true)
        val old=requireNotNull(gate.arm(null,false))
        assertTrue(gate.beginSample(old))
        assertTrue(gate.holdWindow())
        val fresh=requireNotNull(gate.arm(null,false))
        repeat(28) { gate.checkedFrame(fresh) }
        gate.endSample(old,true)
        assertFalse(gate.justListening())
        assertTrue(gate.beginSample(fresh))
        assertTrue(gate.settleRead())
        gate.endSample(fresh,true)
        assertFalse(gate.beginSample(fresh))
        gate.onset(fresh,true)
        assertFalse(gate.detect(fresh))
        assertNull(gate.arm("approval",false))
        assertNull(gate.arm(null,true))
    }
}
