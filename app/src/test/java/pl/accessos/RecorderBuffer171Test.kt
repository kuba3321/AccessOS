package pl.accessos

import org.junit.Assert.assertEquals
import org.junit.Test

class RecorderBuffer171Test {
    @Test fun onlyAnOcrWaitNeedsRoomForFiveSecondsAndSchedulingJitter() {
        val bytesPerFrame = (INPUT_RATE / 25) * 2
        assertEquals(150 * bytesPerFrame, recorderBytes171(4096, waitForOcr171 = true))
        assertEquals(INPUT_RATE, recorderBytes171(4096, waitForOcr171 = false))
        for (wait in listOf(false, true)) assertEquals(256000, recorderBytes171(256000, wait))
    }
}
