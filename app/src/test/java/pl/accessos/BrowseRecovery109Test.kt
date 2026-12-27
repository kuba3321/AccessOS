package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class BrowseRecovery109Test {
    private val grant = Grant61("org.example.fieldguide","signed",7,"Przewodnik",Access61.NAV)
    private val down = Move60("down","n02")
    private val bounds = Box60(0,100,360,600)
    private val names = listOf("Klon","Lipa","Sosna","Grab","Buk","Świerk","Jarząb","Olcha")
    private fun title(name:String) = Item60("n01",name,"TextView","heading",Box60(0,0,350,60),emptyList())
    private fun list(rev:Long,start:Int=0):View60 {
        val list = Item60("n02","","ScrollView","",bounds,if(start==0) listOf("down") else listOf("up","down"))
        val children = List(5) { i ->
            Item60("n1$i",names[start+i],"View","parent=n02",Box60(0,100+100*i,360,200+100*i),
                listOf("click"),browse106=BrowseNode106(BrowseNode106.Kind.CELL,7,start+i,names.size))
        }
        return View60(grant.pkg,8,rev,360,760,listOf(title("Katalog"),list)+children)
    }

    @Test fun revisitingAListAfterAnExactBackCannotReopenTheSameRowAtAnotherPosition() {
        val visit=Browse106(grant,true)
        val first=list(1)
        val detail=first.copy(revision=2,items=listOf(title("Grab"),
            Item60("n02","Liście podłużne","TextView","",Box60(0,90,320,160),emptyList())))
        val restored=list(3)
        assertTrue(visit.observe(first))
        assertTrue(visit.accepted(first,Move60("click","n13"),100))
        assertTrue(visit.observe(detail))
        assertTrue(visit.accepted(detail,Move60("back"),200))
        assertTrue(visit.observe(restored))
        assertEquals(1,visit.verifiedReturns)
        assertFalse(visit.allows(restored,Move60("click","n13")))
        assertTrue(visit.accepted(restored,down,300))
        val shifted=list(4,2)
        assertTrue(visit.observe(shifted))
        val offer=visit.offer(shifted,shifted)
        assertTrue(offer.items.single { it.text=="Grab" }.ops.isEmpty())
        assertFalse(visit.allows(shifted,Move60("click","n11")))
        assertEquals(Decision60.ASK,visit.decision(shifted,Move60("click","n12")))
        assertEquals(3,visit.verifiedMoves)
        visit.stop()
        assertFalse(visit.allows(shifted,Move60("click","n12")))
    }

    private val zero = Scroll106.Sample(grant.pkg,8,2,110,bounds,0,900,0)
    private fun pending() = Browse106(grant,true).also {
        assertTrue(it.observe(list(1)))
        assertTrue(it.accepted(list(1),down,100))
    }

    @Test fun explicitNoMotionOnlyOffersADifferentActionAndDoesNotClaimProgress() {
        val visit=pending()
        visit.scroll(zero)
        val page=list(2)
        assertTrue(visit.observe(page))
        assertFalse(visit.allows(page,down))
        assertEquals(0,visit.verifiedMoves)
        assertEquals(0,visit.verifiedReturns)
        assertEquals(Decision60.ASK,visit.decision(page,Move60("click","n12")))
        assertTrue(visit.offer(page,page).items.single { it.id=="n02" }.ops.isEmpty())
        assertFalse(visit.allows(list(1),Move60("click","n12")))
    }

    @Test fun missingContradictoryOrStaleEvidenceCannotRecoverOrShowProgress() {
        for (samples in listOf(emptyList(),listOf(zero.copy(delta=-1)),listOf(zero.copy(window=7)),
            listOf(zero.copy(at=90)),listOf(zero.copy(revision=1)),listOf(zero.copy(revision=3)),
            listOf(zero.copy(y=10,delta=10),zero.copy(revision=3)))) {
            val visit=pending()
            samples.forEach { visit.scroll(it) }
            assertFalse(visit.observe(list(2)))
            assertFalse(visit.allows(list(2),Move60("click","n12")))
        }
        val visit=pending()
        visit.scroll(zero)
        assertFalse(visit.observe(list(2,2)))
        val conflicting=pending()
        conflicting.scroll(zero.copy(y=200))
        assertFalse(conflicting.observe(list(2,2)))
        val changedRange=pending()
        changedRange.scroll(zero.copy(y=80,delta=80))
        changedRange.scroll(zero.copy(revision=3,y=200,delta=120,max=550))
        assertFalse(changedRange.observe(list(3,2)))
    }

    @Test fun noRecoveryAcrossAHiddenFieldOrWhenTheInitialOffsetIsUnknown() {
        val field=Item60("n07","Tytuł","EditText","editable",Box60(0,670,360,750),
            listOf("set_text"),editable=true,emptyEditor=true,editorHint="Tytuł")
        for (page in listOf(list(1).let { it.copy(items=it.items+field) },list(1,1))) {
            val visit=Browse106(grant,true)
            assertTrue(visit.observe(page))
            assertTrue(visit.accepted(page,down,100))
            visit.scroll(zero)
            assertFalse(visit.observe(page.copy(revision=2)))
        }
    }
}
