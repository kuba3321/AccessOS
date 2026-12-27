package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Pixel63Test {
    private val page = View60("test.canvas", 2, 7, 240, 360, emptyList())
    private val target = Box60(55, 60, 170, 105)
    private val overlap = Box60(169, 104, 180, 119)
    private val move = Move60("tap", value = "Mapa", box = target)
    private val screen = Box60(0, 0, page.width, page.height)

    private fun frame(at: Long, zones: List<Box60> = emptyList(), view: View60 = page): Photo60 {
        val jpeg = byteArrayOf(7, 9)
        return Photo60(view, jpeg, Ground60.stamp(jpeg), at, Ground60.stamp(byteArrayOf(8)), zones)
    }

    @Test fun identicalJpegDoesNotProveAPrivateReadOrGesture() {
        val masked = frame(100, listOf(overlap))
        val fresh = frame(400, listOf(overlap))
        assertNull(Ground60.sameCrop(masked, fresh, target))
        assertNull(Visual61.plan(masked, fresh, page, move, screen, emptyList(), screen, 530, true))
        assertEquals(VisualEffect61.INVALID, Visual61.effect(masked, fresh, move))
        assertNull(Visual61.validThrough(frame(100), fresh))
        assertNull(Visual61.validThrough(masked, frame(400)))
    }

    @Test fun aClearCaptionDoesNotGrantAccessToAPartiallyHiddenButton() {
        val button = Item60("n01", "Mapa", "Button", "", target, listOf("click"))
        val view = page.copy(items = listOf(button))
        val label = Box60(70, 65, 150, 88)
        val masked = frame(100, listOf(overlap), view)
        assertFalse(Ground60.sameTarget(masked, masked.copy(capturedAt = 500), label))
    }

    @Test fun aRepeatedSliderRegionDoesNotConfirmMovement() {
        val drag = Move60("drag_slider", value = "40", box = target)
        assertEquals(VisualEffect61.UNCHANGED, Visual61.effect(frame(100), frame(400), drag))
        assertEquals(VisualEffect61.INVALID, Visual61.effect(frame(100), frame(400, listOf(overlap)), drag))
    }

    private val ink = 0xffc72b56.toInt()
    private val black = 0xff000000.toInt()
    private val rows = Array(page.height) { IntArray(page.width) { -1 } }
    private fun fill(x: Int, y: Int, w: Int, h: Int) {
        repeat(h) { rows[it + y].fill(ink, x, x + w) }
    }

    private val refused = mutableListOf<String>()
    private fun prepare(view: View60 = page): Pixel63.Prepared? = Pixel63.prepare(view,
        read = { y, row -> rows[y].copyInto(row) },
        write = { y, row -> row.copyInto(rows[y]) }, qaFailure = { refused.add(it.name) })

    @Test fun drawnCodeWithNoNodesIsCoveredBeforeEncodingWhileSeparateSliderSurvives() {
        for (x in listOf(50, 70, 90, 110, 130, 150)) fill(x, 75, 8, 12)
        fill(30, 240, 180, 4)
        fill(67, 232, 20, 20)
        val original = Ground60.rawStamp(page.width, page.height) { y, row -> rows[y].copyInto(row) }
        val prepared = requireNotNull(prepare())
        assertEquals(original, prepared.raw)
        for (y in 74..87) for (x in 49..158) assertEquals(black, rows[y][x])
        assertEquals(ink, rows[240][75])
        val image = frame(100, prepared.zones)
        assertFalse(Pixel63.clear(image, target))
        assertTrue(Pixel63.clear(image, Box60(30, 230, 210, 260)))
    }

    @Test fun aPatternUnlockGridWithoutAnAndroidDescriptionBlocksTheFrame() {
        repeat(3) { r -> repeat(3) { c -> fill(26 + c * 83, 86 + r * 83, 20, 20) } }
        assertNull(prepare())
        if (BuildConfig.BUILD_TYPE == "mobileQa") assertEquals(listOf("PIXEL_GRID"), refused)
        else assertTrue(refused.isEmpty())
    }

    @Test fun unevenlySpacedColumnsStillVetoTheWholeWindowBeforeLocalOcr() {
        // Uneven horizontal pitch rules out a horizontal triple. Repeated
        // glyph-like elements in three vertical runs could still be keys.
        for (x in listOf(18,60,178)) for (y in listOf(54,126,198)) fill(x,y,16,10)
        assertNull(prepare())
        val scan = Pixel63Scan.localLine(page.width,page.height)
        try {
            rows.forEachIndexed(scan::observe)
            assertNull(scan.zones())
        } finally { scan.erase() }
        val local = mutableListOf<String>()
        val frame = LocalFrame106.inspect(page,100,{ local.add(it.name) }) { y,row -> rows[y].copyInto(row) }
        try { assertNull(frame) } finally { frame?.erase() }
        if (BuildConfig.BUILD_TYPE == "mobileQa") {
            assertEquals(listOf("PIXEL_GRID_VERTICAL"),refused)
            assertEquals(refused,local)
        } else assertTrue(refused.isEmpty() && local.isEmpty())
    }

    @Test fun twoGroupsOfThreeMarksAreCoveredAcrossTheGap() {
        for (x in listOf(18, 40, 62, 103, 125, 147)) fill(x, 58, 12, 16)
        val prepared = requireNotNull(prepare())
        assertTrue((18..158).all { rows[65][it] == black })
        assertFalse(Pixel63.clear(frame(1, prepared.zones), Box60(88, 59, 97, 64)))
    }

    @Test fun rotatedCodeIsMaskedWithoutCoveringThePublicIconBesideIt() {
        for (y in listOf(18, 40, 62, 103, 125, 147)) fill(58, y, 16, 12)
        fill(88, 82, 24, 8)
        fill(96, 74, 8, 24)
        val prepared = requireNotNull(prepare())
        val photo = frame(1, prepared.zones)
        assertTrue((18..158).all { rows[it][65] == black })
        assertFalse(Pixel63.clear(photo, Box60(60, 88, 71, 97)))
        assertEquals(ink, rows[86][99])
        assertTrue(Pixel63.clear(photo, Box60(88, 74, 112, 98)))
    }

    @Test fun verticalLowContrastTextureBlocksBothScansBeforeWritingAnyRow() {
        repeat(4) { fill(30 + it * 18, 30, 8, 12) }
        for (y in 110..147) rows[y].fill(-1 - (y % 16) * 0x010101, 80, 120)
        val local = Pixel63Scan.localLine(page.width, page.height)
        try {
            rows.forEachIndexed(local::observe)
            assertNull(local.zones())
        } finally { local.erase() }
        assertNull(Pixel63.prepare(page, read = { y, row -> rows[y].copyInto(row) },
            write = { _, _ -> fail("A veto must precede redaction") }))
    }

    @Test fun flatBreakSeparatesShortGradientsBesideJoinedRotatedMarks() {
        fill(58, 18, 3, 104)
        repeat(6) { fill(58, 18 + it * 20, 16, 4) }
        for (start in listOf(30, 60)) repeat(21) {
            rows[start + it].fill(-1 - it * 0x010101, 88, 112)
        }
        val prepared = requireNotNull(prepare())
        assertTrue((18..121).all { rows[it][60] == black })
        assertEquals(-1 - 20 * 0x010101, rows[80][99])
        assertTrue(Pixel63.clear(frame(1, prepared.zones), Box60(88, 30, 112, 81)))
    }

    @Test fun evenASparseMatrixWithThreeNestedCornerMarkersBlocksTheFrame() {
        for ((x, y) in listOf(30 to 40, 142 to 40, 30 to 152)) {
            fill(x, y, 56, 56)
            for (dy in 8..47) rows[y + dy].fill(-1, x + 8, x + 48)
            fill(x + 16, y + 16, 24, 24)
        }
        assertNull(prepare())
        if (BuildConfig.BUILD_TYPE == "mobileQa") assertEquals(listOf("PIXEL_CORNERS"), refused)
    }

    @Test fun denseMatrixAndParallelBarcodeAreRefusedBeforeEncoding() {
        for (r in 0..20) for (c in 0..20) if ((r + c) % 2 == 0) fill(63 + 5*c, 70 + 5*r, 5, 5)
        assertNull(prepare())
        rows.forEach { it.fill(-1) }
        repeat(26) { i -> fill(41 + 6*i, 150, 1 + i % 4, 56) }
        assertNull(prepare())
        if (BuildConfig.BUILD_TYPE == "mobileQa")
            assertEquals(listOf("PIXEL_DENSE", "PIXEL_BARS"), refused)
    }

    @Test fun pixelMaskAlsoRemovesOverlappingLabelsAndStillHonoursTreeMask() {
        val marked = Item60("n01", "Mapa", "Button", "", target, listOf("click"))
        val safe = marked.copy(id = "n02", text = "Pogoda", box = Box60(24, 152, 100, 185))
        val field = marked.copy(id = "n03", text = "Notatka", box = Box60(40, 260, 100, 283), editable = true)
        val view = page.copy(items = listOf(marked, safe, field))
        repeat(4) { fill(80 + 20*it, 73, 8, 8) }
        val prepared = requireNotNull(prepare(view))
        assertEquals(black, rows[265][65])
        val photo = frame(100, prepared.zones, view)
        assertEquals(listOf(safe), Pixel63.exposed(photo))
        assertFalse(Pixel63.clear(photo, field.box))
        val broken = photo.copy(blocked63 = listOf(Box60(-1, 0, 100, 40)))
        assertFalse(Pixel63.clear(broken, safe.box))
        assertTrue(Pixel63.exposed(broken).isEmpty())
    }

    @Test fun aDistantCopyOfTheHiddenDescriptionIsAlsoWithheld() {
        val hidden = Item60("n01", "Mapa · Xyz", "Button", "", target, listOf("click"))
        val copy = hidden.copy(id = "n02", text = "Kopia Ｘ y\u200Bz", box = Box60(3, 300, 225, 355))
        val photo = frame(100, listOf(overlap), page.copy(items = listOf(hidden, copy)))
        assertTrue(Pixel63.exposed(photo).isEmpty())
        repeat(4) { fill(80 + 20*it, 73, 8, 8) }
        val prepared = requireNotNull(prepare(photo.view))
        assertEquals(black, rows[350][40])
        assertFalse(Pixel63.clear(photo.copy(blocked63 = prepared.zones), copy.box))
    }
}
