package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ReadOnset142Test {
    private class Capture {
        val gate = Voice61Gate()
        val input = requireNotNull(gate.arm(null,false))
        val sent = mutableListOf<ByteArray>()
        val cloud = CloudGate(onset={ gate.onset(input,it) },beforeSend={ gate.detect(input) })

        fun frame(high:Boolean,privateAudio:Boolean=false) {
            // 40 ms of 16 kHz signed little-endian PCM, silence or alternating +/-1024.
            val pcm = ByteArray(1280)
            if (high) for (i in 1 until pcm.size step 2) pcm[i] = (if (i%4==1) 4 else -4).toByte()
            cloud.frame(if (high) 1024.0 else 0.0,privateAudio,pcm) {
                assertTrue(gate.blocked)
                sent.add(it)
            }
        }
    }

    @Test fun onlyAnUnfinishedVoicedRunDefersTheReadUntilDetection() {
        for (prior in 1..3) {
            val c = Capture()
            c.frame(false)
            repeat(prior) { c.frame(true) }
            assertEquals(prior==3,c.gate.settleRead())
            if (prior<3) {
                assertFalse(c.gate.blocked)
                assertTrue(c.sent.isEmpty())
            }
            repeat(3-prior) { c.frame(true) }
            assertTrue(c.cloud.sending)
            assertTrue(c.gate.blocked)
            assertTrue(c.gate.settleRead())
            assertEquals(4,c.sent.size)
            assertTrue(c.sent.first().all { it==0.toByte() })
            assertFalse(c.gate.detect(c.input))
        }
    }

    @Test fun speechStartingAfterASilentSettlementCannotReleaseAnyBufferedPcm() {
        val c = Capture()
        repeat(4) { c.frame(false) }
        assertTrue(c.gate.settleRead())
        repeat(6) { c.frame(true) }
        assertFalse(c.cloud.sending)
        assertTrue(c.sent.isEmpty())
        assertFalse(c.gate.detect(c.input))
    }

    @Test fun aBreakEndsTheOldCandidateEvenBeforeTheMainThreadChecksAgain() {
        for (privateAudio in listOf(false,true)) {
            val c = Capture()
            repeat(2) { c.frame(true) }
            assertFalse(c.gate.settleRead())
            c.frame(false,privateAudio)
            repeat(5) { c.frame(true) }
            assertTrue(c.gate.settleRead())
            assertFalse(c.cloud.sending)
            assertTrue(c.sent.isEmpty())
            assertFalse(c.gate.detect(c.input))
        }
    }

    @Test fun audioOnsetAndMainThreadSettlementAgreeOnWhoWon() {
        repeat(12) {
            val gate = Voice61Gate()
            val input = requireNotNull(gate.arm(null,false))
            val audio = kotlin.concurrent.thread { gate.onset(input,true) }
            val settled = gate.settleRead()
            audio.join()
            assertEquals(!settled,gate.detect(input))
        }
    }

    @Test fun muteAndStopInvalidateAnOnsetAndLateFramesCannotAlterANewInput() {
        val gate = Voice61Gate()
        val old = requireNotNull(gate.arm(null,false))
        gate.onset(old,true)
        assertFalse(gate.settleRead())
        assertTrue(gate.mute())
        gate.onset(old,true)
        assertFalse(gate.detect(old))
        val silent = requireNotNull(gate.arm(null,false))
        gate.onset(old,true)
        assertTrue(gate.settleRead())
        assertFalse(gate.detect(silent))
        val fresh = requireNotNull(gate.arm(null,false))
        gate.onset(fresh,true)
        gate.onset(old,false)
        assertFalse(gate.settleRead())
        assertTrue(gate.detect(fresh))

        val c = Capture()
        repeat(2) { c.frame(true) }
        assertFalse(c.gate.settleRead())
        c.gate.close()
        c.frame(true)
        assertFalse(c.gate.detect(c.input))
        assertTrue(c.sent.isEmpty())
        assertNull(c.gate.arm(null,false))
    }
}
