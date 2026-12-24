package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class MilaSessionTest {
    private val session = MilaSession()
    private val voices = listOf("local","ada")

    @Test fun streamIsBoundedAndOnlyCompletedPlaybackEntersMemory() {
        val a = session.begin("Co oznacza LTE?")
        assertEquals("Skrót sieci.", session.event(a, MilaFrame("say","Skrót sieci."), voices))
        assertTrue(session.history.isEmpty())
        assertNull(session.event(a,MilaFrame("done"),voices))
        assertTrue(session.history.isEmpty())
        assertTrue(session.played(a))
        assertEquals("Skrót sieci.",session.history.single().answer)
        assertFalse(session.played(a))
    }

    @Test fun interruptedTurnsCannotComeBackOrAdvanceMemory() {
        val a=session.begin("Stare")
        session.event(a,MilaFrame("say","Cześć."),voices)
        session.interrupt()
        assertNull(session.event(a,MilaFrame("say","Stara odpowiedź."),voices))
        assertFalse(session.played(a))
        val b=session.begin("Nowe")
        assertFalse(session.current(a))
        session.close()
        assertFalse(session.current(b))
        assertThrows(IllegalStateException::class.java) { session.begin("Po zamknięciu") }
    }

    @Test fun noReadingBeforeDoneAndNeverStorePrivateValues() {
        val a=session.begin("Ile mam baterii?")
        assertNull(session.event(a,MilaFrame("read","battery"),voices))
        assertFalse(session.played(a))
        session.event(a,MilaFrame("done"),voices)
        assertEquals("battery",session.command(a)?.value)
        assertTrue(session.played(a))
        assertEquals("[battery]",session.history.single().answer)
        session.close()
        assertTrue(session.history.isEmpty())
    }

    @Test fun correctionAndSourceVetoStayOnPhone() {
        assertTrue(MilaSession.permits("Która godzina, nie, jaki mam model telefonu?", "model"))
        assertFalse(MilaSession.permits("Która godzina, nie, jaki mam model telefonu?", "time"))
        assertFalse(MilaSession.permits("Jaka data jest w Kalendarzu?", "date"))
        assertFalse(MilaSession.permits("Ile baterii mają słuchawki?", "battery"))
        assertFalse(MilaSession.permits("Ile mam pieniędzy?", "battery"))
        assertTrue(MilaSession.permits("A czy się ładuje?", "charging"))
    }

    @Test fun rejectMixedOrInvalidCommandsAndDuplicateEnd() {
        fun rejected(vararg events: MilaFrame) {
            val a=session.begin("Ile mam baterii?")
            assertThrows(IllegalArgumentException::class.java) {
                for (e in events) session.event(a,e,voices)
            }
        }
        rejected(MilaFrame("done"))
        rejected(MilaFrame("read","battery"),MilaFrame("say","Nie."))
        rejected(MilaFrame("read","password"))
        rejected(MilaFrame("voice","ada"))
        rejected(MilaFrame("say","x".repeat(451)))
        rejected(MilaFrame("say","x"),MilaFrame("done"),MilaFrame("done"))
    }

    @Test fun choiceRequiresExplicitRequestAndAvailability() {
        val a=session.begin("Zmień głos na Adę")
        session.event(a,MilaFrame("voice","ada"),voices)
        assertNull(session.command(a))
        session.event(a,MilaFrame("done"),voices)
        assertEquals("ada",session.command(a)?.value)
        val b=session.begin("Zmień głos na Olę")
        assertThrows(IllegalArgumentException::class.java) {session.event(b,MilaFrame("voice","ola"),voices)}
        val c=session.begin("Nie zmieniaj głosu na Adę")
        assertThrows(IllegalArgumentException::class.java) {session.event(c,MilaFrame("voice","ada"),voices)}
    }

    @Test fun politeRequestProtectsOtherSettingsAndCannotBeQuotedOrNegated() {
        val q = "Nie zmieniaj tempa, poproszę o głos Oli."
        val id = session.begin(q)
        session.event(id,MilaFrame("voice","ola"),listOf("local","ola"))
        session.event(id,MilaFrame("done"),listOf("local","ola"))
        assertEquals("ola", session.command(id)?.value)
        assertEquals("ewa", MilaSession.voiceRequest("Mila, proszę o głos Ewy"))
        assertEquals("iga", MilaSession.voiceRequest("Chcę głos Igi"))
        for (blocked in listOf("Nie chcę głosu Oli", "Czy to głos Oli?", "Powiedział poproszę o głos Oli",
            "Nie zmieniaj głosu, poproszę o głos Oli", "Poproszę o głos Oli lub Ady",
            "„Poproszę o głos Oli”", "Poproszę o głos Oli 2", "Poproszę o głos Oli?"))
            assertNull(MilaSession.voiceRequest(blocked))
    }

    @Test fun noLeakBetweenSessionsAndSmallBoundedContext() {
        repeat(9) {
            val a=session.begin("Pytanie $it")
            session.event(a,MilaFrame("say","Tekst."),voices)
            session.event(a,MilaFrame("done"),voices)
            session.played(a)
        }
        assertEquals(6, session.history.size)
        assertEquals("Pytanie 3", session.history.first().user)
        assertTrue(MilaSession().history.isEmpty())
    }

    @Test fun requireHttpsRunOriginAndRejectInjectedPaths() {
        assertTrue(MilaEndpoint.valid("https://mila-123.europe-west1.run.app"))
        for (u in listOf("http://x.run.app","https://x.run.app/abc","https://x.run.app@evil.run.app",
            "https://x.run.app.example.com","https://x.run.app:8443","https://x.run.app?secret",
            "https://localhost","https://x.run.app\n")) assertFalse(MilaEndpoint.valid(u))
    }
}
