package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ArticleScroll166Test {
    private val grant = Grant61("org.example.nature","signed",1,"Przyroda",Access61.NAV)
    private val down = Move60("down","n02")
    private fun article(i:Int) = "$i\nDrzewa doliny\n" +
        "Nad potokiem rośnie las mieszany. ".repeat(10).take(270) + "\nOkolica $i"

    private fun view(start:Int=1):View60 {
        val root = Item60("n02","","View","",Box60(0,60,360,660),
            if(start==1) listOf("down") else listOf("up","down"))
        val header = Item60("n01","Przyroda","View","",Box60(0,0,360,60),emptyList())
        val rows = List(3) { i ->
            Item60("n${i+10}",article(start+i),"View","parent=n02",
                Box60(8,60+200*i,352,260+200*i), listOf("long"))
        }
        return View60(grant.pkg,8,start.toLong(),360,720,listOf(header,root)+rows)
    }

    private fun View60.change(id:String, edit:(Item60)->Item60) =
        copy(items=items.map { if(it.id==id) edit(it) else it })

    @Test fun onlyTheContainerMovesAndProgressNeedsAnIntactOverlap() {
        val before = view()
        val run = Browse106(grant,true)
        assertTrue(run.observe(before))
        assertEquals(listOf("down"),run.offer(before,before).items.flatMap { it.ops })
        assertFalse(run.allows(before,Move60("click","n11")))
        assertFalse(run.allows(before,Move60("long","n11")))
        assertTrue(run.accepted(before,down,1))
        assertTrue(run.observe(view(2)))
        assertEquals(1,run.verifiedMoves)
        val page = checkNotNull(BrowsePage106.read(grant,before))
        for (bad in listOf(view(3),view(2).change("n10") { it.copy(text=it.text+"a") },
            view(2).change("n01") { it.copy(text="Inna sekcja") },
            view(2).change("n02") { it.copy(ops=listOf("down")) })) {
            assertFalse(page.shifted(down,checkNotNull(BrowsePage106.read(grant,bad)),false))
        }
    }

    @Test fun aLongDescriptionDoesNotMakeAnIndexedCellClickable() {
        val v = view().change("n02") { it.copy(role="RecyclerView") }.let { source ->
            source.copy(items=source.items.mapIndexed { i,item ->
                if(i<2)item else item.copy(ops=listOf("click"),
                    browse106=BrowseNode106(BrowseNode106.Kind.CELL,4,i-2,9))
            })
        }
        val page = checkNotNull(BrowsePage106.read(grant,v))
        assertTrue(page.scrollable(down))
        assertEquals(Decision60.DENY,page.click("n11"))
    }

    @Test fun aPassiveSectionLabelCanMoveWithItsArticles() {
        val v = view().change("n10") { it.copy(text="Dolina rzeki",ops=emptyList()) }
        val page = checkNotNull(BrowsePage106.read(grant,v))
        assertTrue(page.scrollable(down))
        assertTrue(page.shifted(down,checkNotNull(BrowsePage106.read(grant,view(2))),false))
    }

    @Test fun rejectAmbiguousInteractiveOrPrivateLists() {
        val v = view()
        for(bad in listOf(v.change("n10") { it.copy(text=article(2)) },
            v.change("n10") { it.copy(text=it.text.padEnd(301,'x')) },
            v.change("n10") { it.copy(text="Opis\nKod weryfikacyjny 1234") },
            v.change("n10") { it.copy(state="parent=n01") },
            v.change("n10") { it.copy(ops=listOf("click")) },
            v.change("n10") { it.copy(box=it.box.copy(bottom=275)) },
            v.change("n02") { it.copy(ops=listOf("down","click")) },
            v.copy(localOcrVeto=true))) {
            assertFalse(BrowsePage106.read(grant,bad)?.scrollable(down)==true)
        }
        assertFalse(BrowsePage106.read(grant.copy(mode=Access61.READ),v)?.scrollable(down)==true)
        assertFalse(BrowsePage106.read(grant.copy(network=true),v)?.scrollable(down)==true)
        assertFalse(BrowsePage106.read(grant,v,hybrid149=true)?.scrollable(down)==true)
    }
}
