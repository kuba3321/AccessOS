package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class VisualTarget108Test {
    private val page = View60("test.canvas", 5, 42, 1080, 2340, emptyList())
    private val screen = Box60(0, 0, page.width, page.height)
    private val proposal = Box60(200, 460, 600, 700)
    private val label = Item60("n01", "Mapa", "TextView", "", Box60(220, 470, 331, 531), emptyList())
    private val move = Move60("tap", value = label.text, box = proposal)

    private fun tap(view: View60, window: Box60 = screen, inner: Box60 = window,
                    now: Long = 60_000, blocked: List<Box60> = emptyList()): Stroke61? {
        fun frame(at: Long): Photo60 {
            val data = byteArrayOf(3, 5, 6)
            return Photo60(view, data, Ground60.stamp(data), at, Ground60.stamp(byteArrayOf(7)))
        }
        return Visual61.plan(frame(100), frame(59_900), view, move, window, blocked, inner, now, true)
    }

    @Test fun tapUsesTheOnlyMatchingPassiveCaptionEvenWhenTheProposalCentreMissesIt() {
        val view = page.copy(items = listOf(label))
        assertEquals(Stroke61(275, 500, 275, 500), tap(view))
        assertEquals(Stroke61(400, 580, 400, 580), tap(page))
        assertNull(tap(view, blocked = listOf(Box60(599, 699, 700, 800))))
        assertNull(tap(view, now = 59_899))
        assertNull(tap(view, now = 60_101))
        assertNull(tap(view.copy(items = listOf(label.copy(box = label.box.copy(right = 221))))))
    }

    @Test fun oldOrOffsetWindowCannotReuseAnOtherwiseMatchingPicture() {
        val landscape = page.copy(width = 2340, height = 1080)
        assertNull(tap(landscape))
        assertNotNull(tap(landscape, Box60(0, 0, 2340, 1080)))
        assertNull(tap(page, screen.copy(left = 1)))
        assertNull(tap(page, inner = screen.copy(bottom = 2341)))
    }

    @Test fun overlappingControlOutsideTheCaptionStillBlocksTheWholeNativeClick() {
        val button = label.copy(role = "Button", box = proposal, ops = listOf("click"))
        val nested = Item60("n02", "", "Switch", "disabled", Box60(590, 530, 630, 620), emptyList())
        val collision = page.copy(items = listOf(button, nested))
        assertNull(Ground60.match(collision, label.box))
        assertNull(Visual61.question(collision, move.copy(box = label.box)))
        val adjacent = nested.copy(box = nested.box.copy(left = 600))
        assertSame(button, Ground60.match(page.copy(items = listOf(button, adjacent)), label.box))
    }

    @Test fun missingActionDoesNotTurnAControlIntoAPassiveCaption() {
        for (item in listOf(label.copy(role = "Button"), label.copy(role = "SeekBar"),
            label.copy(verifiedTab = true), label.copy(externalTab = true))) {
            val view = page.copy(items = listOf(item))
            assertNull(Visual61.question(view, move))
            assertNull(tap(view))
        }
    }
}
