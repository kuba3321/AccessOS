package pl.accessos

import org.junit.Assert.assertEquals
import org.junit.Test

class Probe95Test {
    private val label = Part95("android.widget.TextView", "demo:id/headline", Box60(3, 5, 80, 20))
    private val username = Part95("android.widget.EditText", "demo:id/username", Box60(3, 30, 80, 45),
        input = 1, editable = true, placeholder = true, canFocus = true)
    private fun frame(vararg nodes: Part95) = Frame95(7, nodes.toList())
    private var calls = 0

    private fun inspect(first: Frame95?, next: Frame95? = first, focus: Boolean = false,
                        allowed: () -> Boolean = { true }, confirmed: Boolean = true): Window95 {
        var scans = 0
        return Probe95.run("demo", focus, allowed, { if (++scans == 1) first else next }) {
            calls++
            confirmed
        }
    }

    @Test fun publicRequiresStableVisibleNativeContent() {
        val page = frame(label)
        assertEquals(Window95.PUBLIC, inspect(page))
        assertEquals(Window95.WAIT, inspect(null))
        assertEquals(Window95.WAIT, inspect(page, page.copy(window = 9)))
        assertEquals(Window95.WAIT, inspect(page, frame(label.copy(id = null))))
        assertEquals(Window95.BLOCKED, inspect(frame()))
        assertEquals(Window95.BLOCKED, inspect(frame(label.copy(visible = false))))
        assertEquals(Window95.BLOCKED, inspect(frame(label.copy(role = "android.webkit.WebView"))))
        assertEquals(Window95.BLOCKED, inspect(frame(label.copy(role = "android.view.View"))))
        assertEquals(Window95.BLOCKED, inspect(frame(label.copy(id = "demo:id/verify_otp"))))
        assertEquals(Window95.BLOCKED, inspect(frame(label.copy(sensitive = true))))
        assertEquals(Window95.BLOCKED, inspect(frame(label.copy(editable = true))))
        assertEquals(Window95.BLOCKED, inspect(frame(label.copy(setText = true))))
        assertEquals(0, calls)
    }

    @Test fun usernameRequiresExplicitRequestAndUniqueNativeEmptyEditor() {
        val page = frame(label, username)
        assertEquals(Window95.BLOCKED, inspect(page))
        assertEquals(Window95.UNAVAILABLE, inspect(frame(label), focus = true))
        assertEquals(Window95.BLOCKED, inspect(frame(username, username), focus = true))
        for (bad in listOf(username.copy(id = null), username.copy(id = "other:id/username"),
            username.copy(id = "demo:id/username_otp"), username.copy(role = "custom.EditText"),
            username.copy(visible = false), username.copy(sensitive = true), username.copy(password = true),
            username.copy(placeholder = false), username.copy(canFocus = false), username.copy(editable = false),
            username.copy(input = 0x81), username.copy(input = 0x12), username.copy(input = 2))) {
            assertEquals(Window95.BLOCKED, inspect(frame(label, bad), focus = true))
            assertEquals(Window95.BLOCKED, inspect(frame(username, bad), focus = true))
        }
        assertEquals(0, calls)
        assertEquals(Window95.FOCUSED, inspect(page, focus = true))
        assertEquals(1, calls)
    }

    @Test fun changesAndLateRevocationPreventFocusAndAmbiguousResultNeverRetries() {
        val page = frame(username)
        assertEquals(Window95.WAIT, inspect(page, frame(label), focus = true))
        var allowed = 2
        assertEquals(Window95.UNAVAILABLE, inspect(page, focus = true, allowed = { allowed-- > 0 }))
        assertEquals(0, calls)
        assertEquals(Window95.UNAVAILABLE, inspect(page, focus = true, confirmed = false))
        assertEquals(1, calls)
        assertEquals(Window95.UNAVAILABLE, inspect(page, focus = true, allowed = { calls == 1 }))
        assertEquals(2, calls)
    }

    @Test fun hiddenOverlayOrUnfinishedTreeDoesNotQualifyForFocus() {
        assertEquals(Window95.BLOCKED, inspect(frame(label.copy(box = username.box), username), focus = true))
        assertEquals(Window95.BLOCKED, inspect(frame(label.copy(children = 1)), focus = false))
        assertEquals(Window95.BLOCKED, inspect(frame(label.copy(role = "android.widget.FrameLayout")), focus = false))
        assertEquals(Window95.BLOCKED, inspect(frame(label.copy(id = "demo:id/permission_dialog"), username), focus = true))
        assertEquals(0, calls)
    }
}
