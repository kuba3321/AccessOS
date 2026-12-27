package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.BrowseNode106.Kind

class BrowseWithdrawal131Test {
    private val grant = Grant61("org.example.guide","signed",2,"Atlas",Access61.NAV,autoTabs=true)
    private val heading = Item60("n01","Atlas","TextView","heading",Box60(0,0,350,55),emptyList())
    private val bounds = Box60(0,150,360,550)
    private val right = Move60("right","n02")
    private val left = Move60("left","n02")
    private val down = Move60("down","n02")
    private val back = Move60("back")
    private fun observed(v:View60) = Browse106(grant,true).apply { assertTrue(observe(v)) }
    private fun View60.change(id:String,update:(Item60)->Item60) =
        copy(items=items.map { if(it.id==id) update(it) else it })

    private fun card(rev:Long,a:String,b:String,ops:List<String>) = View60(grant.pkg,8,rev,360,760,listOf(
        heading,Item60("n02","","ViewPager","",bounds,ops,pager105=true,browse106=BrowseNode106(Kind.PAGER,5)),
        Item60("n03",a,"TextView","parent=n02",Box60(0,165,350,220),emptyList(),pager105=true),
        Item60("n04",b,"TextView","parent=n02",Box60(0,240,350,300),emptyList(),pager105=true)))
    private val first = card(3,"Lipa","Żółte kwiaty",listOf("right"))
    private val next = card(5,"Brzoza","Biała kora",listOf("left","right"))

    private fun rows(rev:Long,start:Int=0):View60 {
        val names = listOf("Lipa","Klon","Buk","Wierzba","Sosna","Świerk","Grab","Modrzew")
        val root = Item60("n02","","ScrollView","",bounds,if(start==0) listOf("down") else listOf("up","down"))
        val entries = List(4) { i ->
            Item60("n1$i",names[start+i],"View","parent=n02",Box60(0,150+100*i,360,250+100*i),
                listOf("click"),browse106=BrowseNode106(Kind.CELL,7,start+i,names.size))
        }
        return View60(grant.pkg,8,rev,360,760,listOf(heading,root)+entries)
    }

    @Test fun withdrawalRequiresAnotherStableObservationAndDoesNotGrantAReturn() {
        val run = observed(first)
        assertEquals(Decision60.AUTO,run.decision(first,right))
        assertTrue(run.withdrawUnissued(first,next,right))
        assertEquals("Ekran się zmienił. Sprawdzam go ponownie.",run.spokenProgress())
        assertFalse(run.allows(first,right))
        assertFalse(run.allows(next,left))
        assertTrue(run.offer(next,next).items.isEmpty())
        assertTrue(run.observe(next))
        assertFalse(run.allows(next,back))
        assertEquals(0,run.depth)
        assertEquals(0,run.verifiedMoves)
        assertEquals(0,run.verifiedReturns)
        assertNull(run.spokenProgress())
        // A later Android action towards the old screen is the first actual move.
        assertTrue(run.accepted(next,left,100))
        val restored = first.copy(revision=6)
        assertTrue(run.observe(restored))
        assertEquals("Przeszłam na inną stronę.",run.spokenProgress())
        assertEquals(1,run.verifiedMoves)
        assertEquals(0,run.verifiedReturns)
        assertTrue(run.allows(restored,right))
    }

    @Test fun withdrawalIsExplicitSingleUseAndBoundToTheReplacement() {
        assertFalse(observed(first).observe(next))
        for (bad in listOf(next.copy(revision=4),next.copy(window=9),
            next.change("n04") { it.copy(text="Drobne liście") })) {
            val run = observed(first)
            assertTrue(run.withdrawUnissued(first,next,right))
            assertFalse(run.observe(bad))
            assertFalse(run.observe(next))
        }
        val run = observed(first)
        assertTrue(run.withdrawUnissued(first,next,right))
        assertTrue(run.observe(next))
        assertFalse(run.withdrawUnissued(next,first.copy(revision=6),left))
    }

    @Test fun pagerNeedsTheExactOfferRootAndTwoNewPublicLabels() {
        for (bad in listOf(next.copy(revision=3),next.copy(revision=2),first.copy(revision=5),
            next.copy(window=7),next.copy(pkg="org.example.other"),next.copy(width=361),next.copy(dialog=true),
            next.change("n02") { it.copy(ops=listOf("right")) },
            next.change("n02") { it.copy(browse106=BrowseNode106(Kind.PAGER,9)) },
            next.change("n01") { it.copy(text="Rośliny") },next.change("n04") { it.copy(text="Żółte kwiaty") },
            next.change("n03") { it.copy(text="Kod dostępu") },next.change("n03") { it.copy(role="WebView") })) {
            val run = observed(first)
            assertFalse(run.withdrawUnissued(first,bad,right))
            assertFalse(run.withdrawUnissued(first,next,right))
        }
        for (move in listOf(left,back,right.copy(id="n03"),right.copy(value="x"),Move60("done","n03")))
            assertFalse(observed(first).withdrawUnissued(first,next,move))
        assertFalse(observed(first).withdrawUnissued(first.copy(revision=4),next,right))
        assertFalse(observed(first).withdrawUnissued(first.change("n03") { it.copy(text="Dąb") },next,right))
    }

    @Test fun listNeedsRealOverlapAndNoEditorEvenWhenTheFieldIsUnchanged() {
        val before = rows(1)
        val after = rows(2,2)
        val run = observed(before)
        assertTrue(run.withdrawUnissued(before,after,down))
        assertTrue(run.observe(after))
        assertTrue(run.allows(after,Move60("up","n02")))
        assertFalse(run.allows(after,back))
        assertEquals(0,run.verifiedMoves)
        assertEquals(0,run.verifiedReturns)
        for (bad in listOf(rows(2,3),rows(2,4),after.change("n02") { it.copy(ops=listOf("down")) },
            after.change("n11") { it.copy(box=it.box.copy(top=251)) },after.change("n01") { it.copy(text="Las") }))
            assertFalse(observed(before).withdrawUnissued(before,bad,down))
        val field = Item60("n30","Filtr","EditText","editable",Box60(0,590,350,700),listOf("set_text"),editable=true)
        val edited = before.copy(items=before.items+field)
        val editing = observed(edited)
        assertEquals(Browse106.Field.EDITOR,editing.field)
        assertTrue(editing.allows(edited,down))
        assertFalse(editing.withdrawUnissued(edited,after.copy(items=after.items+field),down))
    }

    @Test fun nativeTabNeedsTheRequestedSelectionAndNewContents() {
        fun tabs(v:View60,selected:Int) = v.copy(items=v.items+listOf("Park","Las").mapIndexed { i,name ->
            Item60("n2$i",name,"Tab",if(i==selected) "selected" else "",Box60(i*180,70,i*180+178,130),
                if(i==selected) emptyList() else listOf("click"),externalTab=true)
        })
        val source = tabs(rows(1),0)
        val move = Move60("click","n21")
        val fresh = tabs(rows(2,2),1)
        val run = observed(source)
        assertEquals(Decision60.AUTO,run.decision(source,move))
        assertTrue(run.withdrawUnissued(source,fresh,move))
        assertTrue(run.observe(fresh))
        assertEquals(0,run.verifiedMoves)
        for (bad in listOf(tabs(rows(2),1),tabs(rows(2,2),0)))
            assertFalse(observed(source).withdrawUnissued(source,bad,move))
    }

    @Test fun pendingIssuedAndEvenZeroMotionAttemptsCannotBeWithdrawn() {
        val pending = observed(first)
        assertTrue(pending.accepted(first,right,100))
        assertFalse(pending.withdrawUnissued(first,next,right))
        val issued = observed(first)
        assertTrue(issued.accepted(first,right,100))
        assertTrue(issued.observe(next))
        assertEquals(1,issued.verifiedMoves)
        assertFalse(issued.withdrawUnissued(next,first.copy(revision=6),left))

        val before = rows(1)
        val tried = observed(before)
        assertTrue(tried.accepted(before,down,100))
        tried.scroll(Scroll106.Sample(grant.pkg,8,2,110,bounds,0,900,0))
        assertTrue(tried.observe(rows(2)))
        assertEquals(0,tried.verifiedMoves)
        assertFalse(tried.withdrawUnissued(rows(2),rows(3,2),down))
    }

    @Test fun enteringADetailAndShiftingInsideABranchAreNeverWithdrawals() {
        val source = rows(1)
        val open = Move60("click","n11")
        fun branch(rev:Long,start:Int) = rows(rev,start).change("n01") { it.copy(text="Klon") }
        val detail = branch(2,2)
        assertFalse(observed(source).withdrawUnissued(source,detail,open))
        val run = observed(source)
        assertEquals(Decision60.ASK,run.decision(source,open))
        assertTrue(run.accepted(source,open,100))
        assertTrue(run.observe(detail))
        assertEquals(1,run.depth)
        assertTrue(run.allows(detail,down))
        assertFalse(run.withdrawUnissued(detail,branch(3,4),down))
    }

    @Test fun anActiveApprovedObservationIsRequired() {
        for (run in listOf(Browse106(grant,true),Browse106(grant,false),observed(first).apply { stop() },
            Browse106(grant.copy(network=true),true),Browse106(grant.copy(autoTabs=false),true),
            Browse106(grant.copy(mode=Access61.READ),true)))
            assertFalse(run.withdrawUnissued(first,next,right))
    }

    private fun Browse106.confirm(from:View60,move:Move60,to:View60) {
        assertEquals(Decision60.AUTO,decision(from,move))
        assertTrue(accepted(from,move,100*from.revision))
        assertTrue(observe(to))
    }

    private fun Browse106.withdrawOnce(from:View60,move:Move60,to:View60,confirmed:Int) {
        assertEquals(confirmed,verifiedMoves)
        assertEquals(Decision60.AUTO,decision(from,move))
        assertTrue(withdrawUnissued(from,to,move))
        assertFalse(allows(from,move))
        assertFalse(allows(to,Move60("wait")))
        assertTrue(offer(to,to).items.isEmpty())
        assertTrue(observe(to))
        assertTrue(allows(to,Move60("wait")))
        assertFalse(allows(to,back))
        assertEquals(0,depth)
        assertEquals(confirmed,verifiedMoves)
        assertEquals(0,verifiedReturns)
    }

    @Test fun reservationRejectedBeforeDispatchKeepsOneChargeAndNeedsARealFreshObservation() {
        val run=Runtime60(3,control101=ControlProfile101.STANDARD){0L}
        val browse=observed(first)
        assertTrue(run.observe(first,grant))
        run.sent(first,right)
        assertTrue(run.stale104(first,next,right,1,Dispatch60.STALE))
        assertFalse(run.stale104(first,next,right,1,Dispatch60.STALE))
        browse.withdrawOnce(first,right,next,0)
        assertTrue(run.observe(next,grant))
        assertTrue(run.reobserved(next,browse))
        assertEquals("2.1.0.0.1.0",run.progress70(1,0))
        assertTrue(run.allows(next,right))
        assertEquals(0,browse.verifiedMoves)
        run.sent(next,right)
        assertFalse(run.stale104(next,third,right,2,Dispatch60.STALE))
        assertTrue(run.stale104(next,third,right,1,Dispatch60.STALE))
        assertFalse(browse.withdrawUnissued(next,third,right))
    }

    @Test fun onlyAnUnsentNavigationTicketCanBeRetiredForANewerPublicView() {
        fun reserved()=Runtime60(35,control101=ControlProfile101.STANDARD){0L}.apply {
            assertTrue(observe(first,grant))
            sent(first,right)
        }
        fun Runtime60.discard(status:Dispatch60=Dispatch60.STALE,source:View60=first,
                              fresh:View60=next,move:Move60=right) = stale104(source,fresh,move,1,status)
        for (result in Dispatch60.entries.filterNot { it==Dispatch60.STALE })
            assertFalse(reserved().discard(result))
        assertFalse(reserved().apply { accepted(first,right) }.discard())
        assertFalse(reserved().apply { stop() }.discard())
        assertFalse(reserved().apply { pause() }.discard())
        assertFalse(reserved().discard(move=left))
        assertFalse(reserved().discard(source=first.copy(revision=2)))
        assertFalse(reserved().discard(fresh=first.copy(revision=4)))
        assertFalse(reserved().discard(fresh=next.copy(revision=2)))
        assertFalse(reserved().discard(fresh=next.copy(window=12)))
        assertFalse(reserved().discard(fresh=next.copy(dialog=true)))
        val waiting=Runtime60(35,control101=ControlProfile101.STANDARD){0L}
        assertTrue(waiting.observe(first,grant))
        waiting.sent(first,Move60("wait"))
        assertFalse(waiting.discard(move=Move60("wait")))
    }

    private val third = card(6,"Klon","Klapowane liście",listOf("left","right"))
    private val fourth = card(7,"Buk","Gładka kora",listOf("left","right"))

    @Test fun exactExternalReturnToAPagerEdgeNeedsAFreshChoiceAndConsumesOneRecovery() {
        for(turn in listOf(right,left)) {
            val edge=first.change(turn.id) { it.copy(ops=listOf(turn.op)) }
            val restored=edge.copy(revision=6)
            val run=observed(edge)
            run.confirm(edge,turn,next)
            assertTrue(run.withdrawUnissued(next,restored,turn))
            assertNull(run.restoredMove170(restored))
            assertTrue(run.offer(restored,restored).items.isEmpty())
            assertTrue(run.observe(restored))
            assertEquals(turn,run.restoredMove170(restored,turn))
            assertNull(run.restoredMove170(restored,if(turn==right)left else right))
            assertNull(run.restoredDown166(restored))
            assertNull(run.spokenProgress())
            assertEquals(1,run.verifiedMoves)
            assertEquals(0,run.verifiedReturns)
            assertFalse(run.allows(next,turn))
            assertTrue(run.allows(restored,Move60("done","n03")))
            val current=next.copy(revision=7)
            run.confirm(restored,turn,current)
            assertNull(run.restoredMove170(restored))
            assertEquals(2,run.verifiedMoves)
            assertTrue(run.allows(current,turn))
            assertFalse(run.withdrawUnissued(current,edge.copy(revision=8),turn))
        }
    }

    @Test fun aRestoredPagerPreservesIndexEvidenceAndRejectsChangedOrRetiredObservations() {
        val restored=first.copy(revision=6)
        fun advanced()=observed(first).apply {
            assertTrue(accepted(first,right,100))
            pagerEvent(Browse106.PagerSample(grant.pkg,8,4,110,bounds,1,4))
            assertTrue(observe(next))
        }
        for(bad in listOf(restored.copy(window=9),restored.copy(revision=5),
            restored.change("n03"){it.copy(box=it.box.copy(top=168))})) {
            assertFalse(advanced().withdrawUnissued(next,bad,right))
        }
        val unstable=advanced()
        assertTrue(unstable.withdrawUnissued(next,restored,right))
        assertFalse(unstable.observe(restored.change("n04"){it.copy(text="Kwiaty")}))
        val stopped=advanced()
        stopped.withdrawOnce(next,right,restored,1)
        stopped.stop()
        assertNull(stopped.restoredMove170(restored))
        assertFalse(stopped.allows(restored,right))
        val run=advanced()
        run.withdrawOnce(next,right,restored,1)
        assertTrue(run.accepted(restored,right,600))
        run.pagerEvent(Browse106.PagerSample(grant.pkg,8,7,610,bounds,1,5))
        assertFalse(run.observe(next.copy(revision=7)))
    }

    @Test fun aFreshRootAfterAnUnissuedMoveIsNotAStallOrAReceipt() {
        val run=Runtime60(35,control101=ControlProfile101.STANDARD){0L}
        val browse=observed(first)
        assertTrue(run.observe(first,grant))
        run.sent(first,right)
        run.accepted(first,right)
        browse.confirm(first,right,next)
        assertTrue(run.observe(next,grant))
        assertTrue(run.stale104(next,third,right,1))
        assertTrue(browse.withdrawUnissued(next,third,right))
        assertTrue(run.observe(third,grant))
        assertEquals("2.1.0.1.1.0",run.progress70(1,0))
        assertFalse(run.reobserved(third,browse))
        assertTrue(browse.observe(third))
        assertFalse(run.reobserved(next,browse))
        assertFalse(run.reobserved(third,observed(third)))
        assertTrue(run.reobserved(third,browse))
        assertFalse(run.reobserved(third,browse))
        val offer=browse.offer(third,run.available(third))
        assertEquals(listOf("right"),offer.items.single{it.id==right.id}.ops)
        run.availableOps(third,emptySet(),offer)
        assertEquals("2.1.0.0.1.0",run.progress70(1,0))
        assertEquals(1,browse.verifiedMoves)
        val note=run.history().single { "nie wykonano" in it }
        assertTrue("right" in note && "innej drogi" !in note && "Brzoza" !in note)
        assertFalse(browse.allows(third,left))
        run.sent(third,Move60("wait"))
        assertTrue(run.observe(third,grant))
        assertEquals("2.1.0.1.1.0",run.progress70(1,0))
    }

    @Test fun twoConfirmedPageTurnsCanPrecedeOneUnissuedTurnWithoutAnIndexSample() {
        val run = observed(first)
        run.confirm(first,right,next)
        run.confirm(next,right,third)
        run.withdrawOnce(third,right,fourth,2)
        assertTrue(run.allows(fourth,right))
        val fifth = card(8,"Grab","Gęsta korona",listOf("left"))
        assertFalse(run.withdrawUnissued(fourth,fifth,right))
    }

    @Test fun aNewPageInTheWrongDirectionOrAPreviouslySeenPageCannotReplaceTheSource() {
        val middle = first.change("n02") { it.copy(ops=listOf("left","right")) }
        fun advanced() = observed(middle).apply { confirm(middle,right,next) }
        // Each candidate has two changed labels and the required reverse action.
        assertFalse(advanced().withdrawUnissued(next,third,left))
        assertFalse(advanced().withdrawUnissued(next,middle.copy(revision=6),right))
        val reversed = advanced()
        val restored = middle.copy(revision=6)
        reversed.confirm(next,left,restored)
        assertEquals(1,reversed.verifiedReturns)
        assertFalse(reversed.withdrawUnissued(restored,fourth,left))
        val pending = advanced()
        assertTrue(pending.accepted(next,right,600))
        assertFalse(pending.withdrawUnissued(next,third,right))
    }

    @Test fun anEarlierNativeCountCanVetoAnImpossibleNewPage() {
        val run = observed(first)
        assertTrue(run.accepted(first,right,100))
        run.pagerEvent(Browse106.PagerSample(grant.pkg,8,4,110,bounds,1,3))
        assertTrue(run.observe(next))
        // Only the last page remains, but this candidate still advertises right.
        assertFalse(run.withdrawUnissued(next,third,right))
    }

    @Test fun listReplacementNeedsFreshOverlapEvenAfterAnEarlierMeasuredScroll() {
        val source = rows(1)
        val current = rows(2,1)
        fun advanced() = observed(source).apply {
            assertTrue(accepted(source,down,100))
            scroll(Scroll106.Sample(grant.pkg,8,2,110,bounds,100,400,100))
            assertTrue(observe(current))
        }
        val fresh = rows(3,2)
        val run = advanced()
        run.withdrawOnce(current,down,fresh,1)
        run.confirm(fresh,down,rows(4,3))
        assertEquals(2,run.verifiedMoves)
        assertEquals(0,run.verifiedReturns)
        assertFalse(advanced().withdrawUnissued(current,rows(3,4),down))
        val unstable = advanced()
        assertTrue(unstable.withdrawUnissued(current,fresh,down))
        assertFalse(unstable.observe(rows(4,3)))
    }

    private fun tabs(v:View60,selected:Int) = v.copy(items=v.items+listOf("Park","Las","Ogród").mapIndexed { i,name ->
        Item60("n2$i",name,"Tab",if(i==selected) "selected" else "",Box60(i*120,70,i*120+118,130),
            if(i==selected) emptyList() else listOf("click"),externalTab=true)
    })

    @Test fun aVerifiedTabReturnKeepsOtherSafeChoicesAndNeverReplaysTheWithdrawnSelection() {
        val a=tabs(rows(1),0)
        val b=tabs(rows(2,2),1)
        val restored=a.copy(revision=3)
        val firstChoice=Move60("click","n21")
        val discarded=Move60("click","n22")
        fun advanced()=observed(a).apply { confirm(a,firstChoice,b) }
        val run=advanced()
        run.withdrawOnce(b,discarded,restored,1)
        assertEquals(firstChoice,run.restoredMove170(restored,discarded))
        assertNull(run.restoredMove170(restored,firstChoice))
        assertTrue(run.allows(restored,firstChoice))
        assertTrue(run.allows(restored,discarded))
        assertTrue(run.allows(restored,down))
        assertFalse(run.allows(b,discarded))
        val again=b.copy(revision=4)
        run.confirm(restored,firstChoice,again)
        assertTrue(run.allows(again,discarded))
        assertFalse(run.withdrawUnissued(again,a.copy(revision=5),discarded))
        assertFalse(advanced().withdrawUnissued(b,restored,Move60("click","n20")))
        assertFalse(advanced().withdrawUnissued(b,restored.change("n22"){it.copy(text="Pole")},discarded))
    }

    @Test fun aVerifiedTabCanLeadToAReobservedListWithoutCreditingAStaleScroll() {
        val start = tabs(rows(1,3),0)
        val current = tabs(rows(2),1)
        val shifted = tabs(rows(3,1),1)
        val next = tabs(rows(4,2),1)
        val tab = Move60("click","n21")
        val run = Runtime60(35,control101=ControlProfile101.STANDARD){0L}
        val browse = observed(start)
        assertTrue(run.observe(start,grant))
        run.sent(start,tab)
        run.accepted(start,tab)
        browse.confirm(start,tab,current)
        assertTrue(run.observe(current,grant))
        assertTrue(run.stale104(current,shifted,down,1))
        browse.withdrawOnce(current,down,shifted,1)
        assertTrue(run.observe(shifted,grant))
        assertTrue(run.reobserved(shifted,browse))
        val freshOffer=browse.offer(shifted,run.available(shifted))
        assertEquals(listOf("down"),freshOffer.items.single { it.id==down.id }.ops)
        assertFalse(browse.allows(shifted,Move60("up",down.id)))
        browse.confirm(shifted,down,next)
        assertEquals(2,browse.verifiedMoves)
        val scrolled = observed(start).apply {
            confirm(start,tab,current)
            confirm(current,down,shifted)
        }
        scrolled.withdrawOnce(shifted,down,next,2)
    }

    @Test fun aTabDoesNotAuthorizeChangingListOrDirectionOrReenteringAPreviousSection() {
        val start = tabs(rows(1,3),0)
        val current = tabs(rows(2),1)
        val shifted = tabs(rows(3,1),1)
        fun entered() = observed(start).apply { confirm(start,Move60("click","n21"),current) }
        assertFalse(entered().withdrawUnissued(current,tabs(rows(3,1),2),down))
        assertFalse(entered().withdrawUnissued(current,tabs(rows(3,3),1),down))
        assertFalse(entered().withdrawUnissued(current,shifted.change("n22") { it.copy(text="Park") },down))
        val reversed=entered().apply { confirm(current,down,shifted) }
        assertFalse(reversed.withdrawUnissued(shifted,current.copy(revision=4),Move60("up",down.id)))
        val returned=tabs(rows(3,1),0)
        val again=entered().apply { confirm(current,Move60("click","n20"),returned) }
        assertFalse(again.withdrawUnissued(returned,tabs(rows(4,2),0),down))
        val other=tabs(rows(4),2)
        val mixed=entered().apply {
            confirm(current,down,shifted)
            confirm(shifted,Move60("click","n22"),other)
        }
        assertFalse(mixed.withdrawUnissued(other,tabs(rows(5,1),2),down))
    }

    @Test fun anUnissuedTabSelectionMustContinueWithinTheSameGroup() {
        val start = tabs(rows(1),0)
        val current = tabs(rows(2,2),1)
        val fresh = tabs(rows(3,4),2)
        val move = Move60("click","n22")
        fun advanced() = observed(start).apply { confirm(start,Move60("click","n21"),current) }
        advanced().withdrawOnce(current,move,fresh,1)
        assertFalse(advanced().withdrawUnissued(current,fresh.change("n20") { it.copy(text="Polana") },move))
        assertFalse(advanced().withdrawUnissued(current,tabs(rows(3,2),2),move))
        assertFalse(advanced().withdrawUnissued(current,tabs(rows(3,4),0),Move60("click","n20")))
    }
}
