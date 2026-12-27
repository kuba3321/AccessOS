package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ContactRules101Test {
    private val first = ContactPerson101(1, "Anna Łącka")
    private val another = ContactPerson101(2, "Anna Łącka")
    private val mobile = ContactPhone101(first, 7, "+48500000100", "komórkowy")

    @Test fun matchingNamesAndNicknamesKeepDistinctPeople() {
        assertEquals(listOf(first, another), contactMatches101(listOf(first, another, first)))
        assertNull(contactMatches101((1L..13L).map { ContactPerson101(it, "Anna") }))
    }

    @Test fun searchRejectsEmptyQueriesAndControlCharacters() {
        assertNull(contactQuery101("  "))
        assertNull(contactQuery101("Anna\nŁącka"))
        assertNull(contactQuery101("Anna\u202eŁącka"))
        assertEquals("Anna Łącka", contactQuery101("  Anna   Łącka  "))
    }

    @Test fun acceptsNumbersWithoutSendingUntrustedDialSequences() {
        assertEquals("+48500000100", contactNumber101("+48 (500) 000-100"))
        assertEquals("500000100", contactNumber101("500 000 100"))
        for (invalid in listOf("tel:500000100", "500000100;500", "*100#", "500000100,6", "01234+5")) {
            assertNull(contactNumber101(invalid))
        }
    }

    @Test fun whatsAppNeedsAnExplicitInternationalNumber() {
        assertNull(ContactHandoff101.create(mobile.copy(number = "500000100"), ContactChannel101.WHATSAPP, "", 10))
        val handoff = requireNotNull(ContactHandoff101.create(mobile, ContactChannel101.WHATSAPP, "", 10))
        assertTrue(handoff.played(true))
        assertEquals("48500000100", handoff.consume(mobile, 11)?.address)
    }

    @Test fun noHandoffWithoutCompleteReadbackAndIndependentDecision() {
        val handoff = requireNotNull(ContactHandoff101.create(mobile, ContactChannel101.SMS, "Dzień dobry.", 10))
        assertFalse(handoff.played(false))
        assertFalse(handoff.played(true))
        assertNull(handoff.consume(mobile, 11))
    }

    @Test fun recheckingAChangedContactInvalidatesTheApproval() {
        val handoff = requireNotNull(ContactHandoff101.create(mobile, ContactChannel101.PHONE, "", 10))
        assertTrue(handoff.played(true))
        assertNull(handoff.consume(mobile.copy(number = "+48500000101"), 11))
        assertNull(handoff.consume(mobile, 12))
    }

    @Test fun consentPassesOnlyForMatchingVersionWithinThePrivateWindow() {
        val body = "Spotkanie o 15:30.\nPrzynieś notatki."
        val handoff = requireNotNull(ContactHandoff101.create(mobile, ContactChannel101.SMS, body, 10))
        assertTrue(handoff.readback().contains(body))
        assertTrue(handoff.played(true))
        val result = handoff.consume(mobile, 11)
        assertEquals(ContactChannel101.SMS, result?.channel)
        assertEquals(mobile.number, result?.address)
        assertEquals(body, result?.body)
        assertNull(handoff.consume(mobile, 12))

        val expired = requireNotNull(ContactHandoff101.create(mobile, ContactChannel101.PHONE, "", 10))
        assertTrue(expired.played(true))
        assertNull(expired.consume(mobile, 120_010))
    }

    @Test fun rejectsDialBodyAndOpaqueCharactersInDraft() {
        assertNull(ContactHandoff101.create(mobile, ContactChannel101.PHONE, "Dzień dobry", 10))
        assertNull(ContactHandoff101.create(mobile, ContactChannel101.SMS, "Anna\u202e 123", 10))
    }
}
