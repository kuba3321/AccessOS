package pl.accessos

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** JSON contract only. No capture, application launch, edit or request. */
class SearchPacket176Test {
    @Test fun writeOnlyOffersBindTheReplyAndNeverSerializeTheEditor() {
        val grant=Grant61("org.example.fieldguide","signed",7,"Przewodnik",Access61.NAV,network=true)
        val task=Task50("Wyszukaj drzewa lub krzewy",listOf("app_"+grant.alias,"control61")).apply {
            supports70=true
            supports71=true
            acceptControl101(0L)
        }
        val field=Item60("n02","Szukaj w katalogu","View","editable",Box60(10,80,330,136),
            listOf("click","set_text"),editable=true,emptyEditor=true,searchField=true,
            editorHint="Szukaj w katalogu",nativeSearch152=true)
        val label=Item60("n01","Przyroda","TextView","heading",Box60(0,0,320,55),emptyList())
        val before=View60(grant.pkg,8,1,360,760,listOf(label,field))
        var active=true
        val live={active}
        fun offer(v:View60,prior:SearchResult152?=null):JSONObject {
            val editor=v.items.single { it.nativeSearch152 }.copy(ops=listOf("set_text"))
            val request=Wire60.packet(task,if(prior==null)1 else 2,grant.alias,v,emptyList(),null,grant,
                JSONObject().put("next","").put("context",JSONArray()),v.copy(items=listOf(editor)),
                emptySet(),search176=live,prior176=prior)
            OwnerProtocol106.checkScreen(request,false,null)
            val screen=request.getJSONObject("screen")
            for(privateText in listOf(field.text,label.text,"drzewa","krzewy"))
                assertFalse(screen.toString().contains(privateText))
            val node=screen.getJSONArray("nodes").getJSONObject(0)
            assertEquals("[0,0,1000,1000]",node.getJSONArray("box").toString())
            assertEquals(if(prior==null)"write_only_176" else "write_only_176_retry",node.getString("state"))
            return screen
        }
        fun reply(v:View60,screen:JSONObject,body:String,prior:SearchResult152?=null)=
            Wire60.authorized(body,v,screen,goal101=task.goal,canvasGrant133=grant,search176=live,prior176=prior)
        val first=offer(before)
        val body="""{"op":"set_text","id":"n02","value":"drzewa"}"""
        val move=reply(before,first,body)
        assertEquals(Move60("set_text","n02","drzewa"),move)
        assertTrue(runCatching { Wire60.authorized(body,before,first) }.isFailure)
        for(bad in listOf(body.replace("n02","n01"),body.replace("drzewa","lasy"),
                """{"op":"done","id":"n02"}""",body.replace("drzewa","drzewa\",\"value\":\"krzewy")))
            assertTrue(runCatching { reply(before,first,bad) }.isFailure)
        val typed=field.copy(text=move.value,editorText=move.value,emptyEditor=false,state="editable focused")
        val after=before.copy(revision=2,items=listOf(label,typed))
        val receipt=SearchResult152(before,move,network176=true)
        assertTrue(receipt.canCorrect176(grant,after,task.goal,true))
        val retry=offer(after,receipt)
        val alternative=body.replace("drzewa","krzewy")
        assertTrue(runCatching { reply(after,retry,body,receipt) }.isFailure)
        assertTrue(runCatching { reply(after,first,alternative,receipt) }.isFailure)
        assertEquals(move.copy(value="krzewy"),reply(after,retry,alternative,receipt))
        active=false
        assertTrue(runCatching { reply(after,retry,alternative,receipt) }.isFailure)
    }
}
