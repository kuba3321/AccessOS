package pl.accessos

import android.graphics.Bitmap
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Transport and proposal only. No capture, dispatch or service. */
class PixelWire174Test {
    private val grant=Grant61("org.example.reference","signed",2,"Przewodnik",Access61.NAV)
    private val page=View60(grant.pkg,4,9,400,800,emptyList())
    private val pixels=listOf("tap_image","hold_image","swipe_up","swipe_down","swipe_left","swipe_right","drag_slider")
    private val jpeg by lazy {
        val bitmap=Bitmap.createBitmap(page.width,page.height,Bitmap.Config.ARGB_8888)
        val bytes=ByteArrayOutputStream()
        try { check(bitmap.compress(Bitmap.CompressFormat.JPEG,80,bytes)) } finally { bitmap.recycle() }
        bytes.toByteArray()
    }

    private fun packet(ops:List<String> = pixels,seq:Int=1,g:Grant61=grant,v:View60=page,
                       planned:Boolean=false,history:List<String> = emptyList(),live:Boolean=true):JSONObject {
        val task=Task50("Wybierz figurę.",listOf("app_"+g.alias,"control61")).apply {
            supports63=true
            supports70=true
            supports71=true
            planning104=planned
            acceptControl101(0L)
        }
        val stamp=Ground60.stamp(jpeg)
        val frame=Photo60(v,jpeg,stamp,SystemClock.uptimeMillis(),stamp,v.omitted161)
        val phase=JSONObject().put("next","").put("context",JSONArray())
        return Wire60.packet(task,seq,g.alias,v,history,frame,g,phase,v,ops.toSet(),
            ownerImage106={live},hybrid149=true)
    }

    private fun checkPacket(request:JSONObject,planned:Boolean=false)=
        OwnerProtocol106.checkScreen(request,planned,null,image=true,hybrid149=true)
    private fun proposal(op:String)="""{"op":"$op","value":"Figura","box":[200,500,800,700]}"""
    private fun resolve(body:String,screen:JSONObject,g:Grant61=grant,hybrid:Boolean=true)=
        Wire60.authorized(body,page,screen,ownerImage106=hybrid,canvasGrant133=g,hybrid149=hybrid)

    @Test fun exactTailOffersAllSevenProposalsButNeverASliderTrack() {
        assertEquals(pixels,OwnerProtocol106.PIXELS174)
        for(prefix in listOf(emptyList(),listOf("read_chart","wait","back"))) {
            val request=packet(prefix+pixels)
            checkPacket(request)
            val screen=request.getJSONObject("screen")
            assertEquals(JSONArray(prefix+pixels).toString(),screen.getJSONArray("ops").toString())
            for(op in pixels) {
                val json=JSONObject(proposal(op))
                val percent=if(op=="drag_slider")42 else null
                if(percent!=null)json.put("percent",percent).getJSONArray("box").put(3,580)
                val box=Box60(80,400,320,if(percent!=null)464 else 560)
                assertEquals(Move60(op,value="Figura",box=box,percent=percent),resolve(json.toString(),screen))
            }
            assertEquals(Move60("abort"),resolve("""{"op":"abort"}""",screen))
            if("read_chart" in prefix)assertEquals("read_chart",resolve(proposal("read_chart"),screen).op)
        }
    }

    @Test fun rejectsIncompleteOrMixedOffersBeforeSendingAndAtTransport() {
        val request=packet()
        val screen=request.getJSONObject("screen")
        for(ops in listOf(pixels.drop(1),pixels.reversed(),pixels+"back",listOf("tap")+pixels)) {
            assertTrue(runCatching { packet(ops) }.isFailure)
            screen.put("ops",JSONArray(ops))
            assertTrue(runCatching { checkPacket(request) }.isFailure)
        }
        screen.put("ops",JSONArray(pixels+"tap_image"))
        assertFalse(OwnerProtocol106.hybridShape(screen))
        screen.put("ops",JSONArray(pixels))
        screen.put("trail",JSONArray().put("wait"))
        assertFalse(OwnerProtocol106.hybridShape(screen))
        screen.put("trail",JSONArray())
        val phase=screen.getJSONObject("phase")
        phase.put("context",JSONArray().put("Figura"))
        assertFalse(OwnerProtocol106.hybridShape(screen))
        phase.put("context",JSONArray()).put("next","clock")
        assertFalse(OwnerProtocol106.hybridShape(screen))
        phase.put("next","")
        checkPacket(request)
        assertTrue(runCatching { checkPacket(request,true) }.isFailure)
        request.getJSONObject("task").put("seq",2)
        assertTrue(runCatching { checkPacket(request) }.isFailure)
        assertTrue(runCatching { packet(seq=2) }.isFailure)
        assertTrue(runCatching { packet(planned=true) }.isFailure)
        assertTrue(runCatching { packet(history=listOf("wait")) }.isFailure)
        assertTrue(runCatching { packet(live=false) }.isFailure)
        assertTrue(runCatching { packet(g=grant.copy(network=true)) }.isFailure)
        assertTrue(runCatching { packet(g=grant.copy(mode=Access61.READ)) }.isFailure)
        val pass=Partial161.Pass(page,Box60(50,60,130,140),2,0,4)
        val gap=requireNotNull(Partial161.confirm173(pass,pass.copy(view=page.copy())))
        assertTrue(runCatching { packet(v=gap) }.isFailure)
        val line=Item60("n01","Figura","TextView","",Box60(20,20,140,80),listOf("click"))
        assertTrue(runCatching { packet(v=page.copy(items=listOf(line))) }.isFailure)
        screen.getJSONArray("nodes").put(JSONObject().put("id",line.id).put("role",line.role)
            .put("text",line.text).put("state","").put("box",Wire60.box(page,line.box)).put("ops",JSONArray(line.ops)))
        assertFalse(OwnerProtocol106.hybridShape(screen))
        val node=screen.getJSONArray("nodes").getJSONObject(0)
        node.put("ops",JSONArray())
        assertTrue(OwnerProtocol106.hybridShape(screen))
        node.put("role","WebView")
        assertFalse(OwnerProtocol106.hybridShape(screen))
    }

    @Test fun onlyAnOfferedPublicTargetMayReceiveAnExactProposal() {
        val screen=packet().getJSONObject("screen")
        val tap=proposal("tap_image")
        val drag=proposal("drag_slider")
        for(body in listOf(proposal("tap"),drag,tap.replace("800","1001"),tap.replace("800","800.0"),
            tap.replace("Figura","Kod PIN"),tap.replace("Figura","Figura\",\"value\":\"Mapa"),
            JSONObject(tap).put("id","n01").toString(),JSONObject(tap).put("percent",42).toString(),
            JSONObject(drag).put("percent",0).toString(),JSONObject(drag).put("percent",100).toString(),
            JSONObject(drag).put("percent",42).put("track",JSONArray()).toString()))
            assertTrue(body,runCatching { resolve(body,screen) }.isFailure)
        assertTrue(runCatching { resolve(tap,screen,grant.copy(network=true)) }.isFailure)
        assertTrue(runCatching { resolve(tap,screen,hybrid=false) }.isFailure)
        val passive=packet(emptyList()).getJSONObject("screen")
        for(op in pixels)assertTrue(runCatching { resolve(proposal(op),passive) }.isFailure)
    }
}
