package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Capsule96Test {
    private val request = "Odczytaj pogodę na jutro"
    private val correction = "Poprawka, chodzi o piątek o 18:20."
    private val first = Subgoal61("a", "pogoda", "Prognoza na piątek")
    private val second = Subgoal61("b", "pogoda", "Temperatura", listOf("a"))
    private val third = Subgoal61("c", "pogoda", "Ostrzeżenia")
    private val plan = listOf(first, second, third)

    @Test fun preservesClarificationAndCorrectionUntilCancellation() {
        val turns = mutableListOf(request, "Po południu", correction)
        val expected = turns.toList()
        val capsule = requireNotNull(Capsule96.create(turns))
        turns.clear()
        assertFalse(capsule.missing)
        assertEquals(expected, capsule.turns)
        assertEquals(expected, capsule.goals)
        assertNull(capsule.clarification)
        val spoken = requireNotNull(capsule.reminder)
        assertTrue(spoken.indexOf(request) >= 0)
        assertTrue(spoken.indexOf(correction) > spoken.indexOf(request))
        assertFalse(capsule.toString().contains(request))
        capsule.forget()
        assertNull(capsule.reminder)
        assertTrue(capsule.turns.isEmpty())
        assertTrue(capsule.goals.isEmpty())
    }

    @Test fun aTurnNeverDisappearsSilentlyAndUnsafeTextIsNotRetained() {
        for (invalid in listOf("PIN 1234", "", "abc@example.org", "hasło", "Cel ".repeat(125) + "?")) {
            val capsule = requireNotNull(Capsule96.create(listOf(request, invalid), plan))
            assertTrue(capsule.missing)
            assertFalse(capsule.clarification.isNullOrBlank())
            assertEquals(listOf(request), capsule.turns)
            assertTrue(capsule.goals.isEmpty())
            assertTrue(capsule.remaining.isEmpty())
            assertTrue(capsule.ready.isEmpty())
            if (invalid.isNotEmpty()) assertFalse(capsule.reminder.orEmpty().contains(invalid))
        }
        val onlyPrivate = requireNotNull(Capsule96.create(listOf("PIN 1234")))
        assertNull(onlyPrivate.reminder)
        assertTrue(onlyPrivate.missing)
        val lacking = requireNotNull(Capsule96.create(listOf(request), needsClarification = true))
        assertTrue(lacking.missing)
        assertTrue(lacking.goals.isEmpty())
        assertFalse(lacking.clarification.isNullOrBlank())
    }

    @Test fun sixWholeTurnsAndNoSilentTruncation() {
        val turns = List(6) { "długa ".repeat(82) + "końcówka" }
        val capsule = requireNotNull(Capsule96.create(turns))
        assertEquals(3000, capsule.turns.sumOf { it.length })
        assertEquals(turns, capsule.goals)
        assertEquals(6, Regex("końcówka").findAll(requireNotNull(capsule.reminder)).count())
        assertNull(Capsule96.create(turns + request))
        assertNull(Capsule96.create(emptyList()))
    }

    @Test fun onlyReadyUntouchedGoalsRemainEligible() {
        val untouched = requireNotNull(Capsule96.create(listOf(request), plan))
        assertEquals(plan, untouched.remaining)
        assertEquals(listOf(first, third), untouched.ready)
        val pending = requireNotNull(Capsule96.create(listOf(request), plan, completed=setOf("a"), uncertain=setOf("c")))
        assertEquals(listOf(second), pending.remaining)
        assertEquals(listOf(second.objective), pending.goals)
        val blocked = requireNotNull(Capsule96.create(listOf(request), plan, uncertain=setOf("a")))
        assertEquals(listOf(second, third), blocked.remaining)
        assertEquals(listOf(third), blocked.ready)
        pending.forget()
        assertTrue(pending.remaining.isEmpty())
        assertTrue(pending.ready.isEmpty())
        val done = requireNotNull(Capsule96.create(listOf(request), plan, completed=setOf("a","b","c")))
        assertTrue(done.goals.isEmpty())
        assertTrue(done.remaining.isEmpty())
    }

    @Test fun malformedOrImpossibleProgressIsRejected() {
        fun create(steps: List<Subgoal61> = plan, completed: Set<String> = emptySet(), uncertain: Set<String> = emptySet()) =
            Capsule96.create(listOf(request),steps,completed,uncertain)
        assertNull(create(plan + first))
        assertNull(create(plan + first.copy(id="d", objective="Hasło")))
        assertNull(create(listOf(first.copy(dependsOn=listOf("b")),second)))
        assertNull(create(listOf(second)))
        assertNull(create(listOf(first,second.copy(dependsOn=listOf("a","a")))))
        assertNull(create(completed=setOf("a"), uncertain=setOf("a")))
        assertNull(create(completed=setOf("b")))
        assertNull(create(uncertain=setOf("missing")))
        val six = List(6) { first.copy(id="goal$it") }
        assertEquals(6, requireNotNull(create(six)).ready.size)
        assertNull(create(six+third))
    }
    @Test fun secretSplitAcrossUserTurnsIsNeverReassembled() {
        for (split in listOf(listOf("1","2","3","4"), listOf("To mój P", "I", "N 23"), listOf("Numer 123", "456"))) {
            val capsule = requireNotNull(Capsule96.create(split))
            assertTrue(capsule.missing)
            assertTrue(capsule.turns.isEmpty())
            assertNull(capsule.reminder)
            assertTrue(capsule.goals.isEmpty())
        }
    }

    @Test fun externallyMutableInputCannotRewriteProgress() {
        val dependencies = mutableListOf("a")
        val verified = mutableSetOf("a")
        val steps = mutableListOf(first, second.copy(dependsOn = dependencies))
        val capsule = requireNotNull(Capsule96.create(listOf(request), steps, completed = verified))
        verified.clear()
        dependencies.clear()
        steps.clear()
        assertEquals(setOf("a"), capsule.completed)
        assertEquals(listOf(second), capsule.ready)
        capsule.forget()
        assertTrue(capsule.completed.isEmpty())
    }
}
