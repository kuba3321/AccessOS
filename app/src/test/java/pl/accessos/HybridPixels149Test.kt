package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class HybridPixels149Test {
    private val page = View60("org.example.canvas",2,4,240,360,emptyList())
    private val rows = Array(page.height) { IntArray(page.width) { -1 } }
    private val black = 0xff000000.toInt()
    private fun scan(hybrid:Boolean, view:View60=page) = Pixel63.prepare(view,
        read={ y,row -> rows[y].copyInto(row) }, write={ y,row -> row.copyInto(rows[y]) }, hybrid149=hybrid)

    @Test fun publicDetailDoesNotStopScanningBeforeLaterMasksOrHazards() {
        val view=page.copy(width=480,height=840)
        val pixels=Array(view.height) { IntArray(view.width) { -1 } }
        fun prepare(hybrid:Boolean)=Pixel63.prepare(view,
            read={ y,row -> pixels[y].copyInto(row) },write={ y,row -> row.copyInto(pixels[y]) },hybrid149=hybrid)
        // 1,248 independent contours, with alternating gaps rather than a keypad pitch.
        fun at(i:Int)=10+i/2*15+i%2*4
        repeat(24) { y -> repeat(52) { x -> pixels[at(y)][at(x)]=black } }
        assertNull(prepare(false))
        assertTrue(requireNotNull(prepare(true)).zones.isEmpty())
        repeat(5) { i -> for(y in 420..432)pixels[y].fill(black+123,35+i*24,43+i*24) }
        assertTrue(requireNotNull(prepare(true)).zones.isNotEmpty())
        assertEquals(black,pixels[422][50])
        repeat(12) { i -> for(y in 650..712)pixels[y].fill(black,35+i*8,38+i*8) }
        assertNull(prepare(true))
        for(y in 400 until view.height)pixels[y].fill(-1)
        for((x,y) in listOf(50 to 430,220 to 430,50 to 600)) {
            for(dy in 0..55)pixels[y+dy].fill(black,x,x+56)
            for(dy in 8..47)pixels[y+dy].fill(-1,x+8,x+48)
            for(dy in 16..39)pixels[y+dy].fill(black,x+16,x+40)
        }
        assertNull(prepare(true))
    }

    @Test fun textureAndDenseGraphicsAreOptInAndDoNotChangeLocalOcr() {
        for (y in 90..200) for (x in 40..150) rows[y][x] = -1 - ((x+y)%16)*0x010101
        assertNull(scan(false))
        assertTrue(requireNotNull(scan(true)).zones.isEmpty())
        val local = Pixel63Scan.localLine(page.width,page.height)
        try {
            rows.forEachIndexed(local::observe)
            assertNull(local.zones())
        } finally { local.erase() }
        rows.forEach { it.fill(-1) }
        // A single, dense contour with no long gradient or repeated row of labels.
        for (y in 90..189) for (x in 40..199) rows[y][x] = if ((x/4+y/4)%2==0) -1 else black
        assertNull(scan(false))
        assertTrue(requireNotNull(scan(true)).zones.isEmpty())
        assertNull(scan(false))
    }

    @Test fun denseSquareMatrixIsCoveredAndSeparateBarsStillVeto() {
        for (y in 90..189) for (x in 40..139) rows[y][x] = if ((x/4+y/4)%2==0) -1 else black
        val masked = requireNotNull(scan(true))
        assertTrue(masked.zones.isNotEmpty())
        assertTrue((90..189).all { y -> (40..139).all { x -> rows[y][x] == black } })
        assertEquals(-1,rows[310][20])
        rows.forEach { it.fill(-1) }
        repeat(15) { i -> for (y in 70..130) rows[y].fill(black,35+i*8,38+i*8) }
        assertNull(scan(true))
    }

    @Test fun textureCannotHideTheNeedForBothTreeAndPixelRedaction() {
        val editor = Item60("n01","Notatka","EditText","",Box60(40,260,100,283),emptyList(),editable=true)
        for (x in 20..200) rows[200][x] = -1 - (x%16)*0x010101
        repeat(5) { i -> for (y in 70..81) rows[y].fill(black+123,35+i*24,43+i*24) }
        val raw = Ground60.rawStamp(page.width,page.height) { y,row -> rows[y].copyInto(row) }
        val result = requireNotNull(scan(true,page.copy(items=listOf(editor))))
        assertEquals(raw,result.raw)
        assertTrue(result.zones.isNotEmpty())
        assertEquals(black,rows[75][50])
        assertEquals(black,rows[270][60])
        assertNotEquals(black,rows[200][60])
    }

    @Test fun transparencyLoginDialogsAndKeypadGeometryStillStopTheCapture() {
        val login = Item60("n01","Hasło","TextView","",Box60(10,10,140,50),emptyList())
        assertNull(scan(true,page.copy(items=listOf(login))))
        assertNull(scan(true,page.copy(dialog=true)))
        rows[10][10] = 0x7fffffff
        assertNull(scan(true))
        rows[10][10] = -1
        repeat(3) { r -> repeat(3) { c ->
            for (y in 86..105) rows[y+r*83].fill(black,26+c*83,46+c*83)
        } }
        assertNull(scan(true))
    }

    @Test fun anIdenticalJpegCannotAuthorizeChangedOriginalPixelsOrExpiredEvidence() {
        val jpeg = byteArrayOf(1,2,3)
        val before = Photo60(page,jpeg,Ground60.stamp(jpeg),100,Ground60.stamp(byteArrayOf(4)))
        val fresh = before.copy(jpeg=jpeg.copyOf(),capturedAt=600)
        assertTrue(Pixel63.matches149(before,fresh) { 700L })
        assertFalse(Pixel63.matches149(before,fresh) { 3101L })
        for (invalid in listOf(fresh.copy(rawStamp=Ground60.stamp(byteArrayOf(5))),
            fresh.copy(view=page.copy(revision=5)),fresh.copy(capturedAt=100),
            fresh.copy(blocked63=listOf(Box60(5,5,15,15))),fresh.copy(jpeg=byteArrayOf(1,2,4))))
            assertFalse(Pixel63.matches149(before,invalid) { 700L })
    }
}
