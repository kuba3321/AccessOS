package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class MilaPresentationTest {
    @Test fun motionDisabledFreezesTraceEvenWhileMicrophoneIsCapturing() {
        assertEquals(0f, traceAmplitude(.81f, 20L, false), 0f)
    }

    @Test fun traceFollowsFreshInputOnly() {
        assertEquals(.5f, traceAmplitude(.25f, 20L, true), .001f)
        assertEquals(0f, traceAmplitude(.25f, 125L, true), 0f)
        assertEquals(0f, traceAmplitude(Float.NaN, 0L, true), 0f)
        assertEquals(1f, traceAmplitude(3f, 0L, true), 0f)
    }

    @Test fun noOnlineBadgeForLocallySelectedTurnOrLocalPlayback() {
        assertEquals("Lokalnie", homeMode(configured = false, localNext = false, active = false))
        assertEquals("Lokalnie", homeMode(configured = true, localNext = true, active = false))
        assertEquals("Lokalnie", homeMode(configured = true, localNext = false, active = true))
        assertEquals("Online", homeMode(configured = true, localNext = false, active = false))
    }

    @Test fun noServerInThisEditionHidesFormWhileStoredCredentialsRemainRemovable() {
        val fresh = ConnectionPresentation(ready = false, stored = false, checking = false)
        assertFalse(fresh.form || fresh.enabled || fresh.stop || fresh.disconnect)
        val old = ConnectionPresentation(ready = false, stored = true, checking = false)
        assertFalse(old.form || old.enabled || old.stop)
        assertTrue(old.disconnect)
    }

    @Test fun checkingOffersStopAndNeverDeletionUnderTheSameGesture() {
        val busy = ConnectionPresentation(ready = true, stored = true, checking = true)
        assertTrue(busy.stop)
        assertFalse(busy.enabled || busy.disconnect)
        val idle = ConnectionPresentation(ready = true, stored = true, checking = false)
        assertFalse(idle.stop)
        assertTrue(idle.form && idle.enabled && idle.disconnect)
    }

    @Test fun captionsAndButtonsStayLegible() {
        fun luminance(color: Int): Double {
            fun channel(shift: Int): Double {
                val n = ((color shr shift) and 255) / 255.0
                return if (n <= .04045) n / 12.92 else Math.pow((n + .055) / 1.055, 2.4)
            }
            return .2126 * channel(16) + .7152 * channel(8) + .0722 * channel(0)
        }
        for (text in listOf(Ice.white, Ice.quiet, Ice.frost, Ice.iris, Ice.warm)) {
            for (background in listOf(Ice.night, Ice.horizon, Ice.surface, Ice.ink)) {
                val ratio = (luminance(text) + .05) / (luminance(background) + .05)
                assertTrue("Contrast $ratio", ratio >= 4.5)
            }
        }
    }
}
