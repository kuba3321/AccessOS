package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Voice63Test {
    private val clip = "Czytam ekran."
    private val correction = "jednak wybierz sobotę"

    @Test fun losingEchoCancellationAfterTheCutWithholdsTheWords() {
        var cut = false
        val dialog = MilaDialog({}, { cut = true })
        repeat(6) { dialog.frame(1300.0, clip, true, correction, false) { "" } }
        assertTrue(cut)
        dialog.frame(1300.0, clip, false, correction, false) { "" }
        var final: String? = null
        repeat(18) { final = dialog.frame(0.0, clip, true, null, false) { correction } }
        assertEquals("", final)
    }

    @Test fun anIndependentFinalCanProposeACorrectionOnceWithoutRestartingTheRecorder() {
        val run = Prompt()
        run.speak("jednak wybierz")
        assertEquals(listOf("cut"), run.events)
        run.end(correction)
        run.cue.timeout()
        run.cue.finish(true)
        run.final("stop")
        assertEquals(listOf("cut", "proposal"), run.events)
        val turn = requireNotNull(run.proposal)
        assertEquals(correction, turn.text)
        assertFalse(turn.toString().contains(correction))
        assertTrue(turn.overlap && turn.paused && run.gate.blocked)
        assertNull(turn.pending)
        assertNull(run.gate.arm("consent", false))
        assertEquals("correct", run.gate.resolve(turn, "correct"))
        assertNull(run.gate.resolve(turn, "resume"))
    }

    @Test fun evenAModelReplyCannotTurnOverlapIntoAuthority() {
        for (intent in listOf("confirm", "reject", "resume", "open", "grant", "set_text", "click")) {
            val run = Prompt()
            run.speak(correction)
            run.end(correction)
            assertEquals("unclear", run.gate.resolve(requireNotNull(run.proposal), intent))
        }
        val run = Prompt()
        run.speak(correction)
        run.end(correction)
        run.gate.close()
        assertNull(run.gate.resolve(requireNotNull(run.proposal), "correct"))
    }

    @Test fun absentOrRevokedConsentAndConcurrentInputFallBackToPause() {
        for (change in listOf("absent", "withdrawn", "closed", "listening", "timeout")) {
            val run = Prompt(consent = change != "absent")
            run.speak(correction)
            when (change) {
                "absent" -> run.consent = true
                "withdrawn" -> run.consent = false
                "closed" -> run.gate.close()
                "listening" -> run.gate.arm("other", false)
                "timeout" -> run.cue.timeout()
            }
            run.end(correction)
            assertEquals(change, listOf("cut", "pause"), run.events)
        }
    }

    @Test fun uncertainPrivateAndMixedSpeechNeverReachTheControllerAsText() {
        for ((partial, final) in listOf(
            correction to "jednak wybierz wtorek",
            correction to "",
            "czytam jednak wybierz" to "czytam jednak wybierz sobotę",
            "podaj hasło" to "podaj hasło",
            "podaj kod" to "podaj kod teraz",
            "popraw na" to "popraw na pięć zero dwa trzy jeden cztery",
            "podaj numer" to "podaj numer telefonu",
            "podaj numer" to "podaj numer 123456",
            "jednak wybierz" to "jednak wybierz\u202Esobotę",
            "jednak wybierz" to "jednak wybierz " + "x".repeat(135),
            "poczekaj chwilę" to "poczekaj chwilę"
        )) {
            val run = Prompt()
            run.speak(partial)
            run.end(final)
            assertEquals(partial, listOf("cut", "pause"), run.events)
        }
        val unstable = Prompt()
        unstable.speak(correction, count = 3) // Only one hypothesis reaches the detector.
        unstable.end(correction)
        assertEquals(listOf("cut", "pause"), unstable.events)
        val conflict = Prompt()
        conflict.speak(correction)
        conflict.speak("jednak wybierz wtorek")
        conflict.end(correction)
        assertEquals(listOf("cut", "pause"), conflict.events)
    }

    @Test fun stopStillWorksOfflineWithNoEchoCancellationAndNoNewConsent() {
        val run = Prompt(false)
        run.speak("stop", isolated = false)
        run.end("stop")
        assertEquals(listOf("cut", "stop"), run.events)
    }

    @Test fun aCompleteLocalStopNeverEntersCorrectionOrReopensListening() {
        for (request in listOf("proszę stop", "zatrzymaj się", "przerwij proszę")) {
            val run = Prompt()
            run.speak(request)
            assertEquals(listOf("cut"), run.events)
            run.end(request)
            assertEquals(request, listOf("cut", "stop"), run.events)
            assertNull(run.proposal)
        }
    }

    @Test fun withoutEchoCancellationIndependentSpeechCanOnlyPauseAndEchoDoesNothing() {
        val run = Prompt()
        run.speak(correction, isolated = false)
        run.end(correction)
        assertEquals(listOf("cut", "pause"), run.events)
        val echo = Prompt()
        echo.speak("czytam ekran", isolated = false)
        echo.end("czytam ekran")
        echo.cue.finish(true)
        assertEquals(listOf("done"), echo.events)
    }

    @Test fun lossOfIsolationInSilenceOrAMissingProofCannotReleaseText() {
        val run = Prompt()
        run.speak(correction)
        run.silenceWithoutAec()
        run.end(correction)
        assertEquals(listOf("cut", "pause"), run.events)
        val late = Prompt()
        late.final(correction)
        assertEquals(listOf("cut", "pause"), late.events)
    }

    // Replace the recorder and Vosk output only. Keep the dialog, cue and one-use gate.
    private inner class Prompt(var consent: Boolean = true) : MilaEar {
        val gate = Voice61Gate()
        val events = mutableListOf<String>()
        var proposal: Voice61Turn? = null
        private val overlap = Voice63(clip, gate, { consent }) {
            events += "proposal"
            proposal = it
        }
        private var playing: String? = null
        private lateinit var dialog: MilaDialog
        lateinit var final: (String) -> Unit
        val cue = Barge62(this, { events += "cut" },
            { events += if (it) "stop" else "pause" }, { events += "done" }, overlap)

        init { cue.watch(clip) }
        override fun speaking(text: String?) { playing = text }
        override fun stop() = Unit
        override fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
            onFinal: (String) -> Unit, onError: () -> Unit) {
            final = onFinal
            dialog = MilaDialog(onPartial, onSpeech, overlap.evidence)
        }
        fun speak(words: String, isolated: Boolean = true, count: Int = 6) {
            repeat(count) { dialog.frame(1300.0, playing, isolated, words, false) { "" } }
        }
        fun silenceWithoutAec() { dialog.frame(0.0, playing, false, null, false) { "" } }
        fun end(words: String) {
            repeat(18) { dialog.frame(0.0, playing, true, null, false) { words }?.let(final) }
        }
    }
}
