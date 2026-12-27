package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Voice62Test {
    private val output = mutableListOf<String>()
    private val ear = LocalInput()
    private val cue = Barge62(ear, { output += "cut" },
        { output += if (it) "stop" else "pause" }, { output += "done $it" })

    @Test fun aLocalStopNeedsTheWholeShortUtteranceFromTheSameRecorder(){
        val stop=Voice62Endpoint()
        stop.segment("nie")
        assertFalse(stop.finish("stop"))
        val standalone=Voice62Endpoint()
        standalone.segment("stop")
        assertTrue(standalone.finish(""))
        assertFalse(standalone.finish("stop"))
        assertFalse(Voice62Endpoint().finish("potwierdzam"))
    }

    @Test fun anEchoCannotInterruptOrApproveItsOwnPrompt() {
        cue.watch("Potwierdzić wybór?")
        assertTrue(ear.active)
        ear.speech("potwierdzić wybór")
        assertTrue(output.isEmpty())
        cue.finish(true)
        assertFalse(ear.active)
        ear.final("stop")
        assertEquals(listOf("done true"), output)
    }

    @Test fun overlappingSpeechCutsAudioButNeverBecomesConsentOrANewGoal() {
        cue.watch("Zmieniam ustawienie.")
        ear.speech("tak potwierdzam")
        assertEquals(listOf("cut"), output)
        assertTrue(cue.checking)
        cue.finish(true)
        ear.final("tak potwierdzam")
        ear.final("stop")
        cue.timeout()
        assertFalse(ear.active)
        assertEquals(listOf("cut", "pause"), output)
    }

    @Test fun localStopWorksWithoutEchoCancellationButOnlyOnTheFinal() {
        cue.watch("Chwilkę.")
        ear.speech("zmień godzinę", isolated = false)
        assertTrue(output.isEmpty())
        ear.speech("stop", isolated = false)
        assertEquals(listOf("cut"), output)
        ear.final("Stop!")
        assertEquals(listOf("cut", "stop"), output)
        assertFalse(ear.active)
    }

    @Test fun confirmedStopAfterAnEchoEndsBothProgressAndReading() {
        for (reading in listOf(false, true)) {
            val input = LocalInput()
            val events = mutableListOf<String>()
            val monitor = Barge62(input, { events += "cut" },
                { events += if (it) "stop" else "pause" }, { events += "done" }, finalRead = reading)
            monitor.watch(if (reading) "Szlak biegnie wzdłuż jeziora." else "Sprawdzam dostępne wyniki.")
            val echo = if (reading) "wzdłuż jeziora" else "sprawdzam dostępne"
            input.speech(echo, isolated = false)
            input.segment(echo)
            assertTrue(events.isEmpty())
            input.speech("mila stop", isolated = false)
            monitor.finish(true)
            assertEquals(listOf("cut"), events)
            input.end("Mila, stop!")
            monitor.timeout()
            assertEquals(listOf("cut", "stop"), events)
            assertFalse(input.active)
        }
    }

    @Test fun hearingThePromptStopVerbCannotInterruptEvenWithAnAddedName() {
        cue.watch("W każdej chwili możesz dotknąć Stop.")
        ear.speech("mila stop")
        ear.end("mila stop")
        assertTrue(output.isEmpty())
        cue.finish(true)
        assertEquals(listOf("done true"), output)
    }

    @Test fun missingFinalAfterInterruptionCannotReopenAPrompt() {
        cue.watch("Czytam.")
        ear.speech("stop", isolated = false)
        cue.timeout()
        ear.final("stop")
        cue.finish(true)
        assertEquals(listOf("cut", "pause"), output)
        assertFalse(ear.active)
    }

    @Test fun retiringTheMicKeepsNormalPlaybackCompletionAndRejectsLateAudio() {
        cue.watch("Czytam.")
        cue.close()
        assertFalse(ear.active)
        ear.speech("stop")
        ear.final("stop")
        cue.finish(true)
        cue.watch("Poprzednia zapowiedź")
        assertFalse(ear.active)
        assertEquals(listOf("done true"), output)
    }

    @Test fun onlyActualOutputImposesAnEchoDelayAndRearmingCannotRestartIt() {
        var now = 15L
        val tail = Voice62Tail { now }
        assertEquals(0L, tail.remaining())
        tail.played()
        assertEquals(600L, tail.remaining())
        now += 450
        assertEquals(150L, tail.remaining())
        now += 300
        assertEquals(0L, tail.remaining())
    }

    // Replace the microphone and the decoder only. Feed the same echo filter as MilaListen.
    private class LocalInput : MilaEar {
        var active = false
        private var clip: String? = null
        private var dialog: MilaDialog? = null
        var final: (String) -> Unit = {}
        override fun speaking(text: String?) { clip = text }
        override fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
            onFinal: (String) -> Unit, onError: () -> Unit) {
            active = true
            final = onFinal
            dialog = MilaDialog(onPartial, onSpeech)
        }
        fun speech(text: String, isolated: Boolean = true) {
            repeat(6) { dialog?.frame(1350.0, clip, isolated, text, false) { "" } }
        }
        fun segment(text: String) {
            dialog?.frame(0.0, clip, false, text, true) { "" }?.let(final)
        }
        fun end(text: String) {
            repeat(18) { dialog?.frame(0.0, clip, false, null, false) { text }?.let(final) }
        }
        override fun stop() { active = false }
    }
}
