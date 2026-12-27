package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.Owner106.Catalog167
import pl.accessos.Owner106.Permit
import pl.accessos.Owner106.Scope

class OwnerVisit167Test {
    private val handle = Any()
    private val binding = Any()
    private val pair = Core80.fresh()
    private val atlas = Grant61("tools.atlas", "test", 1, "Atlas", Access61.NAV)
    private val garden = Grant61("tools.park", "test", 1, "Ogród", Access61.READ)
    private val small = mapOf(atlas.alias to Permit(atlas, Core80.fresh(), setOf(Scope.BROWSE)),
        garden.alias to Permit(garden, Core80.fresh(), emptySet()))
    private fun catalog(permits: Map<String, Permit>) = Catalog167(handle, binding, pair, permits)

    @Test fun smallDefaultOfferStaysCompleteButClarificationNeverFallsBackToIt() {
        val catalog = catalog(small)
        val goal = "Przeczytaj opis."
        val full = requireNotNull(catalog.visit(goal))
        assertEquals(small.keys, full.create(goal).applications95.keys)
        var asked = 0
        assertNull(catalog.visit(goal, "Brak takiej nazwy") { token -> assertSame(catalog, token); asked++ })
        assertNull(catalog.visit(goal, "Otwórz teraz Atlas") { asked++ })
        assertEquals(2, asked)
        val visit = requireNotNull(catalog.visit(goal, "Atlas") { asked++ })
        val task = visit.create(goal)
        assertEquals(2, asked)
        assertEquals(goal, task.goal)
        assertEquals(listOf("app_" + atlas.alias, "control61"), task.offered)
        assertEquals(setOf(atlas.alias), task.applications95.keys)
        assertTrue(visit.valid(handle, task, small, binding, mapOf(atlas.alias to atlas)))
        assertFalse(visit.valid(handle, task, small, binding, mapOf(garden.alias to garden)))
        assertFalse(visit.valid(handle, task, small - atlas.alias, binding))
        assertFalse(visit.valid(handle, task, small, Any()))
        assertFalse(visit.valid(Any(), task, small, binding))
    }

    @Test fun onlyExplicitlyNamedAppsFromOversizedCatalogueCanReachTheTask() {
        val large = (1..80).associate { index ->
            val g = Grant61("tools.guide$index", "test", 1, "Przewodnik przyrodniczy po lesie $index", Access61.READ)
            g.alias to Permit(g, Core80.fresh(), emptySet())
        } + small
        assertFalse(OwnerProtocol106.apps(large.keys.map { "app_" + it }))
        val catalog = catalog(large)
        var asked = 0
        assertNull(catalog.visit("Przeczytaj tytuł.") { token -> assertSame(catalog, token); asked++ })
        assertEquals(1, asked)
        val goal = "Odczytaj tytuł w aplikacji Atlas."
        val visit = requireNotNull(catalog.visit(goal) { asked++ })
        val task = visit.create(goal)
        assertEquals(1, asked)
        assertEquals(setOf(atlas.alias), task.applications95.keys)
        assertTrue(visit.valid(handle, task, large, binding))
        val permit = small.getValue(atlas.alias)
        for (replacement in listOf(permit.copy(namespace = Core80.fresh()), permit.copy(scopes = emptySet()))) {
            assertFalse(visit.valid(handle, task, large + (atlas.alias to replacement), binding))
        }
    }

    @Test fun clarificationSnapshotIncludesEveryScopePairingAndConnectionWithoutExposingLabels() {
        val mutable = small.toMutableMap()
        val token = catalog(mutable)
        mutable.remove(garden.alias)
        assertEquals(token, catalog(small.entries.reversed().associate { it.toPair() }))
        assertEquals(token.hashCode(), catalog(small).hashCode())
        assertNotEquals(token, catalog(mutable))
        assertNotEquals(token, Catalog167(Any(), binding, pair, small))
        assertNotEquals(token, Catalog167(handle, Any(), pair, small))
        assertNotEquals(token, Catalog167(handle, binding, Core80.fresh(), small))
        val saved = small.getValue(atlas.alias)
        assertNotEquals(token, catalog(small + (atlas.alias to saved.copy(scopes = emptySet()))))
        assertNotEquals(token, catalog(small + (atlas.alias to saved.copy(namespace = Core80.fresh()))))
        assertFalse(token.toString().contains(atlas.label))
    }

    @Test fun lostConnectionOrRevokedCatalogueCannotBecomeAClarification() {
        assertNull(Catalog167(handle, null, pair, small).visit("Odczytaj.", "Atlas") { error("Disconnected") })
        assertNull(catalog(emptyMap()).visit("Odczytaj.", "Atlas") { error("Revoked") })
    }
}
