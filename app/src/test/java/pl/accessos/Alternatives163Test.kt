package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Alternatives163Test {
    private val first = Subgoal61("first", "a", "Odczytaj wskazanie")
    private val remote = Subgoal61("remote", "b", "Odczytaj nazwę")
    private val local = Subgoal61("local", "a", "Sprawdź zakres")
    private val another = Subgoal61("another", "a", "Odczytaj jednostkę".padEnd(160, 'x'))
    private val after = Subgoal61("after", "a", "Sprawdź szczegóły", listOf(another.id))
    private val packages = mapOf("a" to "test.a", "b" to "test.b")
    private val view = View60("test.a", 7, 42, 100, 100, listOf(
        Item60("n01", "Lipa", "Label", "", Box60(3, 5, 65, 28), emptyList())))

    private fun plan(profile: ControlProfile101? = ControlProfile101.COMPLEX) =
        requireNotNull(Planner61.create(listOf(first, remote, local, another, after),
            "a", packages.keys, packages, profile))

    @Test fun allReadyGoalsKeepPlanOrderAndRequireBothProofsBeforeNextDeferral() {
        val plan = plan()
        val choices = plan.alternatives163()
        assertEquals(listOf(remote.id, local.id, another.id), choices.map { it.to })
        assertEquals(listOf(remote.objective, local.objective, another.objective), choices.map(plan::description163))
        assertTrue(choices.all { it.from == first.id && it.planning104 })
        assertTrue(plan.defer(choices.last()) { it == "a" })
        assertEquals(another, plan.current)
        assertEquals(0, plan.completed)
        assertTrue(plan.alternatives163().isEmpty())
        assertTrue(plan.verify("a", view, view, Move60("done", "n01"), cited = true))
        assertEquals(first, plan.current)
        assertTrue(plan.alternatives163().isEmpty())
        assertTrue(plan.verify("a", view, view, Move60("done", "n01"), cited = true))
        assertEquals(listOf(local.id, after.id), plan.alternatives163().map { it.to })
        assertNull(plan.description163(choices[1]))
        assertFalse(plan.defer(choices[1]) { error("Stale offer") })
    }

    @Test fun sameAliasCopiesAndOffersFromOtherPlansDoNotAuthorizePromotion() {
        val planner = plan()
        val legacy = requireNotNull(planner.alternative(true))
        val choices = planner.alternatives163()
        val other = choices.first { it.app == legacy.app && it.to != legacy.to }
        for (invalid in listOf(legacy.copy(to = other.to), other.copy(), plan().alternatives163().first())) {
            assertNull(planner.description163(invalid))
            assertFalse(planner.defer(invalid) { error("Unissued offer") })
        }
        assertFalse(planner.defer(choices.first()) { alias ->
            assertEquals(remote.app, alias)
            assertTrue(planner.alternatives163().isEmpty())
            assertFalse(planner.defer(other) { error("Nested deferral") })
            false
        })
        assertEquals(first, planner.current)
        assertFalse(planner.defer(other) { error("Expired after budget refusal") })
        assertTrue(planner.defer(planner.alternatives163().first()) { it == remote.app })
        assertEquals(remote, planner.current)
    }

    @Test fun uncertainImageAndAuxiliaryGoalBothBlockSelection() {
        val uncertain = plan()
        val old = uncertain.alternatives163().first()
        assertFalse(uncertain.verify("a", view, view, Move60("read_image")))
        assertTrue(uncertain.alternatives163().isEmpty())
        assertFalse(uncertain.defer(old) { error("Uncertain image") })
        val split = plan()
        val prior = split.alternatives163().first()
        assertTrue(split.split104("Znajdź tytuł sekcji") { true })
        assertTrue(split.alternatives163().isEmpty())
        assertFalse(split.defer(prior) { error("Unproved helper") })
        assertTrue(split.verify("a", view, view, Move60("done", "n01"), cited = true))
        assertTrue(split.alternatives163().isEmpty())
    }

    @Test fun olderModePauseAndStopKeepTheirVetoes() {
        val older = plan(null)
        assertTrue(older.alternatives163().isEmpty())
        assertTrue(older.defer(requireNotNull(older.alternative(true))) { it == remote.app })
        val plan = plan()
        val offer = plan.alternatives163().first()
        assertFalse(plan.defer(offer) { plan.pause() })
        assertTrue(plan.alternatives163().isEmpty())
        assertNull(plan.description163(offer))
        assertEquals(first, plan.current)
        plan.stop()
        assertTrue(plan.alternatives163().isEmpty())
        assertFalse(plan.defer(offer) { error("Stopped") })
    }
}
