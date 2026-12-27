package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.Owner106.Scope

class OwnerDisclosure168Test {
    private val image=setOf(Scope.HYBRID149)

    @Test fun microphoneReviewAndLiveNoticeDescribeTheAdditionalChoice() {
        for(overlap in listOf(false,true)) {
            val mode=if(overlap) OwnerConsent106.Navigation.CORRECTIONS else OwnerConsent106.Navigation.COMMANDS
            for(text in listOf(OwnerConsent106.navigationConsent(overlap,"OpenAI"),
                OwnerConsent106.notice(true,false,mode))) {
                for(part in listOf("ElevenLabs Scribe","OpenAI","tej aplikacji","prywatn","STOP na pasku"))
                    assertTrue(part,text.contains(part))
                assertTrue(text.contains("Bez dodatkowej zgody"))
                assertFalse(text.contains(OwnerConsent106.NO_IMAGE))
            }
        }
    }

    @Test fun aSavedImageGrantAndAnActiveMicrophoneDoNotImplyCombinedAccess() {
        val old=OwnerConsent106.imageStatus168(image,microphone=true,voiceReady=true)
        assertTrue(old.contains("wstrzymany"))
        assertTrue(old.contains("osobną zgodę"))
        val repeat=OwnerConsent106.imageStatus168(image+Scope.REPEAT155,microphone=true,voiceReady=true)
        assertTrue(repeat.contains("wyłącz zgodę na kolejne zadania"))
        val combined=image+Scope.VOICE_IMAGE168
        val active=OwnerConsent106.imageStatus168(combined,microphone=true,voiceReady=true)
        for(part in listOf("sesj","OpenAI","Scribe","cofn","STOP"))assertTrue(part,active.contains(part))
        val inactive=OwnerConsent106.imageStatus168(combined,microphone=false,voiceReady=false)
        assertTrue(inactive.contains("wyłączony"))
        assertTrue(inactive.contains("zapisana"))
        assertFalse(inactive.contains("Scribe"))
        assertTrue(OwnerConsent106.imageStatus168(combined,microphone=true,voiceReady=false)
            .contains("wstrzymany"))
    }
}
