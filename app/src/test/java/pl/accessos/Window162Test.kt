package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Window162Test {
    private val display = Box60(0,0,1080,2400)
    private val bounds = Box60(90,180,990,2150)
    private val label = Item60("n01","Podgląd","TextView","",Box60(90,180,400,260),emptyList())
    private val control = Item60("n02","Podgląd","Switch","checked=false",Box60(820,189,990,258),
        listOf("toggle"),linkedLabel138=label.box)
    private val source = View60("test.public",7,12,1080,2400,listOf(label,control))
    private val projected = source.copy(items=emptyList(),localOcrVeto=true,
        omitted161=listOf(Box60(90,180,160,230),Box60(900,2000,990,2150)))

    @Test fun fullDisplayStaysUnchangedAndInsetCoordinatesMoveTogether() {
        assertEquals(source,Window162.local(source,display))
        assertEquals(projected,Window162.local(projected,display))
        val localLabel = label.copy(box=Box60(0,0,310,80))
        val localControl = control.copy(box=Box60(730,9,900,78),linkedLabel138=localLabel.box)
        assertEquals(source.copy(width=900,height=1970,items=listOf(localLabel,localControl),window162=bounds),
            Window162.local(source,bounds))
    }

    @Test fun alreadyPaddedMasksKeepTheirExactLocalEdges() {
        val local = requireNotNull(Window162.local(projected,bounds))
        val zones = listOf(Box60(0,0,70,50),Box60(810,1820,900,1970))
        assertEquals(projected.copy(width=900,height=1970,omitted161=zones,window162=bounds),local)
        val mask = requireNotNull(Mask62.plan(local))
        assertFalse(mask.clear(Box60(69,49,71,51)))
        assertTrue(mask.clear(Box60(70,50,810,1820)))
        val row = IntArray(local.width) { -1 }
        assertTrue(mask.redact(local.height-1,row))
        assertEquals(-1,row[809])
        assertTrue((810 until local.width).all { row[it]==0xff000000.toInt() })
    }

    @Test fun aMovedWindowInvalidatesAnOtherwiseIdenticalFrame() {
        val before = requireNotNull(Window162.local(projected,bounds))
        val moved = projected.copy(omitted161=projected.omitted161.map {
            Box60(it.left+20,it.top+50,it.right+20,it.bottom+50)
        })
        val after = requireNotNull(Window162.local(moved,Box60(110,230,1010,2200)))
        assertEquals(before.copy(window162=Box60(110,230,1010,2200)),after)
        assertFalse(Guard60.sameObservationWindow(before,after))
        val jpeg = byteArrayOf(1,2,3)
        val frame = Photo60(before,jpeg,Ground60.stamp(jpeg),100,"a".repeat(44),before.omitted161)
        assertTrue(Pixel63.matches149(frame,frame.copy(capturedAt=200)) { 201 })
        assertFalse(Pixel63.matches149(frame,frame.copy(view=after,capturedAt=200)) { 201 })
    }

    @Test fun noClippingDialogOrSecondTranslation() {
        assertNull(Window162.local(source.copy(dialog=true),bounds))
        assertNull(Window162.local(source.copy(dialog=true),display))
        for (invalid in listOf(bounds.copy(left=-1),bounds.copy(bottom=2401),bounds.copy(right=90)))
            assertNull(Window162.local(source.copy(items=emptyList()),invalid))
        val outside = label.box.copy(left=89)
        assertNull(Window162.local(source.copy(items=listOf(label.copy(box=outside))),bounds))
        assertNull(Window162.local(source.copy(items=listOf(label,control.copy(linkedLabel138=outside))),bounds))
        assertNull(Window162.local(projected.copy(omitted161=projected.omitted161+outside),bounds))
        val local = requireNotNull(Window162.local(source,bounds))
        assertNull(Window162.local(local,Box60(0,0,local.width,local.height)))
    }

    @Test fun readRegionsCoverBothEdgesWithoutApplyingTheWindowOffsetTwice() {
        val local = requireNotNull(Window162.local(source,Box60(90,180,997,2151)))
        val corner = requireNotNull(Window162.box(local,Box60(996,2150,997,2151)))
        assertEquals(Box60(906,1970,907,1971),corner)
        assertEquals(Box60(998,999,1000,1000),Window162.toUnit(local,corner))
        val region = Box60(1,1,999,999)
        assertEquals(Box60(0,1,907,1970),Window162.fromUnit(local,region))
        assertEquals(Window162.fromUnit(local.copy(window162=null),region),Window162.fromUnit(local,region))
        for (box in listOf(corner,Box60(0,0,1,1),local.items.first().box,Box60(0,0,907,1971))) {
            val unit = requireNotNull(Window162.toUnit(local,box))
            val restored = requireNotNull(Window162.fromUnit(local,unit))
            assertTrue(HandsPolicy60.clear(box,restored,emptyList()))
            assertTrue(HandsPolicy60.clear(unit,requireNotNull(Window162.toUnit(local,restored)),emptyList()))
        }
    }

    @Test fun jpegUsesEachRoundedAxisAndIncludesPartialBoundaryPixels() {
        val local = requireNotNull(Window162.local(source,Box60(90,180,992,2228)))
        val full = Box60(0,0,902,2048)
        assertEquals(677 to 1536,Window162.jpegSize(local,1536))
        assertEquals(1536 to 677,Window162.jpegSize(source.copy(width=2048,height=902),1536))
        assertEquals(902 to 2048,Window162.jpegSize(local,4096))
        assertEquals(Box60(0,0,677,1536),Ground60.crop(local,full,677,1536))
        assertEquals(Box60(676,1535,677,1536),Ground60.crop(local,Box60(901,2047,902,2048),677,1536))
        assertNull(Ground60.crop(local,full,679,1536))
        assertNull(Window162.jpegSize(local,0))
        assertNull(Window162.jpegSize(source.copy(width=1,height=16384),768))
    }

    @Test fun rejectUnprovenGeometryBeforeAnyRescaling() {
        val local = requireNotNull(Window162.local(source,bounds))
        val bad = local.copy(window162=bounds.copy(right=991))
        val unit = Box60(0,0,1000,1000)
        assertNull(Window162.fromUnit(bad,unit))
        assertNull(Window162.toUnit(bad,local.items.first().box))
        assertNull(Window162.jpegSize(bad,1536))
        assertNull(Ground60.crop(bad,local.items.first().box,450,985))
        assertNull(Window162.fromUnit(local,unit.copy(left=-1)))
        assertNull(Window162.fromUnit(local,unit.copy(bottom=1001)))
        assertNull(Window162.fromUnit(local,unit.copy(right=0)))
        assertNull(Window162.toUnit(local,Box60(0,0,901,1970)))
        assertFalse(Window162.valid(source.copy(width=1,window162=Box60(Int.MAX_VALUE,0,Int.MIN_VALUE,2400))))
    }
}
