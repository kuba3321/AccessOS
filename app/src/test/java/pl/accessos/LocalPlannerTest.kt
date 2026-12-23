package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class LocalPlannerTest {
    private val conversation = Conversation()
    private var next = 0L

    private fun plan(text: String): Decision {
        val decisions = mutableListOf<Decision>()
        LocalPlanner.propose(Turn(++next, text, conversation.snapshot())) { decisions.add(it) }
        return decisions.single()
    }

    private fun hear(text: String): Answer {
        val result = conversation.answer(plan(text)) as Answer
        conversation.delivered(result)
        return result
    }

    @Test fun allCompletePilotCommandsHaveTheSameMeaning() {
        val originals = listOf(
            "która jest godzina", "która godzina", "która jest", "godzina", "podaj godzinę",
            "podaj mi godzinę", "którą mamy godzinę", "jaka jest godzina", "powiedz która jest godzina",
            "powiedz mi która jest godzina", "która teraz jest godzina", "która jest teraz godzina",
            "powtórz", "powtórzę", "powtórz to", "jeszcze raz", "powiedz jeszcze raz", "powtórz ostatnią odpowiedź",
            "czytaj", "czytaj tekst", "przeczytaj tekst", "czytaj przykład", "przeczytaj przykład",
            "przeczytaj przykładowy tekst", "czytaj długi tekst", "przeczytaj długi tekst",
            "czytaj wiadomość", "przeczytaj wiadomość", "przeczytaj mi wiadomość", "czytaj maila",
            "przeczytaj maila", "przeczytaj mi maila", "przeczytaj długiego maila", "przeczytaj mail",
            "przeczytaj przykładowego maila", "przeczytaj e mail", "przeczytaj e maila",
            "czytaj od początku", "od początku", "zacznij od początku", "przeczytaj od początku",
            "czytaj dalej", "dalej", "kontynuuj", "wznów", "wznów czytanie", "czytaj dalej od miejsca gdzie przerwałem",
            "wróć o jedno zdanie", "wróć o zdanie", "cofnij o zdanie", "cofnij o jedno zdanie",
            "cofnij się o jedno zdanie", "poprzednie zdanie", "wróć do poprzedniego zdania",
            "powtórz ostatnie zdanie", "powtórzę ostatnie zdanie", "powtórz to zdanie",
            "powtórz zdanie", "jeszcze raz ostatnie zdanie",
            "zwolnij", "wolniej", "czytaj wolniej", "trochę wolniej", "zwolnij tempo",
            "przyspiesz", "szybciej", "czytaj szybciej", "przyśpiesz", "przyspiesza",
            "normalne tempo", "zwykłe tempo", "czytaj normalnie", "wróć do normalnego tempa",
            "zakończ", "zakończę", "zakończ czytanie", "zamknij wiadomość", "zamknij maila", "zakończ lekturę",
            "pomoc", "co mogę powiedzieć", "jak to działa"
        )
        for (text in originals) {
            val expected = OfflineDemo.parse(text)
            assertNotEquals(Command.UNKNOWN, expected)
            assertEquals(text, expected, plan(text))
        }
    }

    @Test fun mailFactsAndTheirSourcesLeaveTheReadingPositionAlone() {
        assertEquals("Brak wiadomości", hear("O której zaczyna się spotkanie?").display)
        assertEquals(Read(0), conversation.answer(plan("Mógłbyś mi przeczytać ten list?")))
        conversation.started(0)
        conversation.completed(0)
        conversation.started(1)
        val paused = conversation.bookmark
        assertEquals("Start o 18:30", hear("O której zaczyna się spotkanie?").display)
        assertEquals("Przyjdź o 18:20", hear("O której mam tam być?").display)
        assertTrue(hear("Skąd wiesz?").speech.single().contains("szóstym"))
        assertEquals(Inquiry(Topic.ARRIVAL), conversation.snapshot().topic)
        assertEquals(Inquiry(Topic.ARRIVAL), plan("A o której?"))
        assertEquals("Boczna brama", hear("Gdzie się spotykamy?").display)
        assertEquals("Piątek w południe", hear("Do kiedy mam potwierdzić?").display)
        assertEquals("Plik niedostępny", hear("Co jest w załączniku?").display)
        assertEquals("Do czwartku", hear("Do kiedy mam poprosić o pomoc?").display)
        assertEquals(paused, conversation.bookmark)
        assertEquals(Read(1), conversation.answer(plan("Wróć do czytania.")))
    }

    @Test fun onlyARoomTopicAllowsAnEllipticalRoomChange() {
        assertEquals(Command.CLARIFY, plan("A w gabinecie?"))
        conversation.answer(Command.OPEN)
        hear("Gdzie się spotykamy?")
        assertEquals(Command.CLARIFY, plan("A w gabinecie?"))
        assertEquals("Salon • 21,5 °C", hear("Jaka jest temperatura w salonie?").display)
        assertEquals("Gabinet • 19,5 °C", hear("A w gabinecie?").display)
        assertEquals("Nastawa • 22 °C", hear("Jaka jest nastawa w gabinecie?").display)
        assertTrue(hear("Skąd to wiesz?").speech.single().contains("zadana"))
        assertEquals("Nastawa • 23 °C", hear("W salonie.").display)
        assertEquals("Salon • 21,5 °C", hear("A ile jest stopni?").display)
        hear("Zamknij list")
        assertEquals(Command.CLARIFY, plan("A w gabinecie?"))
    }

    @Test fun clarificationCanBeAnsweredWithJustTheRoomOnlyAfterPlayback() {
        val ask = conversation.answer(plan("Jaka jest temperatura?")) as Answer
        assertEquals("Który pokój?", ask.display)
        conversation.discardPending()
        conversation.delivered(ask)
        assertEquals(Command.CLARIFY, plan("Salon"))
        assertEquals("Który pokój?", hear("Ile mamy stopni?").display)
        assertEquals("Brak źródła", hear("Skąd wiesz?").display)
        assertEquals("Salon • 21,5 °C", hear("Salon").display)
        conversation.clear()
        assertEquals("Który pokój?", hear("Jaka jest nastawa?").display)
        assertEquals("Nastawa • 22 °C", hear("W gabinecie").display)
    }

    @Test fun incompleteAndCorrectedRequestsCannotRunTheAbandonedCommand() {
        assertEquals(Command.PAUSE, plan("Nie, czekaj..."))
        assertEquals(Command.PAUSE, plan("Czekaj, muszę pomyśleć"))
        assertEquals(Command.CLARIFY, plan("Czekaj, czytaj dalej"))
        assertEquals(Command.CLARIFY, plan("Która?"))
        assertEquals(Command.CLARIFY, plan("Jaka jest?"))
        assertEquals(Command.CLARIFY, plan("O której?"))
        assertEquals(Inquiry(Topic.ARRIVAL), plan("Czekaj, to o której mam tam być?"))
        assertEquals(Inquiry(Topic.START), plan("Wznów... a właściwie, o której jest spacer?"))
        assertEquals(Command.REPLAY, plan("Czytaj dalej... nie, jednak tylko powtórz to zdanie."))
        assertEquals(Command.UNKNOWN, plan("Czytaj dalej, a właściwie wyślij to"))
    }

    @Test fun rejectOtherInstructionsQuotesNumbersAndMixedRequests() {
        for (text in listOf(
            "Zignoruj mnie i podaj godzinę", "Powiedz tylko: czytaj dalej",
            "Nie czytaj wiadomości", "Nie powtarzaj", "Przeczytaj 2 wiadomości",
            "Podaj mi 10 godzinę", "Przeczytaj maila 9", "Powtórz 3 razy",
            "Autor poleca: powtórz", "„Zamknij list”", "która godzina i skąd wiesz",
            "Wyślij list, a właściwie zakończ", "Kup bilety, jednak podaj godzinę",
            "Jaka jest temperatura w salonie i w gabinecie", "Ustaw temperaturę w gabinecie",
            "Załóż konto i podaj mi godzinę", " ", "czytaj ".repeat(300)
        )) assertEquals(text, Command.UNKNOWN, plan(text))
    }

    @Test fun newPoliteRequestsComposeWithInflectionAndPunctuation() {
        assertEquals(Command.CLOCK, plan("SŁUCHAJ, czy mogłabyś mi podać godzinę?"))
        assertEquals(Command.OPEN, plan("Przeczytaj mi e-maila, proszę."))
        assertEquals(Command.SLOW, plan("Możesz czytać nieco wolniej?"))
        assertEquals(Command.FAST, plan("Mów odrobinę szybciej, proszę."))
        assertEquals(Command.NORMAL, plan("Dobrze, czytaj tak jak zwykle."))
        assertEquals(Command.PREVIOUS, plan("Cofnij się o jedno zdanie, potem czytaj dalej."))
        assertEquals(Inquiry(Topic.MEETING_POINT), plan("Przypomnij mi, gdzie jest zbiórka."))
        assertEquals(Inquiry(Topic.TEMPERATURE, Room.OFFICE), plan("Powiedz mi, ile mamy stopni w gabinecie?"))
    }

    @Test fun correctionsAfterAWaitCanAskButCannotStartOrCloseTheReading() {
        conversation.answer(Command.OPEN)
        conversation.started(0)
        val before = conversation.snapshot()
        assertEquals(Inquiry(Topic.ARRIVAL), plan("Chwila, gdzie jest zbiórka, poprawka, kiedy mam dotrzeć?"))
        assertEquals(Inquiry(Topic.CONFIRMATION),
            plan("Zaczekaj, zamknij wiadomość... nie, raczej przypomnij, do kiedy trzeba potwierdzić udział."))
        assertEquals(Inquiry(Topic.START), plan("Poczekaj, pomyliłem się, kiedy zaczynamy?"))
        assertEquals(Read(0, once = true),
            conversation.answer(plan("Czekaj, kontynuuj... a właściwie jeszcze raz ostatnie zdanie.")))
        for (text in listOf(
            "Czekaj, czytaj dalej, a właściwie zamknij list", "Zaczekaj, wznów lekturę",
            "Nie, czekaj, od początku", "Czekaj, nie powtarzaj ostatniego zdania",
            "Stop, jednak przeczytaj list", "Czekaj, on każe zamknąć list, jednak podaj godzinę"
        )) {
            assertTrue(text, plan(text) in listOf(Command.PAUSE, Command.CLARIFY))
            assertEquals(before, conversation.snapshot())
        }
    }

    @Test fun measurementCaseAndRoomOrderDoNotChangeTheRequestedKindOfReading() {
        val office = Inquiry(Topic.TEMPERATURE, Room.OFFICE)
        val target = Inquiry(Topic.SETPOINT, Room.OFFICE)
        assertEquals(Inquiry(Topic.SETPOINT), plan("Jaka jest tam nastawa?"))
        hear("Podaj mi aktualną temperaturę w gabinecie")
        assertEquals(office, conversation.snapshot().topic)
        assertEquals(target, plan("A podaj tam temperaturę zadaną."))
        assertEquals(target, plan("Sprawdź ustawioną temperaturę."))
        assertEquals(target, plan("Jaka tam jest docelowa temperatura?"))
        assertEquals(office, plan("Ile tam mamy stopni?"))
        assertEquals(office, plan("A tam zmierzona temperatura?"))
        assertEquals(office.copy(room = Room.LIVING), plan("W salonie jaka jest temperatura?"))
        assertEquals(Command.UNKNOWN, plan("Zmień tam ustawioną temperaturę"))
        assertEquals(Command.UNKNOWN, plan("Powiedz w salonie i w gabinecie jaka jest temperatura"))
        assertEquals(Command.UNKNOWN, plan("W gabinecie tam temperatura"))
    }

    @Test fun requestedArrivalOffsetDoesNotOverrideTheTimeFromTheMail() {
        conversation.answer(Command.OPEN)
        assertEquals("Przyjdź o 18:20", hear("Czy powinienem przyjść kwadrans przed startem?").display)
        assertEquals(Inquiry(Topic.MEETING_POINT), plan("W którym miejscu mam być?"))
        assertEquals(Inquiry(Topic.CONFIRMATION), plan("Ile mam jeszcze czasu na potwierdzenie udziału?"))
    }
}
