package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Voice48Test {
    @Test fun localControlCanCutOnlyAfterPlaybackAndTwoMatchingHypotheses() {
        var cuts = 0
        val dialog = MilaDialog({ fail() }, { cuts++ }).apply { cloudMode = true }
        repeat(8) { dialog.frame(700.0, "Kolory tęczy.", false, null, false) { "" } }
        dialog.localHint("poczekaj")
        assertEquals(0, cuts)
        dialog.localHint("poczekaj")
        assertEquals(1, cuts)
        assertEquals("Zaczekaj chwilę.", dialog.cloudFinal("Zaczekaj chwilę."))
        assertEquals(1, cuts)
    }

    @Test fun localControlRejectsEchoNonControlsImpulsesAndConflictingCloudHypotheses() {
        fun simulate(clip: String?, local: String, cloud: String? = null, count: Int = 6) {
            val dialog = MilaDialog({ fail() }, { fail() }).apply { cloudMode = true }
            repeat(count) { dialog.frame(700.0, clip, false, cloud, false) { "" } }
            repeat(3) { dialog.localHint(local) }
        }
        simulate("Mila, poczekaj chwilę.", "poczekaj")
        simulate("Kolory tęczy.", "ile mam baterii")
        simulate("Kolory tęczy.", "stop", "co znaczy stop")
        simulate("Kolory tęczy.", "stop", count = 1)
        simulate(null, "stop")
    }

    @Test fun aCompleteCloudPauseCanCutPlaybackBeforeFinalAfterSpeechStops() {
        var cuts = 0
        val dialog = MilaDialog({}, { cuts++ }).apply { cloudMode = true }
        repeat(8) { dialog.frame(750.0, "Mówię dalej.", false, null, false) { "" } }
        dialog.frame(600.0, "Mówię dalej.", false, "Poczekaj.", false) { "" }
        assertEquals(0, cuts)
        repeat(4) { dialog.frame(10.0, "Mówię dalej.", false, null, false) { "" } }
        assertEquals(1, cuts)
        assertEquals("", dialog.cloudFinal(""))
        assertEquals(1, cuts)
    }

    @Test fun neitherAnEchoNorARetractedPartialCanCutPlayback() {
        for ((clip, revision) in listOf(
            "Poczekaj chwilę." to null, "Mówię dalej." to "Poczekaj, nie, jednak podaj datę.",
            "Mówię dalej." to "", "Mówię dalej." to "Powiedz poczekaj"
        )) {
            val dialog = MilaDialog({}, { fail() }).apply { cloudMode = true }
            repeat(8) { dialog.frame(750.0, clip, false, null, false) { "" } }
            dialog.frame(600.0, clip, false, "Poczekaj.", false) { "" }
            dialog.frame(10.0, clip, false, revision, false) { "" }
            repeat(8) { dialog.frame(10.0, clip, false, null, false) { "" } }
            assertNull(dialog.cloudFinal(""))
        }
    }

    @Test fun briefUtteranceClosesAfter400msOfSilence() {
        val gate = CloudGate()
        repeat(13) { assertFalse(gate.frame(700.0, false, byteArrayOf(1)) {}) }
        repeat(9) { assertFalse(gate.frame(10.0, false, byteArrayOf(1)) {}) }
        assertTrue(gate.frame(10.0, false, byteArrayOf(1)) {})
    }

    @Test fun aLongerQuestionCanStillBeCorrectedAfter800ms() {
        val gate = CloudGate()
        fun tick(level: Double) = gate.frame(level, false, byteArrayOf(1)) {}
        repeat(24) { assertFalse(tick(900.0)) }
        repeat(20) { assertFalse(tick(8.0)) }
        repeat(15) { assertFalse(tick(1200.0)) }
        assertTrue((1..25).any { tick(8.0) })
    }

    @Test fun privateReadCannotAnimateMicrophoneLevels() {
        val stage = milaStage("Odczytuję lokalnie")
        assertFalse(stage.audio)
        val shape = ObsidianMotion()
        repeat(80) { shape.frame(stage, .95f, 16, true) }
        assertFalse(shape.frame(stage, .75f, 16, true))
        assertTrue(milaStage("Odpowiadam").audio)
    }

    @Test fun shieldDiscardsTheEntirePreroll() {
        val gate = CloudGate()
        val sent = mutableListOf<Int>()
        fun tick(value: Byte, shield: Boolean) = gate.frame(720.0, shield, byteArrayOf(value)) {
            sent.add(it.first().toInt())
        }
        repeat(2) { tick(1, false) }
        repeat(50) { tick(2, true) }
        repeat(3) { tick(3, false) }
        assertEquals(listOf(3,3,3), sent)
    }
}
