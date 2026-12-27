package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class CloudGateTest {
    @Test fun negotiatedDictationWaitsThroughAnIntraTurnPause() {
        val gate = CloudGate(longTurn = true)
        fun tick(level: Double) = gate.frame(level, false, byteArrayOf(1)) {}
        repeat(300) { assertFalse(tick(900.0)) }
        repeat(40) { assertFalse(tick(10.0)) }
        repeat(100) { assertFalse(tick(900.0)) }
        repeat(45) { assertFalse(tick(10.0)) }
        assertTrue(tick(10.0))
    }

    @Test fun longTurnLimitDoesNotSendOrCommitAnExtraFrame() {
        val gate = CloudGate(longTurn = true)
        var sent = 0
        fun tick() = gate.frame(900.0, false, byteArrayOf(1)) { sent++ }
        repeat(3000) { assertFalse(tick()) }
        assertEquals(3000, sent)
        assertThrows(IllegalStateException::class.java) { tick() }
        assertEquals(3000, sent)
    }

    @Test fun extendedTranscriptLimitPreservesTheExactTurnAndRejectsControlCharacters() {
        val text = "ą".repeat(2000)
        assertFalse(transcriptFits101(text, false))
        assertTrue(transcriptFits101(text, true))
        assertFalse(transcriptFits101(text + "a", true))
        assertFalse(transcriptFits101("A\u202eB", true))
        assertFalse(transcriptFits101("A\uD800B", true))
    }

    @Test fun sentenceBreakWithOneFrameOfJitterPreservesTheFollowingRestriction(){
        val gate=CloudGate()
        fun tick(level:Double)=gate.frame(level,false,byteArrayOf(1)){}
        repeat(64){assertFalse(tick(900.0))}
        repeat(21){assertFalse(tick(10.0))}
        repeat(22){assertFalse(tick(900.0))}
        repeat(23){assertFalse(tick(10.0))}
        assertTrue(tick(10.0))
    }
    @Test fun noAudioBeforeSpeechOrDuringPrivatePlayback() {
        val gate = CloudGate()
        val sent = mutableListOf<Int>()
        fun tick(high: Boolean, private: Boolean=false) =
            gate.frame(if (high) 1200.0 else 10.0, private, byteArrayOf(if(private) 3 else 1)) { sent += it[0].toInt() }
        repeat(30) { tick(false) }
        repeat(20) { tick(true,true) }
        assertTrue(sent.isEmpty())
        repeat(18) { tick(false) }
        repeat(14) { tick(true) }
        assertTrue(sent.size >= 14)
        assertFalse(3 in sent)
        repeat(9) { assertFalse(tick(false)) }
        assertTrue((1..12).any { tick(false) })
    }

    @Test fun newSpeechCanContinuePastAnUnisolatedEchoTail() {
        fun accept(utterance: String, extra:Int):String? {
            val dialog=MilaDialog({},{}).apply { cloudMode=true }
            repeat(4) { dialog.frame(600.0,"Światło rozdziela się na kolory.",false,null,false){""} }
            repeat(extra) { dialog.frame(600.0,null,false,null,false){""} }
            return dialog.cloudFinal(utterance)
        }
        val fresh="Czy w telefonie działa teraz Bluetooth?"
        assertEquals(fresh,accept(fresh,35))
        assertNull(accept(fresh,7))
        assertNull(accept("Światło rozdziela się na kolory.",35))
        assertNull(accept("Mila, światło rozdziela się na kolory.",35))
    }
    @Test fun isolatedImpulseCannotSendAudio() {
        val gate = CloudGate()
        repeat(50) { gate.frame(if(it==7) 700.0 else 22.0,false,byteArrayOf(1)){fail()} }
    }
}
