package pl.accessos
import android.view.accessibility.AccessibilityEvent.*
import org.junit.Test
import org.junit.Assert.*

class Pilot60Test {
    @Test fun windowBoundaryInvalidatesReadAndGesture(){
        val node=Item60("n01","Opcje","Button","",Box60(0,0,120,75),listOf("click"))
        val page=View60("pkg",1,1,640,1024,listOf(node))
        val next=page.copy(revision=3)
        assertFalse(Guard60.sameRead(page,next))
        assertTrue(Guard60.sameRead(page,page.copy()))
        assertFalse(Guard60.sameRead(page,next.copy(window=4)))
        assertFalse(Guard60.sameRead(page,next.copy(dialog=true)))
        assertFalse(Guard60.sameRead(page,next.copy(items=listOf(node.copy(text="Inne")))))
        assertFalse(Guard60.sameRead(page,null))
        assertFalse(HandsPolicy60.permits(page,next,Move60("click","n01")))
    }
    @Test fun temporaryPaneBlocksOnlyBoundedObservation(){
        val settle=Settling60()
        settle.opened(10)
        assertTrue(settle.busy(250))
        settle.event(TYPE_WINDOW_STATE_CHANGED,CONTENT_CHANGE_TYPE_PANE_APPEARED,1100)
        assertTrue(settle.busy(1450))
        settle.event(TYPE_WINDOW_STATE_CHANGED,CONTENT_CHANGE_TYPE_PANE_DISAPPEARED,6010)
        assertTrue(settle.busy(6040))
        assertFalse(settle.busy(6600))
        settle.event(TYPE_WINDOW_STATE_CHANGED,CONTENT_CHANGE_TYPE_PANE_APPEARED,6800)
        assertFalse(settle.busy(14000))
    }
    @Test fun subtreeSignalInvalidatesSnapshot(){
        assertTrue(Guard60.boundary(TYPE_WINDOW_CONTENT_CHANGED,CONTENT_CHANGE_TYPE_SUBTREE))
        assertTrue(Guard60.boundary(TYPE_WINDOW_STATE_CHANGED,CONTENT_CHANGE_TYPE_SUBTREE))
        assertTrue(Guard60.boundary(TYPE_VIEW_SCROLLED,0))
        assertTrue(Guard60.boundary(TYPE_WINDOW_CONTENT_CHANGED,CONTENT_CHANGE_TYPE_SUBTREE or CONTENT_CHANGE_TYPE_CONTENT_DESCRIPTION))
        val item=Item60("n01","Opcje","Button","",Box60(0,0,120,75),listOf("click"))
        val v=View60("pkg",1,1,640,1024,listOf(item))
        val changed=v.copy(items=listOf(item.copy(text="Inne")))
        assertFalse(HandsPolicy60.permits(v,changed,Move60("click","n01")))
    }
    @Test fun actuatorSeparatesReadFromDispatchAndNeverRetries() {
        val page=View60("pkg",2,3,200,300,emptyList())
        val source=Observation60 { page }
        var dispatched=0
        val remote=object:Actuator60 {
            override val capabilities=setOf("back")
            override fun dispatch(before:View60,move:Move60):Dispatch60 {
                dispatched++
                throw IllegalStateException()
            }
        }
        val fresh=source.observe("pkg")!!
        assertEquals(Dispatch60.UNSUPPORTED,remote.perform(fresh,Move60("home")))
        assertEquals(0,dispatched)
        assertEquals(Dispatch60.UNKNOWN,remote.perform(fresh,Move60("back")))
        assertEquals(1,dispatched)
    }
    @Test fun reflowCannotMoveAnyControlDuringConfirmation(){
        val tab=Item60("n01","Karta","Button","",Box60(0,0,120,75),listOf("click"))
        val other=tab.copy(id="n02",text="Przycisk",box=Box60(80,240,150,270))
        val before=View60("pkg",2,3,200,300,listOf(tab,other))
        val after=before.copy(items=listOf(tab,other.copy(box=Box60(80,220,150,250))))
        val m=Move60("click","n01")
        assertFalse(HandsPolicy60.permits(before,after,m))
        assertFalse(HandsPolicy60.permits(before,after.copy(revision=4),m))
        assertFalse(HandsPolicy60.permits(before,after,m.copy(id="n02")))
        assertFalse(HandsPolicy60.permits(before,after.copy(items=listOf(tab,other.copy(box=tab.box))),m))
        assertFalse(HandsPolicy60.permits(before,after.copy(items=listOf(tab,other.copy(text="Inny"))),m))
    }
    @Test fun noSilentGrant() {
        val s=MilaSession(online=true)
        val t=s.begin("Test")
        assertTrue(runCatching { s.event(t,MilaFrame("navigate","credentials"),emptyList()) }.isFailure)
        s.event(t,MilaFrame("navigate","clock"),emptyList())
        assertTrue(Guard60.privateText("hasło do konta"))
        assertTrue(Guard60.privateText("Verification code 486731"))
        assertFalse(Guard60.privateText("Zegar światowy"))
    }
    @Test fun ambiguousLabelsAndVisualClaims(){
        val rect=Box60(0,0,120,75)
        val a=Item60("n01","Opcje","Button","",rect,listOf("click"))
        val v=View60("pkg",1,1,640,1024,listOf(a))
        assertTrue(Guard60.distinct(v,a))
        assertFalse(Guard60.distinct(v.copy(items=listOf(a,a.copy(id="n02"))),a))
        assertTrue(Guard60.visualText(v,"Opcje",rect).second)
        assertFalse(Guard60.visualText(v,"Opcje",Box60(0,100,100,200)).second)
        assertFalse(Guard60.visualText(v,"Inna treść",rect).second)
    }
    @Test fun mutationsRequireObservedOutcome(){
        val node=Item60("n01","Głośność","Switch","checked=false",Box60(0,0,120,75),listOf("toggle"))
        val before=View60("pkg",1,1,640,1024,listOf(node))
        val after=before.copy(revision=2,items=listOf(node.copy(state="checked=true")))
        assertTrue(Guard60.applied(before,after,Move60("toggle","n01")))
        assertFalse(Guard60.applied(before,before,Move60("toggle","n01")))
        assertFalse(Guard60.applied(before,after.copy(window=7),Move60("toggle","n01")))
        assertFalse(Guard60.applied(before,after.copy(items=listOf(node.copy(text="Inny",state="checked=true"))),Move60("toggle","n01")))
    }

    @Test fun guard() {
        val b=Box60(1,2,350,400)
        val a=Item60("n01","Element","Button","",b,listOf("click"))
        assertEquals(Decision60.ASK,Guard60.classify(a,"click"))
        assertEquals(Decision60.DENY,Guard60.classify(a.copy(text="Usuń"),"click"))
        assertEquals(Decision60.AUTO,Guard60.classify(a.copy(role="Tab",text="Widok",verifiedTab=true),"click"))
        for (role in listOf("Tab","TabView")) {
            assertEquals(Decision60.ASK,Guard60.classify(a.copy(role=role,text="Widok"),"click"))
            assertEquals(Decision60.DENY,Guard60.classify(a.copy(role=role,text="Wyczyść"),"click"))
        }
        assertEquals(Decision60.DENY,Guard60.classify(a,"toggle"))
    }
}