package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Routine83Test {
    private val grant=Grant61("com.android.deskclock","signature",1,"Zegar",Access61.NAV)
    private val tab=Item60("n01","Czas","Tab","selected",Box60(0,0,110,80),emptyList(),verifiedTab=true)
    private val other=tab.copy(id="n02",text="Świat",state="",box=Box60(110,0,220,80),ops=listOf("click"))
    private val v=View60(grant.pkg,2,4,300,480,listOf(tab,other))
    private val m=Move60("click","n02")
    private val end=v.copy(revision=5,items=listOf(tab.copy(state="",ops=other.ops),other.copy(state="selected",ops=emptyList())))
    private val now=9000000L
    private val first="a".repeat(32)
    private val second="b".repeat(32)
    private val bytes=byteArrayOf()

    @Test fun procedureOnlyRanksALivePathAfterVerifiedDependencies(){
        fun run(data:ByteArray,paths:ByteArray,expected:Move60?,key:String="a".repeat(64)):ByteArray{
            val p=Planner61.create(listOf(Subgoal61("a","clock","Odczyt"),Subgoal61("b","clock","Sprawdź",listOf("a"))),"clock",setOf("clock"))!!
            val proc=Routine83(p,mapOf("clock" to key),data)
            assertNull(proc.save(now))
            proc.observe(grant,v)
            assertTrue(p.verify("clock",v,v,Move60("done",tab.id)))
            proc.verified(grant,v)
            proc.observe(grant,v)
            assertEquals(expected,proc.prefer(grant,v,listOf(m),paths,now))
            assertNull(proc.prefer(grant,v,emptyList(),paths,now))
            proc.begin(grant,v,m)
            proc.arrived(grant,end,true)
            assertTrue(p.verify("clock",end,end,Move60("done",other.id)))
            proc.verified(grant,end)
            assertEquals(3,p.completed83)
            val result=proc.save(now)!!
            assertNull(proc.save(now))
            return result
        }
        val once=Paths82.learn(bytes,grant,v,m,end,true,first,now)
        val paths=Paths82.learn(once,grant,v,m,end,true,second,now)
        val a=run(bytes,paths,null)
        val b=run(a,paths,null)
        assertEquals(1,Routine83.count(b,now))
        run(b,paths,m)
        run(b,once,null)
        run(b,paths,null,"b".repeat(64))
        assertTrue(Routine83.prune(b,now+2592000000L).isEmpty())
    }

    @Test fun caseGuardAllowsOnlyOnePendingGenerationAndFailureNoticeCannotResume(){
        assertTrue(Continuity83.sameWrite(12,12,false,false,false))
        assertTrue(Continuity83.sameWrite(12,13,true,false,false))
        assertFalse(Continuity83.sameWrite(12,14,true,false,false))
        assertFalse(Continuity83.sameWrite(12,13,false,false,true))
        assertFalse(Continuity83.sameWrite(12,13,false,true,false))
        assertTrue(Continuity83.sameWrite(12,13,false,true,true))
        assertFalse(Continuity83.sameWrite(12,14,false,true,true))
    }

    @Test fun cannotTurnAnActionButtonIntoAnExplorableTab(){
        assertFalse(TabBar61.tabOrigin("android.widget.ImageButton","ImageButton"))
        assertFalse(TabBar61.tabOrigin("custom.SaveButton","View"))
        assertFalse(TabBar61.tabOrigin("android.webkit.WebView","View"))
        assertTrue(TabBar61.tabOrigin("android.widget.LinearLayout","LinearLayout"))
        assertTrue(Explore83.riskyTitle("Zapisz"))
        assertFalse(Explore83.riskyTitle("Wyniki"))
    }

    @Test fun savedInquiryCannotIssueAChangeOrAnUnconfirmedClick(){
        assertTrue(Continuity83.safe(grant,v,m))
        val unsafe=v.copy(items=listOf(other.copy(verifiedTab=false,role="Button",ops=listOf("set_text","click","toggle"))))
        assertTrue(Continuity83.offer(grant,unsafe,unsafe).items.single().ops.isEmpty())
        assertFalse(Continuity83.safe(grant,v.copy(dialog=true),m))
        assertFalse(Continuity83.safe(grant,v.copy(items=listOf(other.copy(verifiedTab=false,role="Button"))),m))
        listOf("toggle","set_text","progress","home","long","tap","vision","read_image").forEach{
            assertFalse(Continuity83.safe(grant,v,m.copy(op=it)))
        }
    }
}
