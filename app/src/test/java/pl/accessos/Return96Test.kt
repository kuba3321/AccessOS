package pl.accessos

import android.service.voice.VoiceInteractionSession
import org.junit.Assert.*
import org.junit.Test

class Return96Test {
    private val owner = object : Panel95 {
        override var ready95 = true
        var returns = 0
        var accepted = true
        override fun trustedReturn96(): Boolean {
            returns++
            return accepted
        }
        var lost = false
        override fun needsClarification96() = lost
        override fun canContinue95() = true
        override fun canFocus95() = true
        override fun continue95() = error("No read from choice list")
        override fun focus95() = error("No focus from choice list")
        override fun reminder95() = error("No disclosure from choice list")
    }

    @Test fun lostDetailsPreventReplayingTheOldRequest() {
        owner.lost = true
        assertEquals(listOf(Return95.CHECK, Return95.FOCUS), Assistance95.actions(owner))
        assertTrue(Assistance95.instruction(owner).contains("doprecyz", ignoreCase = true))
    }

    @Test fun onlyAnUnambiguousSystemInvocationCanSkipThePanel() {
        val gesture = VoiceInteractionSession.SHOW_SOURCE_ASSIST_GESTURE
        val key = VoiceInteractionSession.SHOW_SOURCE_PUSH_TO_TALK
        val caller = VoiceInteractionSession.SHOW_SOURCE_APPLICATION
        for (flags in listOf(null, 0, caller, caller or gesture, key or caller, key or gesture,
            gesture or 0x40000000, VoiceInteractionSession.SHOW_SOURCE_ACTIVITY)) {
            assertFalse(Assistance95.systemReturn96(owner, flags, 36))
        }
        assertFalse(Assistance95.systemReturn96(owner, gesture, 33))
        owner.ready95 = false
        assertFalse(Assistance95.systemReturn96(owner, gesture, 36))
        assertEquals(0, owner.returns)
        owner.ready95 = true
        assertTrue(Assistance95.systemReturn96(owner, gesture or VoiceInteractionSession.SHOW_WITH_ASSIST, 34))
        assertTrue(Assistance95.systemReturn96(owner, key, 36))
        owner.accepted = false
        assertFalse(Assistance95.systemReturn96(owner, gesture, 36))
        assertEquals(3, owner.returns)
    }

    @Test fun pendingOrActivePanelPreventsASecondGestureFromStartingARead() {
        var active: (() -> Unit)? = null
        var launched = 0
        fun enter(flags: Int?) = Assistance95.return96(owner, active, flags, 36) {
            active = it
            launched++
        }
        enter(null)
        enter(VoiceInteractionSession.SHOW_SOURCE_ASSIST_GESTURE)
        active = {}
        enter(null)
        enter(VoiceInteractionSession.SHOW_SOURCE_PUSH_TO_TALK)
        assertEquals(1, launched)
        assertEquals(0, owner.returns)
    }
}
