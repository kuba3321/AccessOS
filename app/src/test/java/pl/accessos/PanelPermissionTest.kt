package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PanelPermissionTest {
    private val speech = mutableListOf<String>()
    private lateinit var complete: (Boolean) -> Unit
    private var listens = 0
    private val session = Session(object : Microphone {
        override fun listen(ready: () -> Unit, result: (Heard) -> Unit) { listens++ }
        override fun cancel() = Unit
    }, object : Voice {
        override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
            speech.add(text)
            complete = done
            started()
        }
        override fun stop() = Unit
    }, {}, {})

    @Test fun grantNamesTheFreshActionAndDoesNotStartCapture() {
        session.permissionGranted()
        assertTrue(speech.single().contains("Mów"))
        assertTrue(speech.single().contains("nie słucham", ignoreCase = true))
        complete(true)
        assertFalse(session.screen.active)
        assertEquals(0, listens)
    }

    @Test fun refusalExplainsThatTheMicIsOffAndWhereToChangeAccess() {
        session.denied()
        assertTrue(speech.single().contains("nie słucham", ignoreCase = true))
        assertTrue(speech.single().contains("uprawnienia", ignoreCase = true))
        complete(true)
        assertTrue(session.screen.settings)
        assertEquals(0, listens)
    }

    @Test fun localGrantNamesOfflineReentryAndStopRejectsLatePlayback() {
        session.permissionGranted(localOnly = true)
        assertTrue(speech.single().contains("bez internetu", ignoreCase = true))
        assertTrue(speech.single().contains("Mów"))
        assertTrue(session.screen.hint.contains("bez internetu", ignoreCase = true))
        session.stop()
        complete(true)
        assertFalse(session.screen.active)
        assertEquals(0, listens)
    }
}
