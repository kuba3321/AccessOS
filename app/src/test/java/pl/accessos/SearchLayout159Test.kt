package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class SearchLayout159Test {
    private val grant=Grant61("org.example.fieldguide","signed",7,"Przewodnik",Access61.NAV)
    private val goal="Wyszukaj drzewa"
    private val heading=Item60("n01","Szukaj w katalogu","TextView","heading",Box60(0,0,320,55),emptyList())
    private val field=Item60("n02","Szukaj","View","editable",Box60(10,80,330,136),
        listOf("click","set_text"),editable=true,emptyEditor=true,searchField=true,
        editorHint="Szukaj",nativeSearch152=true)
    private val before=View60(grant.pkg,8,1,360,760,listOf(heading,field))
    private val write=Move60("set_text",field.id,"drzewa")

    @Test fun maskedHintCopiesStayHiddenWhileTheRealEditorRemainsAvailable() {
        val moved=field.copy(id="n01",state="editable focused",box=Box60(10,480,330,540))
        val below=heading.copy(id="n02",role="View",state="",text=field.text,box=Box60(10,600,330,655))
        for(view in listOf(before,before.copy(revision=2,items=listOf(moved,below)))) {
            val editor=view.items.single { it.nativeSearch152 }
            assertTrue(Disclosure62.exposed(view).isEmpty())
            assertTrue(Search152.offer(grant,view,editor))
            assertTrue(Search152.permits(grant,view,write.copy(id=editor.id),goal))
            val label=view.items.single { !it.editable }
            assertFalse(Mask62.clear(view,label.box))
            assertFalse(Search152.offer(grant,view,label))
            assertEquals(Decision60.ASK,Guard60.classify(editor,"set_text",grant,view))
        }
        assertFalse(Search152.permits(grant,before.copy(items=listOf(moved,below)),write,goal))
    }

    @Test fun duplicateLabelsCannotExcuseActionsFormsOrAChangedEditor() {
        for(other in listOf(heading.copy(ops=listOf("click")),heading.copy(state="masked"),
            heading.copy(text="Szukaj hasła"),heading.copy(text="Formularz"),heading.copy(role="CheckBox"),
            heading.copy(box=field.box),heading.copy(role="WebView"),field.copy(id=heading.id))) {
            assertFalse(Search152.offer(grant,before.copy(items=listOf(other,field)),field))
        }
        for(editor in listOf(field.copy(nativeSearch152=false),field.copy(editorText="treść"),
            field.copy(emptyEditor=false),field.copy(editorHint="Inne"))) {
            assertFalse(Search152.offer(grant,before.copy(items=listOf(heading,editor)),editor))
        }
        for(g in listOf(grant.copy(network=true),grant.copy(autoTabs=true),grant.copy(mode=Access61.READ)))
            assertFalse(Search152.offer(g,before,field))
        assertFalse(Search152.permits(grant,before,write.copy(value="krzewy"),goal))
    }

    @Test fun onlyANewListRowAfterTheExactWriteCanBeRead() {
        val typed=field.copy(text=write.value,editorText=write.value,emptyEditor=false,state="editable focused")
        val list=Item60("n03","","ListView","",Box60(0,180,360,640),listOf("down"))
        val row=Item60("n04","Klon","TextView","parent=n03",Box60(5,190,340,245),emptyList())
        val fresh=before.copy(revision=2,items=listOf(heading,typed,list,row))
        val receipt=SearchResult152(before,write)
        assertFalse(receipt.current(grant,fresh.copy(items=listOf(heading,typed,list))))
        assertFalse(receipt.current(grant,fresh.copy(items=listOf(heading,typed,list,row.copy(text=write.value)))))
        assertFalse(receipt.current(grant,fresh.copy(items=listOf(heading,typed.copy(box=heading.box),list,row))))
        assertEquals(listOf(row),receipt.offer(grant,fresh,fresh)?.items)
        assertTrue(receipt.citable(grant,fresh,row.id))
        assertFalse(receipt.citable(grant,fresh.copy(revision=3),row.id))
        assertFalse(receipt.citable(grant,fresh,row.id))
    }
}
