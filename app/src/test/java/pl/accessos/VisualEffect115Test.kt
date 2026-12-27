package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class VisualEffect115Test {
    private val page = View60("org.lab", 3, 10, 400, 720, emptyList())
    private val area = Box60(30, 200, 350, 280)
    private val caption = Item60("n01", "Mapa", "TextView", "", Box60(42, 212, 125, 247), emptyList())
    private val tap = Move60("tap", value = caption.text, box = area)

    // Identical JPEG bytes exercise the comparison gates without an Android decoder.
    private fun frame(view: View60, at: Long, zones: List<Box60> = emptyList()): Photo60 {
        val jpeg = byteArrayOf(3, 8)
        return Photo60(view, jpeg, Ground60.stamp(jpeg), at, Ground60.stamp(byteArrayOf(4)), zones)
    }

    @Test fun laterCaptureCannotRestoreAnOlderRevisionOrAnotherWindow() {
        val before = frame(page, 100)
        for (invalid in listOf(page.copy(revision = 9), page.copy(window = 4), page.copy(pkg = "org.other"),
            page.copy(dialog = true), page.copy(width = 401))) {
            assertEquals(VisualEffect61.INVALID, Visual61.effect(before, frame(invalid, 200), tap))
        }
        for (revision in listOf(10L, 11L)) {
            val after = frame(page.copy(revision = revision), 200)
            assertEquals(VisualEffect61.UNCHANGED, Visual61.effect(before, after, tap))
        }
    }

    @Test fun compareOnlyTheTapCaptionButKeepBothMasksOnTheWholeProposal() {
        val labeled = page.copy(items = listOf(caption))
        val before = frame(labeled, 100)
        val after = frame(page.copy(revision = 11), 200)
        assertEquals(caption.box, Visual61.effectTarget(before, after, tap))
        assertEquals(area, Visual61.effectTarget(before, after, tap.copy(op = "swipe_right")))
        val edge = Box60(349, 279, 361, 291)
        val mask = listOf(edge)
        assertEquals(VisualEffect61.INVALID, Visual61.effect(before.copy(blocked63 = mask),
            after.copy(blocked63 = mask), tap))
        val masked = caption.copy(id = "n02", text = "", box = edge.copy(left = 350), state = "masked")
        val view = labeled.copy(items = listOf(caption, masked))
        assertEquals(VisualEffect61.INVALID, Visual61.effect(frame(view, 100), frame(view, 200), tap))
        val elsewhere = Box60(20, 500, 60, 540)
        assertEquals(VisualEffect61.INVALID, Visual61.effect(before, after.copy(blocked63 = listOf(elsewhere)), tap))
        val changedMask = page.copy(items = listOf(masked.copy(box = elsewhere)))
        assertEquals(VisualEffect61.INVALID, Visual61.effect(before, frame(changedMask, 200), tap))
    }

    @Test fun aClearSubregionDoesNotBypassTheNativeIconMask() {
        val icon = caption.copy(text = "", role = "ImageButton", ops = listOf("click"))
        val view = page.copy(items = listOf(icon))
        val move = tap.copy(box = Box60(55, 215, 120, 241))
        val before = frame(view, 100)
        val after = frame(view, 200)
        assertEquals(VisualEffect61.UNCHANGED, Visual61.effect(before, after, move))
        val edge = listOf(Box60(124, 246, 140, 255))
        assertEquals(VisualEffect61.INVALID, Visual61.effect(before.copy(blocked63 = edge),
            after.copy(blocked63 = edge), move))
    }

    @Test fun aMatchingSliderAtTheSameCoordinatesOnAnotherPageIsNotEvidence() {
        val title = caption.copy(box = Box60(40, 35, 185, 87))
        val original = page.copy(items = listOf(title))
        val moved = original.copy(revision = 11)
        val replacement = moved.copy(items = listOf(title.copy(text = "Atlas")))
        val rail = Track63(55, 315, 240, 120, SliderProfile63(20, 20, 4, 90))
        val drag = Move60("drag_slider", value = "Skala", box = area, percent = 75, track = rail)
        assertTrue(rail.moved(rail.copy(thumb = rail.aim(75)), 75))
        val before = frame(original, 100)
        assertEquals(VisualEffect61.UNCHANGED, Visual61.effect(before, frame(moved, 200), drag))
        assertEquals(VisualEffect61.INVALID, Visual61.effect(before, frame(replacement, 200), drag))
    }
}
