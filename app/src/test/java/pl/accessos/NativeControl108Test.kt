package pl.accessos

import android.view.accessibility.AccessibilityNodeInfo as Node
import org.junit.Assert.*
import org.junit.Test

class NativeControl108Test {
    private val toggle = Item60("n01", "Dźwięk", "Switch", "checked=false Wyłączone",
        Box60(8, 8, 220, 90), listOf("toggle"))
    private val range = Slider62(0f, 100f, 25f, Node.RangeInfo.RANGE_TYPE_INT)
    private val slider = Item60("n02", "Tempo", "SeekBar", range.description(),
        Box60(8, 100, 220, 160), listOf("progress"), slider = range)
    private val view = View60("fixture", 7, 8, 300, 240, listOf(toggle, slider))
    private val flip = Move60("toggle", toggle.id)
    private val set = Move60("progress", slider.id, "40")

    @Test fun onlyFrameworkBinaryStatesCanAuthorizeAToggle() {
        assertEquals(false, HandsPolicy60.binary108(Node.CHECKED_STATE_FALSE))
        assertEquals(true, HandsPolicy60.binary108(Node.CHECKED_STATE_TRUE))
        assertNull(HandsPolicy60.binary108(Node.CHECKED_STATE_PARTIAL))
        assertNull(HandsPolicy60.binary108(99))
        for (text in listOf("checked=true", "zmiana checked=false", "unchecked=true",
            "current=40", "range=0..50 step=1", "parent=n12")) {
            assertFalse(text, HandsPolicy60.description108(text))
        }
        assertTrue(HandsPolicy60.description108("Wyłączone"))
        assertTrue(HandsPolicy60.description108("25%"))
    }

    @Test fun theLiveControlMustStillMatchTheApprovedObservation() {
        fun accepted(node: Item60, move: Move60 = flip, fresh: View60 = view) =
            HandsPolicy60.nativeControl108(view, fresh, move, node)
        assertTrue(accepted(toggle))
        assertTrue(accepted(slider, set))
        assertFalse(accepted(toggle.copy(state = "checked=true")))
        assertFalse(accepted(toggle.copy(ops = emptyList())))
        assertFalse(accepted(toggle.copy(text = "Inne")))
        assertFalse(accepted(toggle, fresh = view.copy(revision = 9)))
        assertFalse(accepted(toggle, fresh = view.copy(window = 9)))
        assertFalse(accepted(toggle, flip.copy(percent = 20)))
        assertFalse(accepted(slider.copy(slider = range.copy(max = 90f)), set))
        assertFalse(accepted(slider, set.copy(value = "25")))
        assertFalse(accepted(slider, set.copy(value = "40.5")))
        assertFalse(accepted(slider, set.copy(value = "101")))
        assertFalse(accepted(slider, set.copy(op = "click")))
    }

    @Test fun aLabelOrAnAcceptedActionCannotProveTheEffect() {
        val changed = range.copy(current = 40f)
        val on = toggle.copy(state = "checked=true Włączone")
        val moved = slider.copy(slider = changed, state = changed.description())
        fun after(first: Item60, second: Item60) = view.copy(revision = 9, items = listOf(first, second))
        assertTrue(Guard60.applied(view, after(on, moved), flip))
        assertTrue(Guard60.applied(view, after(on, moved), set))
        val disabled = after(on.copy(ops = emptyList(), state = "disabled " + on.state),
            moved.copy(ops = emptyList(), state = "disabled " + moved.state))
        assertTrue(Guard60.applied(view, disabled, flip))
        assertTrue(Guard60.applied(view, disabled, set))
        assertEquals("Dźwięk Włączone.", ScreenReading60.capture(disabled, toggle.id)?.read(disabled))
        assertEquals("Tempo Wartość 40.0", ScreenReading60.capture(disabled, slider.id)?.read(disabled))
        assertNull(ScreenReading60.capture(view, slider.id)?.read(disabled))
        assertFalse(Guard60.applied(view, after(toggle.copy(state = "checked=false Włączone"), moved), flip))
        assertFalse(Guard60.applied(view, after(toggle.copy(state = "checked=unknown"), moved), flip))
        assertFalse(Guard60.applied(view, after(on, slider.copy(state = moved.state)), set))
        assertFalse(Guard60.applied(view, after(on, moved.copy(slider = changed.copy(max = 99f))), set))
    }
}
