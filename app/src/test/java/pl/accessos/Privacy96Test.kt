package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Privacy96Test {
    @Test fun changingModeCutsAudioBeforeStoppingWorkAndNeverRevivesOldRequests() {
        val gate=Privacy91()
        val before=gate.permit()
        val events=mutableListOf<String>()
        val transport=CloudTransport123(gate,before)
        transport.open({ Unit },{ events+="socket" },{ events+="cancel" })
        val lease=checkNotNull(gate.reserve(before) {
            events+="cut"
            assertFalse(gate.send(before) { error("queued frame") })
        })
        fun late()=VoicePrivacy96.receive(gate,before,"Podaj godzinę") { fail("late transcript") }
        assertTrue(VoicePrivacy96.change(gate,true,{
            events+="stop"
            assertTrue(transport.closed)
            assertFalse(late())
            assertNull(gate.reserve(gate.permit()) {})
        }) { local ->
            events+="save"
            assertNull(gate.permit())
            local
        })
        assertEquals(setOf("socket","cancel","cut"),events.take(3).toSet())
        assertEquals(listOf("stop","save"),events.drop(3))
        assertNull(gate.permit())
        assertFalse(VoicePrivacy96.change(gate,false,{ fail() }) { error("still draining") })
        lease.released()
        val offline=checkNotNull(gate.permit())
        assertFalse(late())
        assertTrue(VoicePrivacy96.change(gate,false,{}) { !it })
        assertFalse(gate.valid(offline))
        assertFalse(gate.send(before) { error("late commit") })
        assertFalse(late())
        assertNotNull(gate.permit())
    }

    @Test fun cannotChangeModeDuringAuthorizationOrReuseItsPredecessor() {
        val gate=Privacy91()
        val before=gate.permit()
        val ticket=checkNotNull(gate.block())
        assertTrue(gate.confirm(ticket))
        assertFalse(VoicePrivacy96.change(gate,false,{ fail() }) { error("unexpected write") })
        assertTrue(gate.ready(ticket))
        assertTrue(gate.end(ticket))
        assertFalse(gate.valid(before))
    }

    @Test fun failedPreferenceOrStopNeverGrantsOnlineAccess() {
        val gate=Privacy91()
        val old=gate.permit()
        val writes=mutableListOf<Boolean>()
        assertFalse(VoicePrivacy96.change(gate,false,{}) { writes+=it; it })
        assertEquals(listOf(false,true),writes)
        assertFalse(gate.valid(old))
        assertFalse(VoicePrivacy96.change(gate,false,{ error("stop") }) { writes+=it; true })
        assertEquals(listOf(false,true,true),writes)
        assertNull(gate.permit())
        val other=Privacy91()
        assertFalse(VoicePrivacy96.change(other,false,{}) { error("storage") })
        assertNull(other.permit())
    }

    @Test fun captionSilenceRejectsLateVoiceEvenWhileKeepingTheControllerPermit() {
        val gate=Privacy91()
        val before=gate.permit()
        val hold=checkNotNull(gate.silenceForCaption(before))
        assertTrue(gate.valid(before))
        assertFalse(VoicePrivacy96.receive(gate,before,"Podaj godzinę") { fail() })
        assertTrue(VoicePrivacy96.change(gate,true,{}) { it })
        val fresh=checkNotNull(gate.permit())
        hold.close()
        assertTrue(gate.valid(fresh))
        assertFalse(gate.valid(before))
    }

    @Test fun expiredDecoderAndTransportNeverSeeNextSession() {
        val audio=Privacy91()
        val before=audio.permit()
        var calls=0
        val secret="OTP 123456"
        val delayed={ VoicePrivacy96.receive(audio,before,secret){ calls++ } }
        val ticket=checkNotNull(audio.block())
        assertTrue(audio.confirm(ticket))
        assertFalse(delayed())
        assertFalse(audio.send(before){calls++;true})
        assertFalse(VoicePrivacy96.receive(audio,audio.permit(),"Opóźnienie"){calls++})
        audio.end(ticket)
        assertFalse(delayed())
        assertFalse(VoicePrivacy96.receive(audio,before,"Podaj godzinę"){calls++})
        assertEquals(0,calls)
        assertTrue(VoicePrivacy96.receive(audio,audio.permit(),"Podaj godzinę"){calls++})
    }

    @Test fun secretStoppedBeforeAnyConsumerAndNoPrivateTransport(){
        val audio=Privacy91()
        val local=MilaSession(online=true)
        val outputs=mutableListOf<String>()
        val marker="TEST-SENTINEL"
        for(q in listOf("PIN 4312","Hasło $marker","Kod weryfikacyjny 341 569",
            "Bearer $marker","token $marker","OTP 123456","moj@example.com")) {
            assertTrue(q,VoicePrivacy96.secret(q))
            assertNull(Capsule96.create(listOf(q))?.reminder)
            assertFalse(VoicePrivacy96.receive(audio,audio.permit(),q){ outputs+=it;local.begin(it) })
            assertFalse(VoicePrivacy96.external(q))
            assertFalse(Core80.allowed(q))
            val history=MilaContext70(true)
            history.played(1L,MilaExchange(q,"Pytanie"),emptyList())
            assertTrue(history.history.isEmpty())
            var opened=false
            val client=MilaClient(null){ opened=true;error("Network was opened") }
            assertTrue(runCatching{client.plan(q,emptyList(),listOf("local")){}}.exceptionOrNull() is IllegalArgumentException)
            assertFalse(opened)
        }
        assertTrue(outputs.isEmpty())
        assertTrue(local.history.isEmpty())
        assertFalse(VoicePrivacy96.online(true,true))
        assertFalse(VoicePrivacy96.online(false,false))
        assertTrue(VoicePrivacy96.online(false,true))
    }
}
