package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Cases83Test {
    private val now = 1_800_000_000_000L
    private val week = 604_800_000L
    private val empty = byteArrayOf()
    private val a = "a".repeat(64)
    private val b = "b".repeat(64)
    private val task = Case83(Core80.fresh(), "Plan wycieczki", now, listOf(a,b,a), listOf(0,1,1))
    private fun save(item: Case83 = task) = Cases83.put(empty,item,now)

    @Test fun restoredCaseContainsOnlyHistoricalProgressWithFixedDeadline() {
        val saved = save()
        val restored = Cases83.read(saved,now+1).single()
        assertEquals(task,restored)
        assertTrue(restored.uncertain)
        assertEquals(0,restored.completed)
        assertEquals(now+week,restored.expires)
        val partial = restored.copy(completed=5,uncertain=false)
        val later = Cases83.put(saved,partial,now+week-1)
        assertEquals(partial,Cases83.read(later,now+week-1).single())
        assertTrue(Cases83.read(later,now+week).isEmpty())
        assertArrayEquals(empty,Cases83.prune(later,now+week))
        assertTrue(Cases83.read(later,now+1).isEmpty())
        assertThrows(IllegalArgumentException::class.java) { Cases83.put(later,partial,now+week) }
        assertThrows(IllegalArgumentException::class.java) { Cases83.put(later,partial,now+1) }
    }

    @Test fun rejectRebindingRollbackAndCompletionWithoutPrerequisites() {
        val partial = task.copy(completed=1)
        val saved = save(partial)
        for (invalid in listOf(task,partial.copy(completed=2),partial.copy(completed=8),
            partial.copy(uncertain=false),partial.copy(created=now+1),partial.copy(title="Inna sprawa"),
            partial.copy(scopes=listOf(b,a,b)),partial.copy(dependencies=listOf(0,0,1)))) {
            assertThrows(IllegalArgumentException::class.java) { Cases83.put(saved,invalid,now+1) }
        }
        for (invalid in listOf(task.copy(id="stara"),task.copy(scopes=emptyList(),dependencies=emptyList()),
            task.copy(scopes=List(7){a},dependencies=List(7){0}),task.copy(scopes=listOf(a,"?",b)),
            task.copy(dependencies=listOf(0)),task.copy(dependencies=listOf(0,2,1)),
            task.copy(dependencies=listOf(2,0,0)),task.copy(created=Long.MAX_VALUE),task.copy(created=now+1))) {
            assertThrows(IllegalArgumentException::class.java) { save(invalid) }
        }
    }

    @Test fun noSecretsInDescriptionsOrDiagnosticOutput() {
        assertTrue(Cases83.validTitle(task.title))
        for (bad in listOf("PIN","1 2 3 4","A@b.c","a\nB","HAsŁo", "token API", "https://abc.pl",
            "P a s s w o r d","", "   ", "W".repeat(22)+" "+"X".repeat(22)+" "+"Z".repeat(19))) {
            assertFalse(Cases83.validTitle(bad))
            assertThrows(IllegalArgumentException::class.java) { save(task.copy(title=bad)) }
        }
        for (sensitive in listOf(task.id,task.title,a,b)) assertFalse(task.toString().contains(sensitive))
    }

    @Test fun capacityDeletionAndExpiryAreIndependent() {
        val items = List(8) { task.copy(id=Core80.fresh(),created=now+it) }
        val saved = items.fold(empty) { data,item -> Cases83.put(data,item,item.created) }
        assertTrue(saved.size in 1..16_384)
        assertEquals(8,Cases83.read(saved,now+8).size)
        val full = (8 until 32).fold(saved) { data,i ->
            Cases83.put(data,task.copy(id=Core80.fresh(),created=now+i),now+i)
        }
        assertEquals(32,Cases83.read(full,now+32).size)
        assertThrows(IllegalArgumentException::class.java) { Cases83.put(full,task,now+32) }
        val remaining = Cases83.prune(saved,now+week+6)
        assertEquals(items.last(),Cases83.read(remaining,now+week+6).single())
        assertArrayEquals(empty,Cases83.remove(remaining,items.last().id,now+week+6))
    }

    @Test fun invalidFramingCannotExposeAPartialCaseOrAcceptAnotherWrite() {
        val saved = save()
        assertTrue(saved.isNotEmpty())
        for (broken in listOf(saved.copyOf(saved.size-1), saved+0.toByte(), ByteArray(16385))) {
            assertTrue(Cases83.read(broken,now).isEmpty())
            assertArrayEquals(empty,Cases83.prune(broken,now))
            assertThrows(IllegalArgumentException::class.java) { Cases83.put(broken,task,now) }
        }
    }
}
