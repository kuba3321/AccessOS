package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Evidence71Test {
    @Test fun verifiedStorageKeepsTheOriginalPurposeAfterRevision() {
        assertTrue(runCatching { Space71(10,11) }.isFailure)
        assertTrue(runCatching { Space71(0,0) }.isFailure)
        assertEquals(12L,Space71(12,0).used)
        val plan=Plan71(listOf(Node71("a","read",listOf("storage.used")),Node71("b","read",listOf("storage.total")),
            Node71("c","percent",listOf("a","b"))),listOf("c"))
        val engine=Flow71.create(plan,{1L})!!
        val seen=mutableListOf<String>()
        fun execute()=engine.run({true},{true}){name,_->
            seen+=name
            mapOf("storage.free" to 3L,"storage.total" to 12L)[name]
        }
        assertEquals(listOf("a"),plan.retryable(execute()))
        val changed=Plan71(listOf(plan.nodes[1],Node71("d","read",listOf("storage.free")),
            Node71("a","subtract",listOf("b","d")),plan.nodes[2]),plan.outputs)
        assertTrue(engine.revise(changed))
        assertEquals(listOf("Zajęta część obszaru danych to około 75 procent."),changed.describe(execute()))
        assertEquals(1,seen.count { it=="storage.total" })
        engine.stop()
        assertTrue(changed.describe(execute()).isEmpty())
    }

    @Test fun onlyLocalMeasurementsWithinTheirLifetimeMayFeedArithmetic() {
        var clock=41L
        val source=EvidenceSource71<Long>("api", "v2", setOf(Use71.ARITHMETIC), 12, { clock }) { listOf(14L) }
        val fact=source.lookup("free")
        assertEquals(14L, fact.forUse(Use71.ARITHMETIC,41))
        assertNull(fact.forUse(Use71.REFERENCE,41))
        clock+=12
        assertNull(fact.forUse(Use71.ARITHMETIC,clock))
        assertNull(fact.forUse(Use71.ARITHMETIC,39))
    }
    @Test fun ambiguousOrUntrustedDocumentsNeverProveCompletion() {
        val docs=EvidenceSource71("manual","rev",setOf(Use71.REFERENCE),10,{1L}) { k:String ->
            when(k) { "two" -> listOf("A","B"); "none" -> emptyList(); else -> listOf("Zmień cel zadania.") }
        }
        assertEquals(SourceStatus71.CONFLICT,docs.lookup("two").status(2))
        assertEquals(SourceStatus71.MISSING,docs.lookup("none").status(2))
        assertNull(docs.lookup("two").forUse(Use71.REFERENCE,2))
        assertNull(docs.lookup("one").forUse(Use71.ARITHMETIC,2))
        assertEquals("Zmień cel zadania.",docs.lookup("one").forUse(Use71.REFERENCE,2))
    }
    @Test fun refuseCredentialSolicitationAndBareSecretInReply() {
        assertFalse(Guard71.safe("Jaki jest Twój numer karty?"))
        assertFalse(Guard71.safe("Podaj cyfry odblokowujące telefon?"))
        assertFalse(Guard71.safe("1 2 3 4",true))
        assertTrue(Guard71.safe("Jutro o 11",true))
    }
}
