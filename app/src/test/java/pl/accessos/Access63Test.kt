package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Access63Test {
    private val a=Item60("n01","Filtr","EditText","editable",Box60(10,30,190,55),listOf("set_text"),editable=true,emptyEditor=true,searchField=true)
    private val b=a.copy(id="n02",text="Kategoria",box=Box60(10,80,190,110),searchField=false)
    private val v=View60("org.lab",3,1,200,300,listOf(a,b))
    private val grant=Grant61(v.pkg,"sha",1,"Lab",Access61.NAV)
    @Test fun fieldsStayBoundToGoalAndScope(){
        assertEquals(Decision60.ASK,Guard60.classify(a,"set_text",grant,v))
        assertEquals(Decision60.DENY,Guard60.classify(a,"set_text",grant.copy(network=true),v))
        assertFalse(Fields63.offer(v.copy(items=listOf(a,b.copy(text=a.text))),a))
        assertFalse(Fields63.offer(v.copy(items=listOf(a,b.copy(emptyEditor=false,text="inny"))),a))
        val fake=a.copy(emptyEditor=false,text="Jabłko · Filtr")
        assertFalse(Guard60.applied(v,v.copy(items=listOf(fake,b)),Move60("set_text",a.id,"Jabłko")))
        assertTrue(Guard60.applied(v,v.copy(items=listOf(fake.copy(editorText="Jabłko"),b)),Move60("set_text",a.id,"Jabłko")))
        assertFalse(Fields63.offer(v.copy(items=listOf(a,b,Item60("n03","","View","masked",a.box,emptyList()))),a))
        assertTrue(Fields63.fromGoal("Jabłko","Pokaż Jabłko w katalogu"))
        assertFalse(Fields63.fromGoal("Jab","Pokaż Jabłko teraz"))
        for(x in listOf("0000","https://t.pl","tekst\n","konto",""))assertFalse(Fields63.fromGoal(x,"Pokaż Jabłko $x teraz"))
        val online=grant.copy(network=true)
        assertTrue(NetworkVision63.layout(v,online).isEmpty())
        val icon=Item60("n03","Dalej","ImageButton","",Box60(5,160,40,198),listOf("click"))
        assertEquals("n03",NetworkVision63.layout(v.copy(items=listOf(icon)),online).single().id)
        assertTrue(NetworkVision63.layout(v.copy(items=listOf(icon,b.copy(role="WebView"))),online).isEmpty())
    }

    @Test fun secondWriteRequiresTheSameFormAndExactFirstValue(){
        val form=Form63()
        val field=a.copy(editorHint=a.text)
        val before=v.copy(items=listOf(field,b))
        val filled=field.copy(text="Lipiec · Filtr",emptyEditor=false,editorText="Lipiec")
        val after=before.copy(items=listOf(filled,b),revision=2)
        assertFalse(Fields63.offer(after,b))
        form.accepted(before,Move60("set_text",a.id,"Lipiec"))
        assertTrue(Fields63.offer(form.observe(after),b))
        assertFalse(Fields63.offer(form.observe(after),filled))
        assertFalse(Fields63.offer(form.observe(after.copy(items=listOf(filled.copy(editorText="Maj"),b))),b))
        assertFalse(Fields63.offer(form.observe(after),b))
        form.accepted(before,Move60("set_text",a.id,"Lipiec"))
        assertFalse(Fields63.offer(form.observe(after.copy(window=4)),b))
    }

    @Test fun geometryIsMeasuredNotSuppliedByTheModel(){
        val p=IntArray(160*40)
        fun rect(l:Int,t:Int,r:Int,b:Int){for(y in t until b)for(x in l until r)p[y*160+x]=0xffffff}
        rect(10,18,150,22)
        assertNull(Shape63.track(160,40,p))
        rect(32,12,48,28)
        val track=checkNotNull(Shape63.track(160,40,p))
        assertTrue(track.thumb in 39..40)
        val box=Box60(20,40,180,80)
        val gesture=Move60("drag_slider",value="Skala",box=box,percent=75,track=Track63(31,169,61,64))
        assertNotNull(Shape63.stroke(v.copy(items=emptyList()),gesture))
        assertNull(Shape63.stroke(v.copy(items=listOf(Item60("n04","","View","",box,listOf("left","right")))),gesture))
        assertTrue(track.moved(track.copy(thumb=114),75))
        assertFalse(track.moved(track,75))
        rect(102,16,118,24)
        assertNull(Shape63.track(160,40,p))
        p.fill(0)
        rect(20,15,50,35);rect(70,5,100,35)
        assertEquals(listOf(20,30),Shape63.bars(160,40,p))
        rect(120,5,140,26)
        assertNull(Shape63.bars(160,40,p))
    }
    @Test fun onlyNewVisualOffersCanDrag(){
        assertFalse("drag_slider" in Wire60.operations(v,Access61.VISUAL,true))
        assertFalse("read_chart" in Wire60.operations(v,Access61.VISUAL,true,true,false))
        assertTrue("drag_slider" in Wire60.operations(v,Access61.VISUAL,true,true,true))
        assertFalse(grant.copy(network=true).allows("drag_slider"))
    }
}
