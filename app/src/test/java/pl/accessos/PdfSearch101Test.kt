package pl.accessos

import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class PdfSearch101Test {
    private var active=true
    private val zone=ZoneId.of("Europe/Warsaw")

    @Test fun literalQuestionHasExactSourceAndAllowsMoreContextWithoutLeakingTheNextPage() {
        val page=MailFragment101.page(6,70,"Wstęp. "+"x".repeat(90)+" Bilet 11.02.2028. "+"z".repeat(90)+" Koniec.",false){active}
        val hit=page.hits("bilet").single()
        assertTrue(hit.quote.contains("PDF") && hit.quote.contains("6 z 70") && hit.quote.contains("11.02.2028"))
        assertFalse(hit.quote.contains("Koniec.") || hit.quote.contains("Gmail"))
        assertTrue(checkNotNull(hit.context()).contains("Koniec."))
        assertTrue(page.hits(".*").isEmpty())
        val proposal=checkNotNull(page.prepare(0,"09:00","10:00",zone,0))
        assertTrue(proposal.played(true))
        assertFalse(proposal.notice.contains("Bilet"))
        active=false
        assertNull(hit.context())
        assertNull(proposal.consume(zone,10,true))
        assertTrue(page.hits("Bilet").isEmpty())
    }

    @Test fun recognitionNeverMakesAnUnverifiedDateEligible() {
        val page=MailFragment101.page(1,1,"Dzień 11.02.2028",true){active}
        assertTrue(checkNotNull(page.lookup("Dzień")).contains("skan"))
        assertTrue(page.dates().isEmpty())
        assertNull(page.prepare(0,"09:00","10:00",zone,0))
    }

    @Test fun onlyFivePagesPerActionNoOcrAndNoDuplicateCallbacks() {
        val pages=mutableListOf<Int>()
        val batches=mutableListOf<PdfSearch101.Batch>()
        fun run(page:Int) {
            PdfSearch101.search("bilet",page,8,{active},{n,reply ->
                pages+=n
                reply(when(n){ 2->""; 4,7->"Bilet. Kup teraz."; else->"Inne" },8)
                reply("Bilet",8)
            }) { batches+=it }
        }
        run(1)
        assertEquals((1..5).toList(),pages)
        val first=batches.single()
        assertEquals(listOf(2),first.empty)
        assertEquals(4,first.matches.single().page)
        assertTrue(first.matches.single().quote.contains("4 z 8"))
        assertEquals(6,first.next)
        run(checkNotNull(first.next))
        assertEquals((1..8).toList(),pages)
        assertEquals(7,batches.last().matches.single().page)
        assertNull(batches.last().next)
    }

    @Test fun stopSuppressesCallbacksAndRevisionFailureDropsPartialAnswers() {
        var reply:((String?,Int)->Unit)?=null
        PdfSearch101.search("bilet",1,15,{active},{_,callback -> reply=callback }) { fail() }
        active=false
        checkNotNull(reply)("Bilet",15)
        active=true
        var batch:PdfSearch101.Batch?=null
        PdfSearch101.search("bilet",1,15,{active},{n,callback ->
            if(n==1)callback("Bilet",15) else callback(null,0)
        }) { batch=it }
        assertTrue(checkNotNull(batch).failed)
        assertTrue(checkNotNull(batch).matches.isEmpty())
        assertNull(checkNotNull(batch).next)
    }
}
