package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class StaleRead121Test {
    private val grant = Grant61("test.reader", "sig", 1, "Próba", Access61.READ)
    private val app = grant.alias
    private val label = Item60("n01", "Otwarte", "TextView", "", Box60(5, 5, 90, 30), emptyList())
    private val view = View60(grant.pkg, 7, 10, 100, 100, listOf(label))
    private val fresh = view.copy(revision = 11, items = listOf(label.copy(text = "Zamknięte")))
    private val done = Move60("done", label.id)
    private val profile = ControlProfile101.STANDARD
    private fun runtime(steps: Int = profile.steps) = Runtime60(steps, control101 = profile) { 0L }

    @Test fun abandonOnlyTheOldDecisionThenVerifyFreshEvidenceForTheSameMilestone() {
        val scope = Scope61.fromPlan(listOf(Subgoal61("a", app, "Stan"),
            Subgoal61("b", app, "Godziny", listOf("a"))), app, mapOf(app to grant), profile)
        val plan = requireNotNull(scope.planner)
        val run = runtime(3)
        assertTrue(scope.observe(app, view, run))
        assertFalse(plan.verify(app, view, fresh, done, cited = true))
        assertTrue(run.staleRead104(view, fresh, done, plan.remaining, requireNotNull(plan.nextApp)))
        assertFalse(run.advance(view, done))
        assertFalse(run.allows(fresh, done))
        assertTrue(scope.observe(app, fresh, run))
        assertEquals("a", plan.current?.id)
        assertEquals("2.2.0.1.1.0", run.progress70(plan.remaining, scope.completed))
        assertTrue(run.history().any { "nie wykonano" in it && "done" in it })
        assertFalse(run.allows(view, done))
        assertTrue(run.allows(fresh, done))
        assertTrue(plan.verify(app, fresh, fresh, done, cited = true))
        assertTrue(run.advance(fresh, done))
        assertEquals(1, scope.completed)
        assertEquals("b", plan.current?.id)
    }

    @Test fun rejectUnboundFinalUnsafeOrUnchangedReadsWithoutConsumingTheOffer() {
        val run = runtime()
        assertTrue(run.observe(view, grant))
        for (invalid in listOf(view.copy(revision = 11), fresh.copy(revision = 10), fresh.copy(revision = 9),
            fresh.copy(pkg = "test.other"), fresh.copy(window = 8), fresh.copy(dialog = true),
            fresh.copy(items = listOf(label.copy(text = "Hasło"))))) {
            assertFalse(run.staleRead104(view, invalid, done, 2, app))
        }
        for (move in listOf(Move60("click", label.id), Move60("wait"), done.copy(id = "n02"),
            done.copy(value = "Tekst"), done.copy(percent = 20)))
            assertFalse(run.staleRead104(view, fresh, move, 2, app))
        assertFalse(run.staleRead104(view, fresh, done, 1, app))
        assertFalse(run.staleRead104(view, fresh, done, 2, "other"))
        assertTrue(run.allows(view, done))
        run.stop()
        assertFalse(run.staleRead104(view, fresh, done, 2, app))
        assertFalse(run.observe(fresh, grant))

        val clock = label.copy(role = "TextClock", text = "10:20")
        val first = view.copy(items = listOf(clock))
        val tick = fresh.copy(items = listOf(clock.copy(text = "10:21")))
        val ticking = runtime()
        assertTrue(ticking.observe(first, grant))
        assertFalse(ticking.staleRead104(first, tick, done, 2, app))
    }

    @Test fun preserveRemainingStepsAndRespectOfflineGrantAndReplanLimit() {
        for ((steps, access) in listOf(2 to grant, 3 to grant.copy(network = true), 3 to null)) {
            val run = runtime(steps)
            assertTrue(run.observe(view, access))
            assertFalse(run.staleRead104(view, fresh, done, 2, app))
        }
        val run = runtime()
        var current = view
        repeat(profile.replans + 1) { n ->
            val next = current.copy(revision = current.revision + 1, items = listOf(label.copy(text = "Stan $n")))
            assertTrue(run.observe(current, grant))
            assertEquals(n < profile.replans, run.staleRead104(current, next, done, 2, app))
            current = next
        }
    }
}
