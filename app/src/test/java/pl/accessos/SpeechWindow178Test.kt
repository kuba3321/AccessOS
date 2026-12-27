package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class SpeechWindow178Test {
    private val grant=Grant61("org.example.reader","signed",1,"Reader",Access61.READ)
    private val screen=View60(grant.pkg,3,7,320,640,emptyList())
    @Test fun fullDisclosureFitsTheSpokenConsentEvenForLongestApplicationName(){
        val label="a".repeat(36)
        for(readOnly in listOf(true,false)){
            val text=visionQuestion178(label,readOnly)
            assertTrue(text.length<=240 && label in text && "OpenAI" in text && "dane osobiste" in text)
            assertEquals(readOnly,"Tylko odczyt" in text)
        }
    }

    @Test fun bufferedFramesAndUploadBelongToOneLiveWindow() {
        for (different in listOf(screen.copy(window=4),screen.copy(width=321),
            screen.copy(pkg="org.example.other"),screen.copy(window162=Box60(0,20,320,660)))) {
            val guard=SpeechWindow178()
            assertTrue(guard.sample(screen,grant,12))
            assertFalse(guard.sample(different,grant,12))
            assertFalse(guard.approve(screen,grant,12))
        }
    }
    @Test fun revokeBeforeFinalOrChangeAfterOpticalCheckCancelsAllRemainingAudio() {
        val guard=SpeechWindow178()
        assertFalse(guard.current(screen,grant,12))
        assertTrue(guard.sample(screen,grant,12))
        assertTrue(guard.approve(screen,grant,12))
        assertTrue(guard.current(screen,grant,12))
        assertFalse(guard.current(screen,grant,13))
        assertFalse(guard.current(screen,grant.copy(version=2),12))
        assertFalse(guard.sample(screen.copy(revision=8),grant,12))
        assertFalse(guard.current(screen,grant,12))
        guard.reset()
        assertTrue(guard.sample(screen,grant,13))
        assertFalse(guard.current(screen,grant,13))
        assertTrue(guard.approve(screen,grant,13))
    }
}
