package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RawEffectTargetTest {
    private val caption = Box60(55,47,93,76)
    private val page = View60("org.example.canvas",3,5,400,192,
        listOf(Item60("n01","Mapa","TextView","",caption,emptyList())))
    private val move = Move60("tap",value="Mapa",box=Box60(40,40,140,110))
    private val grant = Grant61(page.pkg,"signed",7,"Plansza",Access61.VISUAL)
    private fun photo(at: Long, code: Int = 1): Photo60 {
        val jpeg = byteArrayOf(code.toByte())
        val stamp = Ground60.stamp(jpeg)
        return Photo60(page,jpeg,stamp,at,stamp)
    }
    private val before = photo(100)

    private fun sample(at: Long, changedX: Int = -1): PostGestureCapture.Target {
        val target = requireNotNull(PostGestureCapture.target(before,move))
        var rows = 0
        assertTrue(target.sample(page,emptyList(),at) { x,y,row ->
            assertEquals(caption.left,x)
            assertEquals(caption.top + rows++,y)
            assertEquals(caption.right - caption.left,row.size)
            row.fill(-1)
            if (y == caption.bottom - 1 && changedX in x until x+row.size) row[changedX-x] = 0
        })
        assertEquals(caption.bottom - caption.top,rows)
        return target
    }

    @Test fun changingTheNeighbourInTheSameJpegBlockCannotEstablishAnEffect() {
        val previous = sample(110)
        val after = photo(120,2)
        assertFalse(previous.changed(before,after,sample(120,caption.right)))
        assertTrue(previous.changed(before,after,sample(120,caption.right-1)))
        assertFalse(previous.changed(before,after,sample(119,caption.left)))
        assertFalse(previous.changed(before,photo(110,2),sample(110,caption.left)))
    }

    @Test fun onlyAValidatedRefreshOfTheOriginalFrameCanArmTheExactMove() {
        val registry = PostGestureCapture()
        val latest = photo(110)
        val previous = sample(110)
        assertFalse(registry.bind(before,grant,latest,previous))
        registry.approved(before,Access96.DEV,grant) { true }
        assertFalse(registry.bind(before.copy(),grant,latest,previous))
        assertFalse(registry.bind(before,grant.copy(version=8),latest,previous))
        assertFalse(registry.bind(before,grant,photo(109),previous))
        assertFalse(registry.bind(before,grant,photo(110,2),previous))
        assertTrue(registry.bind(before,grant,latest,previous))
        val session = requireNotNull(registry.take(before))
        assertNull(session.baseline(move.copy(value="Inny")))
        assertSame(previous,session.baseline(move))
        assertNull(registry.take(before))
    }

    @Test fun blockedPixelsAreNeverReadAndMissingMeasurementIsNotAChange() {
        val target = requireNotNull(PostGestureCapture.target(before,move))
        assertFalse(target.sample(page,listOf(caption),110) { _,_,_ -> fail() })
        assertFalse(target.changed(before,photo(120,2),sample(120,caption.left)))
        assertFalse(sample(110).changed(before,photo(120,2),target))
    }
}
