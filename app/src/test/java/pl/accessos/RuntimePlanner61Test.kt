package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RuntimePlanner61Test {
    private val item = Item60("n01", "A", "Tab", "", Box60(3, 5, 65, 28), listOf("click"))
    private val screen = View60("test.one", 7, 42, 100, 100, listOf(item))
    private val click = Move60("click", "n01")
    private val vision = Move60("vision")
    private val visualRead = Move60("read_image", value = "A", box = item.box)
    private var time = 0L
    private val run = Runtime60 { time }

    @Test fun regionReadRequiresAnExplicitCurrentVisualObservation() {
        assertTrue(run.observe(screen))
        assertFalse(run.allows(screen, visualRead))
        run.sent(screen, vision)
        assertTrue(run.observe(screen))
        assertTrue(run.allows(screen, visualRead))
        assertFalse(run.allows(screen, visualRead.copy(value = "")))
        assertFalse(run.allows(screen, visualRead.copy(box = item.box.copy(left = -1))))
        assertFalse(run.allows(screen, visualRead.copy(id = item.id)))
    }

    @Test fun aReadConsumesOneTurnAndDoesNotEvictEarlierAttempts() {
        val limited = Runtime60(maxSteps = 3) { time }
        assertTrue(limited.observe(screen))
        assertFalse(limited.advance(screen, click))
        limited.sent(screen, click)
        assertTrue(limited.observe(screen))
        val read = Move60("done", item.id)
        assertFalse(limited.advance(screen.copy(window = 9), read))
        assertTrue(limited.advance(screen, read))
        assertFalse(limited.advance(screen, read))
        assertTrue(limited.observe(screen))
        assertFalse(limited.allows(screen, Move60("wait")))
        assertTrue(limited.allows(screen, read))
        assertFalse(limited.advance(screen, read))
        assertTrue(limited.history().last().contains("done"))
    }

    @Test fun rejectedRepeatSpendsATurnWithoutSendingAnythingAndCannotBypassTheGate() {
        assertTrue(run.observe(screen))
        assertFalse(run.replan(screen, click))
        run.sent(screen, click)
        repeat(2) {
            assertTrue(run.observe(screen))
            assertFalse(run.replan(screen, Move60("other")))
            assertTrue(run.replan(screen, click))
            assertFalse(run.allows(screen, Move60("back")))
        }
        assertTrue(run.observe(screen))
        assertFalse(run.allows(screen, click))
        assertFalse(run.replan(screen, click))
        assertTrue(run.allows(screen, Move60("back")))
        assertTrue(run.history().last().contains("inny"))
        assertTrue(run.history().none { "n01" in it })
    }

    @Test fun resumeRequiresANewDecisionAndCannotExtendTimeOrReuseImage() {
        assertTrue(run.observe(screen))
        run.sent(screen, vision)
        assertTrue(run.observe(screen))
        assertTrue(run.pause())
        assertFalse(run.observe(screen))
        assertFalse(run.allows(screen, visualRead))
        assertTrue(run.resume())
        assertFalse(run.allows(screen, click))
        assertTrue(run.observe(screen))
        assertFalse(run.allows(screen, visualRead))
        assertTrue(run.allows(screen, click))
        assertTrue(run.pause())
        time = 150_000L
        assertFalse(run.resume())
        run.stop()
        assertFalse(run.resume())
        assertTrue(run.history().isEmpty())
    }

    @Test fun pausedProposalAndBlockedRepeatBothConsumeTheDecisionBudget() {
        val limited = Runtime60(maxSteps = 4) { time }
        assertTrue(limited.observe(screen))
        limited.sent(screen, click)
        assertTrue(limited.observe(screen))
        assertTrue(limited.replan(screen, click))
        assertTrue(limited.observe(screen))
        assertTrue(limited.pause())
        assertTrue(limited.resume())
        assertTrue(limited.observe(screen))
        assertFalse(limited.allows(screen, Move60("back")))
        assertFalse(limited.replan(screen, click))
    }

    @Test fun gestureProposalsNeedAVisualFrameWithABoundedRegionAndNoNodeId() {
        val canvas = screen.copy(items = emptyList())
        val swipe = Move60("swipe_left", value = "Plansza", box = item.box)
        assertTrue(run.observe(canvas))
        assertFalse(run.allows(canvas, swipe))
        run.sent(canvas, vision)
        assertTrue(run.observe(canvas))
        for (op in listOf("swipe_up", "swipe_down", "swipe_left", "swipe_right", "tap")) {
            val move = swipe.copy(op = op)
            assertTrue(run.allows(canvas, move))
            assertFalse(run.allows(canvas, move.copy(box = item.box.copy(top = 28))))
            assertFalse(run.allows(canvas, move.copy(id = "n02")))
            assertFalse(run.allows(canvas, move.copy(value = "x".repeat(181))))
        }
        assertFalse(run.allows(canvas, swipe.copy(value = "")))
        run.sent(canvas, swipe)
        assertTrue(run.observe(canvas))
        run.sent(canvas, vision)
        assertTrue(run.observe(canvas))
        assertFalse(run.allows(canvas, swipe.copy(value = "Inny opis")))
        assertTrue(run.allows(canvas, swipe.copy(op = "swipe_right")))
        assertTrue(run.history().none { "test.one" in it || "Plansza" in it })
    }

    @Test fun trailRevealsAnAppTransitionWithoutNamingAnyPackage() {
        assertTrue(run.observe(screen))
        run.sent(screen, click)
        assertTrue(run.observe(screen.copy(pkg = "test.two")))
        assertFalse(run.history().single().contains("test."))
        assertTrue(run.history().single().contains("zmiana aplikacji"))
    }
}
