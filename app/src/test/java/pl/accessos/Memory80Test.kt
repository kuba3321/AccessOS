package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Memory80Test {
    private val now = 10000L
    private val off = Snapshot80("0".repeat(32))
    private fun change(s:Snapshot80,op:Edit80)=Core80.apply(s,op,now)
    private val fact=Entry80(name="Spacer",detail="Rano",expiresAt=now+1000)
    private val on get()=change(off,Edit80.Personal(true))

    @Test fun enableDisableAndRestore() {
        assertThrows(IllegalArgumentException::class.java) { change(off,Edit80.Put(fact)) }
        val s=change(change(on,Edit80.Rate(0.9f)),Edit80.Put(fact))
        val disabled=change(s,Edit80.Personal(false))
        val hidden=Core80.visible(disabled,now)
        assertTrue(hidden.entries.isEmpty())
        assertEquals(1f,hidden.rate)
        val restored=change(Core80.decode(Core80.encode(disabled)),Edit80.Personal(true))
        assertThrows(IllegalStateException::class.java){ Core80.visible(s,now-1) }
        assertEquals(s.entries,restored.entries)
        assertEquals(s.rate,restored.rate)
        assertNotEquals(s.revision,restored.revision)
        assertTrue(Core80.visible(s,now+1000).entries.isEmpty())
        assertThrows(IllegalArgumentException::class.java){ Core80.decode(Core80.encode(s)+0.toByte()) }
    }

    @Test fun noSecretsNoStaleEdit() {
        for(text in listOf("PIN","1 2 3 4","A@b.c","a\nB","HAsŁo", "token API", "https://abc.pl","123456")) {
            assertThrows(IllegalArgumentException::class.java) { change(on,Edit80.Put(fact.copy(detail=text))) }
        }
        val s=change(on,Edit80.Put(fact))
        val v1=s.entries.single()
        val revised=change(s,Edit80.Put(v1.copy(detail="Wieczorem")))
        assertThrows(IllegalArgumentException::class.java){ change(revised,Edit80.Put(v1)) }
        assertThrows(IllegalArgumentException::class.java){ Core80.apply(s,Edit80.Put(v1.copy(expiresAt=0L)),now+1000) }
        assertThrows(IllegalArgumentException::class.java){ change(s,Edit80.Rate(Float.NaN)) }
        assertFalse(Core80.apply(s,Edit80.Wipe,now).personal)
    }

    @Test fun expiryAndDeletionRemoveEdges() {
        val s=change(on,Edit80.Put(fact.copy(kind="place")))
        val id=s.entries.first().id
        val linked=change(s,Edit80.Put(fact.copy(related=listOf(id),expiresAt=0L)))
        for (pruned in listOf(Core80.visible(linked,now+1000),change(linked,Edit80.Remove(id)))) {
            assertTrue(pruned.entries.single().related.isEmpty())
            assertEquals(2,pruned.entries.single().version)
            assertNotEquals(linked.revision,pruned.revision)
        }
    }
}
