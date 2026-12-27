package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Topics71Test {
    private val session = MilaSession(online = true)

    private fun command(id: Long, frame: MilaFrame) {
        assertNull(session.event(id, frame, emptyList()))
        assertNull(session.command(id))
        session.event(id, MilaFrame("done"), emptyList())
        assertSame(frame, session.command(id))
    }

    @Test fun privateCommandsSurviveUntilPlaybackWithoutAddingAPublicTurn() {
        for (frame in listOf(MilaFrame("ask", "Który termin masz na myśli?"), MilaFrame("flow", "{}"))) {
            val id = session.begin("Fikcyjna sprawa.")
            command(id, frame)
            assertTrue(session.played(id))
            assertTrue(session.history.isEmpty())
        }
    }

    private fun say(text: String) {
        val id = session.begin(text)
        session.event(id, MilaFrame("say", "Opis."), emptyList())
        session.event(id, MilaFrame("done"), emptyList())
        assertTrue(session.played(id))
    }

    @Test fun returningToAnOldTopicIncludesItsCorrectionAndReindexesBothEnds() {
        say("Wrzos.")
        repeat(5) { say("Dygresja $it") }
        val id = session.begin("Wrzos. Poprawka.")
        val history = session.takeContext("Wrzos. Poprawka.")
        assertEquals("Wrzos.", history.first().user)
        command(id, MilaFrame("link", "{}"))
        assertTrue(session.link(id, history, "Mówimy o roślinie.", 0, "correction"))
        assertTrue(session.topics(session.history).isEmpty())
        assertTrue(session.played(id))
        repeat(5) { say("Inne $it") }
        val selected = session.takeContext("Wróćmy do rośliny.")
        assertEquals(listOf("Wrzos.", "Wrzos. Poprawka.", "Inne 2", "Inne 3", "Inne 4"), selected.map { it.user })
        assertEquals(listOf(Relation71(1, 0, "correction")), session.topics(selected))
        assertTrue(session.topics(selected.drop(1)).isEmpty())
        assertTrue(session.topics(selected.drop(2)).isEmpty())
        repeat(16) { say("Jeszcze $it") }
        assertTrue(session.topics(selected).isEmpty())
    }

    @Test fun correctionOfAQuestionWithDifferentWordsIsFoundFromTheOriginalTopic() {
        say("Astrolabium.")
        val id = session.begin("Pomyłka.")
        val history = session.takeContext("Pomyłka.")
        command(id, MilaFrame("link", "{}"))
        assertTrue(session.link(id, history, "Chodziło o sekstant.", 0, "correction"))
        assertTrue(session.played(id))
        repeat(8) { say("Inne $it") }
        val selected = session.takeContext("Astrolabium?")
        assertEquals("Chodziło o sekstant.", selected[1].answer)
        assertEquals(listOf(Relation71(1, 0, "correction")), session.topics(selected))
    }

    @Test fun aSecondCorrectionFollowsTheFirstWithinTheSameWireLimit() {
        say("Astrolabium.")
        for (target in 0..1) {
            val id = session.begin("Pomyłka.")
            val history = session.takeContext("Pomyłka.")
            command(id, MilaFrame("link", "{}"))
            assertTrue(session.link(id, history, "Poprawka $target.", target, "correction"))
            assertTrue(session.played(id))
        }
        repeat(7) { say("Inne $it") }
        val selected = session.takeContext("Astrolabium?")
        assertEquals(6, selected.size)
        assertEquals("Poprawka 1.", selected[2].answer)
        assertEquals(listOf(Relation71(1, 0, "correction"), Relation71(2, 1, "correction")),
            session.topics(selected))
    }

    @Test fun syntheticInterruptionCannotBeUsedAsAnAnswerSource() {
        val first = session.begin("Co to jest?")
        session.event(first, MilaFrame("say", "Niedokończona odpowiedź."), emptyList())
        session.event(first, MilaFrame("done"), emptyList())
        session.breakSpeech(first)
        val id = session.begin("Dalej.")
        val history = session.takeContext("Dalej.")
        assertEquals(1, history.size)
        command(id, MilaFrame("link", "{}"))
        assertFalse(session.link(id, history, "Nowa wypowiedź.", 0, "return"))
        session.close()
        assertFalse(session.played(id))
        assertTrue(session.history.isEmpty())
    }

    @Test fun rejectedTargetsAndInterruptedOrWithheldRepliesLeaveNoLink() {
        say("Opis.")
        for (kind in listOf("return", "reply")) {
            val id = session.begin("Jeszcze raz.")
            val history = session.takeContext("Jeszcze raz.")
            command(id, MilaFrame("link", "{}"))
            assertFalse(session.link(id, history, "Opis.", -1, kind))
            assertFalse(session.link(id, history, "Opis.", 1, kind))
            assertFalse(session.link(id, history, "Opis.", 0, "confirm"))
            assertFalse(session.link(id, history, "a".repeat(451), 0, kind))
            assertFalse(session.link(id, history, "[plan:now.battery]", 0, kind))
            assertFalse(session.link(id, history, "test@example.invalid", 0, kind))
            assertFalse(session.link(id, listOf(MilaExchange("Opis.", "Opis.")), "Opis.", 0, kind))
            assertTrue(session.link(id, history, "Dalej.", 0, kind))
            assertFalse(session.link(id, history, "Podmiana.", 0, kind))
            if (kind == "return") session.breakSpeech(id) else assertTrue(session.played(id, remember = false))
            assertFalse(session.played(id))
            assertTrue(session.topics(session.history).isEmpty())
            assertEquals(1, session.history.size)
        }
        session.close()
        assertTrue(session.history.isEmpty())
    }

    @Test fun invalidShapesAndOfflineFramesAreRejected() {
        val offline = MilaSession()
        for (frame in listOf(MilaFrame("ask", "Kiedy?"), MilaFrame("flow", "{}"), MilaFrame("link", "{}"))) {
            assertThrows(IllegalArgumentException::class.java) {
                offline.event(offline.begin("Temat."), frame, emptyList())
            }
        }
        for (frame in listOf(MilaFrame("ask", "Opis."), MilaFrame("ask", "Który? Kiedy?"),
                MilaFrame("ask", "?"), MilaFrame("ask", "Tak. Kiedy?"), MilaFrame("ask", " Kiedy?"),
                MilaFrame("ask", "Który?\n"), MilaFrame("ask", "a".repeat(180) + "?"),
                MilaFrame("flow", "a".repeat(4097)), MilaFrame("link", ""))) {
            assertThrows(IllegalArgumentException::class.java) {
                session.event(session.begin("Temat."), frame, emptyList())
            }
        }
    }

    @Test fun clarificationBelongsToOneTaskAndExpiresEvenWithoutAnAnswer() {
        val pending = Pending71()
        val task = Task50("Termin.", emptyList())
        assertNull(pending.take(1))
        pending.arm(task, 1, 10)
        val answer = checkNotNull(pending.take(60_009))
        assertSame(task, answer.task)
        assertEquals(1, answer.seq)
        assertNull(pending.take(60_009))
        pending.arm(task, 2, 20)
        assertNull(pending.take(60_020))
        assertNull(pending.take(21))
        pending.arm(task, 3, 30)
        assertNull(pending.take(29))
        pending.arm(task, 4, 40)
        pending.clear()
        assertNull(pending.take(41))
    }
}
