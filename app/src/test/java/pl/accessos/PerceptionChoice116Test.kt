package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PerceptionChoice116Test {
    private val page=View60("org.example.canvas",2,4,400,200,emptyList())
    private val grant=Grant61(page.pkg,"signed",1,"Plansza",Access61.VISUAL)
    private val goal="Sprawdź położenie wskaźnika."
    private val choices=linkedSetOf("read_local","vision")

    @Test fun anEmptyTreeOffersARequestForConsentButNotTheFrameOrAGesture() {
        var current=true
        val run=Runtime60(control101=ControlProfile101.STANDARD){0L}
        assertTrue(run.observe(page,grant))
        assertTrue(run.offerLocal106(Access96.DEV,page,goal){current})
        assertEquals(choices,run.availableOps(page,choices))
        assertFalse(run.allows(page, Move60("tap", box=Box60(90,60,220,110))))
        assertTrue(run.allows(page, Move60("read_local")))
        assertTrue(run.allows(page, Move60("vision")))
        current=false
        assertFalse(run.allows(page, Move60("vision")))
        assertFalse(run.allows(page, Move60("read_local")))
    }

    @Test fun ownerCanAskForAnImageOnlyWithBothLiveGrantsAndAFreeStep() {
        val owner=grant.copy(mode=Access61.NAV)
        val run=Runtime60(control101=ControlProfile101.STANDARD){0L}
        var local=true
        var image=true
        assertTrue(run.observe(page,owner))
        assertTrue(run.offerLocal106(Access96.OWNER,page,goal,{image}){local})
        assertEquals(choices,run.availableOps(page,choices))
        assertFalse(run.allows(page,Move60("tap",box=Box60(90,60,220,110))))
        image=false
        assertEquals(setOf("read_local"),run.availableOps(page,choices))
        assertTrue(run.allows(page,Move60("read_local")))
        local=false
        image=true
        assertFalse(run.allows(page,Move60("vision")))
        assertFalse(run.allows(page,Move60("read_local")))
    }

    @Test fun localOwnerConsentAloneDoesNotExposeVisionOrPermitAnImplicitSecondPhoto() {
        val owner=grant.copy(mode=Access61.NAV)
        val run=Runtime60(control101=ControlProfile101.STANDARD){0L}
        assertTrue(run.observe(page,owner))
        assertTrue(run.offerLocal106(Access96.OWNER,page,goal){true})
        assertFalse(run.allows(page,Move60("vision")))
        val once=Runtime60(control101=ControlProfile101.STANDARD){0L}
        assertTrue(once.observe(page,owner))
        assertTrue(once.offerLocal106(Access96.OWNER,page,goal,{true}){true})
        once.sent(page,Move60("vision"))
        assertTrue(once.observe(page,owner))
        assertFalse(once.allows(page,Move60("vision")))
        assertFalse(once.offerLocal106(Access96.OWNER,page,goal,{true}){true})
    }

    @Test fun onlyDualConsentExplainsAChoiceAndNeverPromisesAnUploadAfterLocalApproval() {
        val both=Owner106.Choice(Access61.NAV,scopes=setOf(Owner106.Scope.LOCAL_READ,Owner106.Scope.IMAGE))
        assertTrue(both.notice("OpenAI").contains("Zgoda na odczyt lokalny nie pozwala wysłać obrazu"))
        assertFalse(both.notice("OpenAI",true).contains("zapyta o wysłanie"))
        assertFalse(both.copy(scopes=setOf(Owner106.Scope.LOCAL_READ)).notice("OpenAI").contains("wysłanie"))
    }

    @Test fun onlyExplicitVisualGrantMayExposeBothRequestsWithoutSendingPixels(){
        fun allowed(g:Grant61,ops:Set<String>)=runCatching {
            Wire60.projected106(goal,page,g,null,ops,true,null,true)
        }.getOrNull()
        assertEquals(choices.toList(),allowed(grant,choices))
        assertNull(allowed(grant.copy(mode=Access61.NAV),choices))
        assertNull(allowed(grant.copy(network=true),choices))
        assertNull(allowed(grant,choices+"tap"))
    }
}
