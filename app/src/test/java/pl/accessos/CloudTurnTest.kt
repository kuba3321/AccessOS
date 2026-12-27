package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class CloudTurnTest {
    private val voices = listOf("local","ada")

    @Test fun offlineGrammarCannotInterceptOrRetryAnOnlineCorrection() {
        val cloud = MilaSession(online = true, extended101 = true)
        val q = "Która jest godzina, nie, poprawka, jaki mam model telefonu?"
        val turn = cloud.begin(q)
        assertThrows(IllegalStateException::class.java) { cloud.offlineDecision(turn, voices) }
        cloud.event(turn, MilaFrame("plan","now.model"), voices)
        cloud.event(turn, MilaFrame("done"), voices)
        assertTrue(cloud.played(turn))
        assertEquals(q, cloud.history.single().user)
        val local = MilaSession()
        val old = local.begin("Która jest?")
        assertEquals("time", local.offlineDecision(old, voices).value)
        local.interrupt()
        assertThrows(IllegalStateException::class.java) { local.offlineDecision(old, voices) }
    }

    @Test fun onlyCompletedPlansEnterHistoryAndNoValuesDo() {
        val chat = MilaSession(online = true)
        val q = "Pomyliłem się, chodziło mi o to, czy starczy mi prądu i czy kabel w ogóle coś daje."
        assertNull(MilaLanguage.offline(q))
        val id = chat.begin(q)
        val steps = "now.battery,now.charging"
        chat.event(id,MilaFrame("plan",steps),voices)
        assertNull(chat.command(id))
        assertTrue(chat.history.isEmpty())
        chat.event(id,MilaFrame("done"),voices)
        assertEquals(steps,chat.command(id)!!.value)
        assertTrue(chat.played(id))
        assertEquals(q,chat.history.single().user)
        assertEquals("[plan:$steps]",chat.history.single().answer)
        val next = chat.begin("A na samym początku?")
        chat.event(next,MilaFrame("plan","first.battery"),voices)
        chat.event(next,MilaFrame("done"),voices)
        chat.interrupt()
        assertFalse(chat.played(next))
        assertEquals(1,chat.history.size)
        chat.close()
        assertTrue(chat.history.isEmpty())
    }

    @Test fun noWritesUnknownDataOrLegacyBypass() {
        val chat = MilaSession(online = true)
        val id = chat.begin("Co z tym?")
        for (frame in listOf(MilaFrame("read","battery"), MilaFrame("voice","ada"),MilaFrame("end"),
            MilaFrame("plan","now.contacts"),MilaFrame("plan","now.battery,send.message"),
            MilaFrame("plan","now.time,now.time"),MilaFrame("plan","now.time,now.date,now.media,now.ring"))) {
            assertThrows(IllegalArgumentException::class.java) { chat.event(id,frame,voices) }
        }
        val offline = MilaSession()
        assertThrows(IllegalArgumentException::class.java) {
            offline.event(offline.begin("A teraz?"),MilaFrame("plan","now.time"),voices)
        }
    }

    @Test fun legitimateClarificationWorksForAmbiguousPhoneQuestion() {
        val chat = MilaSession(online = true)
        val id = chat.begin("Co z głośnością?")
        val clarify = "Chodzi o dzwonek czy o muzykę?"
        assertEquals(clarify,chat.event(id,MilaFrame("say",clarify),voices))
        assertThrows(IllegalArgumentException::class.java) { chat.event(id,MilaFrame("plan","now.media"),voices) }
        chat.event(id,MilaFrame("done"),voices)
        assertTrue(chat.played(id))
        assertEquals(clarify,chat.history.single().answer)
    }

    @Test fun timeoutDoesNotInventAReadInContext() {
        val chat=MilaSession(online=true)
        val id=chat.begin("A czy to dużo?")
        chat.event(id,MilaFrame("plan","last.storage"),voices)
        chat.event(id,MilaFrame("done"),voices)
        assertTrue(chat.played(id, remember=false))
        assertTrue(chat.history.isEmpty())
    }

    @Test fun unsupportedControlDegradesToRefusalInsteadOfClosingTheChannel() {
        val chat = MilaSession(online = true)
        val id = chat.begin("Czy mogłabyś opowiedzieć o głosie Ady?")
        val safe = chat.checkedControl(id, MilaFrame("voice","ada"),voices)
        assertEquals("refuse",safe.type)
        chat.event(id,safe,voices)
        chat.event(id,MilaFrame("done"),voices)
        assertTrue(chat.played(id))
        assertTrue(chat.history.isEmpty())
        val next = chat.begin("Ustaw głos na Adę")
        assertEquals("voice",chat.checkedControl(next,MilaFrame("voice","ada"),voices).type)
        assertEquals("refuse",chat.checkedControl(next,MilaFrame("end"),voices).type)
    }
}
