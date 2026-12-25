package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Recovery62Test {
    private val first = Item60("n01", "Lipa", "Button", "", Box60(3, 5, 65, 28), listOf("click"))
    private val second = first.copy(id = "n02", text = "Buk", box = Box60(3, 35, 65, 65))
    private val page = View60("test.one", 7, 42, 100, 100, listOf(first, second))
    private val click = Move60("click", "n01")
    private val done = Move60("done", "n02")
    private var time = 0L
    private val run = Runtime60 { time }
    private val grants = mapOf(
        "a" to Grant61("test.one", "s1", 1, "Jeden", Access61.NAV),
        "b" to Grant61("test.two", "s2", 1, "Dwa", Access61.READ)
    )
    private val start = Subgoal61("A", "a", "Odczyt pierwszy")
    private val blocked = Subgoal61("B", "a", "Odczyt zależny", listOf("A"))
    private val other = Subgoal61("C", "b", "Odczyt niezależny")
    private val otherPage = page.copy(pkg = "test.two", items = listOf(second.copy(text = "Dąb")))
    private fun scope(vararg goals: Subgoal61) = Scope61.fromPlan(goals.toList(), "a", grants)

    @Test fun revisitingRenumberedControlsBlocksTheSameClickAndItsTapButKeepsOtherOptions() {
        assertTrue(run.observe(page))
        run.sent(page, click)
        val again = page.copy(window = 9, revision = 50, items = listOf(
            second.copy(id = "n01"), first.copy(id = "n02", state = "focused")
        ))
        assertTrue(run.observe(again))
        assertFalse(run.allows(again, Move60("click", "n02")))
        assertTrue(run.available(again).items[1].ops.isEmpty())
        assertTrue(run.allows(again, click))
        run.sent(again, Move60("vision"))
        assertTrue(run.observe(again))
        assertFalse(run.allows(again, Move60("tap", box = first.box)))
        assertTrue(run.allows(again, Move60("tap", box = second.box)))
    }

    @Test fun aWrongBranchReturnsToAnAlternativeWithoutCarryingItIntoTheNextGoal() {
        val wrong = page.copy(items = listOf(first.copy(text = "Dąb")))
        assertTrue(run.observe(page))
        run.sent(page, click)
        assertTrue(run.observe(wrong))
        run.sent(wrong, Move60("back"))
        assertTrue(run.observe(page))
        assertTrue(run.history().last().contains("inną drogę"))
        assertFalse(run.allows(page, click))
        assertTrue(run.allows(page, Move60("click", "n02")))
        assertTrue(run.advance(page, done))
        assertTrue(run.observe(page))
        assertTrue(run.history().none { "back" in it || "click" in it })
        assertFalse(run.allows(page, click))
    }

    @Test fun onlyAnAlreadyReadyGoalCanBeOfferedEvenWhenTheImmediateSuccessorIsBlocked() {
        val plan = scope(start, blocked, other)
        assertTrue(run.observe(page))
        val p = plan.snapshot("", run)
        assertEquals("a", p.next)
        assertEquals("b", p.defer)
        assertEquals(listOf("Odczyt pierwszy"), p.context)
        assertNull(scope(start, blocked).snapshot("", run).defer)
    }

    @Test fun aCorrectionKeepsEveryPrerequisiteEvenAtTheMaximalFanIn() {
        val predecessors = (1..5).map { start.copy(id = "s$it", objective = "Pomiar $it") }
        val last = blocked.copy(dependsOn = listOf("s1", "s2", "s3", "s4", "s5"))
        val plan = scope(*(predecessors + last).toTypedArray())
        for (i in 1..5) {
            val v = page.copy(items = listOf(second.copy(text = "Wynik $i")))
            assertTrue(run.observe(v))
            assertTrue(plan.planner!!.verify("a", v, v, done))
            assertTrue(run.advance(v, done))
        }
        assertTrue(run.observe(page))
        val packet = plan.snapshot("W innej jednostce", run)
        assertTrue(packet.context.first().contains("Odczyt zależny"))
        assertTrue(packet.context.first().contains("W innej jednostce"))
        assertEquals((1..5).map { "s$it — Wynik $it" }, packet.context.drop(1))
        assertEquals("", packet.next)
    }

    @Test fun deferralPreservesProofsAndRequiresARealReadBeforeReturning() {
        val later = start.copy(id = "D", objective = "Kolejny", dependsOn = listOf("B"))
        val plan = scope(start, blocked, later, other)
        val planner = plan.planner!!
        assertTrue(run.observe(page))
        assertTrue(planner.verify("a", page, page, done))
        assertTrue(run.advance(page, done))
        assertTrue(run.observe(page))
        run.sent(page, click)
        assertTrue(run.observe(page))
        assertEquals("b", plan.snapshot("", run).defer)
        assertTrue(plan.defer("a", page, run))
        assertFalse(plan.defer("a", page, run))
        assertEquals(1, plan.completed)
        assertFalse(run.allows(page, done))
        assertTrue(run.observe(otherPage))
        val phase = plan.snapshot("", run)
        assertNull(phase.defer)
        assertEquals("a", phase.next)
        assertEquals(listOf("Odczyt niezależny"), phase.context)
        assertFalse(plan.defer("b", otherPage, run))
        assertFalse(planner.verify("b", otherPage, otherPage.copy(revision = 60), done))
        assertEquals(other, planner.current)
        assertTrue(planner.verify("b", otherPage, otherPage, done))
        assertTrue(run.advance(otherPage, done))
        assertTrue(run.observe(page))
        assertFalse(run.allows(page, click))
        assertEquals(2, plan.completed)
        assertEquals(blocked, planner.current)
        assertEquals(listOf("Odczyt zależny", "A — Buk"), plan.snapshot("", run).context)
        assertEquals(Outcome61.PARTIAL, planner.outcome)
        assertTrue(planner.verify("a", page, page, Move60("done", first.id)))
        assertTrue(run.advance(page, Move60("done", first.id)))
        assertTrue(run.observe(page))
        assertEquals(listOf("Kolejny", "B — Lipa"), plan.snapshot("", run).context)
        assertTrue(planner.verify("a", page, page, done))
        assertEquals(Outcome61.COMPLETED, planner.outcome)
        assertEquals(4, plan.completed)
        assertTrue(planner.report().endsWith("Punkt 1. Buk. Punkt 2. Lipa. Punkt 3. Buk. Punkt 4. Dąb"))
    }

    @Test fun stalePausedCorrectedOrStoppedProposalsCannotReorderAnything() {
        val plan = scope(start, other)
        assertTrue(run.observe(page))
        assertFalse(plan.defer("a", page, run))
        assertEquals("b", plan.snapshot("", run).defer)
        assertFalse(plan.defer("a", page.copy(window = 42), run))
        assertFalse(plan.defer("b", page, run))
        assertTrue(run.pause())
        assertTrue(plan.planner!!.pause())
        assertFalse(plan.defer("a", page, run))
        assertTrue(run.resume())
        assertTrue(plan.planner.resume("a"))
        assertFalse(plan.defer("a", page, run))
        assertTrue(run.observe(page))
        assertFalse(plan.defer("a", page, run))
        assertTrue(plan.correct("Pokaż inną jednostkę"))
        assertNull(plan.snapshot("Pokaż inną jednostkę", run).defer)
        assertFalse(plan.defer("a", page, run))
        assertFalse(plan.correct("PIN 1234"))
        assertFalse(plan.correct("x\ny"))
        assertFalse(plan.correct("x".repeat(135)))
        assertEquals(start, plan.planner.current)
        assertEquals("b", plan.snapshot("", run).defer)
        run.stop()
        plan.planner.stop()
        assertFalse(plan.defer("a", page, run))
        assertTrue(plan.snapshot("", run).context.isEmpty())
    }

    @Test fun aDeferralConsumesOneDecisionAndCannotSpendTheReserveForReadings() {
        val plan = scope(start, other)
        val small = Runtime60(maxSteps = 2) { time }
        assertTrue(small.observe(page))
        assertNull(plan.snapshot("", small).defer)
        assertFalse(plan.defer("a", page, small))
        val limited = Runtime60(maxSteps = 3) { time }
        assertTrue(limited.observe(page))
        assertEquals("b", plan.snapshot("", limited).defer)
        assertTrue(plan.defer("a", page, limited))
        assertTrue(limited.observe(otherPage))
        assertTrue(plan.planner!!.verify("b", otherPage, otherPage, done))
        assertTrue(limited.advance(otherPage, done))
        assertTrue(limited.observe(page))
        assertFalse(limited.allows(page, Move60("wait")))
        assertTrue(limited.allows(page, done))
        val offer = limited.available(page)
        assertTrue(offer.items.all { it.ops.isEmpty() })
        assertEquals(listOf("Lipa", "Buk"), offer.items.map { it.text })
    }

    @Test fun sameAppDeferralCannotBorrowTheImageOrStartAChainOfDeferrals() {
        val plan = scope(start, other.copy(app = "a"), other.copy(id = "D"))
        assertTrue(run.observe(page))
        run.sent(page, Move60("vision"))
        assertTrue(run.observe(page))
        assertTrue(run.allows(page, Move60("tap", box = first.box)))
        assertEquals("a", plan.snapshot("", run).defer)
        assertTrue(plan.defer("a", page, run))
        assertFalse(run.allows(page, done))
        assertTrue(run.observe(page))
        assertFalse(run.allows(page, Move60("tap", box = first.box)))
        assertNull(plan.snapshot("", run).defer)
        assertFalse(plan.defer("a", page, run))
        assertTrue(plan.planner!!.verify("a", page, page, done))
        assertTrue(run.advance(page, done))
        assertTrue(run.observe(page))
        assertEquals(start, plan.planner.current)
        assertNull(plan.snapshot("", run).defer)
        assertFalse(plan.defer("a", page, run))
    }

    @Test fun aLoopExhaustsOnlyUsedGlobalOptionsWithoutRemovingReadingsOrCorrections() {
        val ops = setOf("wait", "back", "vision", "done", "abort", "correct")
        for (op in listOf("back", "wait", "wait")) {
            assertTrue(run.observe(page))
            assertTrue(op in run.availableOps(page, ops))
            run.sent(page, Move60(op))
        }
        assertTrue(run.observe(page))
        assertEquals(setOf("vision", "done", "abort", "correct"), run.availableOps(page, ops))
        assertTrue(run.availableOps(page.copy(window = 9), ops).isEmpty())
        val short = Runtime60(maxSteps = 2) { time }
        assertTrue(short.observe(page))
        short.sent(page, Move60("vision"))
        assertTrue(short.observe(page))
        val visual = ops + setOf("tap", "swipe_up", "read_image")
        assertEquals(setOf("done", "read_image", "abort", "correct"), short.availableOps(page, visual))
    }

    @Test fun theOriginalDeadlineAndSharedRepairBudgetSurviveDeferrals() {
        val plan = scope(start, other)
        assertTrue(run.observe(page))
        run.sent(page, click)
        repeat(2) {
            assertTrue(run.observe(page))
            assertTrue(run.replan(page, click))
        }
        assertTrue(run.observe(page))
        assertNull(plan.snapshot("", run).defer)
        assertFalse(plan.defer("a", page, run))
        val timed = Runtime60(maxMs = 10) { time }
        assertTrue(timed.observe(page))
        assertEquals("b", plan.snapshot("", timed).defer)
        time = 10
        assertFalse(plan.defer("a", page, timed))
        assertEquals(start, plan.planner!!.current)
    }
}
