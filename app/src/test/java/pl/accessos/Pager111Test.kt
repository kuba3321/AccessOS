package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Pager111Test {
    private val grant = Grant61("org.example.cards","signed",2,"Atlas",Access61.NAV,autoTabs=true)
    private val right = Move60("right","n02")
    private val left = Move60("left","n02")
    private val bounds = Box60(0,100,480,800)
    private fun page(rev:Long, first:String="Brzoza", second:String="Biała kora",
                     ops:List<String> = listOf("right")) = View60(grant.pkg,7,rev,480,900,listOf(
        Item60("n01","Atlas","TextView","heading",Box60(0,0,350,80),emptyList()),
        Item60("n02","","ViewPager","",bounds,ops,pager105=true,
            browse106=BrowseNode106(BrowseNode106.Kind.PAGER,5)),
        Item60("n03",first,"TextView","parent=n02",Box60(0,110,330,160),emptyList(),pager105=true),
        Item60("n04",second,"TextView","parent=n02",Box60(0,170,330,210),emptyList(),pager105=true),
        Item60("n05","Informacje","Button","parent=n02",Box60(0,230,200,270),listOf("click"),pager105=true),
        Item60("n06","Menu","ImageButton","",Box60(0,810,200,890),listOf("click"))
    ))
    private val start = page(1)
    private val next = page(3,"Lipa","Pachnące kwiaty",listOf("left","right"))
    private fun View60.change(id:String,update:(Item60)->Item60) =
        copy(items=items.map { if(it.id==id) update(it) else it })
    @Test fun hybridReadDoesNotRequireOrGrantTurningPages178() {
        val viewer=grant.copy(autoTabs=false)
        val session=Browse106(viewer,true,hybrid149=true)
        assertTrue(ImageGate104.eligible(Access96.OWNER,viewer,start,hybrid149=true))
        assertTrue(Controller106.observe(viewer,start,session,false,true))
        assertTrue(session.allows(start,Move60("done","n03")))
        assertTrue(session.offer(start,start).items.all { it.ops.isEmpty() })
        assertFalse(session.allows(start,right))
        assertFalse(session.allows(start,Move60("click","n05")))
        assertFalse(Browse106(viewer,true).observe(start))
        assertFalse(Browse106(viewer,true,hybrid149=true).observe(
            start.change("n03") { it.copy(text="Kod jednorazowy 123456") }))
    }

    @Test fun hybridTurn178RequiresIndividualNamedNativeConsent() {
        val scopes=setOf(Owner106.Scope.BROWSE,Owner106.Scope.HYBRID149,Owner106.Scope.VOICE_IMAGE168)
        assertTrue(Owner106.compatible(grant,scopes,false))
        assertFalse(Owner106.compatible(grant,scopes-Owner106.Scope.BROWSE,false))
        assertFalse(Owner106.compatible(grant.copy(network=true),scopes,false))
        assertFalse(Owner106.compatible(grant,scopes+Owner106.Scope.WEB_TABS165,false))
        val session=Browse106(grant,true,hybrid149=true)
        assertTrue(Controller106.observe(grant,start,session,false,true))
        val item=start.items[1]
        assertTrue(Wire60.nativeAction149(item,"right",grant,start))
        assertTrue(session.allows(start,right))
        assertFalse(session.allows(start,Move60("click","n05")))
        assertTrue(session.accepted(start,right,100))
        assertFalse(session.observe(start.copy(revision=2)))
    }

    private fun pending() = Browse106(grant,true).also {
        assertTrue(it.observe(start))
        assertTrue(it.accepted(start,right,100))
    }

    @Test fun explicitGrantAndNativeRootOfferOnlyRealPageDirections() {
        val run=Browse106(grant,true)
        assertTrue(run.observe(start))
        val offered=run.offer(start,start)
        assertEquals(listOf("right"),offered.items.flatMap { it.ops })
        assertEquals(Decision60.AUTO,run.decision(start,right))
        assertFalse(run.allows(start,left))
        for (id in listOf("n05","n06")) assertFalse(run.allows(start,Move60("click",id)))
        assertFalse(run.allows(start.copy(revision=2),right))
        assertFalse(run.allows(start,right.copy(id="n03")))
        assertFalse(run.allows(start,right.copy(value="force")))
        assertFalse(run.allows(start,Move60("back")))
        assertTrue(run.offer(start,start.change("n02"){it.copy(ops=emptyList())}).items.all { it.ops.isEmpty() })
        for (blocked in listOf(Browse106(grant,false),Browse106(grant.copy(autoTabs=false),true),
            Browse106(grant.copy(network=true),true),Browse106(grant.copy(mode=Access61.READ),true))) {
            assertFalse(blocked.observe(start))
            assertFalse(blocked.allows(start,right))
        }
    }

    @Test fun sameRootNewContentsAndExactReturnRetireTheOriginalMove() {
        val run=pending()
        assertFalse(run.allows(start,right))
        assertTrue(run.observe(next))
        assertTrue(run.allows(next,Move60("done","n04")))
        assertTrue(run.accepted(next,left,250))
        val home=page(5)
        assertTrue(run.observe(home))
        assertEquals(2,run.verifiedMoves)
        assertEquals(1,run.verifiedReturns)
        assertFalse(run.allows(home,right))
        run.stop()
        assertFalse(run.observe(home))
        val wrong=pending()
        assertTrue(wrong.observe(next))
        assertTrue(wrong.accepted(next,left,250))
        assertFalse(wrong.observe(page(5,"Dąb","Duże liście")))
    }

    @Test fun noRoleGuessingMixedActionsOrUnrelatedContents() {
        for (bad in listOf(start.copy(dialog=true),start.change("n02"){it.copy(browse106=null)},
            start.change("n02"){it.copy(pager105=false)},start.change("n02"){it.copy(ops=listOf("right","click"))},
            start.change("n03"){it.copy(state="parent=n01")},start.change("n03"){it.copy(role="WebView")},
            start.change("n04"){it.copy(editable=true)},start.change("n04"){it.copy(ops=listOf("toggle"))},
            start.change("n05"){it.copy(role="ViewPager")})) {
            assertFalse(Browse106(grant,true).observe(bad))
        }
        for (bad in listOf(next.copy(window=9),next.copy(revision=1),start.copy(revision=3),
            next.change("n01"){it.copy(text="Inna aplikacja")},next.change("n02"){it.copy(ops=listOf("right"))},
            next.change("n03"){it.copy(text="Brzoza")},next.change("n02"){it.copy(box=bounds.copy(bottom=790))})) {
            val run=pending()
            assertFalse(run.observe(bad))
            assertEquals(0,run.verifiedMoves)
            assertFalse(run.observe(next))
        }
    }

    @Test fun aContradictoryOrStaleAndroidEventCannotBeOverruledByTheTree() {
        val sample=Browse106.PagerSample(grant.pkg,7,2,130,bounds,1,3)
        val valid=pending()
        valid.pagerEvent(sample)
        assertTrue(valid.observe(next))
        for (bad in listOf(null,sample.copy(at=90),sample.copy(window=9),sample.copy(revision=1),
            sample.copy(revision=4),sample.copy(index=2),sample.copy(count=2),sample.copy(box=bounds.copy(top=101)))) {
            val run=pending()
            run.pagerEvent(bad)
            assertFalse(run.observe(next))
        }
    }
}
