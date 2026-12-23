package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalTime

class MailTest {
    private val lines = listOf("Początek.", "Tak samo.", "Zakończ.", "Tak samo.", "Ostatnie zdanie.")
    private val clock = LocalTime.of(12, 30)
    private val conversation = Conversation(lines) { clock }
    private data class Clip(
        val text: String,
        val speed: Float,
        val start: () -> Unit,
        val complete: (Boolean) -> Unit
    )
    private val clips = mutableListOf<Clip>()
    private val responses = mutableListOf<(Heard) -> Unit>()
    private val mic = object : Microphone {
        override fun listen(ready: () -> Unit, result: (Heard) -> Unit) {
            ready()
            responses.add(result)
        }
        override fun cancel() = Unit
    }
    private val voice = object : Voice {
        override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
            clips.add(Clip(text, speed, started, done))
        }
        override fun stop() = Unit
    }
    private val session = Session(mic, voice, {}, {}, conversation)
    private val mark get() = checkNotNull(session.screen.mail)
    private val clip get() = clips.last()

    private fun say(words: String) {
        assertFalse("Expected an idle microphone before $words", session.screen.active)
        session.start()
        responses.last()(Heard.Words(words))
    }

    private fun hear(text: String) {
        val current = clip
        assertEquals(text, current.text)
        current.start()
        current.complete(true)
    }

    private fun pauseAt(index: Int) {
        say("Przeczytaj wiadomość")
        repeat(index) { hear(lines[it]) }
        clip.start()
        session.stop()
        assertEquals(index, mark.next)
        assertFalse(session.screen.active)
    }

    @Test fun stopRestartsInterruptedSentenceEvenAfterClockAndRepeat() {
        pauseAt(2)
        say("Która jest godzina?")
        hear("Jest dwunasta trzydzieści.")
        say("Powtórz")
        hear("Jest dwunasta trzydzieści.")
        say("Czytaj dalej")
        hear(lines[2])
        assertEquals(lines[3], clip.text)
    }

    @Test fun singleSentenceIsBoundedAndDoesNotMoveBookmark() {
        pauseAt(2)
        say("Powtórz ostatnie zdanie")
        hear(lines[2])
        assertFalse(session.screen.active)
        assertEquals(2, mark.next)
        assertEquals(4, clips.size)
        say("Dalej")
        assertEquals(lines[2], clip.text)
    }

    @Test fun recognizerVariantsAreRestrictedToWholeCommands() {
        pauseAt(1)
        say("Powtórzę ostatnie zdanie")
        hear(lines[1])
        assertFalse(session.screen.active)
        say("Chyba powtórzę ostatnie zdanie z listu")
        assertTrue(clip.text.startsWith("Nie rozumiem"))
        session.stop()
        say("Zakończę")
        assertNull(session.screen.mail)
    }

    @Test fun backUsesIndexNotTextOfRepeatedParagraph() {
        pauseAt(3)
        say("Wróć o jedno zdanie")
        hear(lines[2])
        assertEquals(lines[3], clip.text)
        assertEquals(3, conversation.bookmark!!.next)
    }

    @Test fun firstSentenceCannotUnderflow() {
        pauseAt(0)
        say("Wróć o jedno zdanie")
        hear("To pierwsze zdanie.")
        assertEquals(lines[0], clip.text)
    }

    @Test fun replayBetweenSentencesUsesLastAudibleOneAndResumeUsesNext() {
        say("Przeczytaj maila")
        hear(lines[0])
        val pending = clip
        session.stop()
        assertEquals(1, mark.next)
        say("Powtórz ostatnie zdanie")
        pending.start()
        pending.complete(true)
        hear(lines[0])
        assertEquals(1, mark.next)
        say("Czytaj dalej")
        assertEquals(lines[1], clip.text)
    }

    @Test fun repeatedStopDuringLoadingCannotSkipOrSpeakLater() {
        say("Przeczytaj wiadomość")
        val pending = clip
        session.stop()
        assertNull(mark.lastStarted)
        say("Czytaj dalej")
        clip.start()
        pending.start()
        pending.complete(true)
        pending.complete(false)
        assertEquals(0, mark.next)
        assertEquals(2, clips.size)
        assertEquals(lines[0], session.screen.hint)
    }

    @Test fun slowerPlaybackContinuesAndDoesNotAffectClock() {
        pauseAt(1)
        say("Zwolnij")
        hear("Czytam wolniej.")
        assertEquals(0.8f, clip.speed)
        hear(lines[1])
        assertEquals(0.8f, clip.speed)
        session.stop()
        say("Godzina")
        assertEquals(1f, clip.speed)
        hear("Jest dwunasta trzydzieści.")
        say("Czytaj dalej")
        assertEquals(0.8f, clip.speed)
        assertEquals(lines[2], clip.text)
        session.stop()
        say("Normalne tempo")
        hear("Wracam do zwykłego tempa.")
        assertEquals(1f, clip.speed)
        session.stop()
        say("Czytaj szybciej")
        hear("Czytam szybciej.")
        assertEquals(1.2f, clip.speed)
    }

    @Test fun stopDuringSpeedCueDoesNotLaunchStaleRead() {
        pauseAt(1)
        say("Zwolnij")
        val cue = clip
        cue.start()
        session.stop()
        say("Zakończ")
        cue.complete(true)
        assertNull(session.screen.mail)
        assertTrue(clip.text.startsWith("Zakończono"))
    }

    @Test fun finishErasesBookmarkAndAllRepeatPathsBeforeAcknowledgement() {
        pauseAt(1)
        val old = clip
        say("Godzina")
        hear("Jest dwunasta trzydzieści.")
        say("Zakończ")
        assertNull(session.screen.mail)
        session.stop()
        old.start()
        old.complete(true)
        for (command in listOf("Czytaj dalej", "Powtórz", "Powtórz ostatnie zdanie",
            "Cofnij o zdanie", "Zwolnij", "Czytaj od początku")) {
            say(command)
            assertFalse(clip.text in lines)
            assertFalse(clip.text.contains("dwunasta"))
            clip.start()
            clip.complete(true)
            assertNull(session.screen.mail)
            assertFalse(session.screen.active)
        }
    }

    @Test fun backgroundCancelsAndForgetsEvenDuringReplay() {
        pauseAt(1)
        say("Powtórz ostatnie zdanie")
        val replay = clip
        session.stop(background = true)
        replay.start()
        replay.complete(true)
        assertNull(session.screen.mail)
        say("Czytaj dalej")
        assertTrue(clip.text.startsWith("Nie ma otwartej"))
    }

    @Test fun fullMessageKeepsDuplicatesAndTreatsCommandsAsContent() {
        say("Przeczytaj wiadomość")
        lines.forEach { hear(it) }
        hear("Koniec wiadomości.")
        assertTrue(mark.finished)
        assertEquals(lines + "Koniec wiadomości.", clips.map { it.text })
        say("Powtórz ostatnie zdanie")
        hear(lines.last())
        assertTrue(mark.finished)
        say("Czytaj dalej")
        assertTrue(clip.text.startsWith("To już koniec"))
        session.stop()
        say("Czytaj od początku")
        assertEquals(lines.first(), clip.text)
        assertEquals(0, mark.next)
    }

    @Test fun speechFailureIsRetryableAndDoesNotAdvance() {
        pauseAt(1)
        say("Czytaj dalej")
        clip.start()
        clip.complete(false)
        assertEquals(Phase.ERROR, session.screen.phase)
        assertEquals(1, mark.next)
        say("Czytaj dalej")
        assertEquals(lines[1], clip.text)
    }

    @Test fun silenceAndUnknownCommandDoNotLosePlace() {
        pauseAt(2)
        session.start()
        responses.last()(Heard.Silence)
        clip.complete(true)
        say("Przeczytaj mój ostatni mail od Pawła")
        clip.complete(true)
        say("Czytaj dalej")
        assertEquals(lines[2], clip.text)
    }
}
