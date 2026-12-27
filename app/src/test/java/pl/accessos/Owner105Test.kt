package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Owner105Test {
    private val grant=Grant61("com.example.index","sig",2,"Indeks",Access61.NAV,autoTabs=true)
    private val tab=Item60("n01","Funkcje","Tab","",Box60(0,0,85,55),listOf("click"),true)
    private val view=View60(grant.pkg,23,14,100,100,listOf(tab))

    @Test fun sameMotionNeedsNewLabelsInTheSameListNotAnAnimationOrClock() {
        val scroll=Item60("n02","","ScrollView","",Box60(0,20,100,100),listOf("down"))
        val row=Item60("n03","Alfa","TextView","parent=n02",Box60(5,30,90,80),emptyList())
        val initial=view.copy(items=listOf(scroll,row))
        val progress=Owner105.Scroll()
        val move=Move60("down","n02")
        progress.accepted(initial,move)
        val changed=initial.copy(revision=15,items=listOf(scroll,row.copy(box=Box60(5,25,90,75)),
            row.copy(id="n04",role="TextClock",text="10:20"),row.copy(id="n05",text="Inny",box=Box60(5,0,85,18))))
        assertFalse(progress.allows(changed,move))
        progress.accepted(changed,Move60("wait"))
        assertFalse(progress.allows(changed,move))
        val next=changed.copy(items=listOf(scroll,row.copy(text="Beta")))
        assertTrue(progress.allows(next,move))
        assertFalse(progress.allows(next.copy(window=99),move))
        assertTrue(progress.allows(changed,Move60("done","n03")))
    }

    @Test fun noPagerThroughListScope() {
        val list=Item60("n02","","ScrollView","",Box60(0,0,100,100),listOf("down","right"))
        val nav=grant.copy(autoTabs=false)
        fun allowed(item:Item60,op:String)=Owner105.permits(nav,view.copy(items=listOf(item)),Move60(op,item.id))
        assertTrue(allowed(list,"down"))
        for(role in listOf("ViewPager","ViewPager2","HorizontalScrollView","SeekBar"))assertFalse(role,allowed(list.copy(role=role),"down"))
        assertFalse(allowed(list,"right"))
        assertFalse(allowed(list.copy(role="RecyclerView",pager105=true),"down"))
    }

    @Test fun onlyCurrentDeviceReadsMayBePlanned(){
        assertTrue(Owner105.frame(MilaFrame("plan","now.battery,now.charging")))
        for(step in listOf("first.battery","now.charging,last.battery","now.unknown","now.battery,now.battery"))
            assertFalse(Owner105.frame(MilaFrame("plan",step)))
        for(kind in listOf("read","resume","control","daily","flow","agenda_range","voice"))
            assertFalse(Owner105.frame(MilaFrame(kind,"now.battery")))
        assertFalse(Owner105.frame(MilaFrame("navigate","dynamic|admin")))
    }

    @Test fun everyAliasSentMustHaveAnUnrevokedBinding(){
        val offer=listOf("app_a","app_b")
        assertTrue(Owner105.complete(offer,setOf("b","a")))
        assertFalse(Owner105.complete(offer,setOf("a")))
        assertFalse(Owner105.complete(offer,setOf("a","c")))
        assertFalse(Owner105.complete(offer+listOf("app_a"),setOf("b","a")))
    }

    @Test fun noSilentPairingUpgradeOrDowngrade(){
        assertEquals(Access96.NONE,Access96.negotiate("owner",true,true))
        assertEquals(Access96.OWNER,Access96.negotiate("owner",true,true,true))
        assertEquals(Access96.NONE,Access96.negotiate("owner",false,true,true))
        assertTrue(Owner105.exchange(true,true,"owner","105"))
        assertTrue(Owner105.exchange(false,true,"reader",null))
        assertFalse(Owner105.exchange(false,true,"owner","105"))
        assertFalse(Owner105.exchange(true,true,"dev","105"))
        assertFalse(Owner105.exchange(true,true,"owner",null))
        assertFalse(Owner105.exchange(true,false,"owner","105"))
    }

    @Test fun limitToPublicOfflineGrantsAndRecheckAgainstLiveTab(){
        assertTrue(Access96.OWNER.permits(grant))
        assertTrue(Access96.OWNER.permits(grant.copy(mode=Access61.READ,autoTabs=false)))
        for (blocked in listOf(grant.copy(network=true),grant.copy(assisted95=true),
            grant.copy(mode=Access61.VISUAL),grant.copy(pkg="com.android.calendar"),
            grant.copy(pkg="other.password.manager"),grant.copy(signer="")))assertFalse(Access96.OWNER.permits(blocked))
        val click=Move60("click",tab.id)
        assertTrue(Owner105.permits(grant,view,click))
        assertFalse(Owner105.permits(grant,view.copy(dialog=true),click))
        assertFalse(Owner105.permits(grant,view.copy(items=listOf(tab.copy(role="Button",verifiedTab=false))),click))
        assertFalse(Owner105.permits(grant,view,click.copy(value="inject")))
        assertFalse(Owner105.permits(grant.copy(autoTabs=false),view,click))
        for (op in listOf("toggle","tap","open","back","vision","progress","set_text","long","home","split"))
            assertFalse(Owner105.permits(grant,view,Move60(op,tab.id)))
    }
}
