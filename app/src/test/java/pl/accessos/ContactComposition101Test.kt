package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ContactComposition101Test {
    @Test fun appendsSeveralLocalPhrasesWithoutDiscardingTheExistingText() {
        val first = requireNotNull(contactDraftEdit101("Dzień dobry.", " Proszę potwierdzić termin. "))
        val second = requireNotNull(contactDraftEdit101(first.after, "Do zobaczenia!"))
        assertEquals("Dzień dobry. Proszę potwierdzić termin. Do zobaczenia!", second.after)
        assertEquals(first.after, second.before)
    }

    @Test fun correctionOnlyChangesTheLatestFragmentOnItsOriginalVersion() {
        val first = requireNotNull(contactDraftEdit101("Spotkanie.", "W piątek."))
        val correction = requireNotNull(contactDraftEdit101(first.after, "W środę.", first))
        assertEquals("Spotkanie. W środę.", correction.after)
        assertEquals("Spotkanie. W piątek.", correction.before)
        assertNull(contactDraftEdit101(first.after + " Zmiana.", "W środę.", first))
    }

    @Test fun anInvalidOrTooLongFragmentCannotReplaceAnApprovedDraft() {
        val draft = "a".repeat(1996)
        val exact = requireNotNull(contactDraftEdit101(draft, "abc"))
        assertEquals(2000, exact.after.length)
        assertNull(contactDraftEdit101(exact.after, "Dalszy tekst"))
        assertNull(contactDraftEdit101(draft, "a\u202eb"))
        assertNull(contactDraftEdit101(draft, "\uD800"))
    }

    @Test fun approvalWindowStartsAfterFullPlaybackOfTheCurrentRevision() {
        val phone = ContactPhone101(ContactPerson101(7, "Fikcyjna Wrzos"), 8, "+12025550129", "")
        val handoff = requireNotNull(ContactHandoff101.create(phone, ContactChannel101.SMS, "Dzień dobry.", 10))
        assertTrue(handoff.played(true, 140_000))
        assertEquals("Dzień dobry.", handoff.consume(phone, 140_100)?.body)
        assertNull(handoff.consume(phone, 140_200))
        val late = requireNotNull(ContactHandoff101.create(phone, ContactChannel101.SMS, "Dzień dobry.", 10))
        assertTrue(late.played(true, 140_000))
        assertNull(late.consume(phone, 260_000))
    }

    @Test fun whatsappAcceptsExplicitCountryPrefixWithoutGuessingOne() {
        assertEquals("48202555010", contactWhatsApp101("0048202555010"))
        assertEquals("48202555010", contactWhatsApp101("+48202555010"))
        assertNull(contactWhatsApp101("202555010"))
        assertNull(contactWhatsApp101("0000202555010"))
    }
}
