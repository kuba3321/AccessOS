package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ControlPanel50Test {
    private val stages = mutableListOf<String>()
    private val events = mutableListOf<String>()
    private var accepted = true
    private var onStop: () -> Unit = {}
    private val window = object : ControlPanel50.Surface {
        override var ready = false
        override fun attach(stop: () -> Unit): Boolean {
            onStop = stop
            events += "attach"
            return accepted
        }
        override fun describe(label: String) { stages += label }
        override fun detach() {
            events += "detach"
            onStop()
        }
    }

    private val panel: ControlPanel50 = ControlPanel50(window) { stopAndClose() }

    private fun stopAndClose() {
        assertFalse(panel.ready)
        events += "stop"
        panel.close()
    }

    @Test fun noOperationIsReadyUntilStopHasAVisibleTarget() {
        assertFalse(panel.ready)
        assertTrue(panel.show())
        assertFalse(panel.ready)
        window.ready = true
        assertTrue(panel.ready)
        assertTrue(panel.show())
        assertEquals(listOf("attach"), events)
        window.ready = false
        assertFalse(panel.ready)
    }

    @Test fun refusalIsFinalEvenIfALateCallbackArrives() {
        accepted = false
        assertFalse(panel.show())
        window.ready = true
        onStop()
        assertFalse(panel.ready)
        assertFalse(panel.show())
        assertEquals(listOf("attach", "detach"), events)
    }

    @Test fun badTokenAtAttachmentOrRemovalDoesNotEscape() {
        val broken = object : ControlPanel50.Surface by window {
            override fun attach(stop: () -> Unit): Boolean = throw IllegalArgumentException()
            override fun detach(): Unit = throw IllegalArgumentException()
        }
        val declined = ControlPanel50(broken) { fail("Session should not have started") }
        assertFalse(declined.show())
        declined.close()
        assertFalse(declined.ready)
    }

    @Test fun modelFailureKeepsTheSameStopAndLateActionsCannotRestart() {
        assertTrue(panel.show())
        window.ready = true
        panel.stage("error")
        assertTrue(panel.ready)
        assertEquals("Wystąpił błąd", stages.last())
        onStop()
        panel.stage("search")
        onStop()
        assertFalse(panel.ready)
        assertFalse(panel.show())
        assertEquals("Wystąpił błąd", stages.last())
        assertEquals(listOf("attach", "stop", "detach"), events)
    }

    @Test fun lostWindowAbortsEvenBeforeFirstLayout() {
        assertTrue(panel.show())
        onStop()
        panel.close()
        assertEquals(listOf("attach", "stop", "detach"), events)
    }

    @Test fun completionSuppressesDetachNotificationAndForbidsReopening() {
        assertTrue(panel.show())
        panel.close()
        onStop()
        assertFalse(panel.show())
        assertEquals(listOf("attach", "detach"), events)
    }

    @Test fun displayUsesOnlyKnownStagesWithoutRepeatingUnchangedLabels() {
        panel.show()
        panel.stage("open")
        panel.stage("open")
        panel.stage("Fikcyjna nazwa załącznika")
        panel.stage("check")
        panel.stage("back")
        assertEquals(listOf("Zaczynam", "Otwieram", "Sprawdzam", "Wracam"), stages)
    }
}
