package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Assistance95Test {
    @Test fun reminderAloneCannotAuthorizeRead() {
        assertFalse(Assistance95.mayRead95(true,false,true))
        assertFalse(Assistance95.mayRead95(true,true,false))
        assertFalse(Assistance95.mayRead95(false,true,true))
        assertTrue(Assistance95.mayRead95(true,true,true))
    }
    @Test fun unsupportedWaitDoesNotExtendTheDeadline() {
        for (invalid in listOf(null, "5", 0, -1, 3, 10, Int.MAX_VALUE)) {
            assertEquals(120_000L, Assistance95.delay(invalid))
        }
        assertEquals(60_000L, Assistance95.delay(1))
        assertEquals(120_000L, Assistance95.delay(2))
        assertEquals(300_000L, Assistance95.delay(5))
    }

    @Test fun oldPageCannotGrantConsentToNewPairing() {
        assertFalse(Assistance95.samePair(null, null))
        assertFalse(Assistance95.samePair("", ""))
        assertFalse(Assistance95.samePair("a", "b"))
        assertTrue(Assistance95.samePair("a", "a"))
    }

    @Test fun privateShortcutNeverFallsThroughToVoice() {
        assertEquals(Shortcut95.PANEL, Assistance95.route(true, true))
        assertEquals(Shortcut95.HIDE, Assistance95.route(true, false))
        assertEquals(Shortcut95.HIDE, Assistance95.route(false, true))
        assertEquals(Shortcut95.LIVE, Assistance95.route(false, false))
    }

    @Test fun onlyOfferApprovedActionsAfterRecorderRelease() {
        val owner = object : Panel95 {
            override var ready95 = false
            var read = true
            var focus = true
            override fun canContinue95() = read
            override fun canFocus95() = focus
            override fun continue95() = error("No automatic continuation")
            override fun focus95() = error("No automatic focus")
            override fun reminder95() = error("No automatic disclosure")
        }
        assertTrue(Assistance95.actions(owner).isEmpty())
        owner.ready95 = true
        assertEquals(listOf(Return95.READ, Return95.CHECK, Return95.FOCUS, Return95.REMIND), Assistance95.actions(owner))
        owner.read = false
        assertEquals(listOf(Return95.CHECK, Return95.FOCUS), Assistance95.actions(owner))
        owner.focus = false
        assertEquals(listOf(Return95.CHECK), Assistance95.actions(owner))
    }
}
