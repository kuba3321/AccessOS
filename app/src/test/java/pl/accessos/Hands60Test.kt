package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Hands60Test {
    @Test fun onlyTheSameDepartingAssistantBehindTheSameStopMayDelayInspection() {
        val front = app.copy(owner="assistant")
        val own = listOf(panel,front)
        val stamp = HandsPolicy60.departing(own,"assistant")
        assertNotNull(stamp)
        assertEquals(stamp,HandsPolicy60.departing(listOf(panel,front.copy(active=false,focused=false)),"assistant"))
        assertNull(HandsPolicy60.target(own,"test.app","assistant"))
        assertNull(HandsPolicy60.departing(listOf(panel,app),"assistant"))
        assertNull(HandsPolicy60.departing(own.reversed(),"assistant"))
        assertNull(HandsPolicy60.departing(own+app,"assistant"))
        assertNull(HandsPolicy60.departing(listOf(panel.copy(active=true),front),"assistant"))
        assertNull(HandsPolicy60.departing(listOf(panel,front.copy(parent=panel.id)),"assistant"))
        assertNotEquals(stamp,HandsPolicy60.departing(listOf(panel,front.copy(id=42)),"assistant"))
        assertNotEquals(stamp,HandsPolicy60.departing(listOf(panel.copy(id=42),front),"assistant"))
    }

    private val box = Box60(30, 200, 300, 240)
    private val first = Item60("n01", "Opcje", "Button", "", box, listOf("click", "long"))
    private val second = first.copy(id = "n02", box = Box60(30, 300, 300, 340))
    private val clock = Item60("n03", "19.04", "TextClock", "", Box60(0, 60, 300, 100), emptyList())
    private val page = View60("test.app", 7, 42, 800, 1400, listOf(first, second, clock))
    private val click = Move60("click", second.id)
    private val tap = Move60("tap", box = box)
    private val app = Layer60(7, "test.app", box = Box60(0, 0, 800, 1400), active = true, focused = true)
    private val panel = Layer60(8, "assistant", box = Box60(30, 1100, 700, 1300), overlay = true)

    @Test fun onlyForegroundAppUnderOwnStopAndSamePackageDialog() {
        fun screen(vararg windows: Layer60) = HandsPolicy60.target(windows.toList(), "test.app", "assistant")
        assertEquals(app, screen(panel, app))
        val dialog = app.copy(id = 9, box = Box60(10, 300, 750, 900))
        val background = app.copy(active = false, focused = false)
        assertEquals(dialog, screen(panel, dialog, background))
        assertNull(screen(panel, dialog, background.copy(owner = "other")))
        assertNull(screen(panel, dialog, app))
        assertNull(screen(panel.copy(owner = "other"), app))
        assertNull(screen(panel, app.copy(owner = "other")))
        assertNull(screen(panel, app.copy(focused = false)))
        assertNull(screen(panel, app.copy(id = panel.id)))
        assertNull(screen(app, panel))
        assertNull(screen(app))
    }

    @Test fun sensitiveFieldsNeverEnterTheTree() {
        assertTrue(HandsPolicy60.safeInput(1, false, false))
        assertTrue(HandsPolicy60.safeInput(0, false, false))
        for (type in listOf(0x81, 0x91, 0xe1, 0x12, 0x80081, 0x21, 0xd1)) {
            assertFalse(HandsPolicy60.safeInput(type, false, false))
        }
        assertFalse(HandsPolicy60.safeInput(1, true, false))
        assertFalse(HandsPolicy60.safeInput(0, false, true))
    }

    @Test fun authenticationCanBeDeclaredOnlyInOmittedNodeMetadata() {
        for (marker in listOf("OTP", "otp_field", "enterOtpCode", "TOTPEntry", "sms_otp_4",
            "Wpisz kod SMS", "Kod jednorazowy", "One-time password", "hasło", "PIN_Code",
            "BiometricPrompt", "Face ID", "Uwierzytelnij", "Autoryzacja operacji", "Autoryzuj",
            "Weryfikacja tożsamości", "otpinput", "login_form", "Kod bezpieczeństwa",
            "Potwierdź swoją tożsamość", "verification code", "authorization_code", "O\u200bTP")) {
            assertTrue(marker, HandsPolicy60.authorization171(marker))
        }
    }

    @Test fun ordinaryHiddenLabelsAndMeasurementsAreNotAuthentication() {
        for (label in listOf(null, "", "WebView", "android.widget.TextView", "Wybierz kartę",
            "Pinezka", "spin", "dropdown", "authenticationless", "123456", "Wysokość 123456 m",
            "Rok 2026", "Kod pocztowy", "Numer katalogowy", "Wykres temperatury")) {
            assertFalse(label, HandsPolicy60.authorization171(label))
        }
    }

    @Test fun signInShortcutAloneDoesNotMakePublicContentAnAuthenticationForm() {
        for (marker in listOf("Zaloguj się", "Sign_in", "Login", "Nazwa użytkownika")) {
            assertFalse(marker, HandsPolicy60.authorization171(marker))
            assertTrue(marker, HandsPolicy60.authorization171(marker, editable = true))
        }
    }

    @Test fun passiveTipMustBelongToActiveParent() {
        val tip = app.copy(id = 9, active = false, focused = false, parent = app.id)
        fun target(layer: Layer60) = HandsPolicy60.target(listOf(panel, layer, app), "test.app", "assistant")
        assertEquals(app, target(tip))
        assertNull(target(tip.copy(parent = 24)))
        assertNull(target(tip.copy(owner = "other")))
        assertNull(target(tip.copy(active = true)))
    }

    @Test fun repeatedCaptionDoesNotGrantAccessToReusedOrMissingTarget() {
        assertTrue(HandsPolicy60.permits(page, page, click))
        assertTrue(HandsPolicy60.permits(page, page, Move60("long", first.id)))
        for (fresh in listOf(page.copy(revision = 43), page.copy(pkg = "other"), page.copy(window = 9),
            page.copy(dialog = true), page.copy(width = 900), page.copy(items = listOf(first, clock)),
            page.copy(items = listOf(second, first, clock)), page.copy(items = listOf(first, second.copy(box = box), clock)),
            page.copy(items = listOf(first, second.copy(text = "Inne"), clock)))) {
            assertFalse(HandsPolicy60.permits(page, fresh, click))
        }
        for (invalid in listOf(click.copy(id = "n03"), click.copy(id = ""), click.copy(op = "toggle"),
            click.copy(box = box), click.copy(value = "x"), Move60("back", "n01"), Move60("launch"))) {
            assertFalse(HandsPolicy60.permits(page, page, invalid))
        }
    }

    @Test fun onlyAClockOutsideANodeActionMayTick() {
        val fresh = page.copy(items = listOf(first, second, clock.copy(text = "19.05")))
        assertTrue(HandsPolicy60.permits(page, fresh, click))
        assertFalse(HandsPolicy60.permits(page, fresh, tap))
        assertFalse(HandsPolicy60.permits(page, fresh, Move60("home")))
        assertTrue(HandsPolicy60.permits(page, page, Move60("back")))
        assertTrue(HandsPolicy60.permits(page, page, Move60("home")))
    }

    @Test fun gesturesMustStayInTheActiveWindowAndClearOfStopAndBars() {
        val dialog = Box60(10, 100, 750, 1200)
        fun allowed(target: Box60) = HandsPolicy60.clear(target, dialog, listOf(panel.box, Box60(0, 0, 800, 130)))
        assertTrue(HandsPolicy60.permits(page, page, tap))
        assertTrue(allowed(box))
        assertFalse(allowed(box.copy(left = 0)))
        assertFalse(allowed(box.copy(top = 120)))
        assertFalse(allowed(box.copy(bottom = 1101)))
        assertFalse(allowed(box.copy(right = 30)))
        assertFalse(allowed(box.copy(bottom = Int.MIN_VALUE)))
        assertFalse(HandsPolicy60.permits(page, page, tap.copy(id = "n01")))
        assertFalse(HandsPolicy60.permits(page, page, tap.copy(box = box.copy(right = 801))))
    }

    @Test fun systemInsetsReserveSpaceEvenIfTheBarWindowIsMissing() {
        val inset = Box60(0, 100, 800, 1320)
        assertTrue(HandsPolicy60.clear(box, app.box, emptyList(), inset))
        assertFalse(HandsPolicy60.clear(box.copy(top = 80), app.box, emptyList(), inset))
        assertFalse(HandsPolicy60.clear(box.copy(bottom = 1330), app.box, emptyList(), inset))
    }

    @Test fun onlyAdvertisedActionsWithTypedArguments() {
        val field = first.copy(ops = listOf("set_text", "toggle", "progress", "down", "up", "left", "right"))
        val frame = page.copy(items = listOf(field))
        fun allowed(op: String, arg: String = "") = HandsPolicy60.permits(frame, frame, Move60(op, field.id, arg))
        for (op in listOf("toggle", "down", "up", "left", "right")) {
            assertTrue(allowed(op))
            assertFalse(allowed(op, "1"))
        }
        assertTrue(allowed("set_text", "Żółć 35"))
        assertFalse(allowed("set_text", "foo\nbar"))
        assertFalse(allowed("set_text", "a".repeat(2000)))
        assertTrue(allowed("progress", "0.5"))
        for (value in listOf("", "NaN", "Infinity", "0x1.0p0", "1f")) assertFalse(allowed("progress", value))
    }

    @Test fun floatRoundingCannotBypassASlidersRangeOrIntegerRequirement() {
        fun valid(value: String, integer: Boolean = true) = HandsPolicy60.progress(value, -2f, 50f, integer)
        assertTrue(valid("-2"))
        assertTrue(valid("50.0"))
        assertTrue(valid("3.5", false))
        assertFalse(valid("50.000000001", false))
        assertFalse(valid("1.000000001"))
        assertFalse(valid("NaN", false))
        assertFalse(valid("-2.5", false))
        assertFalse(HandsPolicy60.progress("1", 0f, Float.POSITIVE_INFINITY, false))
    }
}
