package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Caption120Test {
    private val page = View60("org.example.canvas", 2, 1, 432, 216, emptyList())
    private val dark = 0xff101010.toInt()
    private val light = 0xffefefef.toInt()

    private fun caption(inverted: Boolean, split: Boolean = false, texture: Boolean = false):
        (Int, IntArray) -> Unit = { y, row ->
        row.fill(when {
            split -> if (y < page.height / 2) -1 else 0xff000000.toInt()
            inverted -> dark
            else -> light
        })
        if (y in 52..64) for (x in 85 until 211) {
            if ((x - 85) % 9 < 5) row[x] = if (inverted) light else dark
        }
        // A low-contrast texture well outside the line, invisible to the stroke counter.
        if (texture && y in 150..166) for (x in 290..350 step 2) row[x] = 0xff111111.toInt()
    }

    private fun locate(read: (Int, IntArray) -> Unit) =
        LocalFrame106.locate(page.width, page.height, read = read)

    private fun accepted(read: (Int, IntArray) -> Unit): Boolean {
        val frame = LocalFrame106.inspect(page, 100, null, read) ?: return false
        frame.erase()
        return true
    }

    @Test fun eitherPolarityLocatesAndAcceptsTheSameCaption() {
        val normal = caption(false)
        val inverted = caption(true)
        val box = requireNotNull(locate(normal))
        assertTrue(box.left < 85 && box.right > 206 && box.top < 52 && box.bottom > 64)
        assertEquals(box, locate(inverted))
        assertTrue(accepted(normal))
        assertTrue(accepted(inverted))
    }

    @Test fun halfBlackHalfWhiteBackgroundIsAmbiguousEvenWithAClearLineInOneHalf() {
        val read = caption(false, split = true)
        assertNull(locate(read))
        assertFalse(accepted(read))
    }

    @Test fun aClearLightCaptionCannotOverrideTheWholeFrameScanner() {
        val read = caption(true, texture = true)
        assertEquals(requireNotNull(locate(caption(true))), locate(read))
        val scan = Pixel63Scan.localLine(page.width, page.height)
        val row = IntArray(page.width)
        try {
            for (y in 0 until page.height) {
                read(y, row)
                scan.observe(y, row)
            }
            assertNull(scan.zones())
        } finally {
            row.fill(0)
            scan.erase()
        }
        assertFalse(accepted(read))
    }
}
