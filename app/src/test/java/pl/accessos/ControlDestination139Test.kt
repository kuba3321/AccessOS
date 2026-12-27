package pl.accessos

import android.view.accessibility.AccessibilityNodeInfo.RangeInfo
import org.junit.Assert.*
import org.junit.Test

class ControlDestination139Test {
    private val grant = Grant61("org.example.guide","signed",5,"Atlas",Access61.NAV)
    private val menu = View60(grant.pkg,8,1,360,600,listOf("Kolory","Widok").mapIndexed { i,name ->
        Item60("n0${i+1}",name,"View","",Box60(10,80*i,340,80*i+64),listOf("click"),
            browse106=BrowseNode106(BrowseNode106.Kind.NAVIGATION,4))
    })
    private val title = Item60("n01","Widok","TextView","heading",Box60(10,10,340,60),emptyList())
    private val info = Item60("n02","Podgląd mapy","TextView","",Box60(10,80,340,130),emptyList())
    private val range = Slider62(0f,10f,2f,RangeInfo.RANGE_TYPE_INT)
    private val slider = Item60("n03","Rozmiar", "SeekBar",range.description(),Box60(10,160,340,220),
        listOf("progress"),slider=range)
    private val detail = menu.copy(revision=2,items=listOf(title,info,slider))
    private val open = Move60("click","n02")
    private val read = Move60("done",slider.id)
    private val adjust = Move60("progress",slider.id,"4")
    private val back = Move60("back")

    private fun Browse106.see(v:View60,controls:Boolean=true) =
        Controller106.observe(grant,v,this,false,false,controls)
    private fun Browse106.checkMove(v:View60,m:Move60,controls:Boolean=true) =
        Controller106.decision(grant,v,m,this,false,controls)
    private fun Browse106.offered(v:View60,controls:Boolean=true) =
        Controller106.offer(grant,v,v,this,false,Owner105.Scroll(),controls)
    private fun pending() = Browse106(grant,true).apply {
        assertTrue(see(menu))
        assertEquals(Decision60.AUTO,checkMove(menu,open))
        assertEquals(listOf("click"),offered(menu).items.single { it.id==open.id }.ops)
        assertTrue(accepted(menu,open,100))
    }

    @Test fun untrustedDescriptionsCannotSupplyNativeFlags() {
        for (marker in listOf("heading","selected","focused heading"," heading ")) {
            val stored = HandsPolicy60.describe139(marker)
            assertFalse(stored.split(' ').any { it=="heading" || it=="selected" })
            assertNotEquals(stored,HandsPolicy60.describe139(stored))
        }
        assertEquals("2 items ~selected",HandsPolicy60.describe139("2 items selected"))
        assertEquals("25%",HandsPolicy60.describe139("25%"))
        assertFalse(HandsPolicy60.description108("parent=n07"))
    }

    @Test fun descriptiveSelectionDoesNotBecomeAnAndroidSelectionWhenSpoken() {
        for (text in listOf("not selected","unselected","2 items selected")) {
            val item = info.copy(state=text)
            assertFalse(Guard60.spoken(item).contains("Zaznaczone"))
        }
        assertTrue(Guard60.spoken(info.copy(state="parent=n01 selected")).contains("Zaznaczone"))
    }

    @Test fun descriptiveFlagsCannotEnableAControlTheServerWouldRefuse() {
        for (text in listOf("not selected","heading","[interactive]","(disabled)","~masked")) {
            val item=slider.copy(state=slider.state+" "+HandsPolicy60.describe139(text))
            assertFalse(Controller106.state(item,"progress"))
        }
        assertTrue(Controller106.state(slider.copy(state=slider.state+" 20%"),"progress"))
    }

    @Test fun sliderIsReadableWithoutMutationButChangingItRequiresConfirmation() {
        val run = pending()
        assertTrue(run.see(detail))
        assertEquals(1,run.depth)
        assertEquals(listOf("progress"),run.offered(detail).items.flatMap { it.ops })
        assertEquals(Decision60.AUTO,run.checkMove(detail,read))
        val proof = requireNotNull(ScreenReading60.capture(detail,slider.id))
        assertNotNull(proof.read(detail.copy(revision=3)))
        assertEquals(Decision60.ASK,run.checkMove(detail,adjust))
        assertEquals(1,run.verifiedMoves)
        assertEquals(0,run.verifiedReturns)
    }

    @Test fun losingControlsBlocksReadingAndChangingTheSliderButNotVerifiedBack() {
        val run = pending()
        assertTrue(run.see(detail))
        assertFalse(run.offered(detail,false).items.any { "progress" in it.ops })
        for (m in listOf(read,adjust)) assertEquals(Decision60.DENY,run.checkMove(detail,m,false))
        assertEquals(Decision60.AUTO,run.checkMove(detail,back,false))
        assertTrue(run.accepted(detail,back,200))
        val restored = menu.copy(revision=3)
        assertTrue(run.see(restored,false))
        assertEquals(0,run.depth)
        assertEquals(2,run.verifiedMoves)
        assertEquals(1,run.verifiedReturns)
        assertEquals(Decision60.DENY,run.checkMove(restored,open,false))
        assertEquals(Decision60.DENY,run.checkMove(restored,back,false))
    }

    @Test fun onlyTheRequestedFreshDetailWithIndependentPassiveEvidenceCanCompleteEntry() {
        val extra = Item60("n04","Opcje","Button","",Box60(10,250,340,310),listOf("click"))
        for (bad in listOf(detail.copy(revision=menu.revision),
            detail.copy(items=listOf(title.copy(text="Kolory"),info,slider)),
            detail.copy(items=listOf(title,slider)),
            detail.copy(items=listOf(title,info.copy(text="Kolory"),slider)),
            detail.copy(items=detail.items+extra))) {
            val run = pending()
            assertFalse(run.see(bad))
            assertEquals(0,run.verifiedMoves)
            assertEquals(Decision60.DENY,run.checkMove(bad,adjust))
        }
    }
}
