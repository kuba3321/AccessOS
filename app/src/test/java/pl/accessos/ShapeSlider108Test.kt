package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ShapeSlider108Test {
    private val w = 240
    private val h = 78

    // A flat rail from 20 to 220. Its three-quarter point is x=170.
    private fun pixels(center: Int, radius: Int = 12, round: Boolean = true, band: Int = 2): IntArray {
        return IntArray(w * h) {
            val x = it % w
            val dx = x - center
            val dy = it / w - 39
            val onThumb = if (round) dx * dx + dy * dy <= radius * radius
                else dx in -radius..radius && dy in -radius..radius
            if (onThumb || x in 20..220 && dy in -band..band) 0xff107590.toInt() else -1
        }
    }

    @Test fun circularShouldersSurviveTheCropAndTheReverseStrokeIsMeasured() {
        val before = requireNotNull(Shape63.track(w, h, pixels(170)))
        val after = requireNotNull(Shape63.track(w, h, pixels(60)))
        assertEquals(170, before.thumb)
        assertEquals(60, before.aim(20))
        assertTrue(before.moved(after, 20))
        assertFalse(before.moved(before, 20))
        val view = View60("org.lab", 1, 3, 280, 400, emptyList())
        val move = Move60("drag_slider", value = "Skala", box = Box60(20, 100, 260, 178),
            percent = 20, track = before.copy(left = 40, right = 240, y = 139, thumb = 190))
        assertEquals(Stroke61(190, 139, 80, 139), Shape63.stroke(view, move))
    }

    @Test fun replacementOrOffTargetThumbDoesNotVerifyTheRequestedPosition() {
        fun square(x: Int, radius: Int = 12, band: Int = 2) =
            requireNotNull(Shape63.track(w, h, pixels(x, radius, round = false, band = band)))
        val before = square(60)
        assertTrue(before.moved(square(170), 75))
        assertFalse(before.moved(Track63(20, 220, 39, 170), 75))
        assertFalse(before.moved(square(164), 75))
        assertFalse(before.moved(square(170, 17), 75))
        assertFalse(before.moved(square(170, band = 4), 75))
        assertFalse(before.moved(requireNotNull(Shape63.track(w, h, pixels(170))), 75))
    }

    @Test fun labelAppearingOverTheRailInvalidatesTheEarlierMeasurement() {
        val view = View60("org.lab", 1, 4, 280, 400, listOf(
            Item60("n01", "Mapa", "TextView", "", Box60(36, 118, 126, 158), emptyList())))
        val move = Move60("drag_slider", value = "Skala", box = Box60(20, 100, 260, 178),
            percent = 75, track = Track63(40, 240, 139, 80))
        val bytes = byteArrayOf(1, 2)
        val photo = Photo60(view, bytes, Ground60.stamp(bytes), 5, Ground60.stamp(byteArrayOf(3)))
        assertNull(Shape63.stroke(view, move))
        assertNull(Shape63.measure(move, photo).track)
    }

    @Test fun twoThumbsOrAnIrregularShoulderAreAmbiguous() {
        val pair = pixels(60)
        val next = pixels(170)
        for (i in pair.indices) if (next[i] != -1) pair[i] = next[i]
        assertNull(Shape63.track(w, h, pair))
        val irregular = pixels(60)
        for (y in 33..45) irregular[y * w + 83] = 0xff107590.toInt()
        assertNull(Shape63.track(w, h, irregular))
    }
}
