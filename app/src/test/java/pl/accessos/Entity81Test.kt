package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Entity81Test {
    private val floor = Entry80("a".repeat(32), 1, "place", "Piętro", aliases = listOf("Góra"))
    private val meter = Entry80("b".repeat(32), 1, "device", "Sonda", "Czujnik temperatury",
        listOf("Żółta"), listOf(floor.id))
    private val other = Entry80("c".repeat(32), 1, "device", "Termometr", "Parter")
    private val book = Snapshot80("rev", personal = true, entries = listOf(floor, meter, other))

    @Test fun alternativesRequireWholeWordsAndOneDirectNamedRelation() {
        val terms = listOf("termometr", "czujnik temperatury")
        assertEquals(listOf(meter), Entity81.find(book, "device", terms, " GÓRA ", 10))
        assertEquals(listOf(meter), Entity81.find(book, "any", listOf("zolta"), "", 10))
        assertEquals(listOf(meter), Entity81.find(book, "device", emptyList(), "Piętro", 10))
        assertTrue(Entity81.find(book, "device", listOf("czujnik wilgotności"), "Góra", 10).isEmpty())
        assertTrue(Entity81.find(book, "device", listOf("son"), "", 10).isEmpty())
        assertTrue(Entity81.find(book, "person", listOf("sonda"), "", 10).isEmpty())
        assertTrue(Entity81.find(book, "device", terms, floor.id, 10).isEmpty())
        assertTrue(Entity81.find(book.copy(entries = listOf(meter)), "device", terms, "Góra", 10).isEmpty())
    }

    @Test fun rankingCannotChooseAnIdentityOrSilentlyDisambiguateALink() {
        val one = Entry80("d".repeat(32), 1, "person", "Ala Zimowa")
        val two = Entry80("e".repeat(32), 1, "person", "Alicja", aliases = listOf("Ala"))
        val people = book.copy(entries = listOf(one, two))
        assertEquals(listOf(two, one), Entity81.find(people, "person", listOf("Ala"), "", 10))
        val twin = floor.copy(id = "f".repeat(32), name = "Poddasze")
        assertThrows(Ambiguous81::class.java) {
            Entity81.find(book.copy(entries = book.entries + twin), "device", listOf("Sonda"), "Góra", 10)
        }
    }

    @Test fun expirationAtEitherEndAndClockRollbackLeaveNoLiveReference() {
        val linked = book.copy(entries = listOf(floor.copy(expiresAt = 10), meter))
        assertEquals(listOf(meter), Entity81.find(linked, "any", listOf("Sonda"), "Góra", 9))
        assertThrows(Expired81::class.java) { Entity81.find(linked, "any", listOf("Sonda"), "Góra", 10) }
        val stale = book.copy(entries = listOf(floor, meter.copy(changedAt = 5, expiresAt = 10)))
        for (now in listOf(4L, 10L))
            assertThrows(Expired81::class.java) { Entity81.find(stale, "device", emptyList(), "Góra", now) }
        assertTrue(Entity81.find(stale.copy(personal = false), "device", emptyList(), "Góra", 7).isEmpty())
    }

    @Test fun aQueryForOneValueCannotHideContradictoryFactsInTheSameScope() {
        val a = Entry80("d".repeat(32), 1, "fact", "Kolor ścian", "Biały", related = listOf(floor.id))
        val b = a.copy(id = "e".repeat(32), name = "KOLOR  s\u0301cian", detail = "Czerwony")
        val conflict = book.copy(entries = book.entries + listOf(a, b))
        assertThrows(Conflict81::class.java) { Entity81.find(conflict, "fact", listOf("Biały"), "Góra", 10) }
        val corrected = book.copy(entries = book.entries + listOf(a, b.copy(expiresAt = 10)))
        assertEquals(listOf(a), Entity81.find(corrected, "fact", listOf("Kolor"), "Góra", 10))
        val distinct = book.copy(entries = book.entries + listOf(a, b.copy(related = listOf(other.id))))
        assertEquals(listOf(a), Entity81.find(distinct, "fact", listOf("Kolor"), "Góra", 10))
        val duplicate = book.copy(entries = book.entries + meter.copy(version = 2))
        assertThrows(Conflict81::class.java) { Entity81.find(duplicate, "device", listOf("Sonda"), "", 10) }
    }

    @Test fun emptyOrMalformedSelectorsCannotBecomeABulkRead() {
        for (terms in listOf(emptyList(), listOf(" "), listOf("…"), listOf("A".repeat(37)),
            listOf("Sonda", "a\u200Bb"), List(5) { "Sonda" }))
            assertThrows(IllegalArgumentException::class.java) { Entity81.find(book, "any", terms, "", 10) }
        assertThrows(IllegalArgumentException::class.java) { Entity81.find(book, "all", listOf("A"), "", 10) }
        assertThrows(IllegalArgumentException::class.java) { Entity81.find(book, "any", listOf("A"), " ", 10) }
    }
}
