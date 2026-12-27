package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Alternative109Test {
    private val grants = mapOf(
        "a" to Grant61("test.a", "s1", 1, "Jeden", Access61.NAV),
        "b" to Grant61("test.b", "s2", 1, "Dwa", Access61.READ))
    private val view = View60("test.a", 7, 42, 100, 100, listOf(
        Item60("n01", "Lipa", "Label", "", Box60(3, 5, 65, 28), emptyList())))
    private val first = Subgoal61("first", "a", "Odczytaj wskazanie")
    private val local = Subgoal61("local", "a", "Odczytaj jednostkę")
    private val read = Move60("done", "n01")

    @Test fun negotiatedAlternativeReducesAppSwitchesWithoutFreeingABlockedRead() {
        val goals = listOf(first, Subgoal61("blocked", "a", "Porównaj", listOf(first.id)),
            Subgoal61("remote", "b", "Odczytaj nazwę"), local,
            Subgoal61("last", "b", "Sprawdź zakres", listOf(local.id)))
        val scope = Scope61.fromPlan(goals, "a", grants, ControlProfile101.COMPLEX)
        val plan = requireNotNull(scope.planner)
        val run = Runtime60(maxSteps = 6) { 0L }
        assertTrue(scope.observe("a", view, run))
        assertEquals("b", scope.snapshot("", run).defer)
        assertEquals("a", scope.snapshot("", run, planning104 = true).defer)
        assertTrue(scope.defer("a", view, run))
        assertEquals(local, plan.current)
        assertEquals(0, plan.completed)
        assertTrue(scope.observe("a", view, run))
        assertNull(scope.snapshot("", run, true).defer)
        assertTrue(plan.verify("a", view, view, read, cited = true))
        assertTrue(run.advance(view, read))
        assertEquals(first, plan.current)
        assertEquals(listOf(first.objective), plan.context())
        assertEquals(Outcome61.PARTIAL, plan.outcome)
        assertTrue(plan.report().endsWith("Punkt 4. Lipa"))
        assertEquals(4, plan.remaining)
    }

    @Test fun staleOfferCannotSubstituteTheNextGoalWithTheSameAppAlias() {
        val goals = listOf(first, local, Subgoal61("last", "a", "Odczytaj skalę"))
        val scope = Scope61.fromPlan(goals, "a", grants, ControlProfile101.STANDARD)
        val plan = requireNotNull(scope.planner)
        val run = Runtime60 { 0L }
        assertTrue(scope.observe("a", view, run))
        assertEquals("a", scope.snapshot("", run, true).defer)
        val offer = requireNotNull(plan.alternative(true))
        assertEquals(local.id, offer.to)
        assertFalse(plan.defer(offer.copy(to = "last")) { throw AssertionError("Unrequested goal") })
        assertTrue(plan.verify("a", view, view, read, cited = true))
        assertFalse(scope.defer("a", view, run))
        assertEquals(local, plan.current)
        assertTrue(run.advance(view, read))
        assertEquals(1, plan.completed)
    }
}
