package pl.accessos

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WholeText171Test {
    @Test fun completePublicLabelsCanShareAFrame() {
        assertTrue(PrivacyText157.safe(""))
        assertTrue(PrivacyText157.safe(listOf(
            "Wykres", "Rok", "2026", "Cena: 123 456,78 zł", "Kwota 12 345,67 PLN",
            "Pomiar: 123456 km", "Wartość: 123456", "Koszt 12 345,60", "Kwota 123456 zł",
            "Kod błędu: 404", "Error code 503"
        ).joinToString("\n")))
    }

    @Test fun credentialsVetoTheWholeFrameEvenWhenOcrSplitsWords() {
        for (marker in listOf(
            "Kod weryfikacyjny\n731952", "O\nT\nP", "L0\ngin", "H a s ł o", "To\nken",
            "A P I\nK E Y", "Klucz\ndostępu", "Bea\u200Br\ner", "S E K R E T", "PE\nSEL", "Weryfi\nkacja",
            "Identyfikator konta", "Nr klienta", "User_ID", "Account\nID", "Numer rachunku",
            "sk-proj-ExampleOnlyABCxyz", "otpauth://totp/demo", "••\n••", "a@example.org",
            "a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6", "KluczAPI", "CustomerID"
        )) {
            assertFalse(PrivacyText157.safe(marker))
            assertFalse(PrivacyText157.safe("Cena 12 zł\n$marker\nKod błędu: 404"))
        }
    }

    @Test fun publicContextNeverQualifiesASeparateOrUnrecognisedNumber() {
        for (text in listOf(
            "Kwota\n123456", "Kod: 404", "Kod błędu: 404\nKod SMS", "Kod błędu 404 PIN",
            "Cena 1 2 3 4 zł", "Pomiar: 123456 km 654321", "Kwota 123456789",
            "Error code 503\n123456", "Wartość 123456\nWeryfikacja", "Kod błędu 404\n\uFFFD"
        )) assertFalse(PrivacyText157.safe(text))
    }
}
