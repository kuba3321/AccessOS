package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Embedded122Test {
    private val image = Item60("n02","","ImageView","focused",Box60(20,90,480,250),emptyList())
    private val title = Item60("n01","Górskie szlaki","TextView","heading",Box60(20,20,480,70),emptyList())
    private val label = Item60("n03","Mapa","TextView","",Box60(20,260,480,290),emptyList())
    private val view = View60("org.example.canvas",2,4,500,700,listOf(title,image,label))
    private val goal = "Odczytaj napis od Zielona"
    private val read = Move60("read_local",image.id)
    private val done = Move60("done",title.id)

    @Test fun omittedSiblingsNonNativeGraphicsAndWebContentStillVetoALocalRead() {
        for (blocked in listOf(
            LocalVision104.observed(view,2,image.box,false){true},
            LocalVision104.observed(view,1,null,false){true},
            LocalVision104.observed(view,1,image.box,true){true},
            LocalVision104.observed(view,1,label.box,false){true}
        )) {
            assertNull(LocalVision104.area(blocked))
            assertFalse(LocalVision104.accepts(blocked,goal,read))
            assertFalse(LocalVision104.passiveLabel(blocked,done))
        }
        val textOnly=view.copy(items=listOf(title))
        assertEquals(textOnly,LocalVision104.observed(textOnly,1,image.box,false){false})
        val panel=LocalVision104.observed(textOnly,1,image.box,false){true}
        assertEquals(image.box,LocalVision104.area(panel))
        assertTrue(LocalVision104.accepts(panel,goal,read))
    }

    @Test fun graphicAndPassiveLabelsHaveSeparateExactTargets() {
        for (page in listOf(view,view.copy(items=listOf(image,title)),view.copy(items=view.items.reversed()))) {
            assertEquals(image.box,LocalVision104.area(page))
            assertTrue(LocalVision104.accepts(page,goal,read))
            assertTrue(LocalVision104.passiveLabel(page,done))
            assertFalse(LocalVision104.passiveLabel(page,Move60("done",image.id)))
            for (move in listOf(read.copy(id=""),read.copy(id=title.id),read.copy(value="Zielona"),
                Move60("read_local",value="Zielona"),read.copy(box=image.box),done))
                assertFalse(LocalVision104.accepts(page,goal,move))
            for (move in listOf(read,done.copy(id=""),done.copy(id="n99"),done.copy(value=title.text),
                done.copy(box=title.box),done.copy(percent=1),done.copy(chart="line"),done.copy(op="click")))
                assertFalse(LocalVision104.passiveLabel(page,move))
        }
        val grant = Grant61(view.pkg,"signed",1,"Plansza",Access61.VISUAL)
        val request = requireNotNull(LocalVision104.request(Access96.DEV,view,grant,goal,read) { true })
        assertEquals("",request.word)
        assertFalse(request.covers(view.copy(items=listOf(image,title))))
        assertNull(LocalVision104.request(Access96.DEV,view,grant,goal,read) { false })
        assertFalse(LocalVision104.accepts(view,"Odczytaj hasło",read))
    }

    private fun rejected(page: View60) {
        assertNull(LocalVision104.area(page))
        assertFalse(LocalVision104.accepts(page,goal,read))
        assertFalse(LocalVision104.passiveLabel(page,done))
    }

    @Test fun allNodesMustBeIndependentPassiveLeaves() {
        for (invalid in listOf(label.copy(id="ocr"),label.copy(id=image.id),label.copy(id=title.id),
            label.copy(id="n00"),label.copy(id="n003"),label.copy(id="n161"),
            label.copy(role="ImageView",text=""),label.copy(role="ListView"),label.copy(role="EditText"),
            label.copy(ops=listOf("click")),label.copy(state="interactive"),label.copy(state="parent=n01"),
            label.copy(searchField=true),label.copy(parent104=1),label.copy(verifiedTab=true),
            label.copy(editable=true),label.copy(editorHint="Szukaj"),label.copy(editorText=""),
            label.copy(pager105=true),label.copy(browse106=BrowseNode106(BrowseNode106.Kind.ROW,1)),
            label.copy(box=image.box),label.copy(box=Box60(20,69,450,75)),label.copy(box=Box60(20,300,501,350))))
            rejected(view.copy(items=listOf(title,image,invalid)))
        for (invalid in listOf(image.copy(ops=listOf("click")),image.copy(text="Mapa"),
            image.copy(id="x02"),image.copy(searchField=true),image.copy(parent104=1)))
            rejected(view.copy(items=listOf(title,invalid,label)))
        rejected(view.copy(items=listOf(title,label)))
        rejected(view.copy(dialog=true))
        assertFalse(LocalVision104.passiveLabel(view.copy(items=listOf(image)),done))
    }

    @Test fun oneUnsafeSiblingInvalidatesBothReadings() {
        for (text in listOf("","  ","Plan 1","Plan ١","Plan 𝟙","Moje konto","Kod dostępu","Token",
            "Wyślij","Dodaj","Usuń","Profil","a@b.pl","Mapa\u200b","Mapa\nTeren","a".repeat(101)))
            rejected(view.copy(items=listOf(title,image,label.copy(text=text))))
        rejected(view.copy(items=listOf(title.copy(text="To"),image,label.copy(text="ken"))))
    }

    @Test fun sixLabelsAndOneHundredUtf16UnitsAreTheLimits() {
        val text = "Szlak ".repeat(16) + "Góra"
        val labels = listOf(text,"Dolina","Las","Rzeka","Jezioro","Polana","Potok").mapIndexed { i,name ->
            label.copy(id="n0" + (i+3),text=name,box=Box60(20,260+i*50,480,290+i*50))
        }
        val six = view.copy(items=listOf(image)+labels.take(6))
        assertEquals(100,text.length)
        assertTrue(LocalVision104.accepts(six,goal,read))
        for (item in labels.take(6)) assertTrue(LocalVision104.passiveLabel(six,Move60("done",item.id)))
        rejected(view.copy(items=listOf(image)+labels))
        rejected(view.copy(items=listOf(title,image,label.copy(text=text+"a"))))
    }
}
