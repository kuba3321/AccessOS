package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Vision61Test {
    private val page = View60("test.canvas", 9, 721, 900, 1800, emptyList())
    private val area = Box60(135, 250, 435, 450)
    private val label = Item60("n01", "Mapa", "TextView", "", area, emptyList())
    private val move = Move60("tap", value = "Mapa", box = area)
    private val screen = Box60(0, 0, page.width, page.height)
    private val inner = Box60(0, 110, page.width, page.height - 100)

    @Test fun onlyTabCollectionsWithAnUnambiguousSingleCellBecomeTabs() {
        val name = "com.google.android.material.tabs.TabLayout"
        val bar = requireNotNull(TabBar61.from(name, 1, 4))
        assertTrue(bar.tab(0, 2, 1, 1, listOf("click")))
        assertFalse(bar.tab(0, 2, 1, 1, emptyList()))
        assertTrue(bar.tab(0, 2, 1, 1, emptyList(), selected=true))
        assertFalse(bar.tab(0, 2, 1, 1, listOf("long"), selected=true))
        assertFalse(bar.tab(1, 0, 1, 1, listOf("click")))
        assertFalse(bar.tab(0, 4, 1, 1, listOf("click")))
        assertFalse(bar.tab(0, 0, 1, 2, listOf("click")))
        assertFalse(bar.tab(0, 0, 1, 1, listOf("click", "long")))
        assertFalse(bar.tab(0, 0, 1, 1, listOf("toggle")))
        assertNull(TabBar61.from("arbitrary.TabLayout", 1, 4))
        assertNull(TabBar61.from(name, 2, 3))
        assertNull(TabBar61.from(name, 1, -1))
        val sideBar = requireNotNull(TabBar61.from("android.widget.TabWidget", 3, 1))
        assertTrue(sideBar.tab(1, 0, 1, 1, listOf("click")))
    }
    private fun frame(time: Long, view: View60 = page): Photo60 {
        val bytes = byteArrayOf(3, 5, 6)
        return Photo60(view, bytes, Ground60.stamp(bytes), time, Ground60.stamp(byteArrayOf(7)))
    }

    private fun gesture(
        m: Move60 = move, before: Photo60 = frame(100), latest: Photo60 = frame(700),
        fresh: View60 = page, blocked: List<Box60> = emptyList(), granted: Boolean = true,
        now: Long = 980
    ) = Visual61.plan(before, latest, fresh, m, screen, blocked, inner, now, granted)

    @Test fun anImageOnlyLabelIsSpokenAsUnverifiedEvenWhenItLooksLikeAnotherNode() {
        val read = move.copy(op = "read_image")
        val (text, verified) = requireNotNull(Visual61.read(page, read))
        assertTrue(text.contains("Mapa"))
        assertFalse(verified)
        val elsewhere = label.copy(box = Box60(12, 550, 213, 601))
        assertFalse(requireNotNull(Visual61.read(page.copy(items = listOf(elsewhere)), read)).second)
        assertTrue(requireNotNull(Visual61.read(page.copy(items = listOf(label)), read)).second)
        val ambiguous = page.copy(items = listOf(label, label.copy(id = "n02")))
        assertFalse(requireNotNull(Visual61.read(ambiguous, read)).second)
        assertFalse(requireNotNull(Visual61.read(page.copy(items = listOf(label)), read.copy(box = screen))).second)
        for (invalid in listOf(read.copy(value = "PIN"), read.copy(id = "o1"), read.copy(box = null),
            read.copy(box = area.copy(bottom = 1982)), read.copy(value = "\u202Emapa"))) {
            assertNull(Visual61.read(page, invalid))
        }
    }

    @Test fun oneConfirmedGestureIsConfinedToTheProposedRegionEvenWithoutNodes() {
        val tap = requireNotNull(gesture())
        assertEquals(285, tap.x)
        assertEquals(350, tap.y)
        assertEquals(tap.x, tap.endX)
        assertEquals(tap.y, tap.endY)
        assertTrue(requireNotNull(Visual61.question(page, move)).contains("Mapa"))
        for (op in listOf("swipe_left", "swipe_right", "swipe_up", "swipe_down")) {
            val stroke = requireNotNull(gesture(move.copy(op = op)))
            assertTrue(stroke.x in area.left until area.right && stroke.endX in area.left until area.right)
            assertTrue(stroke.y in area.top until area.bottom && stroke.endY in area.top until area.bottom)
            assertEquals(op == "swipe_left", stroke.x > stroke.endX)
            assertEquals(op == "swipe_right", stroke.x < stroke.endX)
            assertEquals(op == "swipe_up", stroke.y > stroke.endY)
            assertEquals(op == "swipe_down", stroke.y < stroke.endY)
        }
    }

    @Test fun neverFallsBackToAnUnlabeledBlockedOrAmbiguousGesture() {
        for (s in listOf("", " ", "PIN", "Kup teraz", "Usuń", "Ｕｓｕń", "Zaloguj", "Wyślij", "Grant", "Płatność")) {
            assertNull(gesture(move.copy(value = s)))
        }
        for (invalid in listOf(move.copy(id = "n01"), move.copy(op = "swipe"), move.copy(box = null),
            move.copy(box = screen), move.copy(box = area.copy(left = -1)), move.copy(box = area.copy(top = 2)),
            move.copy(box = area.copy(right = 136)), move.copy(box = area.copy(right = Int.MAX_VALUE)))) {
            assertNull(gesture(invalid))
        }
        assertNull(gesture(granted = false))
        assertNull(gesture(blocked = listOf(area.copy(left = 434))))
        assertNull(gesture(move.copy(op = "swipe_right"), blocked = listOf(area.copy(top = 449))))
        val elsewhere = label.copy(box = Box60(12, 550, 213, 601))
        for (item in listOf(label.copy(ops = listOf("click")), label.copy(ops = listOf("up")),
            label.copy(text = "Inny"), label.copy(state = "disabled"), elsewhere)) {
            assertNull(Visual61.question(page.copy(items = listOf(item)), move))
        }
        assertNull(Visual61.question(page.copy(dialog = true), move))
    }

    @Test fun dispatchNeedsTwoDistinctUnalteredRecentCapturesOfTheSameWindowAndTree() {
        assertNull(gesture(latest = frame(100)))
        assertNull(gesture(latest = frame(99)))
        assertNull(gesture(latest = frame(1100)))
        assertNull(gesture(now = 8200))
        assertNull(gesture(before = frame(0)))
        assertNull(gesture(latest = frame(700).copy(rawStamp = "")))
        assertNull(gesture(latest = frame(700).copy(rawStamp = Ground60.stamp(byteArrayOf(8)))))
        assertNull(gesture(latest = frame(700).also { it.jpeg.fill(0) }))
        for (changed in listOf(page.copy(revision = 722), page.copy(pkg = "other"), page.copy(window = 10),
            page.copy(height = 1500), page.copy(items = listOf(label)))) {
            assertNull(gesture(fresh = changed))
            assertNull(gesture(latest = frame(700, changed)))
        }
    }

    @Test fun fullResolutionFingerprintIncludesAllChannelsAndLastPixelAndWipesScratch() {
        var pixel = 0xff102030.toInt()
        var scratch = intArrayOf()
        fun stamp() = Ground60.rawStamp(3, 2) { y, row ->
            row.fill(0)
            if (y == 1) row[2] = pixel
            scratch = row
        }
        val first = stamp()
        assertArrayEquals(IntArray(3), scratch)
        for (shift in listOf(0, 8, 16, 24)) {
            pixel = 0xff102030.toInt() xor (1 shl shift)
            assertNotEquals(first, stamp())
        }
    }

    @Test fun anIdenticalOrMissingFrameCannotProveAnEffect() {
        val original = frame(100)
        assertEquals(VisualEffect61.UNCHANGED, Visual61.effect(original, frame(505), move))
        assertEquals(VisualEffect61.INVALID, Visual61.effect(original, frame(90), move))
        assertEquals(VisualEffect61.INVALID, Visual61.effect(original, frame(505, page.copy(window = 10)), move))
        assertEquals(VisualEffect61.INVALID, Visual61.effect(original, frame(505).also { it.jpeg.fill(0) }, move))
    }

    @Test fun ocrDoesNotRetainCredentialsOrHiddenControls() {
        for (text in listOf("PIN", "Hasło", "HASŁO", "１２３４５６", "name@example.test", "Treść\u202Eukryta", "1 2 3 4 5 6")) {
            assertTrue(Ground60.ocr(page, listOf(label.copy(text = text))).isEmpty())
        }
        assertEquals("Mapa", Ground60.ocr(page, listOf(label)).single().text)
    }

    @Test fun unsupportedControlsMustNotBeTreatedAsEmptyCanvas() {
        for (state in listOf("editable", "range=0..1 current=1", "checked=false", "disabled", "interactive")) {
            assertFalse(Ground60.unmapped(page.copy(items = listOf(label.copy(state = state))), area))
        }
    }
}
