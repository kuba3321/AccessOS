package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Request81Test {
    private val now = 10000L
    private val state=Snapshot80("c".repeat(32),personal=true,entries=listOf(
        Entry80("a".repeat(32),1,"place","Kuchnia",aliases=listOf("Kącik"),changedAt=1),
        Entry80("b".repeat(32),1,"device","Eos","Lampka",related=listOf("a".repeat(32)),changedAt=2)))
    @Test fun lookupByRelationCannotMutate() {
        val q=Request81.parse("lookup|device||Kącik","Co mam w kuchni?")
        assertEquals("Eos",q.results(state,now).single().name)
        assertThrows(IllegalArgumentException::class.java){q.change(state,now)}
        assertThrows(IllegalArgumentException::class.java){Request81.parse("lookup|any||","Co to?")}
    }
    @Test fun changesRequireGroundedTextAndUniqueTarget() {
        val q=Request81.parse("update|device|Eos|Duża lampka","Zmień Eos na dużą lampkę. Duża lampka.")
        val op=q.change(state,now) as Edit80.Put
        assertThrows(IllegalArgumentException::class.java){
            Request81.parse("remove|person|Ewa|","Usuń Ewańska")
        }
        assertFalse(Core80.allowed("Zapamiętaj klucz API próba"))
        assertEquals("Lampka",state.entries.last().detail)
        assertEquals("Duża lampka",op.entry.detail)
        assertEquals(state.entries.last().related,op.entry.related)
        val ambiguous=state.copy(entries=state.entries+state.entries.last().copy(id="d".repeat(32)))
        assertNull(q.change(ambiguous,now))
        assertNull(q.change(state.copy(personal=false),now))
        for(value in listOf("create|fact|Kot|wymyślone","remove|place|Kot|dane","remove|device|Eos|","lookup|device|PIN|","remove|any|Kot|","create|fact|Kot|a|b")){
            assertThrows(IllegalArgumentException::class.java){Request81.parse(value,"Kot")}
        }
    }
    @Test fun sessionKeepsLookupOutOfHistoryAndCancelsLateWork() {
        val session=MilaSession(online=true)
        val frame=MilaFrame("memory","lookup|device||Kuchnia")
        val id=session.begin("Jakie urządzenie jest w kuchni?")
        session.event(id,frame,listOf("local"))
        assertNull(session.command(id))
        session.event(id,MilaFrame("done"),listOf("local"))
        assertSame(frame,session.command(id))
        assertTrue(session.played(id))
        assertTrue(session.takeContext().isEmpty())
        val cut=session.begin("Sprawdź jeszcze raz")
        session.close()
        session.event(cut,frame,listOf("local"))
        session.event(cut,MilaFrame("done"),listOf("local"))
        assertNull(session.command(cut))
        assertEquals("Snapshot80(private)",state.toString())
    }

    @Test fun singleUseAndExpiry() {
        val box=Handoff81<String>()
        val first=box.issue("a",now)
        val second=box.issue("b",now)
        assertNull(box.take(first,now))
        assertEquals("b",box.take(second,now))
        assertNull(box.take(second,now))
        assertNull(box.take(box.issue("c",now),now+30000))
        assertNull(box.take(box.issue("d",now),now-1))
    }
}
