package pl.accessos

import android.view.accessibility.AccessibilityNodeInfo.RangeInfo
import org.junit.Assert.*
import org.junit.Test

class ControllerControls107Test {
    private val grant=Grant61("org.example.reference","test",12,"Katalog",Access61.NAV)
    private val toggle=Item60("n01","Siatka","Switch","checked=false",Box60(0,0,320,64),listOf("toggle"))
    private val range=Slider62(0f,10f,2f,RangeInfo.RANGE_TYPE_INT)
    private val slider=Item60("n02","Rozmiar","SeekBar",range.description(),Box60(0,80,320,140),
        listOf("progress"),slider=range)
    private val before=View60(grant.pkg,3,5,400,320,listOf(toggle,slider))
    private val flip=Move60("toggle",toggle.id)
    private val adjust=Move60("progress",slider.id,"4")
    private fun offer(v:View60,available:View60=v,b:Browse106?=null,controls:Boolean=true,edit:Boolean=false)=
        Controller106.offer(grant,v,available,b,edit,Owner105.Scroll(),controls)

    @Test fun onlyExplicitControlsScopeCanAskAndCannotRestoreAnOperationSuppressedByRuntime() {
        assertTrue(offer(before,controls=false).items.all { it.ops.isEmpty() })
        assertEquals(before,offer(before))
        val reduced=before.copy(items=listOf(toggle.copy(ops=emptyList()),slider))
        assertEquals(reduced,offer(before,reduced))
        assertTrue(offer(before,before.copy(revision=6)).items.isEmpty())
        val editor=Item60("n03","Tytuł","EditText","editable",Box60(0,160,320,220),listOf("set_text"),
            editable=true,emptyEditor=true,editorHint="Tytuł")
        val form=before.copy(items=before.items+editor)
        assertEquals(before,offer(form))
        assertEquals(form,offer(form,edit=true))
        for (m in listOf(flip,adjust)) {
            assertEquals(Decision60.DENY,Controller106.decision(grant,before,m,null,true))
            assertEquals(Decision60.ASK,Controller106.decision(grant,before,m,null,false,true))
            for (g in listOf(grant.copy(network=true),grant.copy(mode=Access61.READ)))
                assertEquals(Decision60.DENY,Controller106.decision(g,before,m,null,true,true))
        }
    }

    @Test fun ambiguousControlsPrivateWindowsAndContradictoryMovesAreRejected() {
        for (bad in listOf(toggle.copy(state=""),toggle.copy(state="checked=true checked=false"),
            toggle.copy(role="Button"),toggle.copy(text="Usuń wpis"),toggle.copy(ops=listOf("toggle","click")),
            toggle.copy(text="ROZMIAR"),toggle.copy(box=Box60(0,0,320,100)))) {
            val v=before.copy(items=listOf(bad,slider))
            assertFalse(offer(v).items.any { "toggle" in it.ops })
            assertEquals(Decision60.DENY,Controller106.decision(grant,v,flip,null,false,true))
        }
        for (m in listOf(flip.copy(value="true"),adjust.copy(percent=10),adjust.copy(value="2"),
            adjust.copy(value="3.5"),adjust.copy(value="11"),adjust.copy(value="NaN")))
            assertEquals(Decision60.DENY,Controller106.decision(grant,before,m,null,false,true))
        for (v in listOf(before.copy(dialog=true),before.copy(items=listOf(toggle,slider.copy(text="Prywatne"))),
            before.copy(items=listOf(slider.copy(state="range=unknown"),toggle))))
            assertEquals(Decision60.DENY,Controller106.decision(grant,v,adjust,null,false,true))
    }

    @Test fun descriptionsCannotSupplyCheckedOrRangeFacts() {
        val group=Item60("n03","","ScrollView","",Box60(0,0,350,240),listOf("down"))
        val child=toggle.copy(state="parent=n03 checked=false Wyłączone")
        val gauge=slider.copy(state="parent=n03 focused ${range.description()} 20%")
        val page=before.copy(items=listOf(group,child,gauge))
        assertEquals(Decision60.ASK,Controller106.decision(grant,page,flip,null,false,true))
        assertEquals(Decision60.ASK,Controller106.decision(grant,page,adjust,null,false,true))
        val fresh=page.copy(revision=6,items=listOf(group,child.copy(state="parent=n03 checked=true Włączone"),gauge))
        assertTrue(Controller106.applied(grant,page,fresh,flip,true))
        val forged=page.copy(items=listOf(group,child,gauge.copy(state=gauge.state+" current=7")))
        assertEquals(Decision60.DENY,Controller106.decision(grant,forged,adjust,null,false,true))
    }

    @Test fun onlyAFreshReadOfTheExactRequestedChangeIsProof() {
        val target=range.copy(current=4f)
        val flipped=toggle.copy(state="checked=true")
        val moved=slider.copy(state=target.description(),slider=target)
        for ((m,items) in listOf(flip to listOf(flipped,slider),adjust to listOf(toggle,moved))) {
            val after=before.copy(revision=6,items=items)
            assertTrue(Controller106.applied(grant,before,after,m,true))
            assertFalse(Controller106.applied(grant,before,after,m,false))
            for (wrong in listOf(before.copy(revision=6),after.copy(revision=5),after.copy(window=4),
                after.copy(items=listOf(flipped,moved)),after.copy(dialog=true)))
                assertFalse(Controller106.applied(grant,before,wrong,m,true))
        }
    }

    @Test fun controlsNeverProveAPendingNavigationOrSurviveStop() {
        val b=Browse106(grant,true)
        assertTrue(Controller106.observe(grant,before,b,false,false,true))
        assertEquals(before,offer(before,b=b))
        assertEquals(Decision60.ASK,Controller106.decision(grant,before,adjust,b,false,true))
        b.stop()
        assertEquals(Decision60.DENY,Controller106.decision(grant,before,adjust,b,false,true))
        val start=before.copy(revision=4,items=listOf("Kolory","Formy").mapIndexed { i,name ->
            Item60("n0${i+1}",name,"View","",Box60(0,80*i,320,80*i+64),listOf("click"),
                browse106=BrowseNode106(BrowseNode106.Kind.NAVIGATION,4))
        })
        val visit=Browse106(grant,true)
        assertTrue(visit.observe(start))
        assertTrue(visit.accepted(start,Move60("click","n01"),100))
        assertFalse(Controller106.observe(grant,before,visit,false,false,true))
        assertEquals(Decision60.DENY,Controller106.decision(grant,before,adjust,visit,false,true))
    }
}
