package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class MilaDialogTest {
    private val events = mutableListOf<String>()
    private val dialog = MilaDialog(
        onPartial = { events += "partial $it" },
        onSpeech = { events += "speech" }
    )
    private var playing: String? = null
    private var isolated = true
    private var final: String? = null

    // Each call is 40 ms. Only Vosk's output and the source of PCM are substituted.
    private fun feed(n: Int = 1, level: Int = 1400, words: String? = null,
        endpoint: Boolean = false, finish: String = "") {
        repeat(n) {
            if (final != null) return
            final = dialog.frame(level.toDouble(), playing, isolated, words, endpoint) { finish }
        }
    }

    @Test fun correctionsReplacePartialAndCarryAcrossEarlyRecognizerBoundary() {
        feed(5)
        feed(2, words = "podaj godzinę")
        feed(words = "podaj datę")
        feed(12, 0)
        feed(level = 0, words = "podaj datę", endpoint = true)
        assertNull(final)
        feed(7)
        feed(words = "nie jednak baterię")
        feed(20, 0, finish = "nie jednak godzinę")
        assertEquals(listOf("speech", "partial podaj godzinę", "partial podaj datę",
            "partial podaj datę nie jednak baterię"), events)
        assertEquals("podaj datę nie jednak godzinę", final)
    }

    @Test fun longSilenceAndOneClickCannotStartSpeechEvenWithStrayTranscript() {
        feed(1500, 0)
        feed(words = "stop")
        feed(level = 0, words = "stop", endpoint = true)
        feed(40, 0, finish = "stop")
        assertNull(final)
        assertTrue(events.isEmpty())
    }

    @Test fun energyAloneDoesNotInterruptAndPartialIsNeverPromotedToFinal() {
        feed(20)
        assertTrue(events.isEmpty())
        feed(words = "która godzina")
        feed(20, 0)
        assertEquals("", final)
    }

    @Test fun distinctSpeechDuringPlaybackRequiresStableRecognitionBeforeInterruption() {
        playing = "Jest dobrze."
        feed(6)
        feed(words = "która godzina")
        assertTrue(events.isEmpty())
        feed(words = "która godzina")
        assertEquals(listOf("speech", "partial która godzina"), events)
        playing = null
        feed(12, words = "która godzina")
        feed(20, 0, finish = "która jest godzina")
        assertEquals("która jest godzina", final)
        assertEquals(1, events.count { it == "speech" })
    }

    @Test fun echoAfterPlaybackEndsNeverBecomesANewQuestionAndNextSpeechSurvives() {
        playing = "Już sprawdzam."
        feed(12, words = "już sprawdzam")
        playing = null
        feed(24, 0, finish = "już sprawdzam")
        assertTrue(events.isEmpty())
        assertNull(final)
        feed(6, words = "która godzina")
        feed(20, 0, finish = "która godzina")
        assertEquals("która godzina", final)
    }

    @Test fun numericEchoAndPartialOverlapDoNotOpenBargeIn() {
        playing = "Naładowanie baterii wynosi 100%."
        feed(7, words = "baterii wynosi sto procent")
        feed(level = 0, words = "baterii wynosi sto procent", endpoint = true)
        feed(20, 0, finish = "baterii wynosi sto procent")
        feed(9, words = "sto procent")
        feed(20, 0, finish = "sto procent")
        assertTrue(events.isEmpty())
        assertNull(final)
    }

    @Test fun withoutEchoSuppressionOnlyUnambiguousStopCanInterrupt() {
        isolated = false
        playing = "Sprawdzam."
        feed(10, words = "ile mam baterii")
        feed(20, 0, finish = "ile mam baterii")
        assertTrue(events.isEmpty())
        assertNull(final)
        feed(6, words = "stop")
        assertEquals("speech", events.firstOrNull())
        playing = null
        feed(20, 0, finish = "stop")
        assertEquals("stop", final)
    }

    @Test fun echoOfStopInInstructionsDoesNotCancelSession() {
        playing = "Naciśnij Stop, żeby zakończyć."
        feed(10, words = "stop")
        feed(level = 0, words = "stop", endpoint = true)
        feed(20, 0, finish = "stop")
        assertTrue(events.isEmpty())
        assertNull(final)
    }

    @Test fun uncorrelatedClicksNeverAccumulateToSpeech() {
        repeat(5) {
            feed(words = "stop")
            feed(5, 0)
        }
        feed(20, 0, finish = "stop")
        assertTrue(events.isEmpty())
        assertNull(final)
    }

    @Test fun nativePauseWithSteadyRoomNoiseEndsRequestAfterGracePeriod() {
        feed(12, words = "kiedy")
        feed(13, 280)
        feed(level = 280, words = "kiedy jest południe", endpoint = true)
        assertNull(final)
        feed(7, 280)
        assertEquals("kiedy jest południe", final)
    }

    @Test fun delayedEchoOfThePreviousClipCannotInterruptTheFollowingClip() {
        playing = "Już sprawdzam."
        feed(9)
        playing = "Bateria jest pełna."
        feed(3, words = "już sprawdzam")
        feed(19, 0, finish = "już sprawdzam")
        assertTrue(events.isEmpty())
        assertNull(final)
    }

    @Test fun mixedEchoAndQuestionAreNeverPassedAsOneCommand() {
        playing = "Już sprawdzam."
        feed(9, words = "już sprawdzam")
        feed(8, words = "już sprawdzam kiedy jest południe")
        feed(20, 0, finish = "już sprawdzam kiedy jest południe")
        assertNull(final)
        assertTrue(events.isEmpty())
    }

    @Test fun aFinishedEchoDoesNotSwallowTheFirstQuestionAfterPlayback() {
        playing = "Już sprawdzam."
        isolated = false
        feed(8, words = "już sprawdzam")
        playing = null
        feed(12, 0)
        feed(level = 0, words = "już sprawdzam", endpoint = true)
        assertTrue(events.isEmpty())
        feed(10, words = "która godzina")
        feed(20, 0, finish = "która godzina")
        assertEquals("która godzina", final)
        assertEquals(listOf("speech", "partial która godzina"), events)
    }

    @Test fun confirmedSpeechSurvivesAQueuedPlaybackStartAndImmediateInterruption() {
        isolated = false
        feed(8, words = "która godzina")
        assertEquals("speech", events.firstOrNull())
        playing = "Już sprawdzam."
        feed(words = "która godzina")
        playing = null
        feed(8, words = "która godzina")
        feed(20, 0, finish = "która godzina")
        assertEquals("która godzina", final)
        assertEquals(1, events.count { it == "speech" })
    }

    @Test fun aProvisionalStopDoesNotAuthorizeAnUnrelatedFinalWithoutAec() {
        isolated = false
        playing = "Już sprawdzam."
        feed(8, words = "stop")
        playing = null
        feed(8, words = "która godzina")
        feed(20, 0, finish = "która godzina")
        assertEquals("", final)
        assertEquals(listOf("speech", "partial stop"), events)
    }
}
