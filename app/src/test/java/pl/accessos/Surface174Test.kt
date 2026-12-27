package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Surface174Test {
    private val grant=Grant61("org.example.draw","signed",1,"Rysunek",Access61.NAV)
    private val label=Item60("n01","Paleta","TextView","heading",Box60(36,30,190,92),emptyList())
    private val window=Box60(150,120,550,920)
    private val view=View60(grant.pkg,3,7,400,800,listOf(label),window162=window)
    private val tap=Move60("tap_image",value="Fioletowa plama",box=Box60(80,400,320,560))

    @Test fun onlyOfflinePassiveHybridSurfaceWithoutOtherAuthority() {
        assertTrue(OwnerSurface133.eligible174(grant,view))
        assertTrue(OwnerSurface133.eligible174(grant,view.copy(items=emptyList())))
        assertFalse(OwnerSurface133.eligible(grant,view))
        for(g in listOf(grant.copy(network=true),grant.copy(assisted95=true),grant.copy(autoTabs=true),
            grant.copy(mode=Access61.READ),grant.copy(mode=Access61.VISUAL),grant.copy(signer="")))
            assertFalse(OwnerSurface133.eligible174(g,view))
        for(item in listOf(label.copy(text="Zaloguj się"),label.copy(text="Kup teraz"),label.copy(role="WebView"),
            label.copy(editorText=""),label.copy(role="Button"),label.copy(state="interactive"),
            label.copy(ops=listOf("click")),label.copy(pager105=true),label.copy(editable=true)))
            assertFalse(OwnerSurface133.eligible174(grant,view.copy(items=listOf(item))))
        for(v in listOf(view.copy(dialog=true),view.copy(localOcrVeto=true),view.copy(revision=-1),
            view.copy(window162=window.copy(top=140)),view.copy(omitted161=listOf(label.box))))
            assertFalse(OwnerSurface133.eligible174(grant,v))
        val pass=Partial161.Pass(view,Box60(30,300,90,350),2,0,4)
        val gap=requireNotNull(Partial161.confirm173(pass,pass.copy(view=view.copy())))
        assertFalse(OwnerSurface133.eligible174(grant,gap))
    }

    @Test fun targetCannotOverlapOrBorrowANameFromTheNativeInterface() {
        for(op in listOf("tap_image","hold_image","swipe_left","swipe_right","swipe_up","swipe_down"))
            assertTrue(op,OwnerSurface133.permits174(grant,view,tap.copy(op=op)))
        assertTrue(OwnerSurface133.permits174(grant,view,tap.copy(op="drag_slider",percent=76)))
        for(move in listOf(tap.copy(op="tap"),tap.copy(op="drag_slider"),tap.copy(value="Paleta"),
            tap.copy(value="Kup teraz"),tap.copy(id="n01"),tap.copy(percent=50),tap.copy(box=label.box),
            tap.copy(box=Box60(10,52,200,150)),tap.copy(box=Box60(10,300,550,400))))
            assertFalse(move.op,OwnerSurface133.permits174(grant,view,move))
    }

    @Test fun clipSystemInsetsAndStopInWindowSpaceAndTranslateThePathExactlyOnce() {
        val display=Box60(0,0,720,1080)
        val inner=Box60(0,135,720,900)
        val stop=Box60(120,240,240,460)
        fun space(v:View60)=GestureWindow174.local(v,window,display,inner,listOf(stop,Box60(0,0,720,100)))
        val local=requireNotNull(space(view))
        assertEquals(Box60(0,0,400,800),local.area)
        assertEquals(Box60(0,15,400,780),local.inner)
        assertEquals(listOf(Box60(0,120,90,340)),local.blocked)
        assertNull(space(view.copy(window162=null)))
        assertNull(space(view.copy(window162=Box60(100,120,500,920))))
        val stroke=Stroke61(100,440,260,440)
        assertEquals(Stroke61(250,560,410,560),local.screen(stroke,requireNotNull(tap.box)))
        assertNull(local.screen(stroke.copy(endX=320),requireNotNull(tap.box)))
        assertNull(local.screen(stroke,Box60(80,300,320,560)))
        assertNull(local.screen(stroke,Box60(90,10,320,560)))
    }

    @Test fun holdUsesSystemThresholdAndLeavesRoomForCompletion() {
        assertEquals(600L,GestureWindow174.holdMillis(400))
        assertEquals(1200L,GestureWindow174.holdMillis(1000))
        for(timeout in listOf(0,-1,1500,2000,Int.MAX_VALUE))assertNull(GestureWindow174.holdMillis(timeout))
    }
}
