package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class WindowYear160Test {
    @Test fun onlyAnImmediatelyPrecedingWholeLabelQualifiesTheYear() {
        for (pair in listOf("Rok\n2026", "Year:\r\n 1997 ", "Styczeń\n2024", "września:\n2020", "December\n2025"))
            assertTrue(pair, PrivacyText157.safe("Kalendarz\n$pair\nWydarzenia"))
        for (text in listOf("2026", "2026\nRok", "Rok\n\n2026", "Rok\nInna linia\n2026",
            "Wybrany rok\n2026", "Rok\n1234", "Rok\n2100", "Rok\n20 26", "Rok\n2026\n2027",
            "Rok\n2026\n34", "Maj\n2 0 2 6", "May\n20\n26"))
            assertFalse(text, PrivacyText157.safe(text))
    }

    @Test fun aMarkerAnywhereVetoesEvenAQualifiedYearOrAnInlineCode() {
        for (marker in listOf("Hasło", "P I N", "Data urodzenia", "ID", "Karta", "Weryfikacja",
            "Autoryzacja", "Kod SMS", "●●●●", "a@example.org")) {
            assertFalse(marker, PrivacyText157.safe("$marker\nWykres\nRok\n2024"))
            assertFalse(marker, PrivacyText157.safe("Year\n2024\nOpis\n$marker"))
            assertFalse(marker, PrivacyText157.safe("Wartość 4321\nOpis\n$marker"))
        }
        assertFalse(PrivacyText157.safe("ID_1234"))
        assertFalse(PrivacyText157.safe("ID 12.34"))
        assertFalse(PrivacyText157.safe("Numer karty 4321"))
        assertTrue(PrivacyText157.safe("Wykres\nPomiar 1234 m"))
    }
}
