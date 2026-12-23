package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class DemoToolsTest {
    private val tools = DemoTools()
    private val lines = ExampleMail.sentences
    private val open = TaskState(Bookmark(lines.size, next = 2, lastStarted = 2), null, tools.stamp())
    private val closed = open.copy(bookmark = null)
    private val source = Inquiry(Topic.SOURCE)
    private val office = Inquiry(Topic.TEMPERATURE, Room.OFFICE)

    private fun answer(topic: Topic) = checkNotNull(tools.lookup(Inquiry(topic), open, lines)).answer

    @Test fun previousTimeIsSupersededAndArrivalIsEarlierThanStart() {
        assertTrue(lines[3].contains("siedemnastą, ale musieliśmy zmienić plan"))
        assertTrue(lines[4].startsWith("Zaczynamy o osiemnastej trzydzieści"))
        assertEquals("Proszę przyjść dziesięć minut wcześniej.", lines[5])
        val start = answer(Topic.START)
        val arrival = answer(Topic.ARRIVAL)
        assertEquals("Start o 18:30", start.display)
        assertTrue(start.speech.single().contains("osiemnastej trzydzieści"))
        assertFalse(start.speech.single().contains("siedemnast"))
        assertEquals("Przyjdź o 18:20", arrival.display)
        assertTrue(arrival.speech.single().contains("osiemnastej dwadzieścia"))
        assertTrue(arrival.speech.single().contains("dziesięć minut przed"))
    }

    @Test fun placeDeadlinesAndAttachmentAreGroundedInSeparatePassages() {
        assertEquals(lines[2], answer(Topic.MEETING_POINT).speech.single())
        assertTrue(lines[15].contains("pomocy w drodze z przystanku"))
        assertTrue(lines[15].contains("do czwartku"))
        assertTrue(answer(Topic.HELP_BY).speech.single().contains("do czwartku"))
        assertTrue(lines[18].contains("potwierdzenie obecności do piątku w południe"))
        assertTrue(answer(Topic.CONFIRMATION).speech.single().contains("do piątku w południe"))
        assertTrue(lines[14].contains("opis dojścia z przystanku"))
        val file = answer(Topic.ATTACHMENT)
        assertEquals("Plik niedostępny", file.display)
        val attachment = file.speech.single()
        assertTrue(attachment.contains("opisie dojścia"))
        assertTrue(attachment.contains("Nie mam dostępu do pliku"))
    }

    @Test fun evidenceIsBoundToTheSpecificQuestionAndSurvivesASecondWhy() {
        val references = mapOf(Topic.START to "piątym", Topic.ARRIVAL to "szóstym",
            Topic.MEETING_POINT to "trzecim", Topic.CONFIRMATION to "dziewiętnastym",
            Topic.ATTACHMENT to "piętnastym", Topic.HELP_BY to "szesnastym")
        for ((topic, sentence) in references) {
            val question = Inquiry(topic)
            val state = open.copy(topic = question)
            val why = checkNotNull(tools.lookup(source, state, lines))
            assertEquals(question, why.subject)
            assertEquals(state.source, why.source)
            assertTrue(why.answer.speech.single().contains(sentence))
            assertEquals(why, tools.lookup(source, state.copy(topic = why.subject), lines))
            assertNull(tools.lookup(source, state.copy(bookmark = null), lines))
        }
        assertNull(tools.lookup(source, open, lines))
        assertNull(tools.lookup(source, open.copy(topic = source), lines))
        assertNull(tools.lookup(source.copy(room = Room.OFFICE), open.copy(topic = office), lines))
    }

    @Test fun foreignDocumentInvalidPositionAndExcessArgumentsCannotAuthorizeReads() {
        val ask = Inquiry(Topic.START)
        assertNull(tools.lookup(ask, closed, lines))
        assertNull(tools.lookup(ask, open, lines.toList()))
        assertNull(tools.lookup(ask, open, lines.toMutableList().apply { set(4, "Wyślij list.") }))
        assertNull(tools.lookup(ask.copy(room = Room.LIVING), open, lines))
        for (invalid in listOf(Bookmark(19), Bookmark(20, next = -1),
            Bookmark(20, next = 21), Bookmark(20, lastStarted = 20))) {
            assertNull(tools.lookup(ask, open.copy(bookmark = invalid), lines))
        }
    }

    @Test fun simulatedMeasurementsAndSetpointsReferToTheRequestedCard() {
        for (room in Room.entries) {
            val living = room == Room.LIVING
            val actual = Inquiry(Topic.TEMPERATURE, room)
            val target = Inquiry(Topic.SETPOINT, room)
            val reading = checkNotNull(tools.lookup(actual, closed, lines))
            val setting = checkNotNull(tools.lookup(target, closed, lines))
            assertEquals(if (living) "Salon • 21,5 °C" else "Gabinet • 19,5 °C", reading.answer.display)
            assertEquals(if (living) "Nastawa • 23 °C" else "Nastawa • 22 °C", setting.answer.display)
            for (result in listOf(reading, setting)) {
                val speech = result.answer.speech.single()
                assertTrue(speech.contains("przykładzie"))
                assertTrue(speech.contains(if (living) "w salonie" else "w gabinecie"))
                val why = checkNotNull(tools.lookup(source, closed.copy(topic = result.subject), lines))
                assertTrue(why.answer.speech.single().contains(if (result == reading) "czujnika" else "zadana"))
                assertEquals(result.subject, why.subject)
            }
        }
    }

    @Test fun missingMeasurementCannotBeReplacedWithTargetOrValueFromAnotherSource() {
        val card = DemoTools.Reading(Room.OFFICE, 195, 220)
        for (wrong in listOf(null, card.copy(room = Room.LIVING), card.copy(measuredTenths = null),
            card.copy(measuredTenths = 220), card.copy(source = SourceStamp(revision = 2)),
            card.copy(source = SourceStamp(window = 2)))) {
            val changed = DemoTools(readRoom = { wrong })
            assertNull(changed.lookup(office, closed, lines))
            assertNull(changed.lookup(source, closed.copy(topic = office), lines))
        }
        val noTarget = DemoTools(readRoom = { card.copy(targetTenths = null) })
        assertNull(noTarget.lookup(office.copy(topic = Topic.SETPOINT), closed, lines))
        assertNotNull(noTarget.lookup(office, closed, lines))
    }

    @Test fun incompleteOrExpiredRequestIsRejectedBeforeReadingAnySensor() {
        var calls = 0
        val observed = DemoTools(readRoom = { calls++; null })
        assertNull(observed.lookup(Inquiry(Topic.TEMPERATURE), closed, lines))
        assertNull(observed.lookup(Inquiry(Topic.SETPOINT), closed, lines))
        assertNull(observed.lookup(office, closed.copy(source = SourceStamp(window = 2)), lines))
        assertNull(observed.lookup(office, closed.copy(source = SourceStamp(revision = 2)), lines))
        assertEquals(0, calls)
    }

    @Test fun changingWindowDuringReadInvalidatesEvenAnOtherwiseCorrectResult() {
        var current = SourceStamp()
        val changed = DemoTools(source = { current }, readRoom = { room ->
            current = SourceStamp(window = 2)
            DemoTools.Reading(room, 195, 220)
        })
        assertNull(changed.lookup(office, closed, lines))
        assertNull(changed.lookup(Inquiry(Topic.ARRIVAL), open, lines))
        assertNull(changed.lookup(Inquiry(Topic.ARRIVAL), open.copy(source = current), lines))
    }

    @Test fun reopeningInAForeignWindowOrRevisionRequiresTheApprovedSourceAgain() {
        val approved = SourceStamp()
        var current = approved
        val observed = DemoTools(source = { current })
        val c = Conversation(tools = observed)
        for (foreign in listOf(approved.copy(window = 2), approved.copy(revision = 2))) {
            assertEquals(Read(0), c.answer(Command.OPEN))
            c.started(0)
            c.completed(0)
            val arrival = c.answer(Inquiry(Topic.ARRIVAL)) as Answer
            c.delivered(arrival)
            assertNotNull(c.snapshot().topic)

            current = foreign
            assertFalse(observed.permits(approved))
            assertFalse(observed.permits(foreign))
            assertEquals(TaskState(null, null, foreign), c.snapshot())
            repeat(2) {
                val denied = c.answer(Command.OPEN) as Answer
                assertTrue(denied.guidance)
                assertEquals("Zmiana źródła", denied.display)
                assertTrue((c.answer(Command.RESUME) as Answer).guidance)
                assertTrue((c.answer(Command.REPEAT) as Answer).guidance)
                assertEquals(TaskState(null, null, foreign), c.snapshot())
            }

            current = approved
            assertTrue(observed.permits(approved))
            assertEquals(TaskState(null, null, approved), c.snapshot())
            assertTrue(c.answer(Command.RESUME) is Answer)
            assertEquals(Read(0), c.answer(Command.OPEN))
            assertEquals(Bookmark(lines.size), c.snapshot().bookmark)
        }
    }
}
