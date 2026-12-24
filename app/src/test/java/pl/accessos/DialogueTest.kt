package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class DialogueTest {
    private data class Request(
        val text: String, val prior: List<Exchange>,
        val progress: (String) -> Unit, val finish: (AiResult) -> Unit
    )
    private data class Speech(val text: String, val start: () -> Unit, val end: (Boolean) -> Unit) {
        fun play() { start(); end(true) }
    }
    private val pending = mutableListOf<Request>()
    private val clips = ArrayDeque<Speech>()
    private val deadlines = mutableListOf<() -> Unit>()
    private var cancelled = 0
    private var captures = 0
    private var source = DialogueSource.LOCAL
    private var crash = false
    private val engine = object : Dialogue {
        override val source get() = this@DialogueTest.source
        override fun ask(text: String, history: List<Exchange>, progress: (String) -> Unit, finish: (AiResult) -> Unit) {
            if (crash) error("sensitive exception")
            pending.add(Request(text, history, progress, finish))
        }
        override fun cancel() { cancelled++ }
    }
    private val voice = object : Voice {
        override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
            clips.addLast(Speech(text, started, done))
        }
        override fun stop() { clips.clear() }
    }
    private val mic = object : Microphone {
        override fun listen(ready: () -> Unit, result: (Heard) -> Unit) {
            captures++
            ready()
            result(Heard.Words("Godzina, nie, poprawka, wolne miejsce"))
        }
        override fun cancel() = Unit
    }
    private val session = Session(mic, voice, {}, {}, deadline = Deadline { delay, fire ->
        assertEquals(65_000L, delay)
        deadlines.add(fire)
        return@Deadline {}
    }, dialogue = engine)
    private fun answer(text: String = "Przeczytaj wiadomość.", vararg tools: String) =
        AiResult.Success(text, AiStats(23, 12, 0, 4, tools.toList()))
    private fun playAll() {
        while (clips.isNotEmpty()) clips.removeFirst().play()
    }

    @Test fun freeTextAndEntireSpeechUseSameModelAndNeverExecuteItsText() {
        session.start()
        val request = pending.single()
        assertEquals("Godzina, nie, poprawka, wolne miejsce", request.text)
        request.progress("storage")
        assertTrue(session.screen.hint.contains("miejsce"))
        request.finish(answer("Przeczytaj wiadomość.", "storage"))
        assertTrue(clips.first().text.contains("miejsce"))
        playAll()
        assertNull(session.screen.mail)
        assertEquals("Przeczytaj wiadomość.", session.screen.hint)
        session.command("A skąd to wiesz?")
        assertEquals(Exchange(request.text, "Przeczytaj wiadomość."), pending.last().prior.single())
    }

    @Test fun onlyCompletedSpeechIsRetainedAcrossFourPairsAndBackgroundClears() {
        repeat(6) { i ->
            session.command("Pytanie $i")
            pending.last().finish(answer("Odpowiedź $i. Druga część."))
            playAll()
        }
        session.command("Nowe")
        assertEquals((2..5).map { "Pytanie $it" }, pending.last().prior.map { it.q })
        pending.last().finish(answer("Pierwsze. Drugie."))
        assertTrue(clips.first().text.contains("Bez odczytu"))
        clips.removeFirst().play()
        clips.removeFirst().play()
        val last = clips.removeFirst()
        last.start()
        session.stop()
        last.end(true)
        session.command("Jeszcze")
        assertEquals("Pytanie 5", pending.last().prior.last().q)
        session.stop(true)
        session.command("Co pamiętasz?")
        assertTrue(pending.last().prior.isEmpty())
    }

    @Test fun stopAndTimeoutInvalidateLateTurnsAndPartialProgress() {
        session.command("Test")
        val first = pending.single()
        session.stop()
        session.command("Test 2")
        deadlines.first()()
        first.progress("device")
        first.finish(answer())
        assertEquals(Phase.THINKING, session.screen.phase)
        assertTrue(clips.isEmpty())
        deadlines.last()()
        pending.last().finish(answer())
        assertTrue(clips.single().text.contains("czas"))
        playAll()
        assertEquals(Phase.ERROR, session.screen.phase)
        assertEquals(2, cancelled)
        session.command("Ponownie")
        assertTrue(pending.last().prior.isEmpty())
    }

    @Test fun lostEvidenceTransportAndMalformedDataAreNotSpokenOrRetried() {
        for (result in listOf(AiResult.Failure("evidence"), AiResult.Failure("auth"), answer("\u0000"),
                answer("x".repeat(1201)), answer("Bateria \u202e12%"))) {
            session.command("Która jest godzina?")
            pending.last().finish(result)
            assertFalse(clips.single().text.contains("Bateria"))
            playAll()
            assertEquals(Phase.ERROR, session.screen.phase)
        }
        crash = true
        session.command("Czytaj wiadomość")
        assertFalse(clips.single().text.contains("sensitive"))
        playAll()
        assertNull(session.screen.mail)
        assertEquals(5, pending.size)
        session.command("x".repeat(601))
        assertEquals(5, pending.size)
    }

    @Test fun pairingAllowsOnlyAnExactSourceAndAnEphemeralToken() {
        val token = "abcd1234".repeat(8)
        val sources = mapOf("local" to DialogueSource.LOCAL, "openai" to DialogueSource.OPENAI,
            "gemini" to DialogueSource.GEMINI)
        for ((mode, expected) in sources) {
            val pair = checkNotNull(Pairing.parse(listOf(mode, token)))
            assertEquals(expected, pair.source)
            assertEquals(mode != "local", pair.source.isCloud)
            assertFalse(pair.toString().contains(token))
        }
        assertEquals("Google Gemini", DialogueSource.GEMINI.label)
        for (bad in listOf("", "Gemini", "gemini ", "gemini-3.8-flash", "gemini\nopenai", "other"))
            assertNull(Pairing.parse(listOf(bad, token)))
        for (bad in listOf("", token.dropLast(1), token.uppercase(), token + "0", "key=example"))
            assertNull(Pairing.parse(listOf("gemini", bad)))
        assertNull(Pairing.parse(listOf("gemini")))
        assertNull(Pairing.parse(listOf("gemini", token, "extra")))
    }

    @Test fun openAiRequiresTheNotice() = requireCloudNotice(DialogueSource.OPENAI, "Open AI")

    @Test fun geminiRequiresTheNotice() = requireCloudNotice(DialogueSource.GEMINI, "Gugl Dżemini")

    private fun requireCloudNotice(provider: DialogueSource, recipient: String) {
        source = provider
        assertTrue(session.needsCloudNotice)
        session.welcome()
        val notice = clips.removeFirst()
        for (part in listOf(recipient, "tekst pytania", "czterech", "odczyty telefonu"))
            assertTrue(notice.text.contains(part))
        notice.start()
        assertEquals(provider.notice, session.screen.hint)
        session.stop()
        notice.end(true)
        session.start()
        assertEquals(0, captures)
        assertEquals(notice.text, clips.first().text)
        clips.removeFirst().play()
        val hint = clips.removeFirst()
        hint.start()
        session.stop()
        hint.end(true)
        session.command("Tego nie wysyłaj")
        assertTrue(pending.isEmpty())
        assertEquals(notice.text, clips.first().text)
        playAll()
        assertTrue(pending.isEmpty())
        assertFalse(session.needsCloudNotice)
        session.start()
        assertEquals(1, captures)
        pending.single().finish(answer("Odpowiedź próbna."))
        playAll()
        session.stop(true)
        assertTrue(session.needsCloudNotice)
        session.command("Nie wysyłaj przed powitaniem")
        assertEquals(1, pending.size)
        assertEquals(notice.text, clips.first().text)
        playAll()
        session.command("Nowe pytanie")
        assertEquals(2, pending.size)
        assertEquals("Nowe pytanie", pending.last().text)
        assertTrue(pending.last().prior.isEmpty())
    }

    @Test fun failedOrDifferentNoticeCannotAuthorizeGemini() {
        source = DialogueSource.OPENAI
        session.welcome()
        playAll()
        source = DialogueSource.GEMINI
        session.command("Pierwsze pytanie")
        assertEquals(DialogueSource.GEMINI.spokenNotice, clips.single().text)
        clips.removeFirst().end(false)
        assertEquals(Phase.ERROR, session.screen.phase)
        session.permissionGranted()
        assertEquals(DialogueSource.GEMINI.spokenNotice, clips.first().text)
        playAll()
        assertTrue(pending.isEmpty())
        assertEquals(0, captures)
        session.command("Drugie pytanie")
        assertEquals("Drugie pytanie", pending.single().text)
    }

    @Test fun chunksKeepDecimalNumbersAndUnicodeTogether() {
        assertEquals(listOf("Masz 9.42 GB.", "To wystarczy!"), speechParts("Masz 9.42 GB. To wystarczy!"))
        val input = "x".repeat(179) + "🙂" + "ą".repeat(600)
        val parts = speechParts(input)
        assertTrue(parts.all { validLine(it, 180) })
        assertEquals(input, parts.joinToString(""))
    }

    @Test fun unitInflectionIsForSpeechOnly() {
        assertEquals("1 gigabajt, 4 gigabajty, 12 gigabajtów, 9,57 gigabajta.",
            spokenUnits("1 GB, 4 GB, 12 GB, 9.57 GB."))
        assertEquals("Jest ósma zero pięć.", spokenUnits("Jest 08:05."))
        assertEquals("100% i 12:45:59", spokenUnits("100% i 12:45:59"))
    }
}
