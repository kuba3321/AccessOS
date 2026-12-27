package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RuntimePause169Test {
    private val grant = Grant61("org.example.guide", "signed", 2, "Atlas", Access61.NAV)
    private val view = View60(grant.pkg, 8, 3, 360, 760, listOf(
        Item60("n01", "Atlas", "TextView", "heading", Box60(0, 0, 350, 55), emptyList()),
        Item60("n02", "Lipa", "Button", "", Box60(0, 80, 330, 130), listOf("click"))
    ))
    private val click = Move60("click", "n02")
    private val done = Move60("done", "n01")
    private fun frame(at: Long): Photo60 {
        val jpeg = byteArrayOf(1, 2, 3)
        return Photo60(view, jpeg, Ground60.stamp(jpeg), at, "a".repeat(44))
    }
    private fun opened() = Runtime60(35, control101 = ControlProfile101.STANDARD) { 0L }.also {
        assertTrue(it.observe(view, grant))
        assertTrue(it.attachFrame149(view, grant, frame(100)) { true })
        assertTrue(it.allows(view, click))
    }

    @Test fun pausedPlanCannotUseTheTreeAloneOrReattachTheEarlierCapture() {
        val scope = Scope61.fromPlan(listOf(Subgoal61("A", "a", "Odczyt pierwszy"),
            Subgoal61("B", "a", "Odczyt zależny", listOf("A"))), "a", mapOf("a" to grant))
        val plan = scope.planner!!
        val run = opened()
        assertTrue(run.pause(unissued = true))
        assertTrue(plan.pause())
        assertTrue(run.resume())
        assertTrue(plan.resume("a"))
        assertFalse(run.prepareCapture(view))
        assertTrue(scope.observe("a", view, run))
        assertFalse(run.allows(view, click))
        assertFalse(run.allows(view, done))
        assertTrue(run.available(view).items.all { it.ops.isEmpty() })
        assertTrue(run.availableOps(view, setOf("back", "wait")).isEmpty())
        assertFalse(run.attachFrame149(view, grant, frame(99)) { true })
        assertFalse(run.attachFrame149(view, grant, frame(100)) { true })
        assertFalse(run.attachFrame149(view, grant, frame(101)) { false })
        assertFalse(plan.verify("a", view, view, done))
        assertTrue(plan.context().isEmpty())
        assertTrue(run.attachFrame149(view, grant, frame(102)) { true })
        assertFalse(run.attachFrame149(view, grant, frame(103)) { true })
        assertTrue(run.allows(view, click))
        assertTrue(plan.verify("a", view, view, done))
    }

    @Test fun aPauseCannotEraseAnImageDispatchOrSubstituteForItsOutcome() {
        for (receipt in listOf(false, true)) {
            val run = opened()
            run.sent(view, click)
            if (receipt) run.accepted(view, click)
            assertFalse(run.pause(unissued = true))
            assertFalse(run.resume())
            assertFalse(run.observe(view, grant))
        }
    }

    @Test fun resumedCaptureStaysWithTheOriginalGrantAndWindow() {
        for ((fresh, owner) in listOf(view.copy(window = 9) to grant, view.copy(revision = 2) to grant,
                view.copy(dialog = true) to grant, view to grant.copy(signer = "other"))) {
            val run = opened()
            assertTrue(run.pause())
            assertTrue(run.resume())
            assertFalse(run.observe(fresh, owner))
            assertFalse(run.observe(view, grant))
        }
    }

    @Test fun stoppingDuringConsentCheckCannotRestoreAnOffer() {
        val run = opened()
        assertTrue(run.pause())
        assertTrue(run.resume())
        assertTrue(run.observe(view, grant))
        assertFalse(run.attachFrame149(view, grant, frame(101)) { run.stop(); true })
        assertFalse(run.allows(view, click))
    }
}
