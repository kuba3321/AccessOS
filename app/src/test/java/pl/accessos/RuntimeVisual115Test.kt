package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RuntimeVisual115Test {
    private val grant = Grant61("org.example.canvas", "signer", 1, "Plansza", Access61.VISUAL)
    private val screen = View60(grant.pkg, 7, 1, 600, 800, emptyList())
    private val area = Box60(100, 160, 340, 260)
    private val tap = Move60("tap", value = "Znacznik", box = area)
    private val slider = Move60("drag_slider", value = "Skala", box = area, percent = 45)
    private val button = Item60("n01", "Znacznik", "Button", "", area, listOf("click"))
    private val other = button.copy(id = "n02", text = "Legenda", box = Box60(100, 360, 340, 460))

    private fun frame(run: Runtime60, view: View60, permission: Grant61 = grant) {
        assertTrue(run.observe(view, permission))
        run.sent(view, Move60("vision"))
        assertTrue(run.observe(view, permission))
    }

    @Test fun aFrameCannotBeRequestedAgainAfterAConfirmedGesture() {
        val run = Runtime60(control101=ControlProfile101.STANDARD) { 0L }
        frame(run, screen)
        run.sent(screen,tap)
        run.accepted(screen,tap)
        val fresh=screen.copy(revision=3,items=listOf(other))
        assertTrue(run.observe(fresh,grant))
        assertFalse(run.allows(fresh, Move60("vision")))
        assertFalse("vision" in run.availableOps(fresh,setOf("vision","wait")))
    }

    @Test fun rawGestureCannotBeReissuedThroughANewNativeControl() {
        for ((gesture, op) in listOf(tap to "click", tap to "toggle", slider to "progress")) {
            val run = Runtime60 { 0L }
            frame(run, screen)
            assertTrue(run.allows(screen, gesture))
            run.sent(screen, gesture)
            run.accepted(screen, gesture)
            val native = button.copy(box = Box60(98, 159, 342, 261), ops = listOf(op))
            val next = screen.copy(revision = 2, items = listOf(native, other))
            assertTrue(run.observe(next, grant))
            val proposed = Move60(op, native.id, if (op=="progress") "45" else "")
            assertFalse(run.allows(next, proposed))
            assertTrue(run.available(next).items.first().ops.isEmpty())
            assertTrue(run.allows(next, Move60("done", native.id)))
            assertTrue(run.allows(next, Move60("click", other.id)))
        }
    }

    @Test fun aVisualProposalRoutedToANativeIconCannotRepeatAsANewlyLabeledButton() {
        val run = Runtime60 { 0L }
        val icon = button.copy(text = "", role = "ImageButton")
        val initial = screen.copy(items = listOf(icon))
        frame(run, initial)
        assertTrue(run.allows(initial, tap))
        run.sent(initial, tap)
        run.accepted(initial, Move60("click", icon.id))
        val next = screen.copy(revision = 2, items = listOf(button.copy(ops = listOf("click", "toggle")), other))
        assertTrue(run.observe(next, grant))
        assertFalse(run.allows(next, Move60("click", button.id)))
        assertFalse(run.allows(next, Move60("toggle", button.id)))
        assertTrue(run.allows(next, Move60("click", other.id)))
    }

    @Test fun aChangedCaptionOrAWaitDoesNotEraseAnUnacknowledgedTap() {
        val run = Runtime60 { 0L }
        frame(run, screen)
        run.sent(screen, tap)
        val next = screen.copy(revision = 2, items = listOf(other.copy(ops = emptyList())))
        assertTrue(run.observe(next, grant))
        run.sent(next, Move60("wait"))
        frame(run, next)
        assertFalse(run.allows(next, tap.copy(value = "Inny opis", box = Box60(99, 159, 340, 259))))
        assertTrue(run.allows(next, tap.copy(box = other.box)))
    }

    @Test fun explicitNonVisualGrantCannotOfferOrDispatchPixelGestures() {
        val moves = listOf(tap, slider, tap.copy(op = "swipe_up"))
        for (mode in listOf(Access61.READ, Access61.NAV)) {
            val run = Runtime60 { 0L }
            // Even a pending capture cannot confer gesture permission.
            assertTrue(run.prepareCapture(screen))
            assertTrue(run.observe(screen, grant.copy(mode = mode)))
            assertTrue(run.availableOps(screen, moves.map { it.op }.toSet()).isEmpty())
            for (move in moves) assertFalse(run.allows(screen, move))
        }
    }

    @Test fun disappearingNativeTargetsCannotBeRetriedByCoordinatesInTheSameApp() {
        for ((gesture, op) in listOf(tap to "click", slider to "progress")) {
            val run = Runtime60 { 0L }
            val initial = screen.copy(items = listOf(button.copy(ops = listOf(op))))
            assertTrue(run.observe(initial, grant))
            val action = Move60(op, button.id, if (op=="progress") "45" else "")
            assertTrue(run.allows(initial, action))
            run.sent(initial, action)
            frame(run, screen)
            assertFalse(run.allows(screen, gesture))
            run.sent(screen, Move60("wait"))
            val separate = screen.copy(pkg = "org.example.other")
            frame(run, separate, grant.copy(pkg = separate.pkg))
            assertTrue(run.allows(separate, gesture))
        }
    }
}
