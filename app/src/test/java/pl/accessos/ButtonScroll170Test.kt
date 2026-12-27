package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ButtonScroll170Test {
    private val grant=Grant61("org.example.nature","signed",1,"Przyroda",Access61.NAV)
    private val down=Move60("down","n02")
    private val box=Box60(0,50,360,400)

    private fun view(y:Int=0,revision:Long=1):View60 {
        val header=Item60("n01","Przyroda","TextView","",Box60(0,0,180,40),emptyList())
        val root=Item60("n02","","ScrollView","",box,if(y==0) listOf("down") else listOf("up","down"))
        val titles=listOf("Rodzime","Klon","Dąb","Lipa","Buk","Modrzew","Topola","Jesion","Sosna")
        val rows=titles.mapIndexedNotNull { i,title ->
            val top=box.top+100*i-y
            if(top>=box.bottom || top+100<=box.top)return@mapIndexedNotNull null
            val area=Box60(10,maxOf(box.top,top),300,minOf(box.bottom,top+100))
            val id="n0${i-y/100+3}"
            if(i==0) Item60(id,title,"CheckBox","parent=n02 checked=false not checked",area,listOf("toggle"))
            else Item60(id,title,"Button","parent=n02",area,listOf("click"))
        }
        return View60(grant.pkg,8,revision,360,440,listOf(header,root)+rows)
    }

    private fun View60.change(id:String, edit:(Item60)->Item60) =
        copy(items=items.map { if(it.id==id) edit(it) else it })

    @Test fun onlyScrollEvenWithControlsAndNeverWithoutApproval() {
        val mixed=view().change("n05") { it.copy(role="TextView",ops=emptyList()) }
        for(v in listOf(view(),mixed,view(350).let { it.copy(items=it.items.drop(1)) })) {
            val run=Browse106(grant,true)
            assertTrue(run.observe(v))
            val offered=Controller106.offer(grant,v,v,run,false,Owner105.Scroll(),controls=true)
            assertEquals(v.items.single { it.id==down.id }.ops,offered.items.flatMap { it.ops })
            assertEquals(Decision60.AUTO,Controller106.decision(grant,v,down,run,false,controls=true))
            for(item in v.items.filter { it.role=="Button" || it.role=="CheckBox" }) {
                for(op in listOf("click","toggle"))
                    assertEquals(Decision60.DENY,Controller106.decision(grant,v,Move60(op,item.id),run,false,controls=true))
            }
            assertFalse(Browse106(grant,false).observe(v))
            run.stop()
            assertFalse(run.allows(v,down))
        }
    }

    @Test fun clippedOverlapAndIndependentReturnRequireFreshProof() {
        val first=view()
        val next=view(350,2)
        val run=Browse106(grant,true)
        assertTrue(run.observe(first))
        assertTrue(run.accepted(first,down,100))
        run.scroll(Scroll106.Sample(grant.pkg,8,2,110,box,350,550,350))
        assertTrue(run.observe(next))
        assertEquals(1,run.verifiedMoves)
        val restored=view(0,3)
        assertTrue(run.withdrawUnissued(next,restored,down))
        assertFalse(run.allows(restored,down))
        assertTrue(run.offer(next,next).items.isEmpty())
        val stable=restored.copy(revision=4)
        assertTrue(run.observe(stable))
        assertEquals(down,run.restoredMove170(stable,down))
        assertTrue(run.accepted(stable,down,200))
        run.scroll(Scroll106.Sample(grant.pkg,8,5,210,box,350,550,350))
        assertTrue(run.observe(next.copy(revision=5)))
        assertTrue(run.allows(next.copy(revision=5),down))
        assertFalse(run.withdrawUnissued(next.copy(revision=5),view(0,6),down))
    }

    @Test fun aSingleClippedRowCannotProveMotionAloneOrOverrideTheOffset() {
        for(y in listOf(null,200)) {
            val run=Browse106(grant,true)
            assertTrue(run.observe(view()))
            assertTrue(run.accepted(view(),down,100))
            if(y!=null)run.scroll(Scroll106.Sample(grant.pkg,8,2,110,box,y,550,y))
            assertFalse(run.observe(view(350,2)))
        }
        val page=checkNotNull(BrowsePage106.read(grant,view()))
        val partial=view(160,2)
        assertTrue(page.shifted(down,checkNotNull(BrowsePage106.read(grant,partial)),false))
        for(bad in listOf(partial.change("n04") { it.copy(box=it.box.copy(top=91)) },
            partial.change("n01") { it.copy(text="Inny dział") },
            partial.change("n03") { it.copy(text="Wierzba") })) {
            assertFalse(page.shifted(down,checkNotNull(BrowsePage106.read(grant,bad)),false))
        }
    }

    @Test fun aCheckboxStillOnScreenMustKeepItsNativeState() {
        fun withCheck(v:View60,checked:Boolean)=v.copy(items=v.items.map {
            when(it.text) {
                "Rodzime" -> it.copy(role="Button",ops=listOf("click"),state="parent=n02")
                "Dąb" -> it.copy(role="CheckBox",ops=listOf("toggle"),state="parent=n02 checked=$checked")
                else -> it
            }
        })
        val first=checkNotNull(BrowsePage106.read(grant,withCheck(view(),false)))
        val shifted=view(160,2)
        assertTrue(first.shifted(down,checkNotNull(BrowsePage106.read(grant,withCheck(shifted,false))),false))
        assertFalse(first.shifted(down,checkNotNull(BrowsePage106.read(grant,withCheck(shifted,true))),false))
    }

    @Test fun rejectAmbiguousOrSensitiveSurfaces() {
        val v=view()
        for(bad in listOf(v.change("n04") { it.copy(text="Kod weryfikacyjny 5555") },
            v.change("n03") { it.copy(state="parent=n02 checked=unknown") },
            v.change("n04") { it.copy(state="parent=n01") },
            v.change("n04") { it.copy(box=it.box.copy(top=149)) },
            v.change("n04") { it.copy(ops=listOf("click","long")) },
            v.change("n05") { it.copy(text="Klon") },
            v.change("n02") { it.copy(ops=listOf("down","click")) },
            v.copy(localOcrVeto=true),v.copy(dialog=true))) {
            assertFalse(BrowsePage106.read(grant,bad)?.scrollable(down)==true)
        }
        assertFalse(BrowsePage106.read(grant.copy(mode=Access61.READ),v)?.scrollable(down)==true)
        assertFalse(BrowsePage106.read(grant.copy(network=true),v)?.scrollable(down)==true)
        assertFalse(BrowsePage106.read(grant,v,hybrid149=true)?.scrollable(down)==true)
    }
}
