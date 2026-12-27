package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Memory94Test {
    private val now = 10000L
    private fun place(n: Int) = Entry80(n.toString(16).padStart(32, '0'), 1, "place", "Park", changedAt = 100)
    private fun book(count: Int) = Snapshot80("a".repeat(32), personal = true, entries = List(count, ::place))

    @Test fun moreThanOneByteOfRecordsAndMoreThanFourNamesAndLinksAreAddressable() {
        val places = book(270)
        val links = places.entries.takeLast(7).map { it.id }
        val device = Entry80(kind = "device", name = "Lampa",
            aliases = listOf("Biała", "Mała", "Kuchenna", "Słaba", "Jasna", "Okrągła"), related = links)
        val active = Core80.apply(places, Edit80.Put(device), now)
        val match = Entity81.find(active, "device", listOf("okrągła"), "", now).single()
        assertEquals(271, active.entries.size)
        assertEquals(links, match.related)
        assertEquals(device.aliases, match.aliases)
        val removed = Core80.apply(active, Edit80.Remove(links[5]), now)
        assertEquals(links - links[5], removed.entries.last().related)
        assertEquals(2, removed.entries.last().version)
    }

    @Test fun broadQueriesMustAskForRefinementWithoutReturningTruncatedMatches() {
        assertThrows(Ambiguous81::class.java) {
            Entity81.find(book(100), "place", listOf("Park"), "", now)
        }
    }

    @Test fun overflowRejectsTheWholeEditIncludingExcessiveAliasesOrLinks() {
        val places = book(600)
        val lamp = Entry80(kind = "device", name = "Lampa")
        val manyNames = List(300) { "Biała mała lampa ogrodowa " + ('a' + it / 26) + ('a' + it % 26) }
        assertThrows(IllegalArgumentException::class.java) {
            Core80.apply(places, Edit80.Put(lamp.copy(aliases = manyNames)), now)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Core80.apply(places, Edit80.Put(lamp.copy(related = places.entries.map { it.id })), now)
        }
    }

    @Test fun changingSessionsRevokesPreviousHandlesEvenForIdenticalData() {
        val privateRevision = book(1).revision
        val before = MemorySession94()
        val handle = before.offer(privateRevision)
        assertEquals(handle, before.offer(privateRevision))
        assertTrue(before.matches(privateRevision, handle))
        assertNotEquals(privateRevision, handle)
        val after = MemorySession94()
        assertFalse(after.matches(privateRevision, handle))
        assertNotEquals(handle, after.offer(privateRevision))
        assertFalse(after.matches(privateRevision, handle))
        assertFalse(before.matches("b".repeat(32), handle))
    }

    @Test fun queuedEditCannotChangeAfterReviewWhenTheFormReusesCollections() {
        val places = book(7)
        val links = places.entries.map { it.id }.toMutableList()
        val aliases = mutableListOf("Lampa", "Mała", "Kuchenna", "Słaba", "Jasna", "Okrągła")
        val change = Edit80.Put(Entry80(kind = "device", name = "Lampka", aliases = aliases, related = links))
        aliases.clear()
        links.clear()
        val selected = Core80.apply(places, change, now).entries.last()
        assertEquals(7, selected.related.size)
        assertEquals("Okrągła", selected.aliases.last())
        val speech = selected.description81(places.entries)
        assertTrue(speech.contains("Okrągła"))
        assertTrue(speech.contains("Wariant 7 z 7"))
    }

    @Test fun querySizeAndStoreBudgetAreBoundedIndependentlyOfRecordCount() {
        val places = book(50)
        val items = List(25) { i -> Entry80((i+50).toString(16).padStart(32, '0'), 1, "device", "Lampa",
            related = places.entries.map { it.id }, changedAt = 100) }
        assertThrows(Ambiguous81::class.java) {
            Entity81.find(places.copy(entries = places.entries + items), "device", listOf("Lampa"), "", now)
        }
        val tooMany = List(320) { i -> items.first().copy(id = (i+50).toString(16).padStart(32, '0')) }
        val full = places.copy(entries = places.entries + tooMany)
        assertThrows(IllegalArgumentException::class.java) { Core80.checked(full) }
    }
}
