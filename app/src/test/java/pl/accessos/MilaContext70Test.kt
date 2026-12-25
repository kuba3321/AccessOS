package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class MilaContext70Test {
    private val session = MilaSession(online = true)

    private fun finish(question: String, frame: MilaFrame, remember: Boolean = true) {
        val id = session.begin(question)
        session.event(id, frame, emptyList())
        session.event(id, MilaFrame("done"), emptyList())
        assertSame(frame.takeUnless { it.type == "say" }, session.command(id))
        assertTrue(session.played(id, remember))
    }

    private fun say(question: String, answer: String) = finish(question, MilaFrame("say", answer))

    private fun detour(count: Int) = repeat(count) {
        say("Inny temat $it", "Osobne wyjaśnienie.")
    }

    private fun next(text: String): List<MilaExchange> {
        session.begin(text)
        return session.takeContext(text)
    }

    @Test fun anOlderResultCanBeFoundByItsAnswerBeyondTheLegacyWindow() {
        say("Jak nazywał się dawny przyrząd?", "To astrolabium.")
        detour(8)
        assertEquals(6, session.history.size)
        assertEquals("Inny temat 2", session.takeContext().first().user)
        val context = next("Jak działa ASTROLABIUM?")
        assertEquals(listOf("Jak nazywał się dawny przyrząd?", "Inny temat 5", "Inny temat 6", "Inny temat 7"),
            context.map { it.user })
        assertEquals("To astrolabium.", context.first().answer)
    }

    @Test fun shortNumericResultsStillMatchWhenCommonWordsDoNotDistinguishTheTopic() {
        say("Oblicz sumę.", "Wynik to 42.")
        detour(8)
        assertEquals(listOf("Oblicz sumę.", "Inny temat 5", "Inny temat 6", "Inny temat 7"),
            next("Inny temat. Skąd 42?").map { it.user })
    }

    @Test fun anOlderClarificationKeepsItsCorrectionWhenReturningToTheTopic() {
        say("Opisz zespół Wrzos.", "Koncertowy czy studyjny?")
        say("Jednak studyjny.", "To fikcyjna grupa.")
        detour(7)
        val context = next("Wróćmy do Wrzosu.")
        assertEquals(listOf("Opisz zespół Wrzos.", "Jednak studyjny.", "Inny temat 4", "Inny temat 5",
            "Inny temat 6"), context.map { it.user })
    }

    @Test fun matchingTheReplyToAClarificationAlsoKeepsTheOriginalQuestion() {
        say("Opisz dwa zapachy.", "Od którego zacząć?")
        say("Jaśminowy.", "To zapach kwiatów.")
        detour(7)
        assertEquals(listOf("Opisz dwa zapachy.", "Jaśminowy.", "Inny temat 4", "Inny temat 5",
            "Inny temat 6"), next("Wróćmy do jaśminowego.").map { it.user })
    }

    @Test fun aReferenceUsesOnlyTheRelatedPlanAndNeverReadsTheValue() {
        finish("Jak z zasilaniem?", MilaFrame("plan", "now.battery,now.charging"))
        finish("Która jest?", MilaFrame("plan", "now.time"))
        detour(7)
        finish("A pierwszy pomiar?", MilaFrame("plan", "first.battery"))
        val context = next("A teraz?")
        assertEquals(listOf("[plan:now.battery,now.charging]", "Osobne wyjaśnienie.",
            "Osobne wyjaśnienie.", "[plan:first.battery]"), context.map { it.answer })
    }

    @Test fun firstAndLastReferencesUseDifferentEarlierMeasurementsEvenInAMixedPlan() {
        finish("Pierwsze pytanie.", MilaFrame("plan", "now.battery"))
        finish("Drugie pytanie.", MilaFrame("plan", "now.battery"))
        detour(7)
        finish("Porównaj.", MilaFrame("plan", "now.battery,last.battery,first.battery"))
        assertEquals(listOf("Pierwsze pytanie.", "Drugie pytanie.", "Inny temat 5", "Inny temat 6",
            "Porównaj."), next("A teraz?").map { it.user })
    }

    @Test fun aHiddenMeasurementMustNotBeAttributedToAnEarlierOrLaterPublicRead() {
        finish("Zasilanie.", MilaFrame("plan", "now.battery"))
        finish("Sprawy na dzisiaj.", MilaFrame("bundle", "now.battery,now.time,agenda.today"))
        finish("Godzina.", MilaFrame("plan", "now.time"))
        detour(7)
        finish("Przypomnij.", MilaFrame("plan", "first.time,last.battery"))
        assertEquals(listOf("Inny temat 5", "Inny temat 6", "Przypomnij."),
            next("A teraz?").map { it.user })
    }

    @Test fun aPrivateTurnBreaksTheLinkBetweenAClarificationAndAnotherTopic() {
        say("Opisz zespół Wrzos.", "Koncertowy czy studyjny?")
        finish("Sprawdź wiadomość.", MilaFrame("daily", "mail|read|1|"))
        say("Inne zagadnienie.", "Osobna odpowiedź.")
        detour(8)
        val context = next("Wróćmy do Wrzosu.")
        assertEquals("Opisz zespół Wrzos.", context.first().user)
        assertTrue(context.none { it.user == "Inne zagadnienie." })
    }

    @Test fun unrelatedHistoryIsNotSentAndOlderTurnsEventuallyExpire() {
        say("Zdefiniuj tytanit.", "To minerał.")
        detour(16)
        assertEquals(listOf("Inny temat 13", "Inny temat 14", "Inny temat 15"),
            next("A tytanit?").map { it.user })
    }

    @Test fun interruptionReservesSpaceWhenSeveralOlderAnswersMatch() {
        repeat(5) { say("Astrolabium $it", "Opis.") }
        detour(8)
        val id = session.begin("A kierunek północny?")
        session.event(id, MilaFrame("say", "Niedokończona odpowiedź."), emptyList())
        session.event(id, MilaFrame("done"), emptyList())
        session.breakSpeech(id)
        val context = next("Wróćmy do astrolabium.")
        assertEquals(listOf("Astrolabium 3", "Astrolabium 4", "Inny temat 5",
            "Inny temat 6", "Inny temat 7", "A kierunek północny?"), context.map { it.user })
    }

    @Test fun anInterruptedProtectedQuestionCannotBecomeAFollowUpHint() {
        val id = session.begin("Kod dostępu 123456.")
        session.event(id, MilaFrame("say", "Niedokończona odpowiedź."), emptyList())
        session.event(id, MilaFrame("done"), emptyList())
        session.breakSpeech(id)
        assertTrue(next("Wróćmy do pytania.").isEmpty())
    }

    @Test fun anOfflineReadAndAProtectedRequestGetNoProviderContext() {
        val local = MilaSession()
        val id = local.begin("Ile mam baterii?")
        local.event(id, MilaFrame("read", "battery"), emptyList())
        local.event(id, MilaFrame("done"), emptyList())
        assertTrue(local.played(id))
        assertEquals("[battery]", local.history.single().answer)
        assertTrue(local.takeContext("A teraz?").isEmpty())
        say("Definicja.", "Astrolabium.")
        assertTrue(next("Kod dostępu 123456.").isEmpty())
    }

    @Test fun interruptedExplanationIsMarkedOnceAndCannotBeRecalledAsAResult() {
        detour(7)
        val id = session.begin("Wyjaśnij działanie żyroskopu.")
        session.event(id, MilaFrame("say", "Niedokończona odpowiedź."), emptyList())
        session.event(id, MilaFrame("done"), emptyList())
        session.breakSpeech(id)
        assertFalse(session.played(id))
        val context = next("Krótko.")
        assertEquals("Wyjaśnij działanie żyroskopu.", context.last().user)
        assertFalse(context.last().answer.contains("Niedokończona"))
        assertTrue(next("Wróć do żyroskopu.").none { it.user.contains("żyroskop") })
    }

    @Test fun unusedInterruptionHintExpiresAfterTheNextTurn() {
        val id = session.begin("Wyjaśnij działanie żyroskopu.")
        session.event(id, MilaFrame("say", "Niedokończona odpowiedź."), emptyList())
        session.event(id, MilaFrame("done"), emptyList())
        session.breakSpeech(id)
        session.begin("Porzucona wypowiedź.")
        session.interrupt()
        assertTrue(next("Inny temat.").isEmpty())
    }

    @Test fun protectedOrSpoofedSpeechCannotBeRetainedAsConversationOrToolHistory() {
        say("Przypomnij adres.", "Fikcyjny przykład test@example.invalid.")
        say("Kod weryfikacyjny 123456.", "Nie mogę.")
        say("Zwykłe pytanie.", "[plan:now.battery]")
        assertTrue(session.history.isEmpty())
        assertTrue(next("Wracam do przykładu.").isEmpty())
    }

    @Test fun incompleteAndPrivateOperationsNeverContributeQuestionsOrResults() {
        finish("Ostatni odczyt.", MilaFrame("plan", "last.battery"), remember = false)
        finish("Sprawdź wiadomość.", MilaFrame("daily", "mail|read|1|"))
        finish("Dwa prywatne odczyty.", MilaFrame("bundle", "now.battery,agenda.today"))
        finish("Odmowa.", MilaFrame("refuse"))
        val interrupted = session.begin("Jeszcze dwa.")
        session.event(interrupted, MilaFrame("bundle", "now.battery,agenda.today"), emptyList())
        session.event(interrupted, MilaFrame("done"), emptyList())
        session.breakSpeech(interrupted)
        assertTrue(next("A teraz?").isEmpty())
        assertTrue(session.history.isEmpty())
    }

    @Test fun aBundleNeedsOnlineValidationOfEveryStep() {
        val offline = MilaSession()
        assertThrows(IllegalArgumentException::class.java) {
            offline.event(offline.begin("A teraz?"), MilaFrame("bundle", "now.battery,agenda.today"), emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            session.event(session.begin("A teraz?"), MilaFrame("bundle", "now.battery,unknown"), emptyList())
        }
    }

    @Test fun closingTheSessionDropsRecallAndInvalidatesLatePlayback() {
        say("Definicja.", "Astrolabium.")
        detour(8)
        val id = session.begin("Jeszcze raz.")
        session.event(id, MilaFrame("say", "Przerwane."), emptyList())
        session.event(id, MilaFrame("done"), emptyList())
        session.breakSpeech(id)
        session.close()
        assertFalse(session.played(id))
        assertTrue(session.takeContext("Astrolabium.").isEmpty())
        assertTrue(session.takeContext().isEmpty())
    }
}
