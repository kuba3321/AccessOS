package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class NavigationRecorder169Test {
    @Test fun delayedNavigationOpenChecksTheOriginalInputAndCurrentWindowBeforeHardware() {
        var opens = 0
        val open: () -> MilaInput = {
            opens++
            MilaSample(ShortArray(0)) {}
        }
        val gate = Voice61Gate()
        var current = gate.arm(null, false)
        var consent = true
        var publicWindow = true
        fun delayed(): () -> MilaInput {
            val input = checkNotNull(current)
            return devRecorder169(open, navigation = true) { current === input && consent && publicWindow }
        }
        val beforeChange = delayed()
        publicWindow = false
        assertThrows(IllegalStateException::class.java) { beforeChange() }
        publicWindow = true
        val beforeRevocation = delayed()
        consent = false
        assertThrows(IllegalStateException::class.java) { beforeRevocation() }
        consent = true
        val beforeHold = delayed()
        assertTrue(gate.holdWindow())
        current = gate.arm(null, true)
        assertThrows(IllegalStateException::class.java) { beforeHold() }
        assertEquals(0, opens)
        delayed().invoke().close()
        assertEquals(1, opens)
    }

    @Test fun ordinaryConversationKeepsTheOriginalFactory() {
        val open: () -> MilaInput = { MilaSample(ShortArray(0)) {} }
        val actual = devRecorder169(open, navigation = false) { error("Unexpected navigation check") }
        assertSame(open, actual)
        actual().close()
    }
}
