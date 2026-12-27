package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.BrowseNode106.Kind

class BrowseLayers109Test {
    private val grant = Grant61("org.example.guide", "signed", 9, "Przewodnik", Access61.NAV)
    private fun run() = Browse106(grant, approved = true)
    private fun caption(row: Item60, id: String) = Item60(id, row.text, "TextView",
        "parent=" + row.id, row.box.copy(left = 20, right = 280), emptyList())
    private fun page(rev: Long, items: List<Item60>) = View60(grant.pkg, 4, rev, 340, 620, items)
    private fun change(v: View60, id: String, edit: (Item60) -> Item60) =
        v.copy(items = v.items.map { if (it.id == id) edit(it) else it })

    private val menu = page(1, listOf("Rośliny", "Ptaki").flatMapIndexed { i, name ->
        val item = Item60("n1$i", name, "View", "", Box60(0, 100*i, 300, 100*i+90),
            listOf("click"), browse106 = BrowseNode106(Kind.NAVIGATION, 2))
        listOf(item, caption(item, "n2$i"))
    })

    private fun listPage(start: Int, rev: Long): View60 {
        val root = Item60("n02", "", "RecyclerView", "", Box60(0, 100, 320, 500),
            if (start == 0) listOf("down") else listOf("up"))
        val all = listOf("Lipa", "Klon", "Buk", "Sosna", "Jesion", "Grab")
        val rows = all.drop(start).take(4).flatMapIndexed { i, name ->
            val y = 100 + 100*i - if (start == 0) 0 else 20
            val row = Item60("n3$i", name, "View", "parent=n02", Box60(0, maxOf(100, y), 300, y+100),
                listOf("click"), browse106 = BrowseNode106(Kind.CELL, 7, start+i, all.size))
            listOf(row, caption(row, "n4$i"))
        }
        val heading = Item60("n01", "Rośliny", "TextView", "heading", Box60(0, 0, 300, 80), emptyList())
        return page(rev, listOf(heading, root) + rows)
    }

    private val open = Move60("click", "n10")
    private val down = Move60("down", "n02")

    @Test fun repeatedCaptionsStayVisibleAndNeverBecomeAnAdditionalDestination() {
        val route = run()
        assertTrue(route.observe(menu))
        assertEquals(Decision60.AUTO, route.decision(menu, open))
        assertFalse(route.allows(menu, Move60("click", "n20")))
        assertTrue(route.accepted(menu, open, 100))
        val first = listPage(0, 2)
        assertTrue(route.observe(first))
        assertEquals(first.items.size, route.offer(first, first).items.size)
        assertEquals(Decision60.ASK, route.decision(first, Move60("click", "n31")))
        assertTrue(route.accepted(first, down, 200))
        val next = listPage(2, 3)
        assertTrue(route.observe(next))
        assertFalse(route.allows(next, Move60("click", "n30")))
        assertTrue(route.accepted(next, Move60("up", "n02"), 300))
        assertTrue(route.observe(first.copy(revision = 4)))
        assertTrue(route.accepted(first.copy(revision = 4), Move60("back"), 400))
        assertTrue(route.observe(menu.copy(revision = 5)))
        assertEquals(4, route.verifiedMoves)
    }

    @Test fun anOverlayOrAControlNeverQualifiesAsAPassiveCaption() {
        for ((view, id, action) in listOf(Triple(menu, "n20", open), Triple(listPage(0, 2), "n41", down))) {
            for (bad in listOf(change(view,id){it.copy(text="Zapisz")},
                change(view,id){it.copy(role="Button")}, change(view,id){it.copy(state="")},
                change(view,id){it.copy(state=it.state+" selected")}, change(view,id){it.copy(ops=listOf("click"))},
                change(view,id){it.copy(box=it.box.copy(right=310))},
                view.copy(items=view.items+view.items.single{it.id==id}.copy(id="n99")))) {
                val route=run()
                route.observe(bad)
                assertFalse(route.allows(bad,action))
            }
        }
        assertFalse(Browse106(grant,false).observe(menu))
    }

    @Test fun aReturnNeedsTheFullOriginalTreeIncludingTheChild() {
        val route = run()
        val first = listPage(0, 2)
        assertTrue(route.observe(menu))
        assertFalse(route.allows(change(menu,"n20"){it.copy(text="Inny dział")}, open))
        assertTrue(route.accepted(menu, open, 100))
        assertTrue(route.observe(first))
        assertTrue(route.accepted(first, Move60("back"), 200))
        assertFalse(route.observe(menu.copy(revision=3, items=menu.items.filterNot { it.id=="n20" })))
        assertEquals(0, route.verifiedReturns)
    }

    @Test fun scrollingStillRequiresTheSameCaptionsAtTheSameDisplacementAsBothAnchors() {
        val first = listPage(0, 2)
        val next = listPage(2, 3)
        for (bad in listOf(change(next,"n41"){it.copy(box=it.box.copy(top=it.box.top+1))},
            next.copy(items=next.items.filterNot { it.id=="n40" }), next.copy(revision=2))) {
            val route = run()
            assertTrue(route.observe(first))
            assertTrue(route.accepted(first, down, 100))
            assertFalse(route.observe(bad))
            assertFalse(route.observe(next))
        }
    }
}
