package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class OmittedMask161Test {
    private val hidden = Box60(0,30,73,65)
    private val view = View60("test.public",1,3,240,360,emptyList(),
        localOcrVeto=true,omitted161=listOf(hidden))
    private val pixels = Array(view.height) { IntArray(view.width) { -1 } }
    private fun capture(source: View60 = view) = Pixel63.prepare(source,
        read={ y,row -> pixels[y].copyInto(row) }, write={ y,row -> row.copyInto(pixels[y]) }, hybrid149=true)

    @Test fun exactPaddedRectanglesAndIndependentPixelMasksAreBothRedacted() {
        repeat(5) { i -> for (y in 100..111) pixels[y].fill(0xff001122.toInt(),35+i*24,43+i*24) }
        val raw = Ground60.rawStamp(view.width,view.height) { y,row -> pixels[y].copyInto(row) }
        val result = requireNotNull(capture())
        assertEquals(raw,result.raw)
        assertEquals(hidden,result.zones.first())
        assertTrue(result.zones.size > 1)
        val black = 0xff000000.toInt()
        for (y in 30 until 65) {
            assertTrue((0 until 73).all { x -> pixels[y][x] == black })
            assertEquals(-1,pixels[y][73])
        }
        assertEquals(-1,pixels[29][0])
        assertEquals(-1,pixels[65][0])
        assertEquals(black,pixels[104][50])
        assertFalse(Mask62.clear(view,Box60(72,64,74,66)))
        assertTrue(Mask62.clear(view,Box60(73,64,74,66)))
    }

    @Test fun unapprovedOrMalformedProjectionsNeverReadPixels() {
        fun refused(v: View60, hybrid: Boolean) {
            assertNull(Pixel63.prepare(v,{ _,_ -> fail("read") },{ _,_ -> fail("write") },hybrid))
        }
        refused(view,false)
        refused(view.copy(localOcrVeto=false),true)
        refused(view.copy(items=listOf(Item60("n01","Opis","TextView","",hidden,emptyList()))),true)
        for (b in listOf(hidden.copy(left=-1),hidden.copy(top=-1),hidden.copy(right=241),
            hidden.copy(bottom=361),hidden.copy(bottom=30),hidden.copy(right=0)))
            refused(view.copy(omitted161=listOf(b)),true)
        val boxes = List(9) { i -> Box60(0,i*20,30,i*20+10) }
        refused(view.copy(omitted161=boxes),true)
        assertEquals(boxes.take(8),requireNotNull(capture(view.copy(omitted161=boxes.take(8)))).zones)
    }

    @Test fun aMatchingJpegRequiresTheSameProjectionAndItsRecordedMask() {
        val prepared = requireNotNull(capture())
        val jpeg = byteArrayOf(1,2,3)
        val first = Photo60(view,jpeg,Ground60.stamp(jpeg),100,prepared.raw,prepared.zones)
        val next = first.copy(capturedAt=200)
        assertTrue(Pixel63.matches149(first,next) { 201 })
        assertFalse(Pixel63.clear(first,hidden))
        assertFalse(Pixel63.valid(first.copy(blocked63=emptyList())))
        val changed = view.copy(omitted161=listOf(hidden.copy(right=74)))
        assertFalse(Mask62.sameZones(view,changed))
        assertFalse(Mask62.sameZones(view,view.copy(width=241)))
        assertFalse(Pixel63.valid(first.copy(view=changed)))
        assertFalse(Pixel63.matches149(first,next.copy(view=changed,blocked63=changed.omitted161)) { 201 })
    }
}
