package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PixelWhole171Test {
    private val page = View60("org.example.canvas", 2, 4, 240, 360, emptyList())
    private val text = Item60("n01", "Atlas", "TextView", "", Box60(3, 5, 65, 28), emptyList())
    private val rows = Array(page.height) { IntArray(page.width) { -1 } }
    private val ink = 0xff000000.toInt()
    private fun rect(x: Int, y: Int, w: Int, h: Int, color: Int = ink) {
        repeat(h) { rows[it + y].fill(color, x, x + w) }
    }

    @Test fun codeMarkersBarsMatrixAndKeypadVetoTheWholePicture() {
        fun refused(reason: CaptureFailure106) {
            val failures = mutableListOf<CaptureFailure106>()
            assertNull(Pixel63.whole171(page, { y,row -> rows[y].copyInto(row) }, { failures.add(it) }))
            if (BuildConfig.BUILD_TYPE == "mobileQa") assertEquals(listOf(reason), failures)
            else assertTrue(failures.isEmpty())
            rows.forEach { it.fill(-1) }
        }
        for ((x,y) in listOf(30 to 40, 142 to 40, 30 to 152)) {
            rect(x,y,56,56)
            rect(x+8,y+8,40,40,-1)
            rect(x+16,y+16,24,24)
        }
        refused(CaptureFailure106.PIXEL_CORNERS)
        repeat(15) { rect(35+it*8,70,3,61) }
        refused(CaptureFailure106.PIXEL_BARS)
        repeat(15) { rect(70,35+it*8,61,3) }
        refused(CaptureFailure106.PIXEL_BARS)
        // Alternating one-pixel bars join into one contour.
        repeat(24) { rect(40+it*2,70,1,80) }
        refused(CaptureFailure106.PIXEL_STRIPES)
        repeat(25) { y -> repeat(25) { x ->
            if ((x+y)%2 == 0) rect(40+4*x,90+4*y,4,4)
        } }
        refused(CaptureFailure106.PIXEL_DENSE)
        repeat(3) { y -> repeat(3) { x -> rect(26+x*83,86+y*83,20,20) } }
        refused(CaptureFailure106.PIXEL_GRID)
    }

    @Test fun aLineOfGlyphsButtonsChartAndDenseColourDetailRemainAvailableForLocalOcr() {
        repeat(6) { rect(35+it*24,43,8,12) }
        rect(15,80,85,32)
        rect(130,80,85,32)
        repeat(9) { x -> rect(10+x*24,210-x*8,12,10+x*8) }
        // A densely shaded square with no straight module boundaries.
        for (y in 240..339) for (x in 40..139)
            rows[y][x] = (if ((x+y)%8 < 4) ink else 0xffeeeeee.toInt()) + (x+y)%16
        val result = requireNotNull(Pixel63.whole171(page, read = { y,row -> rows[y].copyInto(row) }))
        assertTrue(result.zones.isEmpty())
        assertEquals(Ground60.rawStamp(page.width, page.height) { y,row -> rows[y].copyInto(row) }, result.raw)
    }

    @Test fun opaqueDetailKeepsEverySourcePixelAndAnIndependentFingerprint() {
        val pixels = Array(page.height) { y -> IntArray(page.width) { x ->
            -1 - ((x + y) % 16) * 0x010101
        } }
        val source = pixels.map { it.copyOf() }
        val expected = Ground60.rawStamp(page.width, page.height) { y,row -> source[y].copyInto(row) }
        var lines = 0
        val prepared = requireNotNull(Pixel63.whole171(page, read = { y,row ->
            assertEquals(lines++, y)
            pixels[y].copyInto(row)
        }))
        assertEquals(page.height, lines)
        assertEquals(expected, prepared.raw)
        assertTrue(prepared.zones.isEmpty())
        pixels.indices.forEach { assertArrayEquals(source[it], pixels[it]) }
        pixels.last()[0] = 0xff000000.toInt()
        val changed = Pixel63.whole171(page, read = { y,row -> pixels[y].copyInto(row) })
        assertNotEquals(expected, requireNotNull(changed).raw)
    }

    @Test fun unsafeOrIncompleteWindowsNeverReachThePixelReader() {
        val warnings = mutableListOf<CaptureFailure106>()
        val invalid = listOf(page.copy(dialog = true), page.copy(revision = -1),
            page.copy(window162 = Box60(10, 10, 240, 360)),
            page.copy(localOcrVeto = true, omitted161 = listOf(text.box)),
            page.copy(items = listOf(text.copy(box = text.box.copy(left = -1)))),
            page.copy(items = listOf(text.copy(state = "masked"))),
            page.copy(items = listOf(text.copy(text = "Hasło"))),
            page.copy(items = listOf(text.copy(editable = true))),
            page.copy(items = listOf(text.copy(editorText = "Atlas"))))
        for (v in invalid) {
            assertNull(Pixel63.whole171(v, { _,_ -> fail("no pixel read") }, { warnings.add(it) }))
        }
        if (BuildConfig.BUILD_TYPE == "mobileQa")
            assertEquals(List(invalid.size) { CaptureFailure106.TREE_MASK }, warnings)
        else assertTrue(warnings.isEmpty())
    }

    @Test fun staleTreeTransparentOrIncompleteRowsAndReadErrorsCannotProduceAStamp() {
        assertNull(Pixel63.whole171(page, read = { y,row ->
            row.fill(-1)
            if (y == page.height - 1) row[row.lastIndex] = 0x7fffffff
        }))
        assertNull(Pixel63.whole171(page, read = { y,row -> if (y != page.height - 1) row.fill(-1) }))
        assertNull(Pixel63.whole171(page, read = { _,_ -> error("bitmap unavailable") }))
        val items = mutableListOf(text)
        val view = page.copy(items = items)
        assertNotNull(Pixel63.whole171(view, read = { _,row -> row.fill(-1) }))
        assertNull(Pixel63.whole171(view, read = { y,row ->
            row.fill(-1)
            if (y == page.height - 1) items[0] = text.copy(state = "masked")
        }))
    }
}
