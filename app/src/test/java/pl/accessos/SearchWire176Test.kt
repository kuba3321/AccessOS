package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class SearchWire176Test {
    private val grant=Grant61("org.example.fieldguide","signed",7,"Przewodnik",Access61.NAV,network=true)
    private val editor=Item60("n02","Szukaj w katalogu","View","editable",Box60(10,80,330,136),
        listOf("click","set_text"),editable=true,emptyEditor=true,searchField=true,
        editorHint="Szukaj w katalogu",nativeSearch152=true)
    private val title=Item60("n01","Przyroda","TextView","heading",Box60(0,0,320,55),emptyList())
    private val view=View60(grant.pkg,8,1,360,760,listOf(title,editor))
    private val offered=editor.copy(ops=listOf("set_text"))
    private fun project(g:Grant61=grant,v:View60=view,items:List<Item60> = listOf(offered),
                        active:()->Boolean={true}) =
        Wire60.searchNodes176(g,v,v.copy(items=items),null,active)

    @Test fun onlyAnOpaqueSearchHandleLeavesTheDevice() {
        val opaque=Item60(editor.id,"Wyszukaj","SearchField","write_only_176",
            Box60(0,0,view.width,view.height),listOf("set_text"))
        assertEquals(listOf(opaque),project())
        val moved=editor.copy(box=Box60(10,300,330,390),text="Szukaj",editorHint="Szukaj")
        assertEquals(listOf(opaque),project(v=view.copy(items=listOf(title,moved)),
            items=listOf(moved.copy(ops=offered.ops))))
        assertFalse(Search152.offer(grant,view,editor))
        assertEquals(Decision60.DENY,Guard60.classify(editor,"set_text",grant,view))
    }

    @Test fun noAuthorizationByRoleOrPreviousContentsAlone() {
        assertTrue(runCatching { project(active={false}) }.isFailure)
        assertTrue(runCatching { project(active={error("revoked")}) }.isFailure)
        assertTrue(runCatching { project(g=grant.copy(mode=Access61.READ)) }.isFailure)
        assertTrue(runCatching { project(items=listOf(offered,title)) }.isFailure)
        assertTrue(runCatching { project(items=listOf(title)) }.isFailure)
        assertTrue(runCatching { project(items=listOf(editor)) }.isFailure)
        for(bad in listOf(editor.copy(text="drzewa",editorText="drzewa",emptyEditor=false),
                editor.copy(nativeSearch152=false),editor.copy(editorText="drzewa"),
                editor.copy(text="Kod PIN",editorHint="Kod PIN")))
            assertTrue(runCatching { project(v=view.copy(items=listOf(title,bad)),
                items=listOf(bad.copy(ops=offered.ops))) }.isFailure)
    }

    @Test fun onlyAnOwnConfirmedWriteWithoutResultsMayOfferACorrection() {
        val goal="Wyszukaj drzewa lub krzewy"
        val move=Move60("set_text",editor.id,"drzewa")
        val typed=editor.copy(text=move.value,editorText=move.value,emptyEditor=false,state="editable focused")
        val fresh=view.copy(revision=2,items=listOf(title,typed))
        val receipt=SearchResult152(view,move,network176=true)
        assertTrue(receipt.canCorrect176(grant,fresh,goal,true))
        val offer=fresh.copy(items=listOf(typed.copy(ops=offered.ops)))
        val retry=Wire60.searchNodes176(grant,fresh,offer,receipt){true}
        assertEquals(project().single().copy(state="write_only_176_retry"),retry.single())
        assertFalse(Search152.permits(grant,fresh,move,goal,true,receipt))
        assertTrue(Search152.permits(grant,fresh,move.copy(value="krzewy"),goal,true,receipt))
        assertTrue(runCatching { Wire60.searchNodes176(grant,fresh,offer,null){true} }.isFailure)
    }

    private val row=Item60("n04","Klon","TextView","parent=n03",Box60(5,190,340,245),emptyList())
    private fun withResults(move:Move60):View60 {
        val typed=editor.copy(text=move.value,editorText=move.value,emptyEditor=false,state="editable focused")
        val list=Item60("n03","","ListView","",Box60(0,180,360,640),listOf("down"))
        return view.copy(revision=2,items=listOf(title,typed,list,row))
    }

    @Test fun currentResultsCannotBecomeAWriteOnlyRetryByOfferingJustTheEditor() {
        val move=Move60("set_text",editor.id,"drzewa")
        val fresh=withResults(move)
        val receipt=SearchResult152(view,move,network176=true)
        assertTrue(receipt.current(grant,fresh))
        val typed=fresh.items.single { it.id==editor.id }
        val fieldOnly=fresh.copy(items=listOf(typed.copy(ops=offered.ops)))
        fun rejectRetry() {
            assertThrows(IllegalArgumentException::class.java) {
                Wire60.searchNodes176(grant,fresh,fieldOnly,receipt){true}
            }
            assertFalse(Search152.offer(grant,fresh,typed,network176=true,prior=receipt))
        }
        rejectRetry()
        val results=requireNotNull(receipt.offer(grant,fresh,fresh))
        assertEquals(row.id,Wire60.searchNodes176(grant,fresh,results,receipt){true}.single().id)
        rejectRetry()
    }

    @Test fun theReceiptExposesOnlyNewPassiveResultsWithCoarseNetworkBounds() {
        val move=Move60("set_text",editor.id,"drzewa")
        val fresh=withResults(move)
        val receipt=SearchResult152(view,move,network176=true)
        val results=requireNotNull(receipt.offer(grant,fresh,fresh))
        val coarse=NetworkVision63.layout(fresh,grant).single { it.id==row.id }.box
        assertEquals(listOf(row.copy(box=coarse)),Wire60.searchNodes176(grant,fresh,results,receipt){true})
        val forged=results.copy(items=results.items+title)
        assertTrue(runCatching { Wire60.searchNodes176(grant,fresh,forged,receipt){true} }.isFailure)
    }
}
