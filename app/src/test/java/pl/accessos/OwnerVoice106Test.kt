package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class OwnerVoice106Test {
    private val clock=Grant61(Apps60.packages.getValue("clock"),"a",1,"Zegar",Access61.NAV)
    private val sample=Grant61("org.example.cards","b",2,"Karty",Access61.READ)
    private val grants=listOf(clock,sample).associateBy { it.alias }
    private val apps=grants.keys.map { "app_"+it }+"control61"
    private val local=listOf("local")
    private val remote=local+listOf("elara","hekate","lira")
    private fun task(withApps:Boolean=true)=Task50("Odczytaj publiczne dane.",if(withApps)apps else emptyList()).apply {
        if(withApps)applications95=grants.mapValues { Offer95(it.value,"generation") }
        supports70=true
        supports71=true
        acceptControl101(100)
    }

    @Test fun onlyThisOwnerTurnCanAcceptAnEchoedReadOrRevocation() {
        for(withApps in listOf(false,true)) {
            val task=task(withApps)
            val options=OwnerTools172(true,!withApps)
            val owner=OwnerVoice106(task,local,options){true}
            val status=MilaFrame("broad_status172")
            val revoke=MilaFrame("broad_revoke172")
            assertFalse(owner.accepts(revoke))
            options.echo("172",if(withApps)null else "167")
            assertTrue(owner.accepts(status))
            assertTrue(owner.accepts(revoke))
            assertEquals(!withApps,owner.accepts(MilaFrame("app_name167")))
            assertFalse(owner.accepts(MilaFrame("broad_grant172")))
            assertFalse(owner.accepts(MilaFrame("broad_revoke172","app_clock")))
            assertFalse(Owner105.frame(revoke))
            task.planning104=true
            assertFalse(owner.accepts(revoke))
            task.planning104=false
            owner.stop()
            assertFalse(owner.accepts(status))
        }
    }

    @Test fun missingEchoPreservesOldToolsButNoSettingsAction() {
        val options=OwnerTools172(true,true)
        val owner=OwnerVoice106(task(false),local,options){true}
        options.echo(null,null)
        assertTrue(owner.accepts(MilaFrame("plan","now.battery")))
        assertFalse(owner.accepts(MilaFrame("broad_status172")))
        assertFalse(owner.accepts(MilaFrame("app_name167")))
        assertTrue(runCatching { options.echo("172","167") }.isFailure)
        assertTrue(runCatching { OwnerTools172(false,true).echo("172","167") }.isFailure)
        assertTrue(runCatching { OwnerTools172(true,false).echo("171",null) }.isFailure)
        assertTrue(runCatching { OwnerVoice106(task(),local,OwnerTools172(true,true)){true} }.isFailure)
    }

    @Test fun aSettingsCommandIsExclusiveAndRequiresADoneFrame() {
        val session=MilaSession(online=true,extended101=true)
        val id=session.begin("Jakie ustawienie obowiązuje?")
        val frame=MilaFrame("broad_status172")
        val tools=OwnerTools172(true,false).apply { echo("172",null) }
        assertTrue(runCatching { session.event(id,frame,local) }.isFailure)
        session.event(id,frame,local,tools)
        assertNull(session.command(id))
        assertTrue(runCatching { session.event(id,MilaFrame("say","Odpowiedź"),local) }.isFailure)
        assertTrue(runCatching { session.event(id,MilaFrame("broad_revoke172"),local,tools) }.isFailure)
        session.event(id,MilaFrame("done"),local)
        assertSame(frame,session.command(id))
        session.interrupt()
        assertNull(session.command(id))
    }

    @Test fun localStatusNeverWritesAndRevokeNeedsVerifiedReadback() {
        var saved=true
        var writes=0
        fun perform(op:String,persist:Boolean)=OwnerVoice106.settings172(op,{ saved }) {
            writes++
            if(persist)saved=false
            true
        }
        assertTrue(perform("broad_status172",true).contains("jest włączony"))
        assertTrue(runCatching { perform("broad_grant172",true) }.isFailure)
        assertEquals(0,writes)
        assertTrue(perform("broad_revoke172",false).startsWith("Nie potwierdziłam"))
        assertTrue(perform("broad_revoke172",true).startsWith("Wyłączyłam"))
        assertTrue(perform("broad_revoke172",true).contains("jest wyłączony"))
        assertEquals(2,writes)
    }

    @Test fun startUsesASeparateCleanTurnAndTheCapturedOffer() {
        for(withApps in listOf(false,true)) {
            val task=task(withApps)
            val issued=OwnerVoice106(task,local){true}
            assertTrue(OwnerProtocol106.start(task.offered,issued.turn))
            assertTrue(issued.current())
            assertTrue(issued.accepts(MilaFrame("plan","now.battery")))
            assertFalse(issued.accepts(MilaFrame("plan","last.battery")))
            for(type in listOf("link","bundle","daily","resume","ask","flow","memory","control"))
                assertFalse(issued.accepts(MilaFrame(type)))
            assertEquals(withApps,issued.accepts(MilaFrame("navigate","clock")))
        }
        for(tools in listOf(listOf("app_clock"),listOf("control61"),apps+"gmail_read",apps+"app_music"))
            assertTrue(runCatching { OwnerVoice106(Task50("Cel",tools),local){true} }.isFailure)
        assertTrue(runCatching { OwnerVoice106(task().apply{applications95=emptyMap()},local){true} }.isFailure)
    }

    @Test fun multiAppPlanRequiresThisNegotiationAndNeverRestartsTheBudget() {
        val task=task()
        val offer=OwnerVoice106(task,local){true}
        val route=MilaFrame("navigate","clock|plan")
        val plan=Scope61.fromPlan(listOf(
            Subgoal61("a",clock.alias,"Odczytaj nagłówek"),
            Subgoal61("b",sample.alias,"Odczytaj podpis",listOf("a")),
            Subgoal61("c",clock.alias,"Sprawdź widoczny opis",listOf("b"))
        ),clock.alias,grants,task.controlCeiling101)
        assertFalse(offer.accepts(route))
        assertFalse(offer.launch("clock",plan,200))
        task.planning104=true
        assertTrue(offer.accepts(route))
        assertFalse(offer.accepts(MilaFrame("navigate","clock")))
        assertTrue(offer.launch("clock",plan,200))
        assertFalse(offer.launch(sample.alias,plan,200))
        assertFalse(offer.launch("clock",plan,99))
        task.acceptControl101(900_000)
        assertFalse(offer.launch("clock",plan,900_100))
        task.supports71=false
        assertFalse(offer.accepts(route))
        assertFalse(offer.launch("clock",plan,200))
        assertFalse(Owner105.frame(route))
    }

    @Test fun aSingleAppCanStartWithoutPlanningButNeverAccessAnUncapturedGrant() {
        val task=task()
        val offer=OwnerVoice106(task,local){true}
        val single=Scope61.parse("clock",task,grants)
        assertTrue(offer.launch("clock",single,100))
        val one=task(false)
        val isolated=OwnerVoice106(one,local){true}
        assertFalse(isolated.launch("clock",single,100))
        task.planning104=true
        assertFalse(offer.launch("clock",single,100))
    }

    @Test fun stopRevocationOrAFailedCheckCannotReviveAQueuedTurn() {
        for(reason in listOf("stop","revoke","failure")) {
            var active=true
            val task=task()
            val offer=OwnerVoice106(task,remote){ if(!active && reason=="failure")error("expired") else active }
            assertTrue(offer.current())
            if(reason=="stop")offer.stop() else active=false
            assertFalse(offer.current())
            active=true
            assertFalse(offer.accepts(MilaFrame("voice","elara")))
            assertFalse(offer.output("lira",false))
            assertFalse(offer.launch("clock",Scope61.parse("clock",task,grants),200))
            assertFalse(offer.accepts(MilaFrame("done")))
        }
    }

    @Test fun externalVoiceNeedsThisCatalogAndChoiceWhileMeasurementsStayLocal() {
        assertEquals(local,OwnerVoice106.catalog(false,remote,remote))
        assertEquals(local,OwnerVoice106.catalog(true,emptyList(),remote))
        assertEquals(local,OwnerVoice106.catalog(true,remote,local))
        assertEquals(remote,OwnerVoice106.catalog(true,remote+"ada",remote+"ada"))
        val selected=OwnerVoice106.catalog(true,remote,remote).toMutableList()
        val offer=OwnerVoice106(task(false),selected){true}
        selected.clear()
        for((asked,voice) in listOf("Elarę" to "elara","Hekate" to "hekate","Lirę" to "lira")){
            val session=MilaSession(online=true,extended101=true)
            val frame=MilaFrame("voice",voice)
            val ambiguous=session.begin("Jak brzmi ten głos?")
            assertEquals("refuse",session.checkedControl(ambiguous,frame,offer.voices).type)
            val id=session.begin("Zmień głos na "+asked)
            assertTrue(offer.accepts(frame))
            assertSame(frame,session.checkedControl(id,frame,offer.voices))
            assertTrue(offer.output(voice,false))
            assertFalse(offer.output(voice,true))
        }
        assertFalse(offer.output("ada",false))
        assertTrue(offer.output("local",true))
        assertFalse(Owner105.frame(MilaFrame("voice","elara")))
    }
}
