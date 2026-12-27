package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class VoiceContinuity101Test {
    @Test fun delayedPlaybackWaitsForFinalFrameAndCanBeCancelled() {
        val gate=PendingSpeech101()
        var plays=0
        gate.afterAnswer(5L,false) { plays++ }
        assertEquals(0,plays)
        gate.completed(5L)
        gate.completed(5L)
        assertEquals(1,plays)
        gate.afterAnswer(6L,false) { plays++ }
        gate.cancel()
        gate.completed(6L)
        gate.afterAnswer(7L,false) { plays++ }
        gate.completed(8L)
        gate.completed(7L)
        assertEquals(1,plays)
        gate.afterAnswer(9L,true) { plays++ }
        assertEquals(2,plays)
    }
    @Test fun onlyRejectedBeforeAnyAudioAndWithinTheSameConversation() {
        for (code in listOf(401,403,412,429,500,502,503)) {
            assertFalse(localSpeech101(MilaHttpFailure(code),false,false,true))
            val denied = MilaHttpFailure(code,true)
            assertEquals(code==502, localSpeech101(denied,false,false,true))
            assertFalse(localSpeech101(denied,true,false,true))
            assertFalse(localSpeech101(denied,false,true,true))
            assertFalse(localSpeech101(denied,false,false,false))
        }
        assertFalse(localSpeech101(java.io.IOException(),false,false,true))
        assertFalse(localSpeech101(IllegalArgumentException(),false,false,true))
    }
}
