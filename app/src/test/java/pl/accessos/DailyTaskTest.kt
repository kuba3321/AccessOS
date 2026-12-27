package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class DailyTaskTest {
    @Test fun expandedMailSyntaxRequiresNewCapability() {
        for (request in listOf("mail|more|0|", "mail|next|0|", "mail|read|20|",
            "mail|thread|6|", "mail|find|20|zielona")) {
            assertFalse(request, DailyTask.valid(request))
            assertTrue(request, DailyTask.valid(request, mail101 = true))
        }
        for (request in listOf("mail|more|1|", "mail|next|0|text", "mail|read|021|",
            "mail|thread|21|", "mail|search|20|", "mail|draft|20|text")) {
            assertFalse(request, DailyTask.valid(request, mail101 = true))
        }
        assertEquals("mail|next|0|", mailRequest50("next", "", "", mail101 = true))
        assertEquals("mail|thread|20|", mailRequest50("thread", "20", "", mail101 = true))
        assertNull(mailRequest50("thread", "20", ""))
    }

    @Test fun typedAgendaIsOnlyARead() {
        val request = Agenda101Request.parse("conflict", "2026-12-29", "2026-12-29", "10:00", "10:30")
        val task = DailyTask.agenda101(request)
        assertEquals("agenda_range", task.kind)
        assertSame(request, task.agendaRange)
        assertFalse(task.proposal)
        assertFalse(DailyTask.valid("agenda_range|conflict|2026-12-29|10:00|10:30"))
    }
    @Test fun deniesUnexpectedActionsAndInvalidParameters() {
        for (s in listOf("notice|send","agenda|2027-02-29","mail|send|1|hi","mail|find|0|",
            "mail|read|0|text","mail|read|9|","mail|draft|0|a\nb","event|tomorrowT25:00|Go",
            "reminder|in:0|Go","event|tomorrowT11:30|A|B","notice|read|extra")) assertFalse(s, DailyTask.valid(s))
    }
    @Test fun datesAndMidnight() {
        val now = LocalDateTime.parse("2026-12-31T23:59:30")
        assertEquals("2027-01-01T00:01",DailyTask.parse("reminder|in:1|Test").at(now).toString())
        assertEquals("2027-01-01T08:30",DailyTask.parse("event|tomorrowT08:30|Test").at(now).toString())
        assertTrue(DailyTask.valid("notice|calls"))
    }
    @Test fun noPrivateResultInHistory() {
        val s=MilaSession(true)
        val n=s.begin("Co mnie ominęło?")
        s.event(n,MilaFrame("daily","notice|all"),emptyList())
        s.event(n,MilaFrame("done"),emptyList())
        assertEquals("notice|all",s.command(n)?.value)
        assertTrue(s.played(n))
        assertTrue(s.history.isEmpty())
        assertTrue(runCatching { s.event(s.begin("Test"),MilaFrame("daily","mail|send|1|"),emptyList()) }.isFailure)
    }

    @Test fun contactCommandRequiresFeature101AndNeverBecomesHistory() {
        val request = "contact|lookup|0|Jan Kowalski"
        val frame = MilaFrame("daily", request)
        val old = MilaSession(online = true)
        val oldId = old.begin("Znajdź w kontaktach Jana Kowalskiego")
        assertTrue(runCatching { old.event(oldId, frame, listOf("local")) }.isFailure)
        val current = MilaSession(online = true, extended101 = true)
        val id = current.begin("Znajdź w kontaktach Jana Kowalskiego")
        current.event(id, frame, listOf("local"))
        current.event(id, MilaFrame("done"), listOf("local"))
        assertEquals(request, current.command(id)?.value)
        assertTrue(current.played(id))
        assertTrue(current.history.isEmpty())
    }

    @Test fun contactFrameAcceptsOnlyANameWithExplicitPermission() {
        val name = "Małgorzata Żak-O’Neil"
        val request = "contact|lookup|0|$name"
        val granted = DailyTask.parse(request, contact101 = true)
        assertEquals("contact", granted.kind)
        assertEquals(name, granted.value)
        assertFalse(granted.proposal)
        assertFalse(DailyTask.valid(request, mail101 = true))
        for (invalid in listOf("A", "Jan  Kowalski", " Jan", "Jan ", "Jan42", "Jan٤٢", "Jan|0",
            "Jan\nKowalski", "Jan_Kowalski", "Jan@Kowalski", ".-", "A".repeat(81))) {
            assertFalse(invalid, DailyTask.valid("contact|lookup|0|$invalid", contact101 = true))
        }
        assertFalse(DailyTask.valid("contact|call|0|$name", contact101 = true))
        assertFalse(DailyTask.valid("contact|lookup|1|$name", contact101 = true))
    }
}
