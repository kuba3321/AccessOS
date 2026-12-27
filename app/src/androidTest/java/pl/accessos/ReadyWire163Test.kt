package pl.accessos

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ReadyWire163Test {
    private val grant = Grant61("org.example.reference","test",12,"Katalog",Access61.READ)
    private val view = View60(grant.pkg,3,7,320,480,listOf(
        Item60("n01","Kolory","TextView","",Box60(8,20,280,90),emptyList())))
    private val task = Task50("Porównaj tytuły.",listOf("app_clock","app_"+grant.alias,"control61")).apply {
        supports70=true
        supports71=true
        supportsDefer=true
        planning104=true
        choices163=true
        acceptControl101(0L)
    }

    private fun phase(count:Int=2):JSONObject {
        val ready = JSONArray()
        for (i in 1..count) ready.put(JSONObject().put("id","r$i")
            .put("app",if(i==1)"clock" else grant.alias).put("objective","Porównaj tytuł $i"))
        return JSONObject().put("context",JSONArray(listOf("Odczytaj kolory.")))
            .put("next","clock").put("ready163",ready)
    }
    private fun packet(p:JSONObject) = Wire60.packet(task,1,grant.alias,view,emptyList(),null,grant,p)
    private fun reply(id:String) = """{"op":"defer","choice163":"$id","advance":"${grant.alias}"}"""
    private fun denied(action:()->Unit) = assertTrue(runCatching(action).isFailure)

    @Test fun exactChoiceSurvivesRepeatedAppAliasesAndSplit() {
        val offered = phase(19).put("split104",true)
        val body = packet(offered)
        offered.getJSONArray("ready163").getJSONObject(1).put("app","clock")
        OwnerProtocol106.checkScreen(body,true,null,choices163=true)
        val screen = body.getJSONObject("screen")
        for(id in listOf("r2","r19"))
            assertEquals(Move60("defer",value=id),Wire60.authorized(reply(id),view,screen,choices163=true))
        assertEquals(Move60("done","n01"),Wire60.authorized(
            """{"op":"done","id":"n01","advance":"clock"}""",view,screen,choices163=true))
    }

    @Test fun missingNegotiationAndMalformedOffersFailBeforeDisclosure() {
        val body = packet(phase())
        denied { OwnerProtocol106.checkScreen(body,true,null) }
        denied { OwnerProtocol106.checkScreen(body,false,null,choices163=true) }
        denied { Wire60.authorized(reply("r2"),view,body.getJSONObject("screen")) }
        denied { Wire60.parse(reply("r2"),view) }
        for((field,value) in listOf("dialog" to true,"image" to "pixels")) {
            val changed = packet(phase())
            val screen = changed.getJSONObject("screen").put(field,value)
            denied { OwnerProtocol106.checkScreen(changed,true,null,choices163=true) }
            denied { Wire60.authorized(reply("r2"),view,screen,choices163=true) }
        }
        for(p in listOf(phase(0),phase(20),phase().put("defer","clock"),
            phase().put("next",""),phase().put("context",JSONArray()))) denied { packet(p) }
        for((field,bad) in listOf("id" to "r2","app" to "x12345678_other","objective" to "Kod SMS",
            "objective" to "", "objective" to "a ".repeat(80)+"b","extra" to "x")) {
            val p = phase()
            p.getJSONArray("ready163").getJSONObject(0).put(field,bad)
            denied { packet(p) }
        }
        task.choices163=false
        denied { packet(phase()) }
    }

    @Test fun choiceCannotChangeTheDestinationOrDowngradeToLegacyDefer() {
        val screen = packet(phase()).getJSONObject("screen")
        val legacy = """{"op":"defer","advance":"clock"}"""
        for(bad in listOf(legacy,reply("r1"),reply("r3"),reply("r02"),reply("r2")+"{}",
            reply("r2").replace("\"r2\"","2"),
            reply("r2").replaceFirst("{","{\"choice\\u003163\":\"r1\","),
            reply("r2").replaceFirst("{","{\"objective\":\"Inny cel\","),
            """{"op":"abort","choice163":"r2"}"""))
            denied { Wire60.authorized(bad,view,screen,choices163=true) }
        val previous = phase().apply {
            remove("ready163")
            put("defer","clock")
        }
        val oldScreen = packet(previous).getJSONObject("screen")
        assertEquals(Move60("defer"),Wire60.authorized(legacy,view,oldScreen))
        denied { Wire60.authorized(reply("r2"),view,oldScreen,choices163=true) }
    }
}
