package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class BrowseAlternative177Test {
    private val grant=Grant61("org.example.guide","signed",2,"Atlas",Access61.NAV)
    private val box=Box60(0,100,360,600)
    private val down=Move60("down","n02")
    private val row=Move60("click","n12")
    private val list=View60(grant.pkg,8,1,360,760,listOf(
        Item60("n01","Katalog","TextView","heading",Box60(0,0,350,60),emptyList()),
        Item60("n02","","ScrollView","",box,listOf("down"))
    )+listOf("Klon","Lipa","Sosna","Grab","Buk").mapIndexed { i,name ->
        Item60("n1$i",name,"View","parent=n02",Box60(0,100+100*i,360,200+100*i),listOf("click"),
            browse106=BrowseNode106(BrowseNode106.Kind.CELL,7,i,8))
    })
    private val fresh=list.copy(revision=2)
    private val zero=Scroll106.Sample(grant.pkg,8,2,110,box,0,900,0)
    private fun pending(v:View60=list,m:Move60=down)=Browse106(grant,true).apply {
        assertTrue(observe(v))
        assertTrue(accepted(v,m,100))
    }

    @Test fun noProgressConsumesTheAttemptButNotTheOtherChoices() {
        for (next in listOf(list.copy(),fresh)) {
            val run=pending()
            if(next.revision==2L)run.scroll(zero)
            assertTrue(run.alternative177(list,next,down,Dispatch60.ACCEPTED))
            assertFalse(run.allows(next,row))
            assertTrue(Controller106.observe(grant,next,run,false,false))
            assertEquals(0,run.verifiedMoves)
            assertEquals(0,run.verifiedReturns)
            assertFalse(run.allows(next,down))
            assertFalse(run.allows(next,Move60("back")))
            assertTrue(run.allows(next,Move60("done",row.id)))
            assertEquals(Decision60.ASK,Controller106.decision(grant,next,row,run,false))
            val offer=Controller106.offer(grant,next,next,run,false,Owner105.Scroll())
            assertTrue(offer.items.single { it.id==down.id }.ops.isEmpty())
            assertEquals(listOf("click"),offer.items.single { it.id==row.id }.ops)
            assertFalse(run.alternative177(list,next,down,Dispatch60.ACCEPTED))
        }
    }

    @Test fun noSubstitutionForAPendingClickStaleViewOrConflictingEvent() {
        for (status in listOf(Dispatch60.STALE,Dispatch60.UNKNOWN,Dispatch60.UNSUPPORTED))
            assertFalse(pending().alternative177(list,fresh,down,status))
        assertFalse(pending(m=row).alternative177(list,fresh,row,Dispatch60.ACCEPTED))
        assertFalse(pending().alternative177(list,fresh,down.copy(id=row.id),Dispatch60.ACCEPTED))
        assertFalse(Browse106(grant,true).apply { observe(list) }.alternative177(list,fresh,down,Dispatch60.ACCEPTED))
        for (other in listOf(fresh.copy(window=3),fresh.copy(revision=0),fresh.copy(dialog=true),
            fresh.copy(items=fresh.items.dropLast(1)),fresh.copy(width=361)))
            assertFalse(pending().alternative177(list,other,down,Dispatch60.ACCEPTED))
        for (event in listOf(null,zero.copy(delta=-1),zero.copy(y=60,delta=60),zero.copy(window=9)))
            assertFalse(pending().apply { scroll(event) }.alternative177(list,fresh,down,Dispatch60.ACCEPTED))
        val hidden=list.copy(items=list.items+Item60("n20","Tytuł","EditText","editable",Box60(0,670,360,750),
            listOf("set_text"),editable=true,emptyEditor=true,editorHint="Tytuł"))
        assertFalse(pending(hidden).alternative177(hidden,hidden.copy(),down,Dispatch60.ACCEPTED))
    }

    @Test fun secondObservationMustStillMatchTheEvidence() {
        val run=pending()
        assertTrue(run.alternative177(list,fresh,down,Dispatch60.ACCEPTED))
        assertFalse(run.observe(fresh.copy(revision=3)))
        val moved=pending()
        assertTrue(moved.alternative177(list,fresh,down,Dispatch60.ACCEPTED))
        moved.scroll(zero.copy(y=30,delta=30))
        assertFalse(moved.observe(fresh))
        assertFalse(moved.allows(fresh,row))
    }

    @Test fun noActionBudgetIsRestoredAndATerminalReadIsStillAvailable() {
        val run=Browse106(grant,true,actions159={1})
        assertTrue(run.observe(list))
        assertTrue(run.accepted(list,down,100))
        assertTrue(run.alternative177(list,fresh,down,Dispatch60.ACCEPTED))
        assertTrue(run.observe(fresh))
        assertFalse(run.allows(fresh,row))
        assertFalse(run.allows(fresh,Move60("wait")))
        assertTrue(run.allows(fresh,Move60("done","n01")))
    }

    @Test fun webAlternativeRequiresALiveGrantAndNoConflictingScroll() {
        val g=grant.copy(network=true)
        val page=View60(g.pkg,8,1,360,760,listOf(
            Item60("n02","","WebView","",box,listOf("up","down")),
            Item60("n03","Pogoda","TextView","parent=n02",Box60(10,200,300,240),emptyList()),
            Item60("n04","Prognoza","View","parent=n02",Box60(10,400,300,440),emptyList())
        ),localOcrVeto=true)
        var live=true
        fun web()=Browse106(g,true,hybrid149=true,webScroll175={live}).apply {
            assertTrue(observe(page))
            assertTrue(accepted(page,down,100))
        }
        val next=page.copy(revision=2)
        val event=web()
        event.webEvent175(g.pkg,8,2,110)
        assertFalse(event.alternative177(page,next,down,Dispatch60.ACCEPTED))
        val revoked=web()
        assertTrue(revoked.alternative177(page,next,down,Dispatch60.ACCEPTED))
        live=false
        assertFalse(revoked.observe(next))
        live=true
        val run=web()
        assertTrue(run.alternative177(page,next,down,Dispatch60.ACCEPTED))
        assertTrue(run.observe(next))
        assertFalse(run.allows(next,down))
        val up=Move60("up",down.id)
        assertTrue(run.accepted(next,up,200))
        assertFalse(run.alternative177(next,next.copy(revision=3),up,Dispatch60.ACCEPTED))
    }
}
