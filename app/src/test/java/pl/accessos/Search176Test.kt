package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Search176Test {
    private val grant=Grant61("org.example.fieldguide","signed",7,"Przewodnik",Access61.NAV,network=true)
    private val scroll=Item60("n01","","ScrollView","",Box60(0,0,350,730),listOf("down"))
    private val host=Item60("n02","Szukaj","View","parent=n01",Box60(5,70,340,154),emptyList())
    private val field=Item60("n03","Szukaj","EditText","parent=n02 editable",Box60(10,80,330,136),
        listOf("click","set_text"),editable=true,emptyEditor=true,searchField=true,
        editorHint="Szukaj",nativeSearch152=true)
    private val before=View60(grant.pkg,8,1,360,760,listOf(scroll,host,field))
    private val first=Move60("set_text",field.id,"drzewa")
    private val second=first.copy(value="krzewy")
    private val typed=field.copy(text="drzewa · Szukaj",editorText="drzewa",emptyEditor=false)
    private val fresh=before.copy(revision=2,items=listOf(scroll,host,typed))
    private val goal="Wyszukaj krzewy"

    @Test fun onlyExplicitNetworkSearchInProvenNestedField() {
        assertFalse(Search152.offer(grant,before,field))
        assertTrue(Search152.permits(grant,before,first,"Wyszukaj drzewa",true))
        for(bad in listOf(host.copy(role="WebView"),host.copy(state="parent=n99"),
            host.copy(ops=listOf("click")),host.copy(box=host.box.copy(left=70)),host.copy(text="Hasło")))
            assertFalse(Search152.offer(grant,before.copy(items=listOf(scroll,bad,field)),field,true))
        for(query in listOf("kod SMS","Zaloguj się","PIN","1234","hasło","login","hasło użytkownika"))
            assertFalse(Search152.permits(grant,before,first.copy(value=query),"Wyszukaj "+query,true))
        assertFalse(Search152.permits(grant,before,first,"Wyszukaj krzewy",true))
        assertFalse(Search152.permits(grant,before,first.copy(op="click"),"Wyszukaj drzewa",true))
        assertFalse(Search152.offer(grant.copy(publicOnly157=true),before,field,true))
    }

    @Test fun clearButtonCanShortenTheSameFieldButCannotMoveOrEnlargeIt() {
        val after=typed.copy(box=typed.box.copy(right=260))
        val narrowed=fresh.copy(items=listOf(scroll,host,after))
        val receipt=SearchResult152(before,first,true)
        assertTrue(receipt.applied176(grant,before,narrowed,first))
        for(box in listOf(after.box.copy(top=82),after.box.copy(left=20),after.box.copy(right=335),
            after.box.copy(right=80))) {
            assertFalse(receipt.applied176(grant,before,narrowed.copy(items=listOf(scroll,host,after.copy(box=box))),first))
        }
    }

    @Test fun firstSearchHitsRemainAvailableForCitationAndNeverPermitCorrection() {
        val list=Item60("n04","","ListView","parent=n01",Box60(0,180,350,640),listOf("down"))
        val row=Item60("n05","Brzoza","TextView","parent=n04",Box60(5,190,340,245),emptyList())
        val hits=fresh.copy(items=listOf(scroll,host,typed,list,row))
        for(checkCurrentFirst in listOf(true,false)) {
            val receipt=SearchResult152(before,first,true)
            assertTrue(receipt.applied176(grant,before,hits,first))
            if(checkCurrentFirst) assertTrue(receipt.current(grant,hits))
            assertFalse(receipt.canCorrect176(grant,hits,goal,true))
            assertTrue(receipt.current(grant,hits))
            assertFalse(Search152.offer(grant,hits,typed,true,receipt))
            assertFalse(Search152.permits(grant,hits,second,goal,true,receipt))
            assertNull(receipt.correct176(grant,hits,second,goal,true))
            assertEquals(listOf(row),receipt.offer(grant,hits,hits)?.items)
            assertTrue(receipt.citable(grant,hits,row.id))
        }
    }

    @Test fun noResultsStillPermitExactlyOneCorrectionOfTheObservedWrite() {
        val receipt=SearchResult152(before,first,true)
        assertTrue(receipt.applied176(grant,before,fresh,first))
        assertFalse(receipt.current(grant,fresh))
        assertFalse(Fields63.offer(fresh,typed))
        assertFalse(Search152.offer(grant,fresh,typed,true))
        assertTrue(receipt.canCorrect176(grant,fresh,goal,true))
        assertTrue(receipt.current(grant,fresh))
        assertNull(receipt.offer(grant,fresh,fresh))
        assertFalse(Search152.permits(grant,fresh,first.copy(value="Drzewa"),"Wyszukaj Drzewa",true,receipt))
        assertTrue(Search152.permits(grant,fresh,second,goal,true,receipt))
        val corrected=requireNotNull(receipt.correct176(grant,fresh,second,goal,true))
        assertNull(receipt.correct176(grant,fresh,second,goal,true))
        val list=Item60("n04","","ListView","parent=n01",Box60(0,180,350,640),listOf("down"))
        val row=Item60("n05","Jałowiec","TextView","parent=n04",Box60(5,190,340,245),emptyList())
        val after=fresh.copy(revision=3,items=listOf(scroll,host,typed.copy(text="krzewy",editorText="krzewy"),list,row))
        assertFalse(corrected.current(grant,after))
        assertTrue(corrected.dispatch176(grant,fresh,second))
        assertFalse(corrected.dispatch176(grant,fresh,second))
        assertTrue(corrected.applied176(grant,fresh,after,second))
        assertEquals(listOf(row),corrected.offer(grant,after,after)?.items)
        assertTrue(corrected.citable(grant,after,row.id))
        assertFalse(corrected.canCorrect176(grant,after,"Wyszukaj kwiaty",true))
    }

    @Test fun replacementCannotBeCreatedByStartingWithAnOccupiedFieldOrDispatchedAfterMismatch() {
        val after=fresh.copy(revision=3,items=listOf(scroll,host,typed.copy(text="krzewy",editorText="krzewy")))
        val forged=SearchResult152(fresh,second,true)
        assertFalse(forged.applied176(grant,fresh,after,second))
        assertFalse(forged.canCorrect176(grant,after,goal,true))
        val firstReceipt=SearchResult152(before,first,true)
        assertFalse(firstReceipt.canCorrect176(grant,fresh,goal,false))
        assertTrue(firstReceipt.canCorrect176(grant,fresh,goal,true))
        val corrected=requireNotNull(firstReceipt.correct176(grant,fresh,second,goal,true))
        assertFalse(corrected.dispatch176(grant,fresh,first))
        assertFalse(corrected.dispatch176(grant,fresh,second))
        assertFalse(corrected.applied176(grant,fresh,after,second))
    }

    @Test fun changedFieldOrGrantCannotBorrowThePreviousWrite() {
        val changed=fresh.copy(items=listOf(scroll,host,typed.copy(editorText="moje",text="moje")))
        for(v in listOf(changed,fresh.copy(window=9),fresh.copy(dialog=true),fresh.copy(revision=3))) {
            val receipt=SearchResult152(before,first,true)
            assertTrue(receipt.canCorrect176(grant,fresh,goal,true))
            assertNull(receipt.correct176(grant,v,second,goal,true))
        }
        val receipt=SearchResult152(before,first,true)
        assertFalse(receipt.canCorrect176(grant,changed,goal,true))
        val ready=SearchResult152(before,first,true)
        assertTrue(ready.canCorrect176(grant,fresh,goal,true))
        assertNull(ready.correct176(grant.copy(version=8),fresh,second,goal,true))
    }
}
