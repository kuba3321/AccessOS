package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Values96Test {
    @Test fun ordinaryNumbersRemainAvailableInRequestsAndResults() {
        for (text in listOf(
            "Wybierz połączenie o 08:15 lub 13:47.",
            "Rozkład na 26.12.2026 14:30", "Dostawa 2026-12-27", "Wydarzenie 4 lutego 2027",
            "Temperatura −12,5 °C", "Na dworze +7°C", "Następny przystanek za 14 minut",
            "Cena 1 250,99 zł", "Razem 1345 PLN", "Koszt 84,50 zł", "Trasa 37 km",
            "Stan baterii 65%", "Liczba stron 125", "Wynik 21 do 12", "Suma z 2026 roku",
            "Wycieczka 25km", "Wartość 98zł", "Wysokość 1530 m", "Dzień w 2026"
        )) {
            assertTrue(text, Values96.safeGoal(text))
            assertTrue(text, Values96.safeResult(text))
        }
        assertTrue(Values96.safeResult("13:59"))
        assertTrue(Values96.safeResult("Wartość · 13,50 zł"))
        assertTrue(Values96.safeGoal("12"))
    }

    @Test fun aCalendarOrUnitMustNotHideACode() {
        for (text in listOf(
            "hasło teraz", "Haslo to sekret", "Kod SMS na 14:30", "PIN 2026", "P I N 12",
            "Kod 12 zł", "token sesji", "MFA", "login", "Dane karty", "CVV 311", "PESEL",
            "Hasło do konta", "Uwierzytelnij", "numer telefonu", "1234", "Pięć 12345", "123 456",
            "10 20 30", "1.2.3.4", "1 2 3 4", "1-2-3-4", "1·2·3·4", "1?2?3?4", "1. 2. 3. 4",
            "Odbiór 2 3 4 5 zł", "123456 zł",
            "Rachunek 11 2222 3333 4444", "AB10CD45", "Przesyłka XYZ123", "a@b.pl",
            "https://example.org", "example.org", "abc.def", "sekret", "Klucz API", "1234 i godzina 15:10",
            "１２３４", "١٢٣٤", "treść\u202E", "ha\u200Bsło", "Słowo\ninne", "Słowo\tinne",
            " ", "12:64", "99:00", "31.02.2026", "2026-13-24", "PIN 24.12.2026", "Usuń element", "Wyślij",
            "poświadczenia", "sekretny klucz", "P A S S W O R D", "1·2·3·4", "B E A R E R", "C . V . C 12", "S E K R E T", "P I N 1 2", "C . V . V 12"
        )) {
            assertFalse(text,Values96.safeGoal(text))
            assertFalse(text,Values96.safeResult(text))
        }
    }

    @Test fun limitsApplyToTheWholeInput() {
        val request = "kiedy ".repeat(82) + "zostanie"
        assertEquals(500, request.length)
        assertTrue(Values96.safeGoal(request))
        assertFalse(Values96.safeGoal("$request?"))
        assertTrue(Values96.safeResult("$request rozwiązanie"))
        assertFalse(Values96.safeResult("$request rozwiązanie!"))
        assertFalse(Values96.safeGoal("a".repeat(80)))
    }
}
