package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ScopeCorrection179Test {
    private val grant = Grant61("org.example.guide", "signed", 2, "Atlas", Access61.NAV)
    private val other = Grant61("org.example.weather", "signed", 3, "Pogoda", Access61.READ)
    private val grants = mapOf("a" to grant, "b" to other)
    private val view = View60(grant.pkg, 8, 3, 360, 760, listOf(
        Item60("n01", "Atlas", "TextView", "heading", Box60(0, 0, 350, 55), emptyList())))
    private val done = Move60("done", "n01")
    private val goals = listOf(Subgoal61("A", "a", "Odczytaj tytuł"),
        Subgoal61("B", "a", "Odczytaj opis", listOf("A")),
        Subgoal61("C", "b", "Odczytaj prognozę"))
    private fun scope() = Scope61.fromPlan(goals, "a", grants, ControlProfile101.COMPLEX)

    @Test fun repeatedCorrectionsReplaceOnlyTheCurrentObjectiveAfterFreshObservation() {
        val scope = scope()
        val planner = requireNotNull(scope.planner)
        val run = Runtime60(12, control101 = scope.control101, owner106 = true) { 0L }
        val first = requireNotNull(scope.correctionKey179("a"))
        assertNull(scope.correctionKey179("b"))
        assertTrue(scope.observe("a", view, run))
        assertTrue(planner.verify("a", view, view, done))
        assertTrue(run.advance(view, done))
        assertTrue(scope.observe("a", view, run))
        val current = requireNotNull(scope.correctionKey179("a"))
        assertNotEquals(first, current)
        val original = planner.context()
        assertTrue(original.last().contains("Atlas"))
        for (text in listOf("Pierwszy akapit", "Tylko drugi akapit")) {
            assertTrue(scope.correct(text, planning104 = true))
            assertTrue(run.pause(remaining = planner.remaining))
            assertTrue(planner.pause())
            assertEquals(current, scope.correctionKey179("a"))
            assertTrue(scope.snapshot(text, run, true).context.isEmpty())
            assertTrue(run.resume() && planner.resume("a"))
            assertTrue(scope.snapshot(text, run, true).context.isEmpty())
            assertTrue(scope.observe("a", view, run))
            val phase = scope.snapshot(text, run, planning104 = true, choices163 = true)
            assertEquals(listOf("Odczytaj opis. Korekta użytkownika: $text") + original.drop(1), phase.context)
            assertTrue(phase.ready163.isEmpty())
            assertNull(phase.defer)
            assertEquals("b", phase.next)
            assertEquals(current, scope.correctionKey179("a"))
            assertEquals(original, planner.context())
            assertEquals(1, planner.completed)
        }
        assertTrue(planner.verify("a", view, view, done))
        assertTrue(run.advance(view, done))
        assertNull(scope.correctionKey179("a"))
        assertNotNull(scope.correctionKey179("b"))
        val fresh = view.copy(pkg = other.pkg, window = 9)
        assertTrue(scope.observe("b", fresh, run))
        assertEquals(listOf(goals.last().objective), scope.snapshot("", run, true).context)
        assertTrue(planner.verify("b", fresh, fresh, done))
        assertNull(scope.correctionKey179("b"))
        assertFalse(scope.correct("Drugi dzień", true))
    }

    @Test fun helperAndDeferredReadsHaveSeparateKeysEvenWhenTheAppDoesNotChange() {
        val scope = scope()
        val planner = requireNotNull(scope.planner)
        val parent = requireNotNull(scope.correctionKey179("a"))
        assertTrue(planner.split104("Odczytaj nazwę rozdziału") {
            assertNull(scope.correctionKey179("a"))
            true
        })
        assertNotEquals(parent, requireNotNull(scope.correctionKey179("a")))
        assertTrue(planner.verify("a", view, view, done, cited = true))
        assertEquals(parent, scope.correctionKey179("a"))
        val reordered = Scope61.fromPlan(goals.take(2).map { it.copy(dependsOn = emptyList()) },
            "a", grants, ControlProfile101.STANDARD)
        val before = requireNotNull(reordered.correctionKey179("a"))
        assertTrue(requireNotNull(reordered.planner).defer { true })
        assertNotEquals(before, requireNotNull(reordered.correctionKey179("a")))
    }

    @Test fun revokedOrUncertainScopeDoesNotAcceptAnotherCorrection() {
        val scope = scope()
        assertFalse(scope.correct("PIN 1234", true))
        assertFalse(scope.correct("a".repeat(136), true))
        (scope.grants as MutableMap<String, Grant61>)["b"] = other.copy(version = 4)
        assertNull(scope.correctionKey179("a"))
        assertFalse(scope.correct("Sam tytuł", true))
        val uncertain = scope()
        assertFalse(requireNotNull(uncertain.planner).verify("a", view, view,
            Move60("read_image", value = "Atlas", box = view.items.first().box)))
        assertNull(uncertain.correctionKey179("a"))
        assertFalse(uncertain.correct("Sam tytuł", true))
        val stopped = scope()
        requireNotNull(stopped.planner).stop()
        assertNull(stopped.correctionKey179("a"))
        assertFalse(stopped.correct("Sam tytuł", true))
    }

    @Test fun unplannedKeyBelongsOnlyToTheSelectedApp() {
        val task = Task50("Odczytaj nagłówek.", listOf("app_" + grant.alias, "app_" + other.alias, "control61"))
        val scope = Scope61.parse(grant.alias, task, listOf(grant, other).associateBy { it.alias })
        assertNotNull(scope.correctionKey179(grant.alias))
        assertNull(scope.correctionKey179(other.alias))
        assertTrue(scope.correct("Sam tytuł"))
    }
}
