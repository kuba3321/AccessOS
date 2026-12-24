package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class NavPolicyTest {
    private val item = NavItem("n01", "Szczegóły", false)
    private val button = NavItem("n99", "Zobacz", true)
    private val page = NavFrame(listOf(item, button), scroll = true, opened = true)
    private val outside = NavFrame(emptyList(), scroll = false, opened = false)

    @Test fun exactPackageAndOneApplicationUnderTheAssistant() {
        assertEquals(NavOwner.FIXTURE, NavPolicy.owner("pl.accessos.fixture"))
        for (name in listOf(null, "pl.accessos.fixture.test", "pl.accessos.fixture ", "pl.AccessOS.fixture")) {
            assertEquals(NavOwner.OTHER, NavPolicy.owner(name))
        }
        val overlay = NavLayer(2, NavOwner.ASSISTANT, true, overlay = true)
        val app = NavLayer(1, NavOwner.FIXTURE, false)
        val other = NavLayer(3, NavOwner.OTHER, true)
        assertEquals(app, NavPolicy.target(listOf(overlay, app)))
        assertEquals(app.copy(foreground = true), NavPolicy.target(listOf(app.copy(foreground = true))))
        assertEquals(NavOwner.OTHER, NavPolicy.target(listOf(overlay, other))?.owner)
        val assistantActivity = overlay.copy(id = 9, overlay = false)
        val foreignOverlay = other.copy(foreground = false, overlay = true)
        val activeApp = app.copy(foreground = true)
        assertEquals(assistantActivity, NavPolicy.target(listOf(overlay, assistantActivity)))
        for (blocked in listOf(emptyList(), listOf(overlay), listOf(app), listOf(other, app), listOf(app, overlay),
            listOf(assistantActivity, activeApp), listOf(foreignOverlay, activeApp),
            listOf(overlay, foreignOverlay, activeApp), listOf(foreignOverlay.copy(foreground = true)),
            listOf(overlay, app, other), listOf(overlay, overlay.copy(id = 3)),
            listOf(overlay, app.copy(id = overlay.id)), listOf(app.copy(id = -1, foreground = true)),
            listOf(app.copy(foreground = true), app.copy(id = 3)))) {
            assertNull(NavPolicy.target(blocked))
        }
    }

    @Test fun recheckLaunchOriginEvenWhenTwoClosedFramesLookIdentical() {
        val expected = NavSnapshot(outside, window = 55, revision = 6)
        val origin = NavLayer(55, NavOwner.OTHER, true)
        assertTrue(NavPolicy.current(expected, origin, 6))
        assertFalse(NavPolicy.current(expected, origin.copy(id = 56), 6))
        assertFalse(NavPolicy.current(expected, origin, 8))
        assertFalse(NavPolicy.current(expected, origin.copy(owner = NavOwner.FIXTURE), 6))
        assertFalse(NavPolicy.current(expected, null, 6))
    }

    @Test fun captionsDependOnTheSelectedButtonButDoNotEchoMessageContents() {
        fun caption(text: String, title: String = "Menu") =
            NavPolicy.clickCaption(page.copy(nodes = listOf(item.copy(text = title), button.copy(text = text))),
                NavStep("click", "n99"))
        assertEquals("Otwieram pocztę", caption("Poczta · Test"))
        assertEquals("Otwieram list", caption("Biuro · 19 grudnia\nTajny temat", "Skrzynka odbiorcza"))
        assertEquals("Wracam", caption("Wstecz", "Skrzynka odbiorcza"))
        assertEquals("Otwieram szczegóły", caption("Dane z wiadomości"))
    }

    @Test fun launchOnlyExposesAnEmptyFrameBeforeEntry() {
        assertTrue(NavPolicy.permits(outside, NavStep("launch")))
        assertFalse(NavPolicy.permits(outside, NavStep("launch", "pl.other")))
        assertFalse(NavPolicy.permits(page, NavStep("launch")))
        assertFalse(NavPolicy.valid(outside.copy(nodes = listOf(item))))
        assertFalse(NavPolicy.valid(outside.copy(scroll = true)))
        for (step in listOf(NavStep("click", "n99"), NavStep("scroll"), NavStep("done", "n01"))) {
            assertFalse(NavPolicy.permits(outside, step))
            assertTrue(NavPolicy.permits(page, step))
        }
    }

    @Test fun noCoordinatesGlobalActionsFreeTextOrOperationsOnTheWrongRole() {
        for (step in listOf(NavStep("click", "120,340"), NavStep("click", "Zobacz"), NavStep("click", "n01"),
            NavStep("click", "n45"), NavStep("done", "n99"), NavStep("done", "Przeprowadzono płatność"),
            NavStep("scroll", "n01"), NavStep("back"), NavStep("grant"), NavStep("set_text", "n99"),
            NavStep("confirm", "n99"), NavStep("send"), NavStep("screenshot"), NavStep("CLICK", "n99"))) {
            assertFalse(NavPolicy.permits(page, step))
        }
        assertFalse(NavPolicy.permits(page.copy(scroll = false), NavStep("scroll")))
    }

    @Test fun rejectAmbiguousMalformedAndUnboundedNodeLists() {
        for (id in listOf("n00", "n1", "n100", "N01", "n01 ", "android:id/n01", "n0ł")) {
            assertFalse(NavPolicy.valid(page.copy(nodes = listOf(item.copy(id = id)))))
        }
        for (text in listOf("", "   ", "a\u0000b", "a\u202eb", "a\u2068b", "a\ud800b", "a".repeat(601))) {
            assertFalse(NavPolicy.valid(page.copy(nodes = listOf(item.copy(text = text)))))
        }
        assertFalse(NavPolicy.valid(page.copy(nodes = listOf(item, item.copy(clickable = true)))))
        assertFalse(NavPolicy.valid(page.copy(nodes = emptyList())))
        assertFalse(NavPolicy.valid(page.copy(nodes = (10..50).map { item.copy(id = "n$it") })))
        assertFalse(NavPolicy.valid(page.copy(nodes = (10..16).map { item.copy(id = "n$it", text = "a".repeat(600)) })))
    }
}
