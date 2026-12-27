package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Voice61Test {
    @Test fun visualCheckMustFinishWithinTheOriginalClaimAndOnlyOnce() {
        var now=100L
        val claim=VoiceClaim171 { now }
        now+=4_999
        assertTrue(claim.reply(true) { true })
        assertFalse(claim.reply(true) { error("duplicate response") })
        assertTrue(claim.await())
        val blocked=VoiceClaim171 { now }
        assertFalse(blocked.reply(true) { now+=5_000; true })
        assertFalse(blocked.await())
        val missed=VoiceClaim171 { now }
        now+=5_000
        assertFalse(missed.await())
        assertFalse(missed.reply(true) { error("late inspection") })
    }

    @Test fun cancellationAndWindowChangesDiscardTheWholePreRoll() {
        for(reason in listOf("private","window","stop","expired","failed")) {
            var now=100L
            val claim=VoiceClaim171 { now }
            val gate=CloudGate {
                claim.reply(reason!="private") {
                    when(reason) {
                        "window" -> false
                        "stop" -> { claim.cancel(); true }
                        "failed" -> error("window unavailable")
                        "expired" -> { now+=5_000; true }
                        else -> true
                    }
                }
                claim.await()
            }
            repeat(8) { gate.frame(800.0,false,byteArrayOf(1)) { fail("unexpected transmission") } }
            assertFalse(gate.sending)
            assertFalse(claim.reply(true) { error("stale authorization") })
        }
    }

    @Test fun aFreshVisualCheckPreservesTheBufferedFramesInOrder() {
        var now=0L
        val sent=mutableListOf<Int>()
        val gate=CloudGate {
            assertTrue(sent.isEmpty())
            val claim=VoiceClaim171 { now }
            now+=4_100
            assertTrue(claim.reply(true) { true })
            claim.await()
        }
        repeat(7) { i ->
            gate.frame(if(i<3) 0.0 else 800.0,false,byteArrayOf(i.toByte())) { sent+=it.single().toInt() }
        }
        assertEquals((0..6).toList(),sent)
    }

    @Test fun onlyAVisibleConsentedSessionCanHandOverTheMicrophone() {
        fun allowed(visible: Boolean = true, consent: Boolean = true, mic: Boolean = true,
            unlocked: Boolean = true, scribe: Boolean = true) =
            Voice61Limits.mayOpen(visible, consent, mic, unlocked, scribe)
        assertTrue(allowed())
        assertFalse(allowed(visible = false))
        assertFalse(allowed(consent = false))
        assertFalse(allowed(mic = false))
        assertFalse(allowed(unlocked = false))
        assertFalse(allowed(scribe = false))
    }

    @Test fun noDeadlineExtendsTheWholeSessionOrSurvivesItsEnd() {
        var now = 13L
        val limits = Voice61Limits { now }
        assertFalse(limits.live())
        limits.begin()
        assertTrue(limits.live())
        now += 149_999
        assertTrue(limits.live())
        limits.begin()
        now++
        assertFalse(limits.live())
        limits.begin()
        assertFalse(limits.live())
    }

    @Test fun detectorAndMuteCannotBothWin() {
        repeat(30) {
            val gate = Voice61Gate()
            val input = gate.arm(null, false)!!
            var detected = false
            val worker = kotlin.concurrent.thread { detected = gate.detect(input) }
            val muted = gate.mute()
            worker.join()
            assertNotEquals(detected, muted)
            assertEquals(detected, gate.blocked)
        }
    }

    @Test fun gateFreezesBeforePreRollAndRejectsLateAudio() {
        val events = mutableListOf<String>()
        val gate = CloudGate { events.add("freeze"); true }
        repeat(5) { gate.frame(0.0, false, byteArrayOf()) { fail() } }
        repeat(4) { gate.frame(440.0, false, byteArrayOf()) { events.add("audio") } }
        assertEquals(listOf("freeze") + List(7) { "audio" }, events)
        val stale = CloudGate { false }
        repeat(4) { stale.frame(440.0, false, byteArrayOf()) { fail("Nieaktualne audio") } }
        assertFalse(stale.sending)
    }

    @Test fun muteInvalidatesSamplesAndCapturesCannotInterruptEachOther() {
        val gate = Voice61Gate()
        val previous = gate.arm(null, false)!!
        assertTrue(gate.mute())
        val next = gate.arm("A", false)!!
        assertFalse(gate.detect(previous))
        assertTrue(gate.detect(next))
        assertTrue(gate.blocked)
        assertFalse(gate.mute())
        assertNull(gate.arm("B", false))
        assertNull(gate.finish(previous, "tak"))
        val turn = gate.finish(next, "Jasne, zgadzam się.")!!
        assertEquals("A", turn.pending)
        assertTrue(gate.blocked)
        assertNull(gate.finish(next, "powtórka"))
        assertEquals("confirm", gate.resolve(turn, "confirm"))
        assertFalse(gate.blocked)
        assertNull(gate.resolve(turn, "confirm"))
    }

    @Test fun pendingConsentIsSingleUseEvenForSameTextAndIdentifier() {
        val gate = Voice61Gate()
        val first = turn(gate, "A")
        assertEquals("status", gate.resolve(first, "status"))
        val current = turn(gate, "A")
        assertNull(gate.resolve(first, "confirm"))
        assertTrue(gate.blocked)
        assertEquals("reject", gate.resolve(current, "reject"))
        val final = turn(gate, "B")
        gate.close()
        assertNull(gate.resolve(final, "confirm"))
        assertNull(gate.arm(null, false))
    }

    @Test fun modelMayNotInventPermissionOrResumeWhenNotPaused() {
        fun action(request: String, pending: String? = null, paused: Boolean = false, text: String = "Głos"): String? {
            val gate = Voice61Gate()
            return gate.resolve(turn(gate, pending, paused, text), request)
        }
        assertEquals("unclear", action("confirm"))
        assertEquals("unclear", action("reject"))
        assertEquals("unclear", action("confirm", " ", false))
        assertEquals("unclear", action("confirm", "A", true))
        assertEquals("unclear", action("resume"))
        assertEquals("unclear", action("confirm", "A", text = ""))
        assertEquals("unclear", action("click", "A"))
        assertEquals("resume", action("resume", paused = true))
        for (intent in listOf("pause", "status", "correct", "cancel", "unclear"))
            assertEquals(intent, action(intent))
    }

    @Test fun withdrawalRequiresTheCurrentStandaloneUtteranceAndKeepsDispatchBlocked() {
        for(paused in listOf(false,true)) {
            val gate=Voice61Gate()
            val current=turn(gate,null,paused,"Cofnij dostęp")
            assertFalse(gate.withdraw172(Voice61Turn(current.text,null,paused)))
            assertTrue(gate.blocked)
            assertTrue(gate.withdraw172(current))
            assertTrue(gate.blocked)
            assertFalse(gate.withdraw172(current))
            assertNull(gate.resolve(current,"resume"))
            assertNull(gate.arm(null,false))
        }
        val asking=Voice61Gate()
        assertFalse(asking.withdraw172(turn(asking,"a")))
        val echo=Voice61Gate()
        assertFalse(echo.withdraw172(echo.propose(echo.beginPrompt()!!,"Cofnij dostęp")!!))
        val stopped=Voice61Gate()
        val late=turn(stopped,null)
        stopped.close()
        assertFalse(stopped.withdraw172(late))
        val ordinary=Voice61Gate()
        assertEquals("unclear",ordinary.resolve(turn(ordinary,null),"broad_revoke172"))
    }

    @Test fun stopInvalidatesPendingVoiceBeforeAnyFinalOrLateDetector() {
        val gate = Voice61Gate()
        val input = gate.arm("A", false)!!
        assertNull(gate.finish(input, "tak"))
        gate.close()
        assertFalse(gate.detect(input))
        assertNull(gate.finish(input, "tak"))
    }

    @Test fun onlyEmergencyStopCanBypassModel() {
        assertTrue(emergencyVoice61(" STOP! "))
        for (text in listOf("anuluj", "potwierdzam", "pauza", "nie stop", "Co to znaczy stop?", "stop, jednak nie"))
            assertFalse(emergencyVoice61(text))
    }

    private fun turn(gate: Voice61Gate, pending: String?, paused: Boolean = false, text: String = "Tak"): Voice61Turn {
        val capture = gate.arm(pending, paused)!!
        assertTrue(gate.detect(capture))
        return gate.finish(capture, text)!!
    }
}
