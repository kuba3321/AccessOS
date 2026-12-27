package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ScopeChoices163Test {
    private val grants = mapOf(
        "a" to Grant61("test.a", "s1", 1, "Jeden", Access61.NAV),
        "b" to Grant61("test.b", "s2", 1, "Dwa", Access61.READ))
    private val view = View60("test.a", 7, 42, 100, 100, listOf(
        Item60("n01", "Lipa", "Label", "", Box60(3, 5, 65, 28), emptyList())))
    private val first = Subgoal61("first", "a", "Odczytaj wskazanie")
    private val goals = listOf(first, Subgoal61("blocked", "a", "Porównaj", listOf(first.id)),
        Subgoal61("remote", "b", "Odczytaj jednostkę"), Subgoal61("last", "b", "Odczytaj zakres"))
    private fun scope() = Scope61.fromPlan(goals, "a", grants, ControlProfile101.COMPLEX)
    private fun offer(scope: Scope61, runtime: Runtime60): Phase62 {
        assertTrue(scope.observe("a", view, runtime))
        return scope.snapshot("", runtime, planning104 = true, choices163 = true)
    }

    @Test fun opaqueIdsDistinguishReadyGoalsInOneAppWithoutReleasingDependencies() {
        val scope = scope()
        val runtime = Runtime60 { 0L }
        val phase = offer(scope, runtime)
        assertNull(phase.defer)
        assertEquals(listOf("r1", "r2"), phase.ready163.map { it.id })
        assertEquals(listOf("b", "b"), phase.ready163.map { it.app })
        assertEquals(goals.drop(2).map { it.objective }, phase.ready163.map { it.objective })
        assertTrue(scope.defer("a", view, runtime, "r2"))
        assertEquals(goals.last(), scope.planner?.current)
        assertEquals(0, scope.completed)
        assertFalse(scope.defer("a", view, runtime, "r2"))
    }

    @Test fun invalidChoiceOrChangedObservationConsumesTheOffer() {
        for (invalid in listOf("", "r0", "R1", "r01", "r1 ", "r3", "last", "b")) {
            val scope = scope()
            val runtime = Runtime60 { 0L }
            offer(scope, runtime)
            assertFalse(scope.defer("a", view, runtime, invalid))
            assertFalse(scope.defer("a", view, runtime, "r1"))
            assertEquals(first, scope.planner?.current)
        }
        val scope = scope()
        val runtime = Runtime60 { 0L }
        offer(scope, runtime)
        assertFalse(scope.defer("a", view.copy(revision = 43), runtime, "r2"))
        assertFalse(scope.defer("a", view, runtime, "r2"))
    }

    @Test fun replacementOfAnyFrozenGrantVetoesSelection() {
        val scope = scope()
        val runtime = Runtime60 { 0L }
        offer(scope, runtime)
        (scope.grants as MutableMap<String, Grant61>)["b"] = grants.getValue("b").copy(version = 2)
        assertFalse(scope.defer("a", view, runtime, "r2"))
        assertEquals(first, scope.planner?.current)
        assertTrue(scope.snapshot("", runtime, true, true).ready163.isEmpty())
    }

    @Test fun anotherRuntimeWithIdenticalPageAndAliasesCannotTakeOverAnOffer() {
        val original = scope()
        val firstRun = Runtime60 { 0L }
        val otherRun = Runtime60 { 0L }
        offer(original, firstRun)
        offer(scope(), otherRun)
        assertFalse(original.defer("a", view, otherRun, "r1"))
        assertFalse(original.defer("a", view, firstRun, "r1"))
        assertEquals(first, original.planner?.current)
    }

    @Test fun correctionAndLegacyOffersCannotReuseIdsOrBypassBudget() {
        val scope = scope()
        val runtime = Runtime60 { 0L }
        offer(scope, runtime)
        val corrected = scope.snapshot("Uwzględnij opis", runtime, true, true)
        assertTrue(corrected.ready163.isEmpty())
        assertNull(corrected.defer)
        assertFalse(scope.defer("a", view, runtime, "r1"))
        val old = scope.snapshot("", runtime, true)
        assertEquals("b", old.defer)
        assertTrue(old.ready163.isEmpty())
        assertFalse(scope.defer("a", view, runtime, "r1"))
        assertTrue(offer(this.scope(), Runtime60(maxSteps = 4) { 0L }).ready163.isEmpty())
    }

    @Test fun onlyAProvedRemoteReadReopensChoicesAndUnlocksItsOwnDependants() {
        val remote = goals[2]
        val unlocked = Subgoal61("after", "b", "Odczytaj nazwę", listOf(remote.id))
        val scope = Scope61.fromPlan(goals + unlocked, "a", grants, ControlProfile101.COMPLEX)
        val plan = requireNotNull(scope.planner)
        val run = Runtime60 { 0L }
        val done = Move60("done", "n01")
        val other = view.copy(pkg = "test.b", window = 8, revision = 43)
        assertEquals(listOf(remote.objective, goals.last().objective), offer(scope,run).ready163.map { it.objective })
        val stale = plan.alternatives163().last()
        assertTrue(scope.defer("a", view, run, "r1"))
        assertTrue(scope.observe("b", other, run))
        assertFalse(plan.verify("b", other, view, done, cited = true))
        assertTrue(scope.snapshot("", run, true, true).ready163.isEmpty())
        assertFalse(scope.defer("b", other, run, "r1"))
        assertTrue(plan.verify("b", other, other, done, cited = true))
        assertTrue(run.advance(other, done))
        assertEquals(first, plan.current)
        val back = view.copy(revision = 44)
        assertTrue(scope.observe("a", back, run))
        assertNull(scope.snapshot("", run, true).defer)
        val again = scope.snapshot("", run, true, true)
        assertEquals(listOf(first.objective), again.context)
        assertEquals(listOf(goals.last().objective, unlocked.objective), again.ready163.map { it.objective })
        assertFalse(plan.defer(stale) { error("Old offer reused") })
        assertTrue(scope.defer("a", back, run, "r2"))
        assertEquals(unlocked, plan.current)
        assertEquals(listOf(unlocked.objective, "remote — Lipa"), plan.context())
        assertEquals(1, plan.completed)
        assertEquals(4, plan.remaining)
        assertTrue(plan.alternatives163().isEmpty())
    }

    @Test fun anotherDeferralCannotBorrowTheReservedReadBudget() {
        val scope = scope()
        val run = Runtime60(maxSteps = goals.size+1) { 0L }
        val done = Move60("done", "n01")
        val other = view.copy(pkg = "test.b", window = 8)
        assertEquals(2, offer(scope,run).ready163.size)
        assertTrue(scope.defer("a", view, run, "r1"))
        assertTrue(scope.observe("b", other, run))
        assertTrue(scope.planner!!.verify("b", other, other, done, cited = true))
        assertTrue(run.advance(other, done))
        assertTrue(offer(scope,run).ready163.isEmpty())
        assertFalse(scope.defer("a", view, run, "r1"))
        assertTrue(run.allows(view,done))
    }

    @Test fun unexportableAndEquivalentGoalsAreNotChoicesOrRemovedObligations() {
        val hidden = Subgoal61("hidden", "b", "Odczytaj nazwisko")
        val duplicate = first.copy(id = "duplicate", objective = "ODCZYTAJ wskazanie!")
        val differentApp = first.copy(id = "other", app = "b")
        val scope = Scope61.fromPlan(listOf(first, hidden, duplicate, differentApp, goals.last()),
            "a", grants, ControlProfile101.COMPLEX)
        val run = Runtime60 { 0L }
        val phase = offer(scope,run)
        assertEquals(listOf("r1","r2"), phase.ready163.map { it.id })
        assertEquals(listOf(first.objective, goals.last().objective), phase.ready163.map { it.objective })
        assertTrue(scope.defer("a", view, run, "r1"))
        val plan = requireNotNull(scope.planner)
        assertEquals(differentApp, plan.current)
        assertEquals(5, plan.remaining)
        assertEquals(0, scope.completed)
    }

    @Test fun equivalentReadingCannotDeferToItselfOrHideAnotherDecimal() {
        val active = first.copy(objective = "Odczytaj wynik dla 2,5 km")
        val same = active.copy(id = "echo", objective = "Odczytaj wynik dla 2,5 km.")
        val other = active.copy(id = "different", objective = "Odczytaj wynik dla 25 km")
        val scope = Scope61.fromPlan(listOf(active, same, other), "a", grants, ControlProfile101.STANDARD)
        val run = Runtime60 { 0L }
        assertEquals(listOf(other.objective), offer(scope,run).ready163.map { it.objective })
        assertFalse(scope.defer("a", view, run, "r2"))
        assertEquals(active, scope.planner!!.current)
    }
}
