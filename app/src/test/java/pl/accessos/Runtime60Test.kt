package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Runtime60Test {
    private val first = Item60("n01", "Ten sam napis", "button", "", Box60(3, 10, 98, 50), listOf("click", "toggle"))
    private val second = first.copy(id = "n02", box = Box60(3, 55, 98, 92))
    private val screen = View60("test.one", 7, 42, 100, 100, listOf(first, second))
    private val click = Move60("click", "n01")
    private val vision = Move60("vision")
    private val tap = Move60("tap", box = Box60(10, 20, 33, 38))
    private var time = 0L
    private val run = Runtime60 { time }

    private fun attempt(view: View60, move: Move60) {
        assertTrue(run.observe(view))
        assertTrue(run.allows(view, move))
        run.sent(view, move)
    }

    @Test fun noProgressBlocksOnlyTheAttemptedEdgeDespiteNewWindowAndRevision() {
        attempt(screen, click)
        val again = screen.copy(window = 9, revision = 43)
        assertTrue(run.observe(again))
        assertFalse(run.allows(again, click))
        assertFalse(run.allows(again, Move60("toggle", "n01")))
        assertTrue(run.allows(again, Move60("click", "n02")))
        assertTrue(run.allows(again, Move60("wait")))
        assertTrue(run.history().single().contains("bez zmiany"))
    }

    @Test fun equalLookingScreensInDifferentAppsStayDistinctButCyclesDoNotResetAttempts() {
        attempt(screen, click)
        attempt(screen.copy(pkg = "test.two"), click)
        assertTrue(run.observe(screen))
        assertFalse(run.allows(screen, click))
        assertTrue(run.allows(screen, Move60("open", value = "test.three")))
        assertTrue(run.history().last().contains("powrót"))
    }

    @Test fun noStaleOrMultipleDecisionsFromOneObservation() {
        assertFalse(run.allows(screen, click))
        assertTrue(run.observe(screen))
        assertFalse(run.allows(screen.copy(revision = 44), click))
        assertFalse(run.allows(screen.copy(window = 6), click))
        assertFalse(run.allows(screen, Move60("long", first.id)))
        assertFalse(run.allows(screen, Move60("shell", value = "bad")))
        assertTrue(run.allows(screen, click))
        run.sent(screen, click)
        assertFalse(run.allows(screen, Move60("back")))
    }

    @Test fun doneRequiresUniqueObservedEvidenceEvenForClickableLabels() {
        val invalid = first.copy(id = "n03", text = "  ")
        val view = screen.copy(items = listOf(first, second, second, invalid))
        assertTrue(run.observe(view))
        for (id in listOf("", "n02", "n03", "n04")) assertFalse(run.allows(view, Move60("done", id)))
        assertFalse(run.allows(view, Move60("done", first.id, box = tap.box)))
        assertTrue(run.allows(view, Move60("done", first.id)))
        assertTrue(run.allows(view, Move60("abort")))
    }

    @Test fun visionAdvancesOneDecisionAndCannotBypassAnAlreadyAttemptedNode() {
        assertTrue(run.observe(screen))
        assertFalse(run.allows(screen, tap))
        run.sent(screen, click)
        attempt(screen, vision)
        val next = screen.copy(items = screen.items + first.copy(id = "o1", ops = emptyList()))
        assertTrue(run.observe(next))
        assertFalse(run.allows(next, vision))
        assertFalse(run.allows(next, tap))
        assertTrue(run.allows(next, Move60("done", "o1")))
        assertTrue(run.allows(next, tap.copy(box = second.box)))
        assertFalse(run.allows(next, tap.copy(box = Box60(20, 20, 21, 20))))
        assertFalse(run.allows(next, tap.copy(box = Box60(50, 50, 101, 100))))
    }

    @Test fun visionPermissionExpiresOnWindowChange() {
        attempt(screen, vision)
        val other = screen.copy(window = 8)
        assertTrue(run.observe(other))
        assertFalse(run.allows(other, tap))
    }

    @Test fun visualTapBlocksRepeatingItsSmallestContainingClickableNode() {
        val outer = first.copy(id = "n03", box = Box60(0, 0, 100, 100))
        val nested = screen.copy(items = listOf(outer, first, second))
        attempt(nested, vision)
        attempt(nested, tap)
        assertTrue(run.observe(nested))
        assertFalse(run.allows(nested, click))
        assertTrue(run.allows(nested, Move60("click", "n03")))
    }

    @Test fun waitsAreBoundedOnTheSameScreen() {
        repeat(2) { attempt(screen.copy(revision = it.toLong()), Move60("wait")) }
        assertTrue(run.observe(screen))
        assertFalse(run.allows(screen, Move60("wait")))
        assertTrue(run.allows(screen, click))
    }

    @Test fun stopClearsHistoryAndRejectsLateEffects() {
        attempt(screen, click)
        assertTrue(run.observe(screen))
        assertTrue(run.history().isNotEmpty())
        run.stop()
        run.sent(screen, Move60("home"))
        assertFalse(run.observe(screen))
        assertFalse(run.allows(screen, Move60("back")))
        assertTrue(run.history().isEmpty())
    }

    @Test fun deadlineCheckedAfterNetworkAndObservationCountBounded() {
        val limited = Runtime60(maxSteps = 2, maxMs = 30) { time }
        assertTrue(limited.observe(screen))
        limited.sent(screen, click)
        assertTrue(limited.observe(screen))
        assertTrue(limited.allows(screen, Move60("done", first.id)))
        assertFalse(limited.observe(screen))
        assertTrue(run.observe(screen))
        time = 150_000
        assertFalse(run.allows(screen, click))
        assertFalse(run.observe(screen))
    }

    @Test fun compactPlannerHistoryNeverEchoesInputAndDoesNotEvictCycleProtection() {
        val field = first.copy(text = "DANE_POLA", ops = listOf("set_text"))
        val write = Move60("set_text", field.id, value = "TAJNY_WPIS")
        fun page(i: Int) = screen.copy(items = listOf(field, second.copy(text = "STRONA $i")))
        repeat(10) { attempt(page(it), write) }
        assertTrue(run.observe(page(0)))
        assertFalse(run.allows(page(0), write.copy(value = "INNY_WPIS")))
        val lines = run.history()
        assertEquals(8, lines.size)
        assertTrue(lines.all { it.length <= 160 && "set_text" in it && "n01" !in it })
        assertFalse(lines.any { "TAJNY_WPIS" in it || "DANE_POLA" in it || "STRONA" in it })
        assertTrue(lines.last().contains("powrót"))
    }
    @Test fun oldNodeAndTapIndicesLeavePlannerHistoryButStillBlockRepeats() {
        attempt(screen, click)
        attempt(screen, vision)
        attempt(screen, tap.copy(box = second.box))
        assertTrue(run.observe(screen))
        val history = run.history()
        assertTrue("click" in history.first() && "tap" in history.last())
        assertFalse(history.any { "n01" in it || "n02" in it || first.text in it })
        assertFalse(run.allows(screen, click))
        assertFalse(run.allows(screen, Move60("click", "n02")))
    }

    @Test fun passiveClockTickIsNotProgressButListMovementIs() {
        val clock = second.copy(role = "TextClock", text = "11.12", ops = emptyList())
        val start = screen.copy(items = listOf(first, clock))
        val tick = start.copy(items = listOf(first, clock.copy(text = "11.13")))
        attempt(start, click)
        assertTrue(run.observe(tick))
        assertFalse(run.allows(tick, click))
        run.sent(tick, Move60("wait"))
        val changed = tick.copy(items = listOf(first.copy(text = "Kolejny wynik"), clock))
        assertTrue(run.observe(changed))
        assertTrue(run.allows(changed, click))
    }

    @Test fun changingUnindexedTapBoundsSlightlyIsStillTheSameAttempt() {
        val canvas = screen.copy(items = emptyList())
        attempt(canvas, vision)
        attempt(canvas, tap)
        attempt(canvas, vision)
        assertTrue(run.observe(canvas))
        assertFalse(run.allows(canvas, tap.copy(box = Box60(11, 19, 34, 39))))
        assertTrue(run.allows(canvas, tap.copy(box = second.box)))
    }

    @Test fun finalTurnCannotDispatchAnUnverifiableAction() {
        val last = Runtime60(maxSteps = 1) { time }
        assertTrue(last.observe(screen))
        assertFalse(last.allows(screen, click))
        assertFalse(last.allows(screen, vision))
        assertTrue(last.allows(screen, Move60("done", first.id)))
    }
}
