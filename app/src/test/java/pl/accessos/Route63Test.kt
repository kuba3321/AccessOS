package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Route63Test {
    private val a = Item60("n01", "Lipa", "Button", "", Box60(3, 5, 65, 28), listOf("click"))
    private val b = a.copy(id = "n02", text = "Buk", box = Box60(3, 35, 65, 65))
    private val page = View60("test.one", 7, 42, 100, 100, listOf(a, b))
    private val grants = mapOf(
        "a" to Grant61("test.one", "s1", 1, "Jeden", Access61.NAV),
        "b" to Grant61("test.two", "s2", 1, "Dwa", Access61.READ)
    )
    private val start = Subgoal61("A", "a", "Odczyt pierwszy")
    private val next = Subgoal61("B", "a", "Odczyt zależny", listOf("A"))
    private val scope = Scope61.fromPlan(listOf(start, next), "a", grants)
    private val plan = scope.planner!!
    private val run = Runtime60 { 0L }
    private val done = Move60("done", "n02")
    private val click = Move60("click", "n01")
    private val back = Move60("back")
    private val middle = page.copy(items = listOf(a.copy(text = "Dąb")))
    private val leaf = page.copy(items = listOf(b.copy(text = "Grab", ops = emptyList())))

    private fun offer(view: View60, ops: Set<String> = setOf("back", "wait")): List<String> {
        assertTrue(scope.observe("a", view, run))
        run.available(view)
        scope.snapshot("", run)
        run.availableOps(view, ops)
        return run.history()
    }

    private fun dispatch(view: View60, move: Move60) {
        assertTrue(run.allows(view, move))
        run.sent(view, move)
        run.accepted(view, move)
    }

    @Test fun anUnavailableBranchNeverPromptsTheModelToReturnOrRetry() {
        assertTrue(scope.observe("a",page,run))
        val narrowed=page.copy(items=listOf(a,b.copy(ops=emptyList())))
        run.availableOps(page,setOf("wait"),narrowed)
        dispatch(page,click)
        assertFalse(offer(leaf).any { it.contains("Inna droga") })
        dispatch(leaf,back)
        val again=page.copy(revision=60)
        assertTrue(scope.observe("a",again,run))
        run.availableOps(again,emptySet(),narrowed.copy(revision=60))
        assertFalse(run.history().any { "click n02" in it })
    }

    @Test fun nestedDeadEndPointsBackToTheNearestRemainingChoiceAndRebindsOnlyLiveIds() {
        offer(page)
        dispatch(page, click)
        offer(middle)
        dispatch(middle, click)
        val stuck = offer(leaf)
        assertTrue(stuck.last().contains("back") && stuck.last().contains("kroku 1"))
        dispatch(leaf, back)
        assertTrue(offer(middle).last().contains("kroku 1"))
        assertFalse(run.allows(middle, click))
        dispatch(middle, back)
        val hints = offer(page.copy(revision = 60))
        assertTrue(hints.last().contains("click n02"))
        assertTrue(hints.size <= 8 && hints.all { it.length <= 160 })
        assertFalse(hints.any { "n01" in it || "test." in it || "Dąb" in it || "Buk" in it })
        assertTrue(run.allows(page.copy(revision = 60), Move60("click", "n02")))
        assertFalse(run.allows(page.copy(revision = 60), click))
        run.stop()
        assertTrue(run.history().isEmpty())
    }

    @Test fun aPausedDispatchCannotBecomeABacktrackOrUnlockARetry() {
        offer(page)
        dispatch(page, click)
        assertTrue(run.pause(unissued = true))
        assertTrue(plan.pause())
        assertTrue(run.resume())
        assertTrue(plan.resume("a"))
        assertFalse(scope.observe("a", page.copy(pkg = "test.two"), run))
        assertFalse(scope.observe("a", page.copy(items = listOf(a.copy(text = "PIN 1234"))), run))
        val history = offer(page)
        assertFalse(run.allows(page, click))
        assertTrue(history.any { "Wznowienie" in it && "1 z 2" in it })
        assertFalse(history.any { "back" in it })
    }

    @Test fun noProgressNeverSuggestsAMaskedControlOrAConsumedAlternative() {
        val screen = page.copy(items = page.items + b.copy(
            id = "n03", text = "Klon", state = "masked", box = Box60(3, 70, 65, 85)))
        offer(screen)
        dispatch(screen, click)
        val line = offer(screen).last()
        assertTrue("click n02" in line)
        assertFalse("n01" in line || "n03" in line || "Klon" in line)
        dispatch(screen, Move60("click", b.id))
        assertFalse(offer(screen).any { "n02" in it || "n03" in it })
    }

    @Test fun unissuedProposalAndAnUnavailableBackCannotInventARoute() {
        offer(page)
        run.sent(page, click)
        assertTrue(run.pause(unissued = true))
        assertTrue(plan.pause())
        assertTrue(run.resume())
        assertTrue(plan.resume("a"))
        offer(page)
        dispatch(page, click)
        assertFalse(offer(leaf, setOf("wait")).any { "back" in it })
    }

    @Test fun rankerCanChangeOrderButNeverSupplyAnActionOrRestoreAPreviousSlot() {
        val third = b.copy(id = "n03", text = "Klon", box = Box60(3, 70, 65, 85))
        val screen = page.copy(items = page.items + third)
        val ranker = Learning63 {
            listOf(Way63(Motion63.CLICK, 0), Way63(Motion63.UP, 99)) + it.choices.reversed()
        }
        val custom = Runtime60(learning = ranker) { 0L }
        assertTrue(scope.observe("a", screen, custom))
        custom.availableOps(screen, setOf("wait"))
        custom.sent(screen, click)
        custom.accepted(screen, click)
        assertTrue(scope.observe("a", screen, custom))
        custom.availableOps(screen, setOf("wait"))
        val hint = custom.history().last()
        assertTrue("click n03, click n02" in hint)
        assertFalse("n01" in hint || "up" in hint)
        assertFalse(custom.allows(screen, click))
        assertFalse(custom.allows(screen, Move60("up", "n03")))
    }

    @Test fun deferredGraphIsIsolatedUntilVerifiedReadingAndSurvivesPauseWithItsDependencies() {
        val branch = Scope61.fromPlan(listOf(start, next, Subgoal61("C", "b", "Inny odczyt")), "a", grants)
        val planner = branch.planner!!
        fun open(app: String, v: View60): Phase62 {
            assertTrue(branch.observe(app, v, run))
            run.availableOps(v, setOf("wait", "back"))
            return branch.snapshot("", run)
        }
        open("a", page)
        assertTrue(planner.verify("a", page, page, done))
        assertTrue(run.advance(page, done))
        open("a", page)
        dispatch(page, click)
        assertEquals("b", open("a", page).defer)
        assertTrue(branch.defer("a", page, run))
        val other = page.copy(pkg = "test.two")
        open("b", other)
        assertFalse(run.history().any { "n02" in it })
        assertTrue(run.pause())
        assertTrue(planner.pause())
        assertTrue(run.resume())
        assertTrue(planner.resume("b"))
        assertFalse(branch.observe("a", page, run))
        assertNull(open("b", other).defer)
        assertTrue(run.history().any { "3 z 3" in it && "punkt 2" in it })
        assertFalse(planner.verify("b", other, other.copy(revision = 60), done))
        assertTrue(planner.verify("b", other, other, done))
        assertTrue(run.advance(other, done))
        assertEquals(listOf("Odczyt zależny", "A — Buk"), open("a", page).context)
        assertTrue(run.history().last().contains("click n02"))
        assertFalse(run.allows(page, click))
        assertEquals(2, planner.completed)
        assertEquals(Outcome61.PARTIAL, planner.outcome)
    }

    @Test fun resumingTheSameAppRequiresANewObservationBeforeUsingEarlierEvidence() {
        assertTrue(run.observe(page))
        assertTrue(plan.verify("a", page, page, done))
        assertTrue(run.advance(page, done))
        assertTrue(run.observe(page))
        assertTrue(run.pause())
        assertTrue(plan.pause())
        assertTrue(run.resume())
        assertFalse(plan.resume("b"))
        assertTrue(plan.resume("a"))
        assertTrue(scope.snapshot("", run).context.isEmpty())
        assertFalse(plan.verify("a", page, page, done))
        val fresh = page.copy(revision = 60)
        assertTrue(run.observe(fresh))
        assertEquals(listOf("Odczyt zależny", "A — Buk"), scope.snapshot("", run).context)
        assertEquals(1, plan.completed)
        assertTrue(plan.verify("a", fresh, fresh, done))
    }

    @Test fun sliderIsAnImageOnlyMoveAndANewDescriptionCannotRepeatIt() {
        val drag = Move60("drag_slider", value = "Skala", box = a.box)
        val ops = setOf("drag_slider")
        assertTrue(run.observe(page))
        assertFalse(run.allows(page, drag))
        assertTrue(run.availableOps(page, ops).isEmpty())
        run.sent(page, Move60("vision"))
        assertTrue(run.observe(page))
        assertEquals(ops, run.availableOps(page, ops))
        assertTrue(run.allows(page, drag))
        assertFalse(run.allows(page, drag.copy(id = a.id)))
        assertFalse(run.allows(page, drag.copy(box = a.box.copy(right = 3))))
        assertFalse(run.allows(page, drag.copy(value = "")))
        assertFalse(run.allows(page, drag.copy(value = "PIN 1234")))
        run.sent(page, drag)
        assertTrue(run.observe(page))
        run.sent(page, Move60("vision"))
        assertTrue(run.observe(page))
        assertFalse(run.allows(page, drag.copy(box = a.box.copy(left = 4), value = "Inna skala")))
    }

    @Test fun visualTapConvertedByTheControllerToItsNativeClickIsAnActualDispatch() {
        val visual = Scope61.fromPlan(listOf(start, next), "a",
            mapOf("a" to grants.getValue("a").copy(mode = Access61.VISUAL)))
        assertTrue(visual.observe("a", page, run))
        run.sent(page, Move60("vision"))
        assertTrue(visual.observe("a", page, run))
        run.availableOps(page, setOf("back", "tap"))
        run.sent(page, Move60("tap", value = "Lipa", box = a.box))
        run.accepted(page, click)
        assertTrue(visual.observe("a", leaf, run))
        run.availableOps(leaf, setOf("back"))
        assertTrue("back" in run.history().last())
    }

    @Test fun chartCanOnlyEndASingleVisualReadAndNeverProvesADependency() {
        val chart = Move60("read_chart", value = "Buk", box = b.box)
        assertTrue(run.observe(page))
        assertFalse(run.allows(page, chart))
        run.sent(page, Move60("vision"))
        assertTrue(run.observe(page))
        assertTrue(run.allows(page, chart))
        assertFalse(run.allows(page, chart.copy(value = "")))
        assertFalse(run.allows(page, chart.copy(box = null)))
        assertFalse(run.advance(page, chart))
        assertFalse(plan.verify("a", page, page, chart, true))
        assertEquals(0, plan.completed)
        run.sent(page, chart)
        assertFalse(run.observe(page))
    }
}
