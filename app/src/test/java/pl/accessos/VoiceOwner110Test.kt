package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class VoiceOwner110Test {
    @Test fun retiredRecorderCannotConsumeASampleForANewWindow() {
        var pulls=0
        val clip=ShortArray(INPUT_RATE) { 200 }
        val feed=Voice61Pcm106 { pulls++; clip }
        val old=feed.open()
        val frame=ShortArray(INPUT_RATE/25)
        old.start()
        old.halt()
        old.close()
        assertTrue(runCatching { old.read(frame,0) }.isFailure)
        assertEquals(0,pulls)
        val next=feed.open()
        next.start()
        next.read(frame,0)
        assertEquals(1,pulls)
        next.close()
        assertTrue(clip.all { it.toInt()==0 })
    }

    @Test fun changingWindowWhileTakingPcmErasesTheClipAndDoesNotReplayIt() {
        var live=true
        var pulls=0
        val clip=ShortArray(INPUT_RATE) { 123 }
        val feed=Voice61Pcm106 { pulls++; live=false; clip }
        val source=feed.open { live }
        val frame=ShortArray(INPUT_RATE/25) { 34 }
        source.start()
        assertTrue(runCatching { source.read(frame,0) }.isFailure)
        assertTrue(frame.all { it.toInt()==0 })
        assertTrue(clip.all { it.toInt()==0 })
        source.close()
        live=true
        val next=feed.open()
        next.start()
        next.read(frame,0)
        next.close()
        assertEquals(1,pulls)
        assertTrue(frame.all { it.toInt()==0 })
    }

    @Test fun syntheticInputCannotRenewAnOldTurnOrAcquireAnActionTicket() {
        val gate=Voice61Gate(synthetic=true)
        val old=requireNotNull(gate.arm(null,false))
        assertNull(gate.arm("old approval",false))
        assertFalse(gate.detect(old))
        assertNull(gate.arm(null,true))
        assertNull(gate.beginPrompt())
        val input=requireNotNull(gate.arm(null,false))
        assertTrue(gate.detect(input))
        val turn=requireNotNull(gate.finish(input,"potwierdzam"))
        assertEquals("unclear",gate.resolve(turn,"confirm"))
    }

    @Test fun losingOverlapRetiresThatPromptAndLeavesThePausedInputAvailable() {
        var allowed=true
        val gate=Voice61Gate()
        val prompt=Voice63("Czytam ekran.",gate,{allowed}) { fail() }
        val evidence=requireNotNull(prompt.evidence)
        repeat(2) { evidence.hypothesis("wybierz sobotę") }
        allowed=false
        assertFalse(prompt.current())
        allowed=true
        assertFalse(prompt.offer("wybierz sobotę"))
        assertFalse(gate.blocked)
        assertNotNull(gate.arm(null,true))
    }

    @Test fun aDelayedLocalCorrectionCannotClaimANewerMutedWindow() {
        val gate=Voice61Gate()
        val stale=Voice63("Czytam ekran.",gate,{true}) { fail() }
        val evidence=requireNotNull(stale.evidence)
        repeat(2) { evidence.hypothesis("wybierz sobotę") }
        assertNotNull(gate.arm("another",false))
        assertTrue(gate.mute())
        assertFalse(stale.offer("wybierz sobotę"))
        assertFalse(gate.blocked)
    }
}
