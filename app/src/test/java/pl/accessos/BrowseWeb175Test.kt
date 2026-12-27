package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class BrowseWeb175Test {
    private val grant=Grant61("org.example.guide","signed",2,"Atlas",Access61.NAV,network=true)
    private val down=Move60("down","n01")
    private val up=Move60("up","n01")
    private fun page(rev:Long=1, shift:Int=0, ops:List<String> = listOf("down")):View60 {
        val host=Item60("n01","","WebView","",Box60(0,0,400,700),ops)
        val a=Item60("n02","Pogoda","TextView","parent=n01",Box60(10,200-shift,300,240-shift),emptyList())
        val b=Item60("n03","Prognoza","View","parent=n01",Box60(10,400-shift,300,440-shift),emptyList())
        return View60(grant.pkg,3,rev,400,700,listOf(host,a,b),localOcrVeto=true)
    }
    private fun View60.change(index:Int, edit:(Item60)->Item60) =
        copy(items=items.mapIndexed { i,item -> if (i==index) edit(item) else item })
    private fun browse(live:()->Boolean={true})=Browse106(grant,true,hybrid149=true,webScroll175=live)
    private val first=page()
    private val next=page(2,80,listOf("up","down"))

    @Test fun liveScopeAndExactHostAreRequiredAtEveryBoundary() {
        var live=true
        val run=browse { live }
        fun offer()=Controller106.offer(grant,first,first,run,false,Owner105.Scroll())
        assertTrue(Controller106.observe(grant,first,run,false,true))
        assertEquals(listOf("down"),offer().items.single { it.id=="n01" }.ops)
        assertEquals(Decision60.AUTO,Controller106.decision(grant,first,down,run,false))
        for (m in listOf(up,Move60("click","n01"),down.copy(id="n02"),down.copy(value="x")))
            assertEquals(Decision60.DENY,run.decision(first,m))
        live=false
        assertTrue(offer().items.all { it.ops.isEmpty() })
        assertFalse(run.accepted(first,down,100))
        for (old in listOf(Browse106(grant,true,true),Browse106(grant,true,false),
            Browse106(grant,true,hybrid149=false,webScroll175={true}))) {
            old.observe(first)
            assertFalse(old.allows(first,down))
        }
    }

    @Test fun twoMovingLabelsAllowAnotherDecisionWithoutAuthorisingAReplay() {
        val run=browse()
        assertTrue(run.observe(first))
        assertTrue(run.accepted(first,down,100))
        assertFalse(run.allows(next,down))
        assertTrue(run.observe(next))
        assertEquals(1,run.verifiedMoves)
        assertEquals(0,run.depth)
        assertTrue(run.allows(next,down))
        assertTrue(run.accepted(next,up,200))
        val back=first.copy(revision=3)
        assertTrue(run.observe(back))
        assertFalse(run.allows(back,down))
        assertFalse(run.allows(back,Move60("back")))
    }

    @Test fun aFreshScrollReceiptCanReplaceTheMissingReverseOfferButNeverTheContentChange() {
        for(valid in listOf(true,false)) {
            val run=browse()
            assertTrue(run.observe(first))
            assertTrue(run.accepted(first,down,100))
            run.webEvent175(grant.pkg,if(valid)3 else 4,2,120)
            assertEquals(valid,run.observe(page(2,80)))
        }
    }

    @Test fun oneSharedAnchorNeedsAnExitAndAnEntranceAtOppositeEdges() {
        val source=first.change(1) { it.copy(box=Box60(10,20,300,60)) }
        val fresh=next.change(1) { it.copy(role="View",text="Prognoza",box=Box60(10,320,300,360)) }
            .change(2) { it.copy(text="Wiatr",box=Box60(10,640,300,680)) }
        val run=browse()
        assertTrue(run.observe(source))
        assertTrue(run.accepted(source,down,100))
        assertTrue(run.observe(fresh))
        assertEquals("Przewinęłam stronę.",run.spokenProgress())
        assertTrue(run.allows(fresh,down))
        assertEquals(1,run.verifiedMoves)
    }

    @Test fun movingOneElementOrChangingTheWindowIsNotProof() {
        val sparse=first.copy(items=first.items.take(2))
        assertFalse(browse().apply { observe(sparse) }.allows(sparse,down))
        for (bad in listOf(
            next.copy(revision=1),next.copy(window=4),next.copy(localOcrVeto=false),
            next.copy(items=next.items.take(1)),page(2,0,listOf("up")),page(2,-80,listOf("up")),
            page(2,80,listOf("down")),next.change(2) { first.items[2] },
            next.change(2) { it.copy(text="Inny napis") },
            next.change(1) { it.copy(text="Hasło") },next.change(1) { it.copy(role="Tab") },
            next.change(0) { it.copy(box=Box60(0,0,400,690)) }
        )) {
            val run=browse()
            assertTrue(run.observe(first))
            assertTrue(run.accepted(first,down,100))
            assertFalse(run.observe(bad))
            assertEquals(0,run.verifiedMoves)
            assertFalse(run.observe(next))
        }
        var live=true
        val run=browse { live }
        assertTrue(run.observe(first))
        assertTrue(run.accepted(first,down,100))
        live=false
        assertFalse(run.observe(next))
    }
}
