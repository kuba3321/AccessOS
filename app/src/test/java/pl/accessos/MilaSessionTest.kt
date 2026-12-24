package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class MilaSessionTest {
    @Test fun interruptedTopicIsOneTurnOnlyAndNeverIncludesTheMissingAnswerOrMeasurements() {
        val s = MilaSession(online = true)
        val a = s.begin("Wyjaśnij działanie radia")
        s.event(a,MilaFrame("say","Odpowiedź zagubiona."),emptyList())
        s.event(a,MilaFrame("done"),emptyList())
        s.breakSpeech(a)
        assertFalse(s.current(a))
        assertTrue(s.history.isEmpty())
        s.begin("Krócej")
        val context=s.takeContext()
        assertEquals("Wyjaśnij działanie radia",context.single().user)
        assertFalse(context.single().answer.contains("zagubiona"))
        assertTrue(s.takeContext().isEmpty())
        val b=s.begin("Jak z baterią?")
        s.event(b,MilaFrame("plan","now.battery"),emptyList())
        s.event(b,MilaFrame("done"),emptyList())
        s.breakSpeech(b)
        assertTrue(s.takeContext().isEmpty())
    }

    @Test fun allDesignedVoicesNeedAnExplicitMatchingSelection() {
        val catalog = "luna selena elara diana kalisto hekate lira wega astra leda miranda rea talasa dione asteria".split(" ")
        val forms = "Lunę Selenę Elarę Dianę Kalisto Hekate Lirę Wegę Astrę Ledę Mirandę Reę Talasę Dione Asterię".split(" ")
        catalog.forEachIndexed { index, id ->
            assertEquals(id, MilaSession.voiceRequest("Zmień głos na " + forms[index]))
            assertEquals(id, MilaSession.voiceRequest("Wybierz głos " + id))
            assertNull(MilaSession.voiceRequest("Nie zmieniaj głosu na " + id))
        }
        val call = session.begin("Zmień głos na Elarę")
        assertThrows(IllegalArgumentException::class.java) {
            session.event(call,MilaFrame("voice","lira"),catalog)
        }
    }

    private val session = MilaSession()
    private val voices = listOf("local","ada")

    @Test fun busyAndExpiredCredentialsAreNotAnOfflineFailure() {
        assertTrue(MilaHttpFailure(429).hint.contains("później"))
        assertTrue(MilaHttpFailure(401).hint.contains("kod"))
        assertTrue(MilaHttpFailure(403).hint.contains("bez internetu"))
    }

    @Test fun noFreeTextInsteadOfSourceAndNoUnrequestedEnd() {
        for (q in listOf("Która jest?", "Ile mam baterii?", "A czy się ładuje?")) {
            val id=session.begin(q)
            assertThrows(IllegalArgumentException::class.java) {
                session.event(id,MilaFrame("say","Jest dwunasta."),voices)
            }
        }
        for (q in listOf("Co to jest tęcza?", "Nie kończ", "Co znaczy stop?", "Powiedział stop")) {
            val id=session.begin(q)
            assertThrows(IllegalArgumentException::class.java) { session.event(id,MilaFrame("end"),voices) }
        }
        assertEquals("time",MilaLanguage.offline("Która jest?"))
        assertEquals("charging",MilaLanguage.offline("A czy się ładuje?"))
        assertEquals("time",MilaLanguage.offline("Która teraz jest?"))
        for (q in listOf("Która teraz jest?", "Jaka data jest w Kalendarzu?", "Czy ładuje się telefon mamy?")) {
            assertTrue(q, MilaLanguage.needsRead(q))
        }
        val answer = "To sześćdziesiąt minut."
        assertFalse(MilaLanguage.needsRead("Ile godzin ma doba?"))
        assertFalse(MilaLanguage.permits("Ile godzin ma doba?", "time"))
        val definition = "Czym jest godzina?"
        assertFalse(MilaLanguage.permits(definition,"time"))
        assertEquals(answer, session.event(session.begin(definition),MilaFrame("say", answer), voices))
    }

    @Test fun unrelatedCloudRunServiceCannotReceivePairingCode() {
        assertFalse(MilaEndpoint.valid("https://obcy.run.app"))
        if (BuildConfig.BUILD_TYPE == "debug" || BuildConfig.BUILD_TYPE == "mobileQa")
            assertFalse(MilaEndpoint.provisionable)
    }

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
            val a=session.begin("Opowiedz coś.")
            assertThrows(IllegalArgumentException::class.java) {
                for (e in events) session.event(a,e,voices)
            }
        }
        rejected(MilaFrame("done"))
        rejected(MilaFrame("say","Nie."),MilaFrame("read","battery"))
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
        val chosen = "https://mila-123.europe-central2.run.app"
        assertTrue(MilaEndpoint.trusted(chosen, chosen))
        assertFalse(MilaEndpoint.trusted("https://obcy.run.app", chosen))
        assertFalse(MilaEndpoint.trusted("", ""))
        for (u in listOf("http://x.run.app","https://x.run.app/abc","https://x.run.app@evil.run.app",
            "https://x.run.app.example.com","https://x.run.app:8443","https://x.run.app?secret",
            "https://localhost","https://x.run.app\n")) assertFalse(MilaEndpoint.trusted(u,u))
    }

    @Test fun activeQuestionAtSecond119ExtendsWatchdogButSilenceDoesNot() {
        val limit = LiveDeadline()
        limit.progress(0)
        limit.progress(119_000)
        assertEquals(119_000L, limit.remaining(120_000))
        assertEquals(0L, limit.remaining(239_500))
    }
}
