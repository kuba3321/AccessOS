package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class CatalogChain167Test {
    // Synthetic installed identities. PackageManager and durable storage are outside this test.
    @Test fun selectedVisitCannotBorrowAnotherVisitOrSurviveRegrantOfTheSameAlias() {
        val pair = Core80.fresh()
        fun permit(g: Grant61): Owner106.Permit {
            val p = Owner106.Permit(g, Core80.fresh(), emptySet())
            return checkNotNull(Owner106.decode(g, p.namespace, pair, p.record(pair), false))
        }

        // Seven ASCII characters in each label put the first 128 offers exactly at 3072 bytes.
        val entries = (101..230).map { Grant61("org.example.map$it", "signed", 1, "Mapa$it", Access61.READ) }
        val grants = entries.associateBy { it.alias }
        val live = grants.mapValues { permit(it.value) }
        val tools = grants.keys.map { "app_$it" }
        assertEquals(130, live.size)
        assertTrue(Registry61.ownerRoom158(entries.dropLast(1), entries.last()))
        assertTrue(OwnerProtocol106.catalog167(tools))
        assertFalse(OwnerProtocol106.apps(tools))

        val user = Any()
        val service = Any()
        val first = entries.first()
        val other = entries[127]
        val last = entries.last()
        val previous = Owner106.Visit(user, live - entries.takeLast(2).map { it.alias }, service)
        val oldTask = previous.create("Odczytaj dane w ${other.label}.")
        assertTrue(OwnerProtocol106.start(oldTask.offered, Turn71()))
        assertEquals(other.alias, oldTask.route96(other.alias, emptyList()))

        val goal = "Porównaj dane w ${last.label} i ${first.label}."
        val selected = checkNotNull(OwnerCatalog167.select(grants, goal))
        assertEquals(setOf(first.alias, last.alias), selected)
        val visit = Owner106.Visit(user, live.filterKeys { it in selected }, service)
        val task = visit.create(goal)
        assertTrue(OwnerProtocol106.start(task.offered, Turn71()))
        assertEquals(selected.map { "app_$it" }.toSet() + "control61", task.offered.toSet())
        assertEquals(selected, task.applications95.keys)
        assertEquals(last.alias, task.route96(last.alias, emptyList()))
        assertThrows(IllegalArgumentException::class.java) { task.route96(other.alias, emptyList()) }

        val route = mapOf(last.alias to last)
        assertTrue(visit.valid(user, task, live, service, route))
        assertFalse(visit.valid(user, task, live, service, route + (other.alias to other)))
        // Even a route to the unaffected app must stop if its companion grant was replaced.
        val renewed = live + (first.alias to permit(first))
        assertFalse(visit.valid(user, task, renewed, service, route))
        val next = Owner106.Visit(user, renewed.filterKeys { it in selected }, service)
        val newTask = next.create(goal)
        assertEquals(task.offered, newTask.offered)
        assertFalse(next.valid(user, task, renewed, service, route))
        assertTrue(next.valid(user, newTask, renewed, service, route))
    }
}
