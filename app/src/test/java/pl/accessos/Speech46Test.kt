package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Speech46Test {
    private val signals = mutableListOf<String>()
    private val dialog = MilaDialog({ signals += it }, { signals += "speech" })
    private var result: String? = null

    private fun feed(count: Int, level: Double, words: String? = null, clip: String? = null,
        end: Boolean = false, finish: String = "") {
        repeat(count) {
            if (result == null) result = dialog.frame(level, clip, true, words, end) { finish }
        }
    }

    @Test fun anEarlySegmentBoundaryCannotManufactureHalfASecondOfSilence() {
        feed(8, 900.0)
        feed(1, 0.0, "ile kosztuje", end = true)
        feed(12, 0.0)
        assertNull(result)
        feed(8, 900.0)
        feed(20, 0.0, finish = "ten drugi")
        assertEquals("ile kosztuje ten drugi", result)
    }

    @Test fun correctionAfterOneSecondAndAnEightHundredMillisecondPauseSurvives() {
        // First 45 frames of fixture p5-pause, including the 40 ms lead-in.
        val levels = listOf(30, 8444, 16497, 16082, 16093, 10878, 13114, 10284, 6039,
            5209, 5150, 5912, 7138, 5063, 3729, 3199, 1462, 2675, 632, 1379, 3694, 6916,
            4553, 3009, 1047, 11, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1)
        levels.forEachIndexed { index, level ->
            feed(1, level.toDouble(), if (index >= 28) "ile mam miejsca" else null,
                finish = "ile mam miejsca")
        }
        assertNull(result)
        feed(24, 1200.0)
        feed(28, 0.0, finish = "ile mam miejsca nie przepraszam sprawdź baterię")
        assertEquals("ile mam miejsca nie przepraszam sprawdź baterię", result)
    }

    @Test fun longSpokenStopDoesNotWaitForExtraHesitationTime() {
        feed(35, 1200.0, "mila stop", clip = "Czytam dłuższą wypowiedź")
        assertEquals("speech", signals.first())
        feed(18, 0.0, finish = "mila stop")
        assertEquals("mila stop", result)
    }

    @Test fun longSpeechHasRoomToResumeAfterAnEightHundredMillisecondPause() {
        feed(40, 1300.0, "chciałem się")
        feed(14, 0.0)
        feed(1, 0.0, "chciałem się zapytać", end = true)
        feed(5, 0.0)
        assertNull(result)
        feed(12, 1000.0)
        feed(30, 0.0, finish = "czy będzie padać")
        assertEquals("chciałem się zapytać czy będzie padać", result)
    }

    @Test fun trailingSpeakerEchoAfterThreeHundredMillisecondsDoesNotRestartConversation() {
        feed(1, 0.0, clip = "Spotkanie zostało odwołane")
        feed(8, 0.0)
        feed(9, 1100.0, "spotkanie zostało odwołane")
        feed(24, 0.0, finish = "spotkanie zostało odwołane")
        assertNull(result)
        assertTrue(signals.isEmpty())
        feed(6, 1050.0)
        feed(18, 0.0, finish = "a jutro")
        assertEquals("a jutro", result)
    }

    @Test fun aGrowingStablePrefixCanInterruptBeforeTheCompleteCorrectionIsReady() {
        val clip = "Przedstawię wszystkie dostępne rozwiązania"
        feed(5, 1400.0, clip = clip)
        feed(1, 1400.0, "chwila chodzi", clip)
        assertTrue(signals.isEmpty())
        feed(1, 1400.0, "chwila chodzi mi", clip)
        assertEquals(listOf("speech", "chwila chodzi mi"), signals)
        feed(20, 0.0, finish = "chwila chodzi mi o jutro")
        assertEquals("chwila chodzi mi o jutro", result)
    }
}
