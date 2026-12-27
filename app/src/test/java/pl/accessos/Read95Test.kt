package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Read95Test {
    private val grant = Grant61("org.example.transport","fixture",1,"Podróże",Access61.NAV,network=true,assisted95=true)
    private val goal = "Podróże, sprawdź Rozkład oraz opóźnienie"
    private val item = Item60("n39","OPÓŹNIENIE pociągu 7 minut","TextView","parent=n28",Box60(13,17,113,220),emptyList())
    private val view = View60(grant.pkg,52,16,700,1400,listOf(item))
    private val answer = """{"op":"done","id":"n01"}"""

    private class Calls(val app:String) : Read95.Port {
        var frames = listOf(MilaFrame("navigate",app),MilaFrame("done"))
        var reply = """{"op":"done","id":"n01"}"""
        var task:Task50? = null
        var packet:Map<String,Any>? = null
        var cancelled = false
        var afterPlan:()->Unit = {}
        var afterStep:()->Unit = {}
        override fun plan(task:Task50,valid:()->Boolean):List<MilaFrame> {
            this.task = task
            task.supports70 = true
            afterPlan()
            return frames
        }
        override fun step(body:Map<String,Any>):String {
            packet = body
            afterStep()
            return reply
        }
        override fun stop() { cancelled = true }
    }
    private val calls = Calls(grant.alias)
    private val reader = Read95(calls)

    @Test fun regularGrantAloneCannotSelect() {
        assertNull(reader.select(goal,grant.copy(assisted95=false),view){true})
        assertNull(calls.task)
    }

    @Test fun packetContainsOnlyGoalWordsAndConstantShapes() {
        val both = item.copy(id="n07",text="opóźnienie ROZKŁAD ukryta treść")
        val two = view.copy(items=listOf(item,both))
        assertEquals("n07",reader.select(goal,grant,two){true})
        val task = requireNotNull(calls.task)
        assertEquals(listOf("app_"+grant.alias),task.offered)
        assertEquals(goal,task.goal)
        fun node(id:String,text:String) = mapOf("id" to id,"text" to text,"role" to "TextView",
            "state" to "", "box" to listOf(0,0,1,1),"ops" to emptyList<String>())
        val screen = mapOf("app" to grant.alias,"dialog" to false,"image" to "",
            "trail" to emptyList<String>(),"ops" to emptyList<String>(),
            "nodes" to listOf(node("n01","Rozkład opóźnienie"),node("n02","opóźnienie")))
        assertEquals(mapOf("task" to mapOf("id" to task.id,"tools" to task.offered,"seq" to 1),
            "text" to goal,"history" to emptyList<String>(),"voices" to listOf("local"),"screen" to screen),calls.packet)
        assertTrue(Read95.eligible(goal,grant,two,"n07"))
        assertFalse(Read95.eligible(goal,grant,two,"n01"))
    }

    @Test fun noMatchOrAmbiguousLabelSendsNothing() {
        for (v in listOf(view.copy(items=listOf(item.copy(text="Podróże oraz na czas"))),
            view.copy(items=listOf(item.copy(text="opóźnieniem"))),
            view.copy(items=listOf(item,item.copy(id="n51",text="opóźnienie 2 minuty"))),
            view.copy(items=listOf(item,item.copy(text="Rozkład"))))) {
            assertNull(Read95(calls).select(goal,grant,v){true})
            assertNull(calls.task)
        }
    }

    @Test fun invalidViewAndCredentialsFailBeforePlan() {
        for (v in listOf(view.copy(pkg="another.app"),view.copy(dialog=true),
            view.copy(items=listOf(item.copy(state="masked"))),
            view.copy(items=listOf(item.copy(role="Button",ops=listOf("click")))),
            view.copy(items=listOf(item,item.copy(id="n01",editable=true))),
            view.copy(items=listOf(item,item.copy(id="n05",text="Podaj hasło"))))) {
            assertNull(Read95(calls).select(goal,grant,v){true})
        }
        for (secret in listOf("PIN", "1 2 3 4","token", "abc@example.org","numer karty"))
            assertNull(Read95(calls).select("$goal $secret",grant,view){true})
        assertNull(Read95(calls).select(goal,grant.copy(network=false),view){true})
        assertNull(calls.task)
    }

    @Test fun onlySingleMatchingNavigationAllowsStep() {
        val launch = MilaFrame("navigate",grant.alias)
        val done = MilaFrame("done")
        for (bad in listOf(listOf(launch),listOf(launch,MilaFrame("say","tekst"),done),
            listOf(MilaFrame("navigate","music"),done),listOf(MilaFrame("navigate",grant.alias+"|[]"),done),
            listOf(MilaFrame("refuse"),done))) {
            calls.frames = bad
            assertNull(Read95(calls).select(goal,grant,view){true})
            assertNull(calls.packet)
        }
    }

    @Test fun onlyExactDoneOfOfferedIdIsAccepted() {
        for (bad in listOf(answer.replace("n01","n39"),answer.replace("done","click"),
            answer.replace("}", ""","value":"x"}"""),"""{"op":"abort"}""","")) {
            calls.reply=bad
            assertNull(Read95(calls).select(goal,grant,view){true})
        }
        calls.reply=answer
        assertEquals("n39",reader.select(goal,grant,view){true})
        assertNull(reader.select(goal,grant,view){true})
    }

    @Test fun lateApprovalLossAndStopDiscardResponse() {
        var active = true
        calls.afterPlan = { active=false }
        assertNull(Read95(calls).select(goal,grant,view){active})
        assertNull(calls.packet)
        calls.afterPlan = {}
        calls.afterStep = { reader.stop() }
        assertNull(reader.select(goal,grant,view){true})
        assertTrue(calls.cancelled)
        assertNotNull(calls.packet)
    }
}
