package pl.accessos

import org.junit.Assert.*
import org.junit.Test

/** Only synthetic sample buffers. No device, service or network calls. */
class OwnerScribe106Test {
    private fun tone()=ShortArray(INPUT_RATE) { if(it%2==0)1600 else -1600 }

    @Test fun oneAudibleClipGetsPrerollAndConsumesTheOriginalBuffer() {
        val audio=tone()
        val clip=OwnerScribe106.prepare(audio)
        assertTrue(audio.all { it==0.toShort() })
        assertEquals(INPUT_RATE*3/2,clip.size)
        assertEquals(0,clip[0].toInt())
        assertEquals(1600,clip[INPUT_RATE/2].toInt())
        clip.fill(0)
    }

    @Test fun invalidSilentOrSplitRequestsNeverReachScribe() {
        for(audio in listOf(ShortArray(8),ShortArray(INPUT_RATE),ShortArray(INPUT_RATE*15+1),
                tone()+ShortArray(INPUT_RATE*2)+tone())) {
            assertTrue(runCatching { OwnerScribe106.prepare(audio) }.isFailure)
            assertTrue(audio.all { it==0.toShort() })
        }
    }

    @Test fun onlySafeCompleteSpeechCanBecomeTheGoal() {
        val gate=Privacy91()
        val lease=gate.permit()
        assertTrue(OwnerScribe106.safe(gate,lease,"A".repeat(4)))
        for(value in listOf(""," ","stop","poczekaj","A".repeat(2001),"AA\nBB","PIN 1234"))
            assertFalse(OwnerScribe106.safe(gate,lease,value))
        assertTrue(gate.end(gate.block()))
        assertFalse(OwnerScribe106.safe(gate,lease,"A".repeat(4)))
    }

    @Test fun correctionsUseTheShorterNavigationCommitWindow() {
        val clip=ShortArray(4*INPUT_RATE){1400}+ShortArray(INPUT_RATE*6/5)+tone()
        OwnerScribe106.prepare(clip.copyOf(),longTurn=true).fill(0)
        assertTrue(runCatching { OwnerScribe106.prepare(clip) }.isFailure)
    }
}
