package pl.accessos

import org.junit.Assert.assertEquals
import org.junit.Test

class Forms96Test {
    private val user = Part95("android.widget.EditText", "demo:id/username", Box60(3, 10, 90, 30),
        input = 1, editable = true, placeholder = true, canFocus = true)
    private val email = user.copy(id = "demo:id/email", input = 0x21)
    private val secret = user.copy(id = "demo:id/password", box = Box60(3, 35, 90, 55),
        input = 0x81, password = true)
    private val label = Part95("android.widget.TextView", "demo:id/title", Box60(3, 1, 90, 8))
    private fun frame(vararg fields: Part95) = Frame95(5, listOf(label, *fields))
    private val targets = mutableListOf<Int>()
    private fun check(screen: Frame95, focus: Boolean = true): Window95 =
        Probe95.run("demo", focus, { true }, { screen }) { targets.add(it) }

    @Test fun explicitFocusMayOnlyReachLoginAndNeverMakesThePairReadable() {
        for (field in listOf(user, email)) {
            val page = frame(field, secret)
            assertEquals(Window95.BLOCKED, check(page, focus = false))
            assertEquals(Window95.FOCUSED, check(page))
        }
        assertEquals(listOf(1, 1), targets)
    }

    @Test fun mismatchedFieldsAndAmbiguousFormsNeverReceiveActions() {
        for (bad in listOf(secret.copy(id = "demo:id/otp"), secret.copy(password = false),
            secret.copy(visible = false), secret.copy(sensitive = true), secret.copy(input = 0x12),
            secret.copy(input = 0x91), secret.copy(box = user.box), secret.copy(children = 1))) {
            assertEquals(Window95.BLOCKED, check(frame(user, bad)))
        }
        assertEquals(Window95.BLOCKED, check(frame(email, secret, user)))
        assertEquals(Window95.BLOCKED, check(frame(email.copy(id = "other:id/email"), secret)))
        assertEquals(Window95.BLOCKED, check(frame(user.copy(placeholder = false), secret)))
        assertEquals(Window95.BLOCKED, check(frame(secret)))
        assertEquals(0, targets.size)
    }

    @Test fun alreadyFocusedFieldNeedsNoDispatchAndDoesNotMakeThePageReadable() {
        val selected = user.copy(focused = true, canFocus = false)
        assertEquals(Window95.FOCUSED, check(frame(selected, secret)))
        assertEquals(Window95.BLOCKED, check(frame(selected, secret), focus = false))
        assertEquals(Window95.BLOCKED, check(frame(user, secret.copy(focused = true))))
        assertEquals(0, targets.size)
    }

    @Test fun onlyTwoStableAuthorizedSamplesClassifyAPage() {
        val plain = frame()
        val login = frame(email, secret)
        fun gate(first: Frame95, second: Frame95? = first, allow: () -> Boolean = { true }): Gate96 {
            var scans = 0
            return Probe95.gate96("demo", allow) { if (++scans == 1) first else second }
        }
        assertEquals(Gate96.CLEAR, gate(plain))
        assertEquals(Gate96.LOGIN, gate(login))
        assertEquals(Gate96.UNKNOWN, gate(plain, login))
        assertEquals(Gate96.UNKNOWN, gate(login, null))
        assertEquals(Gate96.UNKNOWN, gate(frame(secret)))
        assertEquals(Gate96.UNKNOWN, gate(frame(email)))
        assertEquals(Gate96.UNKNOWN, gate(frame(email.copy(placeholder = false), secret)))
        assertEquals(Gate96.UNKNOWN, gate(frame(email, secret.copy(placeholder = false))))
        assertEquals(Window95.BLOCKED, check(frame(user, secret.copy(placeholder = false))))
        assertEquals(Gate96.UNKNOWN, gate(frame(user, secret.copy(id = "demo:id/otp"))))
        assertEquals(Gate96.UNKNOWN, gate(frame(user.copy(sensitive = true))))
        assertEquals(Gate96.UNKNOWN, gate(plain, plain.copy(window = 9)))
        var permission = 2
        assertEquals(Gate96.UNKNOWN, gate(plain) { permission-- > 0 })
    }

    @Test fun loginButtonRemainsPassiveWhenTheLoginAndPasswordAreExplicit() {
        val submit = Part95("android.widget.Button", "demo:id/login_button", Box60(3, 60, 90, 75))
        val page = frame(submit, email, secret)
        assertEquals(Window95.FOCUSED, check(page))
        assertEquals(Window95.BLOCKED, check(page, focus = false))
        assertEquals(Window95.BLOCKED, check(frame(submit, user)))
        assertEquals(Window95.BLOCKED, check(frame(submit.copy(id = "demo:id/otp"), email, secret)))
        assertEquals(listOf(2), targets)
    }
}
