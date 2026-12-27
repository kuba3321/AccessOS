package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PixelGap173Test {
    private val label = Item60("n01", "Atlas", "TextView", "", Box60(140,200,300,260), emptyList())
    private val view = View60("org.example.guide", 7, 12, 1000, 1000, listOf(label))
    private val gap = Box60(50,60,130,140)
    private fun confirmed(): View60 {
        val pass = Partial161.Pass(view, gap, 2, 0, 4)
        return requireNotNull(Partial161.confirm173(pass, pass.copy(view = view.copy())))
    }

    @Test fun wholePixelsKeepTheirLocalExclusionAndNeverRestoreLabels() {
        val verified = confirmed()
        val blocked = verified.omitted161.single()
        fun source(y: Int, row: IntArray) {
            row.fill(-1)
            if (y == gap.top) row[gap.left] = 0xff115577.toInt()
        }
        val expected = Ground60.rawStamp(view.width, view.height, read = ::source)
        val frame = requireNotNull(Pixel63.whole171(verified, ::source))
        assertEquals(expected, frame.raw)
        assertEquals(listOf(blocked), frame.zones)
        val jpeg = byteArrayOf(1,2,3)
        val photo = Photo60(verified, jpeg, Ground60.stamp(jpeg), 10, frame.raw, frame.zones)
        assertTrue(Pixel63.valid(photo))
        assertTrue(Pixel63.exposed(photo).isEmpty())
        assertFalse(Pixel63.clear(photo, gap))
        assertTrue(Pixel63.clear(photo, label.box))
        assertFalse(Pixel63.valid(photo.copy(blocked63 = emptyList())))
        assertFalse(Pixel63.valid(photo.copy(blocked63 = frame.zones + label.box)))
        assertFalse(Mask62.sameZones(verified, verified.copy(proof173 = null)))
    }

    @Test fun theProofCannotBeMovedRemovedOrCombinedWithPreviousNodes() {
        val v = confirmed()
        for (invalid in listOf(v.copy(proof173 = null), v.copy(items = listOf(label)),
            v.copy(localOcrVeto = false), v.copy(revision = v.revision + 1), v.copy(window = v.window + 1),
            v.copy(pkg = "org.example.other"), v.copy(dialog = true), v.copy(omitted161 = emptyList()),
            v.copy(omitted161 = listOf(label.box)), v.copy(omitted161 = v.omitted161 + label.box),
            v.copy(window162 = Box60(1,1,1001,1001)))) {
            assertFalse(Mask62.whole171(invalid))
            assertNull(Pixel63.whole171(invalid, read = { _,_ -> fail("invalid proof") }))
        }
    }

    @Test fun theScannerStillSeesTheGapAndRejectsLateGeometryChanges() {
        val v = confirmed()
        assertNull(Pixel63.whole171(v, read = { y,row ->
            row.fill(-1)
            if (y in gap.top until gap.bottom)
                repeat(9) { row.fill(0xff000000.toInt(), gap.left + it*8, gap.left + it*8 + 3) }
        }))
        val zones = v.omitted161.toMutableList()
        val mutable = v.copy(omitted161 = zones)
        assertTrue(Mask62.whole171(mutable))
        assertNull(Pixel63.whole171(mutable, read = { y,row ->
            row.fill(-1)
            if (y == v.height - 1) zones.clear()
        }))
    }
}
