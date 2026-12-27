package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Identity93Test {
    @Test fun explicitProjectionIsBoundAndSingleUse() {
        val pick=Selection93.entry(Entry80(id="reference",name="Fikcyjna nazwa",kind="place"), 100L)
        assertEquals("place",pick.wire)
        assertFalse(pick.toString().contains("Fikcyjna"))
        assertTrue(pick.send(110L))
        assertFalse(pick.send(111L))
        assertTrue(runCatching { pick.selected("selected|person||") }.isFailure)
        assertTrue(runCatching { pick.selected("remove|place|Fikcyjna|") }.isFailure)
        assertTrue(pick.selected("selected|place||").lookup)
        assertFalse(Selection93.rate(1f, 10).send(121000))
    }
    @Test fun savedProgressDoesNotAuthorizeDeletion() {
        val example=Case83("a".repeat(32),"Kontrola",42L,listOf("b".repeat(64)),listOf(0))
        val before=Cases83.put(byteArrayOf(),example,50)
        val progress=Cases83.put(before,example.copy(completed=1,uncertain=false),60)
        assertTrue(Cases83.progressOnly(before,progress,61))
        assertFalse(Cases83.progressOnly(before,byteArrayOf(),61))
        assertFalse(Cases83.progressOnly(before,byteArrayOf(1,2),61))
    }
    @Test fun lookupMayOnlySelectTheOriginalItem() {
        val one=Entry80(id="a",kind="place",name="A")
        val two=Entry80(id="b",kind="place",name="B")
        val state=Snapshot80("example",personal=true,entries=listOf(one,two))
        val s=Selection93.entry(two,0)
        assertTrue(s.send(1))
        val result=s.selected("selected|place||")
        assertEquals(listOf(two),result.results(state,1))
        assertTrue(runCatching { result.results(state.copy(entries=listOf(one)),1) }.isFailure)
        val session=MilaSession(online=true,selection93=s)
        val id=session.begin("Pytanie")
        session.event(id,MilaFrame("memory","selected|place||"),listOf("local"))
        session.event(id,MilaFrame("done"),listOf("local"))
        assertEquals("memory",session.command(id)?.type)
        assertTrue(runCatching { Request81.parse("selected|place||","Pytanie") }.isFailure)
    }
    @Test fun unknownAndSensitiveActionsNeverBecomeRoutine() {
        assertEquals(Risk93.R4, Policy93.motion("authorize",Decision60.AUTO))
        assertEquals(Risk93.R4, Policy93.motion("click",Decision60.DENY))
        assertEquals(Risk93.R2, Policy93.motion("up",Decision60.AUTO))
        assertTrue(Policy93.fresh(Edit80.Wipe))
        assertFalse(Policy93.fresh(Edit80.Rate(1f)))
    }
}
