package pl.accessos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalTurnCloseTest {
    @Test fun stopInvalidatesControlsBeforeCallingOwnerAndDetachingWindow() {
        val events = mutableListOf<String>()
        val panel = LocalTurnClose { events += "detach" }
        panel.close {
            assertTrue(panel.closed)
            events += "stop"
            panel.close()
        }
        panel.close { events += "late" }
        assertEquals(listOf("stop", "detach"), events)
    }

    @Test fun programmaticCloseSuppressesDetachmentCallback() {
        var stops = 0
        lateinit var panel: LocalTurnClose
        panel = LocalTurnClose { panel.close { stops++ } }
        panel.close()
        assertTrue(panel.closed)
        assertEquals(0, stops)
    }

    @Test fun ownerFailureStillReleasesControls() {
        val events = mutableListOf<String>()
        val panel = LocalTurnClose { events += "detach" }
        val error = runCatching { panel.close { throw IllegalStateException() } }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        panel.close { events += "late" }
        assertEquals(listOf("detach"), events)
    }

    @Test fun losingWindowTokenCannotPreventStop() {
        var stops = 0
        val panel = LocalTurnClose { throw IllegalArgumentException() }
        val error = runCatching { panel.close { stops++ } }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(1, stops)
    }
}
