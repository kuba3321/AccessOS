package pl.accessos

import android.view.accessibility.AccessibilityNodeInfo.RangeInfo
import org.junit.Assert.*
import org.junit.Test
import pl.accessos.BrowseNode106.Kind

class ControlLabel138Test {
    private val grant = Grant61("org.example.reference","signed",4,"Atlas",Access61.NAV)
    private val caption = Item60("n01","Siatka","TextView","",Box60(20,30,165,90),emptyList())
    private val toggle = Item60("n02","","Switch","checked=false",Box60(200,30,360,90),listOf("toggle"))
    private val range = Slider62(0f,10f,2f,RangeInfo.RANGE_TYPE_INT)
    private val slider = Item60("n02","","SeekBar",range.description(),toggle.box,listOf("progress"),slider=range)
    private val link = mapOf(toggle.id to caption.id)
    private val flip = Move60("toggle",toggle.id)
    private fun view(vararg items:Item60) = View60(grant.pkg,3,7,400,320,items.toList())
    private fun projected(v:View60) = ControlLabel138.project(v,link)
    private fun decision(v:View60,m:Move60,controls:Boolean) =
        Controller106.decision(grant,v,m,null,edit=false,controls=controls)

    @Test fun onlyTheExplicitLinkCanNameAnEmptyControlAndItStillRequiresConfirmation() {
        for ((control,move) in listOf(toggle to flip,slider to Move60("progress",slider.id,"4"))) {
            val raw = view(caption,control)
            assertEquals(raw,ControlLabel138.project(raw,emptyMap()))
            assertEquals(Decision60.DENY,decision(raw,move,true))
            val before = projected(raw)
            val named = control.copy(text=caption.text,linkedLabel138=caption.box)
            assertEquals(view(caption,named),before)
            assertEquals(Decision60.DENY,decision(before,move,false))
            assertEquals(Decision60.ASK,decision(before,move,true))
            assertEquals(Decision60.DENY,decision(before,move.copy(id=caption.id),true))
            assertEquals(before,Controller106.offer(grant,before,before,null,false,Owner105.Scroll(),true))
            assertTrue(Controller106.offer(grant,before,before,null,false,Owner105.Scroll(),false)
                .items.all { it.ops.isEmpty() })
            val target = range.copy(current=4f)
            val changed = if (move==flip) toggle.copy(state="checked=true")
                else slider.copy(state=target.description(),slider=target)
            val fresh = view(caption,changed).copy(revision=8)
            val after = projected(fresh)
            assertTrue(Controller106.applied(grant,before,after,move,true))
            assertFalse(Controller106.applied(grant,before,after,move,false))
            assertFalse(Controller106.applied(grant,before,fresh,move,true))
            for (other in listOf(caption.copy(text="Linie"),caption.copy(box=caption.box.copy(left=25)))) {
                val rebound = projected(view(other,changed).copy(revision=8))
                assertEquals(Decision60.ASK,decision(rebound,move.copy(value=if(move==flip) "" else "6"),true))
                assertFalse(Controller106.applied(grant,before,rebound,move,true))
            }
        }
    }

    @Test fun browseCanReadAnOfferedControlWithoutIssuingOrReplayingItsAction() {
        for (v in listOf(projected(view(caption,slider)),view(slider.copy(text=caption.text)))) {
            val b = Browse106(grant,true)
            assertTrue(Controller106.observe(grant,v,b,false,false,true))
            val read = Move60("done",slider.id)
            fun allowed(screen:View60=v,move:Move60=read,scope:Boolean=true) =
                Controller106.decision(grant,screen,move,b,false,scope)
            assertEquals(listOf(slider.id),Controller106.offer(grant,v,v,b,false,Owner105.Scroll(),true).items.map { it.id })
            assertEquals(Decision60.AUTO,allowed())
            assertEquals(Decision60.DENY,allowed(scope=false))
            assertEquals(Decision60.DENY,allowed(v.copy(revision=v.revision+1)))
            assertEquals(Decision60.DENY,allowed(move=read.copy(id=caption.id)))
            assertEquals(Decision60.DENY,allowed(move=read.copy(value="7")))
            assertEquals(Decision60.ASK,allowed(move=Move60("progress",slider.id,"4")))
            b.stop()
            assertEquals(Decision60.DENY,allowed())
        }
    }

    @Test fun siblingsMayShareAPlainContainerButCannotBorrowFromAnotherParent() {
        val group = Item60("n03","","LinearLayout","",Box60(5,5,380,145),emptyList())
        val label = caption.copy(state="parent=n03")
        val control = toggle.copy(state="parent=n03 checked=false")
        val linked = projected(view(group,label,control))
        assertEquals(view(group,label,control.copy(text=label.text,linkedLabel138=label.box)),linked)
        assertEquals(Decision60.ASK,decision(linked,flip,true))
        for (bad in listOf(view(group,caption,control),view(group,label,toggle),view(label,control),
            view(group,label.copy(state="parent=n04"),control))) assertEquals(bad,projected(bad))
    }

    @Test fun ambiguousGeometryRepeatedLabelsAndIncompleteRelationsDoNotCreateNames() {
        val raw = view(caption,toggle)
        val other = toggle.copy(id="n03",box=Box60(200,130,360,190))
        val shared = view(caption,toggle,other)
        assertEquals(shared,ControlLabel138.project(shared,link+(other.id to caption.id)))
        for (bad in listOf(mapOf(caption.id to toggle.id),mapOf(toggle.id to "n09"),
            mapOf(toggle.id to toggle.id),link+("n08" to "n09")))
            assertEquals(raw,ControlLabel138.project(raw,bad))
        val duplicate = caption.copy(id="n04",text="SIATKA",box=Box60(20,130,165,190))
        for (v in listOf(view(caption,toggle,duplicate),view(caption,toggle,duplicate.copy(id=caption.id)),
            view(caption,toggle.copy(box=Box60(150,30,360,90))),
            view(caption,toggle,other.copy(box=caption.box)),view(caption,toggle,other.copy(box=toggle.box)),
            raw.copy(dialog=true))) assertEquals(v,projected(v))
    }

    @Test fun foreignRolesActionsPrivateDataAndLocalMetadataDisqualifyThePair() {
        for (bad in listOf(caption.copy(text=""),caption.copy(text="Kod dostępu"),caption.copy(text="Usuń wpis"),
            caption.copy(role="Button"),caption.copy(role="EditText"),caption.copy(role="WebView"),
            caption.copy(state="heading"),caption.copy(state="masked"),caption.copy(state="focused"),
            caption.copy(ops=listOf("click")),caption.copy(editable=true),caption.copy(editorHint="Filtr"),
            caption.copy(editorText="Dane"),caption.copy(searchField=true),caption.copy(verifiedWrite=true),
            caption.copy(pager105=true),caption.copy(display104=Display104.TIME),
            caption.copy(browse106=BrowseNode106(Kind.ROW,2)))) {
            val raw = view(bad,toggle)
            assertEquals(raw,projected(raw))
        }
        for (bad in listOf(toggle.copy(text="Własna nazwa"),toggle.copy(role="Button"),
            toggle.copy(ops=listOf("toggle","click")),toggle.copy(state="checked=unknown"),
            toggle.copy(verifiedTab=true),toggle.copy(pager105=true),toggle.copy(editable=true),
            toggle.copy(browse106=BrowseNode106(Kind.ROW,2)),slider.copy(slider=null))) {
            val raw = view(caption,bad)
            assertEquals(raw,projected(raw))
        }
    }

    @Test fun aCopiedNameOrAnOrphanedLinkCannotStandInForTheLiveCaption() {
        val named = toggle.copy(text=caption.text,linkedLabel138=caption.box)
        for (bad in listOf(view(named),view(caption,named.copy(linkedLabel138=null)),
            view(caption,named.copy(linkedLabel138=caption.box.copy(left=25))),
            view(caption.copy(text="Linie"),named),view(caption.copy(ops=listOf("click")),named)))
            assertEquals(Decision60.DENY,decision(bad,flip,true))
    }
}
