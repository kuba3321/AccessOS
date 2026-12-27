package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.BrowseNode106.Kind

class BrowseLayout159Test {
    private val grant = Grant61("org.example.guide","signed",9,"Przewodnik",Access61.NAV,autoTabs=true)
    private fun route(g: Grant61 = grant) = Browse106(g,true)
    private val click = Move60("click","n03")
    private fun page(rev: Long, items: List<Item60>) = View60(grant.pkg,8,rev,360,600,items)
    private fun edit(v: View60, id: String, change: (Item60)->Item60) =
        v.copy(items=v.items.map { if(it.id==id) change(it) else it })

    private fun tabs(selected: Int, text: String, rev: Long): View60 {
        val bar = Item60("n01","","TabLayout","interactive",Box60(0,0,360,80),emptyList())
        val children = listOf("Las","Park").flatMapIndexed { i,name ->
            val id = "n0"+(i+2)
            val tab = Item60(id,name,"Tab","parent=n01"+if(i==selected)" selected" else "",
                Box60(i*180,0,i*180+180,80),if(i==selected) emptyList() else listOf("click"),externalTab=true)
            listOf(tab,Item60("n1$i",name,"TextView","parent=$id",Box60(i*180+20,10,i*180+160,70),emptyList()))
        }
        return page(rev,listOf(bar)+children+Item60("n20",text,"TextView","",Box60(0,120,350,180),emptyList()))
    }

    @Test fun tabCaptionsStayPassiveAndNeverCountAsChangedPageContent() {
        val first=tabs(0,"Dęby",1)
        val fresh=tabs(1,"Klon",2)
        val run=route()
        assertTrue(run.observe(first))
        assertEquals(Decision60.AUTO,run.decision(first,click))
        assertFalse(run.allows(first,Move60("click","n11")))
        assertTrue(run.accepted(first,click,100))
        assertTrue(run.observe(fresh))
        assertEquals(1,run.verifiedMoves)
        for (bad in listOf(tabs(1,"Dęby",2),tabs(0,"Klon",2),fresh.copy(window=9),
            edit(fresh,"n11"){it.copy(text="Inny")},edit(fresh,"n01"){it.copy(ops=listOf("click"))})) {
            val check=route()
            assertTrue(check.observe(first))
            assertTrue(check.accepted(first,click,100))
            assertFalse(check.observe(bad))
            assertEquals(0,check.verifiedMoves)
            assertFalse(check.allows(first,click))
        }
        val denied=route(grant.copy(autoTabs=false))
        assertTrue(denied.observe(first))
        assertFalse(denied.allows(first,click))
        val flat=first.copy(items=first.items.drop(1).map {
            if(it.role=="Tab") it.copy(state=it.state.removePrefix("parent=n01").trim()) else it
        })
        val plain=route()
        assertTrue(plain.observe(flat))
        assertEquals(Decision60.AUTO,plain.decision(flat,click))
        for (bad in listOf(edit(first,"n11"){it.copy(state="parent=n02")},
            edit(first,"n10"){it.copy(ops=listOf("click"))},edit(first,"n01"){it.copy(text="Katalog")},
            first.copy(items=first.items+first.items[4].copy(id="n99")))) {
            val check=route()
            check.observe(bad)
            assertFalse(check.allows(bad,click))
        }
    }

    private fun list(kind: Kind): View60 {
        val heading=Item60("n01","Kategorie","TextView","heading",Box60(0,0,360,60),emptyList())
        val root=Item60("n02","","RecyclerView","",Box60(0,100,360,400),listOf("down"))
        return page(1,listOf(heading,root)+listOf("Drzewa","Kwiaty","Zioła").mapIndexed { i,name ->
            val marker=if(kind==Kind.CELL)BrowseNode106(kind,4,i,8) else BrowseNode106(kind,4)
            Item60("n0"+(i+3),name,"View","parent=n02",Box60(0,100+100*i,360,200+100*i),
                listOf("click"),browse106=marker)
        })
    }

    @Test fun ordinaryListAndNavigationMenuKeepConfirmationAndNeedNewEvidence() {
        for(kind in listOf(Kind.NAVIGATION,Kind.CELL)) {
            val v=list(kind)
            val run=route()
            assertTrue(run.observe(v))
            assertEquals(Decision60.ASK,run.decision(v,click))
            assertEquals(listOf("click"),run.offer(v,v).items.single { it.id==click.id }.ops)
            assertFalse(run.allows(v.copy(revision=2),click))
            assertFalse(run.allows(v,Move60("click","n05")))
            assertTrue(run.accepted(v,click,110))
            val title=v.items.first().copy(text="Drzewa")
            assertTrue(run.observe(page(2,listOf(title,Item60("n02","Lipa","TextView","",
                Box60(0,100,360,160),emptyList())))))
            assertEquals(1,run.verifiedMoves)
            val uncertain=route()
            assertTrue(uncertain.observe(v))
            assertTrue(uncertain.accepted(v,click,110))
            assertFalse(uncertain.observe(page(2,listOf(title))))
            assertFalse(uncertain.allows(v,click))
            for(bad in listOf(edit(v,"n02"){it.copy(ops=listOf("up","down"))},
                edit(v,"n03"){it.copy(text="Zapisz")},edit(v,"n03"){it.copy(box=it.box.copy(bottom=180))},
                edit(v,"n04"){it.copy(browse106=null)},edit(v,"n05"){it.copy(ops=listOf("toggle"))},
                v.copy(localOcrVeto=true))) {
                val denied=route()
                denied.observe(bad)
                assertFalse(denied.allows(bad,click))
            }
        }
    }
}
