package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class MilaDialogTest {
    @Test fun longerLocalTurnPreservesFinalClauseAfterPause() {
        val longTurn = MilaDialog({}, {}, longTurn = true)
        val first = "Opisz sytuację i zaplanuj spotkanie."
        repeat(300) { longTurn.frame(900.0, null, true, first, false) { "" } }
        assertNull(longTurn.frame(0.0, null, true, first, true) { "" })
        repeat(40) { assertNull(longTurn.frame(0.0, null, true, null, false) { "" }) }
        repeat(100) { assertNull(longTurn.frame(900.0, null, true, null, false) { "" }) }
        val last = "Nie zmieniaj terminu."
        repeat(45) { assertNull(longTurn.frame(0.0, null, true, null, false) { last }) }
        assertEquals("$first $last", longTurn.frame(0.0, null, true, null, false) { last })
    }

    @Test fun overlongLocalTurnDoesNotBecomeAClippedRequest() {
        val longTurn = MilaDialog({}, {}, longTurn = true)
        val invalid = "a".repeat(2001)
        repeat(10) { longTurn.frame(900.0, null, true, invalid, false) { "" } }
        repeat(17) { assertNull(longTurn.frame(0.0, null, true, null, false) { invalid }) }
        assertEquals("", longTurn.frame(0.0, null, true, null, false) { invalid })
    }

    @Test fun longerDictationStillCutsPlaybackAsSoonAsFreshSpeechIsConfirmed() {
        var cuts = 0
        val longTurn = MilaDialog({}, { cuts++ }, longTurn = true)
        val clip = "Zaraz coś sprawdzę."
        repeat(5) { longTurn.frame(900.0, clip, true, "która godzina", false) { "" } }
        assertEquals(1, cuts)
        repeat(300) {
            assertNull(longTurn.frame(900.0, null, true, "która godzina", false) { "" })
        }
        assertEquals(1, cuts)
    }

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

    @Test fun addressedStopWithoutAecInterruptsExactlyOnceAfterConfirmation() {
        isolated = false
        playing = "Jest godzina dziesiąta."
        feed(5)
        feed(words = "mila stop")
        assertTrue(events.isEmpty())
        feed(words = "mila stop")
        assertEquals(listOf("speech", "partial mila stop"), events)
        playing = null
        feed(20, 0, finish = "Mila, stop!")
        assertEquals("Mila, stop!", final)
        assertEquals(1, events.count { it == "speech" })
    }

    @Test fun addressedCancellationCanSpanRecognizerSegmentsWithoutAec() {
        isolated = false
        playing = "Już sprawdzam."
        feed(6)
        feed(level = 0, words = "mila", endpoint = true)
        feed(5, words = "anuluj proszę")
        playing = null
        feed(20, 0, finish = "anuluj proszę")
        assertEquals("mila anuluj proszę", final)
        assertEquals(1, events.count { it == "speech" })
    }

    @Test fun wholePolishStopRequestsPassTheUnisolatedGuardButMentionsDoNot() {
        fun heard(words: String): String? {
            val speech = MilaDialog({}, {})
            repeat(6) { speech.frame(1400.0, "Już sprawdzam.", false, words, false) { "" } }
            repeat(18) {
                speech.frame(0.0, null, false, null, false) { words }?.let { return it }
            }
            return null
        }
        for (request in listOf("Mila,   STOP!", "Mila, anuluj.", "zatrzymaj się", "Przerwij proszę",
                "Mila, proszę zakończ rozmowę", "przestań mówić", "dobra wystarczy",
                "nie czytaj już tego", "poczekaj chwilę", "zaczekaj bo nie zrozumiałem")) {
            assertEquals(request, request, heard(request))
        }
        for (text in listOf("nie zatrzymuj się", "Mila, nie kończ", "co oznacza stop", "„Mila stop”",
                "powiedz stop", "Mila stop?", "anuluj spotkanie", "stop, nie, podaj godzinę")) {
            assertNull(text, heard(text))
        }
    }

    @Test fun naturalRequestsToFinishCloseTheConversation() {
        for (request in listOf("Dobra, wystarczy.", "wystarczy", "nie czytaj już tego", "Mila, wystarczy!")) {
            assertTrue(request, milaStop(request))
        }
    }

    @Test fun shortPausesAreLocalAndDoNotCloseTheConversation() {
        for (request in listOf("poczekaj chwilę", "Zaczekaj, bo nie zrozumiałem.", "Mila, zaczekaj proszę",
                "poczekaj chwilę bo nie zrozumiałam")) {
            assertEquals(request, MilaInterruption.PAUSE, milaInterruption(request))
            assertFalse(request, milaStop(request))
        }
    }

    @Test fun aNegationQuoteOrCorrectionIsNotAStandaloneInterruption() {
        for (request in listOf("nie wystarczy", "czy wystarczy", "nie czekaj", "nie, nie czytaj już tego",
                "przeczytaj słowo wystarczy", "„Poczekaj chwilę”", "powiedz zaczekaj bo nie zrozumiałem",
                "nie czytaj już tego tylko podaj godzinę", "zaczekaj, jednak sprawdź baterię")) {
            assertNull(request, milaInterruption(request))
        }
    }

    @Test fun wordsOfTheActiveClipCannotBecomeAPauseOrStopThroughExtraPoliteness() {
        playing = "Wystarczy. Zaczekaj. Czytaj ostrożnie."
        for (words in listOf("mila dobra wystarczy", "zaczekaj bo nie zrozumiałem", "nie czytaj już tego")) {
            feed(6, words = words)
            feed(18, 0, finish = words)
            assertNull(words, final)
            assertTrue(words, events.isEmpty())
        }
    }

    @Test fun droppingTheFirstSegmentCannotTurnAQuoteOrNegationIntoStop() {
        isolated = false
        playing = "Już sprawdzam."
        for (prefix in listOf("nie", "co oznacza słowo", "powiedziała")) {
            feed(6)
            feed(level = 0, words = prefix, endpoint = true)
            feed(5, words = "stop")
            feed(20, 0, finish = "stop")
            assertNull(prefix, final)
            assertTrue(prefix, events.isEmpty())
        }
    }

    private fun afterSegment(clip: String, segment: String): String? {
        val speech = MilaDialog({}, { events += "speech" })
        repeat(6) { speech.frame(1400.0, clip, false, null, false) { "" } }
        speech.frame(0.0, clip, false, segment, true) { "" }
        repeat(6) { speech.frame(1400.0, clip, false, "mila stop", false) { "" } }
        repeat(18) {
            speech.frame(0.0, null, false, null, false) { "mila stop" }?.let { return it }
        }
        return null
    }

    @Test fun stopSurvivesTheEchoOfTheStartOfAClip() {
        assertEquals("mila stop", afterSegment("Jest godzina dziesiąta.", "jest godzina"))
        assertEquals(listOf("speech"), events)
    }

    @Test fun stopSurvivesTheEchoOfTheEndOfAClip() {
        assertEquals("mila stop", afterSegment("Jest godzina dziesiąta.", "godzina dziesiąta"))
        assertEquals(listOf("speech"), events)
    }

    @Test fun mixedPrefixesAndQuotationMarkersCannotBeDiscardedAsPartialEcho() {
        val clip = "Nie wiem, co oznacza słowo zegar."
        for (prefix in listOf("nie", "nie wiem", "co oznacza słowo", "wiem słowo", "wiem coś innego")) {
            assertNull(prefix, afterSegment(clip, prefix))
        }
        assertTrue(events.isEmpty())
    }

    @Test fun addressingMilaDoesNotOverrideAnEchoedStopVerbEvenWithAec() {
        playing = "Naciśnij stop, żeby zakończyć."
        feed(8, words = "mila proszę stop")
        playing = null
        feed(20, 0, finish = "mila proszę stop")
        assertTrue(events.isEmpty())
        assertNull(final)
    }

    @Test fun aCorrectedStopDuringUnisolatedPlaybackNeverBecomesANewRequest() {
        isolated = false
        playing = "Już sprawdzam."
        feed(6, words = "mila stop")
        playing = null
        feed(10, words = "mila stop nie jednak podaj godzinę")
        feed(20, 0, finish = "mila stop nie jednak podaj datę")
        assertEquals("", final)
        assertEquals(listOf("speech", "partial mila stop"), events)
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
