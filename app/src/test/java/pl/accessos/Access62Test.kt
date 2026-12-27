package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import android.view.accessibility.AccessibilityEvent.*

class Access62Test {
    @Test fun queuedSpeechCannotRenewExpiredOrRevokedPixels() {
        assertTrue(Visual61.allowStart(6_500,{6_500}) { true })
        assertFalse(Visual61.allowStart(6_500,{6_501}) { true })
        assertFalse(Visual61.allowStart(6_500,{4_001}) { false })
        assertTrue(Visual61.allowStart(Long.MAX_VALUE,{100_000}) { true })
        var now=6_499L
        assertFalse(Visual61.allowStart(6_500,{now}) { now+=5; true })
    }
    private val net = "android.permission.INTERNET"
    @Test fun internetNeedsDedicatedPolicyAndCannotGrantImage(){
        val pkg="org.example.read"
        val base=Grant61(pkg,"abcd",3,"Publiczny",Access61.NAV)
        val online=base.copy(network=true)
        assertFalse(Grant61.eligible(pkg,base.label,setOf(net)))
        assertTrue(PublicAccess62.admit(pkg,base.label,setOf(net,"android.permission.ACCESS_NETWORK_STATE")))
        for(p in listOf("READ_SMS","READ_CONTACTS","CAMERA","GET_ACCOUNTS","READ_MEDIA_IMAGES","SYSTEM_ALERT_WINDOW","REQUEST_INSTALL_PACKAGES","RECORD_AUDIO")){
            assertFalse(PublicAccess62.admit(pkg,base.label,setOf(net,"android.permission.$p")))
        }
        assertFalse(PublicAccess62.admit("org.tools.wallet",base.label,setOf(net)))
        assertNotEquals(online.pin,base.pin)
        assertFalse(online.allows("set_text"))
        assertFalse(online.copy(mode=Access61.VISUAL).allows("vision"))
        assertTrue(online.allows("click"))
        assertTrue(online.allows("down"))
        assertFalse(online.copy(mode=Access61.READ).allows("down"))
    }
    @Test fun autoTabsAreGrantedSeparatelyAndBoundToTheScreen(){
        val target=Item60("n02","Mapa","Tab","",Box60(81,0,160,40),listOf("click"),externalTab=true)
        val from=target.copy(id="n01",text="Opis",state="selected",ops=emptyList(),box=Box60(0,0,80,40))
        val view=View60("pkg",5,0,400,700,listOf(from,target))
        val g=Grant61("pkg","a",1,"Demo",Access61.NAV,network=true)
        assertEquals(Decision60.ASK,Guard60.classify(target,"click",g,view))
        assertEquals(Decision60.AUTO,Guard60.classify(target,"click",g.copy(autoTabs=true),view))
        assertEquals(Decision60.DENY,Guard60.classify(target,"click",g.copy(autoTabs=true),view.copy(dialog=true)))
        assertEquals(Decision60.DENY,Guard60.classify(target.copy(text="Zapłać"),"click",g.copy(autoTabs=true),view))
        assertEquals(Decision60.DENY,Guard60.classify(target,"click",g.copy(mode=Access61.READ),view))
        assertEquals(Decision60.ASK,Guard60.classify(target,"click",g.copy(autoTabs=true),view.copy(items=listOf(target))))
        val misleading=target.copy(text="Kup teraz")
        val removed=from.copy(text="Zadzwoń",state="selected masked")
        assertEquals(Decision60.DENY,Guard60.classify(misleading,"click",g.copy(autoTabs=true),
            view.copy(items=listOf(from,misleading))))
        assertFalse(PublicAccess62.canSwitch(view.copy(items=listOf(removed,target)),target,g.copy(autoTabs=true)))
        assertNotEquals(g.pin,g.copy(autoTabs=true).pin)
    }
    @Test fun noEditableValueOrCoveredCaptionInObservation(){
        val field=Item60("n01","prywatne","EditText","",Box60(0,0,70,50),listOf("set_text"),editable=true)
        val caption=field.copy(id="n02",editable=false,role="TextView",ops=emptyList())
        val safe=caption.copy(id="n03",text="otwarte",box=Box60(71,0,140,50))
        val v=View60("pkg",5,0,400,700,listOf(field,caption,safe))
        assertEquals(listOf(safe),Disclosure62.exposed(v))
        val copy=safe.copy(text="Podgląd",state="Borówka")
        val visible=safe.copy(id="n04",text="Borówka",box=Box60(150,0,180,50))
        val duplicated=v.copy(items=listOf(field.copy(text="Borówka · Nazwa"),copy,visible))
        assertTrue(Disclosure62.exposed(duplicated).isEmpty())
        assertFalse(Mask62.clear(duplicated,visible.box))
        assertFalse(Mask62.clear(duplicated,copy.box))
        assertFalse(Guard60.safe(v.copy(items=listOf(safe.copy(text="Wpisz kod SMS")))))
    }
    @Test fun anAnonymousIconRequiresAClearSingleTargetAndBoundedNonSensitiveDescription(){
        val hit=Item60("n01","","ImageButton","",Box60(50,80,110,140),listOf("click"))
        val v=View60("pkg",5,0,400,700,listOf(hit))
        val m=Move60("tap",value="Lupa",box=Box60(60,90,100,130))
        assertNotNull(Visual61.iconQuestion(v,m))
        val data=byteArrayOf(2,1)
        val before=Photo60(v,data,Ground60.stamp(data),1_000,"x".repeat(44))
        val fresh=before.copy(capturedAt=4_000)
        assertEquals(6_500L,Visual61.validThrough(before,fresh))
        assertTrue(SpeechWindow178.sameFrame(before,before,fresh,4000L))
        assertFalse(SpeechWindow178.sameFrame(before,before.copy(),fresh,4000L))
        assertFalse(SpeechWindow178.sameFrame(before,before,fresh.copy(view=v.copy(window=6)),4000L))
        assertFalse(SpeechWindow178.sameFrame(before,before,fresh.copy(rawStamp="w".repeat(44)),4000L))
        assertFalse(SpeechWindow178.sameFrame(before,before,fresh,6501L))
        assertEquals(6_500L,Visual61.regionThrough(before,fresh))
        assertNull(Visual61.regionThrough(before,before))
        assertNull(Visual61.regionThrough(before,fresh.copy(capturedAt=61_001)))
        assertNull(Visual61.regionThrough(before,fresh.copy(view=v.copy(window=6))))
        assertNull(Visual61.regionThrough(before,fresh.copy(capturedAt=Long.MAX_VALUE)))
        assertEquals(61_000L,Visual61.validThrough(before,fresh.copy(capturedAt=60_000)))
        assertNull(Visual61.validThrough(before,fresh.copy(rawStamp="y".repeat(44))))
        assertNull(Visual61.validThrough(before,fresh.copy(capturedAt=61_001)))
        assertNull(Visual61.validThrough(before,before))
        assertNull(Visual61.iconQuestion(v,m.copy(value="Potwierdź zakup")))
        assertNull(Visual61.iconQuestion(v,m.copy(box=Box60(60,90,61,91))))
        assertNull(Visual61.iconQuestion(v.copy(items=listOf(hit,hit.copy(id="n02"))),m))
        assertNull(Visual61.iconQuestion(v.copy(items=listOf(hit.copy(state="checked=true"))),m))
        assertNull(Visual61.iconQuestion(v.copy(dialog=true),m))
    }
    @Test fun noExistingTextCanBeReplacedOrReadThroughAnEmptyField(){
        val field=Item60("n03","Tytuł","EditText","editable",Box60(0,0,70,50),listOf("set_text"),editable=true,emptyEditor=true)
        val g=Grant61("pkg","a",1,"Demo",Access61.NAV)
        val v=View60("pkg",5,0,400,700,listOf(field))
        assertTrue(Disclosure62.exposed(v).isEmpty())
        assertEquals(Decision60.ASK,Guard60.classify(field,"set_text",g,v))
        assertEquals(Decision60.DENY,Guard60.classify(field.copy(emptyEditor=false),"set_text",g,v))
        assertEquals(Decision60.DENY,Guard60.classify(field,"set_text",g.copy(network=true),v))
        assertEquals(Decision60.DENY,Guard60.classify(field,"set_text",g,v.copy(dialog=true)))
        assertFalse(Mask62.clear(v,field.box))
    }
    @Test fun noAuthorityOrAuthDataInDevicePlan(){
        for(text in listOf("Autoryzacja operacji","Zeskanuj odcisk palca","Kod SMS: 8 4 3 2", "Security key", "Login", "123 456", "Kod: 1234", "Bearer abcXYZ-1287762", "abc@example.test")) {
            assertTrue(text,Guard60.privateText(text))
        }
        assertFalse(Guard60.privateText("Temperatura 23,5°C"))
    }
    @Test fun transientWindowCanSettleEarlyButNeverOnOneFrame(){
        val s=Settling60()
        s.opened(10)
        s.event(TYPE_WINDOW_STATE_CHANGED,CONTENT_CHANGE_TYPE_PANE_APPEARED,50)
        assertTrue(s.busy(250))
        assertFalse(s.busy(1400))
    }
}
