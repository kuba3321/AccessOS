package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import android.view.accessibility.AccessibilityNodeInfo.RangeInfo

class Perception62Test {
    private val box = Box60(40, 100, 160, 140)
    private val label = Item60("n01", "Mapa", "ImageButton", "", box, listOf("click"))
    private val field = Item60("n02", "Notatka", "EditText", "editable", Box60(64, 250, 140, 280), listOf("set_text"))
    private val screen = View60("test", 4, 8, 320, 520, listOf(label, field))

    @Test fun anEditFieldAndItsEdgesCannotBeReadOrTargetedThroughTheImage() {
        assertNull(Ground60.reading(screen, field.text, field.box))
        assertSame(label, Ground60.match(screen, box))
        val touching = Box60(40, 170, 140, 250)
        val near = screen.copy(items = listOf(label.copy(box = touching), field))
        assertNull(Ground60.match(near, Box60(48, 180, 95, 220)))
        assertEquals("ocr", Ground60.reading(near, "Mapa", Box60(48, 180, 95, 220))?.role)
        assertNull(Visual61.question(screen, Move60("swipe_left", value = "Plansza", box = touching)))
        assertNull(Ground60.reading(screen, "Plansza", touching))
    }

    @Test fun aBiometricOrLoginPromptVetoesEvenASeparateTarget() {
        for (warning in listOf("Rozpoznawanie twarzy", "BiometricPrompt", "odcisk palca", "s\u200Bign in",
            "Ｌｏｇ＿ｉｎ", "Zaloguj się", "odblokuj twarzą", "pin_input", "edit_otp", "user_passcode")) {
            val page = screen.copy(items = listOf(label, field.copy(text = warning)))
            assertNull(warning, Ground60.match(page, box))
            assertNull(warning, Visual61.read(page, Move60("read_image", value = "Mapa", box = box)))
            assertFalse(warning, Ground60.safeLabel(warning))
        }
        assertTrue(Ground60.safeLabel("Odtwarzacz"))
        assertTrue(Ground60.safeLabel("Odtwarzanie"))
    }

    @Test fun aDegenerateRangeOrFractionalIntegerBoundaryCannotAuthorizeProgress() {
        assertFalse(HandsPolicy60.progress("3", 3f, 3f, true))
        assertFalse(HandsPolicy60.progress("3", .5f, 8f, true))
        assertTrue(HandsPolicy60.progress("3", 1f, 8f, true))
    }

    @Test fun anUnlabelledDisabledEditorIsRedactedBeforeResamplingAndInvalidBoundsVetoTheFrame() {
        val editor = field.copy(text = "", role = "View", state = "disabled", editable = true, ops = emptyList())
        val view = screen.copy(items = listOf(editor))
        val mask = requireNotNull(Mask62.plan(view))
        val row = IntArray(320) { -1 }
        assertTrue(mask.redact(250, row))
        assertEquals(-1, row[0])
        assertEquals(0xff000000.toInt(), row[63])
        assertEquals(0xff000000.toInt(), row[139])
        assertFalse(mask.redact(300, row))
        assertFalse(Mask62.allowed(view.copy(items = listOf(editor.copy(box = editor.box.copy(right = 321))))))
        assertTrue(Mask62.allowed(view.copy(items = emptyList())))
    }

    @Test fun aSliderMustChangeByAnAllowedAmountWithinTheSameTypedRange() {
        val range = Slider62(-2f, 20f, 3f, RangeInfo.RANGE_TYPE_INT)
        val slider = label.copy(role = "SeekBar", ops = listOf("progress"), slider = range)
        assertEquals(1f, range.step)
        assertTrue(Slider62.permits(slider, "5"))
        for (invalid in listOf("4.5", "3", "21", "NaN", "5.000000001")) assertFalse(Slider62.permits(slider, invalid))
        val changed = slider.copy(slider = range.copy(current = 5f))
        assertTrue(Slider62.applied(slider, changed, "5"))
        assertFalse(Slider62.applied(slider, changed.copy(slider = range.copy(max = 25f, current = 5f)), "5"))
        assertFalse(Slider62.applied(slider, slider.copy(state = "current=5"), "5"))
        val floating = range.copy(type = RangeInfo.RANGE_TYPE_FLOAT)
        assertNull(floating.step)
        assertTrue(Slider62.permits(slider.copy(slider = floating), "4.5"))
    }

    @Test fun onlyOnePassiveIconCanSupplyTheMissingLabelOnItsClickableParent() {
        val parent = label.copy(text = "", role = "FrameLayout")
        val icon = label.copy(id = "n02", state = "parent=n01", role = "ImageView", ops = emptyList())
        assertEquals("Mapa", Perception62.caption(parent, listOf(icon)).text)
        for (other in listOf(icon.copy(ops = listOf("click")), icon.copy(text = "Usuń"), icon.copy(role = "ocr"),
            icon.copy(state = "parent=n04"), icon.copy(box = box.copy(bottom = 141)))) {
            assertEquals(parent, Perception62.caption(parent, listOf(other)))
        }
        assertEquals(parent, Perception62.caption(parent, listOf(icon, icon.copy(id = "n03"))))
        assertEquals("ImageView", Perception62.role("android.view.View", "test", "test:id/ic_draw"))
        assertEquals("View", Perception62.role("android.view.View", "test", "other:id/ic_draw"))
        assertEquals("View", Perception62.role("test.Token_123456", "test", "test:id/ic_token_123456"))
    }

    @Test fun anExternalStripRequiresAWholeCollectionAndOneSelectedCell() {
        val first = label.copy(state = "selected", ops = emptyList())
        val second = label.copy(id = "n02", text = "Schemat", box = Box60(160, 100, 280, 140))
        val bar = requireNotNull(TabBar61.from("android.widget.TabWidget", 1, 2))
        bar.addExternal(0, 0, first, true)
        assertTrue(bar.externalIds(listOf(first)).isEmpty())
        bar.addExternal(0, 1, second, false)
        assertEquals(setOf("n01", "n02"), bar.externalIds(listOf(first, second)))
        assertTrue(bar.externalIds(listOf(first, second, field)).isEmpty())
        bar.addExternal(0, 1, second.copy(id = "n03"), false)
        assertTrue(bar.externalIds(listOf(first, second)).isEmpty())
    }
}
