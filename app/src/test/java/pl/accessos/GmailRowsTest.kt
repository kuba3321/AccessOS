package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class GmailRowsTest {
    @Test fun orderIsVisualNotSortedByDateAndEveryItemIsReadOnly() {
        val input = listOf("Muzeum, nowe wystawy, 5 maja", "Biblioteka, nowe godziny, 7 maja")
        val page = requireNotNull(GmailRows.frame(input))
        assertEquals(input, page.nodes.map { it.text })
        assertEquals(listOf("n01", "n02"), page.nodes.map { it.id })
        assertTrue(page.opened && !page.scroll && page.nodes.none { it.clickable })
        assertEquals(page, GmailRows.frame(input))
        for (row in page.nodes) {
            assertTrue(NavPolicy.permits(page, NavStep("done", row.id)))
            assertFalse(NavPolicy.permits(page, NavStep("click", row.id)))
        }
        for (op in listOf("scroll", "launch", "send", "open", "back", "delete")) {
            assertFalse(NavPolicy.permits(page, NavStep(op)))
        }
    }

    @Test fun maskCompleteEmailAndUrlTokensIncludingQueryStrings() {
        val labels = listOf(
            "Zespół <abc+test@przyklad.invalid> Wiadomość",
            "Zespół abc＠przyklad.invalid Wiadomość",
            "Odsyłacz HTTPS://przyklad.invalid/a?kodX=557788#zapis Szczegóły",
            "Inny www.przyklad.invalid/test Koniec",
            "Adres przyklad.invalid/tekst/abc Koniec"
        )
        val page = requireNotNull(GmailRows.frame(labels))
        assertEquals(listOf("Zespół [adres] Wiadomość", "Odsyłacz [link] Szczegóły",
            "Inny [link] Koniec", "Adres [link] Koniec"), page.nodes.map { it.text })
    }

    @Test fun noPartialLongIdentifiersOrGroupedPhoneNumbersRemain() {
        for (token in listOf("12345", "XY-12345678-Z", "123 456 789", "+48 555-444-333",
            "AA1B2C3D4E5F", "１２３４５", "١٢٣٤٥٦")) {
            val text = GmailRows.frame(listOf("Numer $token Gotowe"))?.nodes?.single()?.text
            assertTrue(text == "Numer [numer] Gotowe")
        }
        val date = "Termin 8 stycznia o 14:30"
        assertEquals(date, GmailRows.frame(listOf(date))?.nodes?.single()?.text)
    }

    @Test fun discardWholeSecurityRowsEvenIfAnOrdinarySubjectIsAlsoPresent() {
        for (secret in listOf("Twój kod to 4821", "KOD WERYFIKACYJNY", "Użyj kodu", "PIN", "OTP",
            "Hasło", "Alert bezpieczeństwa", "Logowanie", "Zweryfikuj adres", "Zaloguj się",
            "Jednorazowy numer", "weryfikacja dwuetapowa", "Sign-in", "Login", "Security alert",
            "one-time code", "password reset", "Passkey", "G-543210", "2FA", "Authentication",
            "ＫＯＤ", "k\u0301od")) {
            val page = GmailRows.frame(listOf("Muzeum $secret Nowa wystawa", "Biblioteka"))
            assertTrue(page?.nodes == listOf(NavItem("n01", "Biblioteka", false)))
        }
    }

    @Test fun rejectUntrustedControlsBrokenUnicodeAndAmbiguousAddresses() {
        for (control in listOf("\u0000", "\u000b", "\u001b", "\u007f", "\u200b", "\u200f", "\u202e",
            "\u2066", "\u2069", "\u2028", "\ufeff", "\ud800", "\udc00", "\ufffd")) {
            assertNull(GmailRows.frame(listOf("Tekst" + control + "Dalszy tekst")))
        }
        for (broken in listOf("Wiadomość test @domena.invalid", "Od test@ domena.invalid")) {
            assertNull(GmailRows.frame(listOf(broken)))
        }
    }

    @Test fun removeRepeatsAfterMaskingAndWhitespaceNormalization() {
        val page = requireNotNull(GmailRows.frame(listOf(
            "  Sport\nNowy\t  sezon ", "SPORT Nowy sezon", "Sport\u00a0Nowy sezon",
            "Bilet 1234567", "Bilet 9999999", "Spotkanie"
        )))
        assertEquals(listOf("Sport Nowy sezon", "Bilet [numer]", "Spotkanie"), page.nodes.map { it.text })
        assertEquals(listOf("n01", "n02", "n03"), page.nodes.map { it.id })
    }

    @Test fun omitEntireOversizedRowsAndReturnNoFrameWhenNothingUsefulRemains() {
        assertNull(GmailRows.frame(emptyList()))
        assertNull(GmailRows.frame(listOf("  ", "111111", "a@b.invalid", "https://a.invalid",
            "OTP", "x".repeat(321), "y".repeat(601))))
        val page = requireNotNull(GmailRows.frame(listOf("z".repeat(321), "Poczta", "a".repeat(6000))))
        assertEquals(listOf(NavItem("n01", "Poczta", false)), page.nodes)
        val rows = (1..80).map { "Wiadomość $it" }
        val many = requireNotNull(GmailRows.frame(rows))
        assertEquals("n12", many.nodes.last().id)
        assertEquals(rows.take(12), many.nodes.map { it.text })
        val long = rows.map { it + " " + "x".repeat(300) }
        val bounded = requireNotNull(GmailRows.frame(long))
        assertTrue(bounded.nodes.sumOf { it.text.length } <= 2400)
        assertEquals(long.take(bounded.nodes.size), bounded.nodes.map { it.text })
    }
}
