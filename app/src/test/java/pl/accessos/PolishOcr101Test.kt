package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PolishOcr101Test {
    @Test fun scanUsesBoundedAspectPreservingRaster() {
        val (w,h) = checkNotNull(PolishOcr101.raster(595,842))
        assertTrue(w >= 1000 && h >= 1400)
        assertTrue(w*h <= 2_500_000 && maxOf(w,h) <= 2200)
        assertEquals(595.0/842,w.toDouble()/h,0.002)
        assertEquals(h to w,PolishOcr101.raster(842,595))
        assertNull(PolishOcr101.raster(-50,0))
        assertNull(PolishOcr101.raster(Int.MAX_VALUE,32))
    }
    @Test fun uncertainEmptyOversizedAndHiddenOutputRemainsUnavailable() {
        assertEquals("Łódź 2026",PolishOcr101.accept("Łódź 2026",92))
        for (text in listOf(" ", "a\u202eb", "b".repeat(12_001))) assertNull(PolishOcr101.accept(text,90))
        for (value in listOf(-1,0,45,69,101)) assertNull(PolishOcr101.accept("tajne",value))
    }
    @Test fun untrustedModelCannotReachTheRecognizer() {
        assertFalse(PolishOcr101.validModel(ByteArray(4765518)))
        assertFalse(PolishOcr101.validModel(ByteArray(0)))
    }
}
