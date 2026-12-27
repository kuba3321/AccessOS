package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Access96Test {
    private val grant = Grant61("org.example.transport","fixture",1,"Podróże",Access61.NAV,network=true,assisted95=true)
    private val key = Binding96(grant,"generation","permission","task","epoch")
    private val view = View60(grant.pkg,52,16,700,1400,listOf(
        Item60("n39","Opóźnienie 7 minut","TextView","parent=n28",Box60(13,17,113,220),emptyList()),
        Item60("n27","Rozkład wieczorny","TextView","",Box60(14,230,110,310),emptyList())))
    @Test fun currentTaskNeverInheritsUnrelatedTopicsOrModelText(){
        val task=Task50("A jutro?",listOf("app_"+grant.alias))
        val history=listOf("Rozkład w sobotę","Niepowiązana sprawa","Chodziło o niedzielę").map{MilaExchange(it,"odpowiedź")}
        task.turns96=listOf(task.goal)
        task.disclosed96=3
        assertEquals(grant.alias,task.route96(grant.alias+"|turns96=0,2",history))
        assertEquals(listOf(history[0].user,history[2].user,task.goal),task.turns96)
        for(suffix in listOf("0,0","1,0","3","-1","1,2,","0|turns96=1","abc")){
            assertTrue(runCatching{task.route96(grant.alias+"|turns96="+suffix,history)}.isFailure)
        }
        val empty=Task50("Czas",listOf("app_"+grant.alias))
        empty.route96(grant.alias+"|turns96=1",history)
        assertTrue(empty.turns96.isEmpty())
    }
    @Test fun noUpgradeAndNoFallback() {
        assertEquals(Access96.NONE,Access96.negotiate("reader",false,true))
        assertEquals(Access96.NONE,Access96.negotiate("reader",true,false))
        assertEquals(Access96.NONE,Access96.negotiate(null,true,true))
        assertEquals(Access96.READER,Access96.negotiate("reader",true,true))
        assertFalse(Access96.READER.permits(grant.copy(assisted95=false)))
        assertFalse(Access96.READER.permits(grant.copy(autoTabs=true)))
        assertTrue(Access96.READER.permits(grant))
        assertFalse(Access96.NONE.permits(grant))
        assertFalse(Access96.READER.accepts("dev",true))
        assertFalse(Access96.READER.accepts("reader",false))
    }
    @Test fun proofCannotCrossAccountOrTaskAndPublicNeverProvesIdentity(){
        val proof=Evidence96(key,view)
        assertEquals(Level96.V1,proof.level(key,view))
        assertEquals(Level96.V2,proof.level(key,view,setOf("n39")))
        assertEquals(Level96.V0,proof.level(key,view,setOf("made-up")))
        assertEquals(Level96.V0,proof.level(key,view.copy(window=55),setOf("n39")))
        for(other in listOf(key.copy(task="b"),key.copy(grant=grant.copy(version=2)),key.copy(owner="b"),
            key.copy(namespace="b"),key.copy(generation="b"), key.copy(account="verified-account")))
            assertEquals(Level96.V0,proof.level(other,view,setOf("n39")))
    }
    @Test fun officialProofRequiresOneFreshAccountBoundAttempt(){
        val phone=Epoch90()
        val account=Epoch90()
        val scope=AccountScope96("gmail","test-reader","mail-task",phone.now(),account.now())
        fun proof()=ProviderCheck96(scope)
        assertEquals(Level96.V0,proof().take(scope,false))
        val one=proof()
        assertEquals(Level96.V3,one.take(scope,true))
        assertEquals(Level96.V0,one.take(scope,true))
        for(other in listOf(scope.copy(source="other"),scope.copy(account="other"),scope.copy(task="other"),
            scope.copy(device=phone.now()),scope.copy(session=account.now()))) {
            val check=proof()
            assertEquals(Level96.V0,check.take(other,true))
            assertEquals(Level96.V0,check.take(scope,true))
        }
        account.advance()
        assertEquals(Level96.V0,proof().take(scope,true))
        phone.advance()
        assertEquals(Level96.V0,proof().take(scope,true))
    }
    @Test fun protectedOrRevokedCannotReachNetwork(){
        var packets=0
        val calls=object:Read95.Port{
            override fun plan(task:Task50,valid:()->Boolean):List<MilaFrame> {
                packets++
                task.supports70=true
                return listOf(MilaFrame("navigate",grant.alias),MilaFrame("done"))
            }
            override fun step(body:Map<String,Any>):String{
                packets++
                assertFalse(body.toString().contains("wieczorny"))
                assertFalse(body.toString().contains("7 minut"))
                return """{"op":"done","ids":["n02","n01"]}"""
            }
            override fun stop() {}
        }
        val goal="Sprawdź rozkład\nI opóźnienie o 17:20"
        assertNull(Read95(calls).results96(goal,grant,view){false})
        assertNull(Read95(calls).results96("PIN 4682",grant,view){true})
        assertNull(Read95(calls).results96(goal,grant,view.copy(items=listOf(view.items.first().copy(text="Opóźnienie OTP 123456")))){true})
        assertEquals(0,packets)
        assertEquals(listOf("n27","n39"),Read95(calls).results96(goal,grant,view){true})
        assertEquals(2,packets)
    }
}
