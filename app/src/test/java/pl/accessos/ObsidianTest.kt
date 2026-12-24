package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ObsidianTest {
    @Test fun noBlueGradientAndStableEndAction() {
        assertEquals(0xff0d0d0f.toInt(), Ice.night)
        assertTrue(MILA_GUIDE_SUMMARY.contains("Zakończ rozmowę"))
        assertTrue(MILA_GUIDE_SUMMARY.contains("środ"))
    }

    @Test fun noAnimationWhenMotionIsOff() {
        val shape = ObsidianMotion()
        for (stage in MilaStage.entries) {
            assertFalse(shape.frame(stage, .95f, 16, false))
            val initial = shape.bars.map { listOf(it.x, it.y, it.height, it.opacity) }
            shape.frame(stage, .1f, 32, false)
            assertEquals(initial, shape.bars.map { listOf(it.x, it.y, it.height, it.opacity) })
        }
    }

    @Test fun orbitUsesThreeOfTheSameBarsAndActivityDoesNotRestart() {
        val shape = ObsidianMotion()
        val elements = shape.bars.copyOf()
        repeat(75) { shape.frame(MilaStage.THINK, 1f, 16, true) }
        assertEquals(3, shape.bars.count { it.opacity > .1f })
        val x = shape.bars[3].x
        shape.frame(MilaStage.LISTEN, .7f, 0, true)
        assertEquals(x, shape.bars[3].x, .001f)
        repeat(80) { shape.frame(MilaStage.SPEAK, .8f, 16, true) }
        val high = shape.bars[3].height
        repeat(80) { shape.frame(MilaStage.SPEAK, 0f, 16, true) }
        assertTrue(shape.bars[3].height < high)
        assertFalse(shape.frame(MilaStage.SPEAK, 0f, 16, true))
        assertArrayEquals(elements, shape.bars)
    }

    @Test fun idleBreathesButNeverUsesAnAudioLevel() {
        val silent = ObsidianMotion()
        val loud = ObsidianMotion()
        repeat(30) {
            assertTrue(silent.frame(MilaStage.READY,0f,20,true))
            loud.frame(MilaStage.READY,1f,20,true)
        }
        val alpha = silent.bars[3].opacity
        assertEquals(alpha,loud.bars[3].opacity,0f)
        repeat(35) { silent.frame(MilaStage.READY,0f,20,true) }
        assertTrue(kotlin.math.abs(alpha - silent.bars[3].opacity) > .005f)
    }

    @Test fun noFakeVoiceFromIdleOrInvalidInput() {
        val shape = ObsidianMotion()
        repeat(60) { shape.frame(MilaStage.READY, 1f, 20, true) }
        assertTrue(shape.frame(MilaStage.READY, 1f, 16, true))
        assertTrue(shape.frame(MilaStage.READY, Float.NaN, 16, true))
        assertEquals(MilaStage.PAUSED, milaStage("Wstrzymano"))
        assertEquals(MilaStage.ERROR, milaStage("Nie udało się"))
    }
}
