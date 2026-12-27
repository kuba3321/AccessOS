package pl.accessos

import android.graphics.Bitmap
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class HybridWire169Test {
    private fun jpeg(view:View60):ByteArray {
        val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
        val bytes=ByteArrayOutputStream()
        try { check(bitmap.compress(Bitmap.CompressFormat.JPEG,80,bytes)) } finally { bitmap.recycle() }
        return bytes.toByteArray()
    }

    @Test fun onlyFullFramesCanCarryAnEmptyOrVerifiedPartialTree() {
        val grant=Grant61("org.example.reference","signed",2,"Przewodnik",Access61.READ)
        val task=Task50("Odczytaj pierwszy wiersz.",listOf("app_"+grant.alias,"control61")).apply {
            supports63=true
            supports70=true
            supports71=true
            acceptControl101(0)
        }
        val title=Item60("n01","Historia miasta i jego okolice","TextView","",Box60(10,20,350,90),emptyList())
        val empty=View60(grant.pkg,4,9,360,760,emptyList())
        val jpeg=jpeg(empty)
        val stamp=Ground60.stamp(jpeg)
        fun packet(view:View60,blocked:List<Box60> = view.omitted161,ops:Set<String> = emptySet()):JSONObject {
            val img=Photo60(view,jpeg,stamp,SystemClock.uptimeMillis(),stamp,blocked)
            val phase=JSONObject().put("next","").put("context",JSONArray())
            return Wire60.packet(task,1,grant.alias,view,emptyList(),img,grant,phase,view,ops,
                ownerImage106={true},hybrid149=true).getJSONObject("screen")
        }
        val pass=Partial161.Pass(empty,Box60(50,60,130,140),2,0,4)
        val partial=requireNotNull(Partial161.confirm173(pass,pass.copy(view=empty.copy())))
        assertTrue(partial.omitted161.isNotEmpty())
        val read="""{"op":"read_image","text":"Drzewa","box":[190,100,301,151]}"""
        for(view in listOf(empty,partial)) {
            val screen=packet(view)
            assertEquals(7,screen.length())
            for(key in listOf("nodes","ops","trail"))assertEquals(0,screen.getJSONArray(key).length())
            assertEquals("",screen.getJSONObject("phase").getString("next"))
            assertEquals(0,screen.getJSONObject("phase").getJSONArray("context").length())
            assertEquals(java.util.Base64.getEncoder().encodeToString(jpeg),screen.getString("image"))
            fun reply(body:String)=Wire60.authorized(body,view,screen,
                ownerImage106=true,canvasGrant133=grant,hybrid149=true)
            assertEquals(Move60("read_image",value="Drzewa",box=Box60(68,76,109,115)),reply(read))
            assertEquals(Move60("abort"),reply("""{"op":"abort"}"""))
            assertTrue(runCatching { reply(read.replace("301","1001")) }.isFailure)
            assertTrue(runCatching { reply(read.replace("190,100,301,151","1,1,999,999")) }.isFailure)
            if(view==partial) {
                screen.getJSONArray("ops").put("back")
                assertTrue(runCatching { reply("""{"op":"back"}""") }.isFailure)
                assertTrue(runCatching { reply(read) }.isFailure)
            }
        }
        val chart=Wire60.authorized("""{"op":"read_chart","value":"Drzewa","box":[190,100,301,151]}""",
            empty,packet(empty,ops=setOf("read_chart")),ownerImage106=true,canvasGrant133=grant,hybrid149=true)
        assertEquals(Box60(68,76,109,115),chart.box)
        // Old masked LocalText packets, unconfirmed gaps and extra pixel zones must fail.
        val old=packet(empty.copy(items=listOf(title)))
        old.getJSONArray("nodes").getJSONObject(0).put("role","LocalText").put("text","")
        assertFalse(OwnerProtocol106.hybridShape(old))
        assertTrue(runCatching { packet(empty.copy(items=listOf(title)),listOf(title.box)) }.isFailure)
        assertTrue(runCatching { packet(partial,emptyList()) }.isFailure)
        assertTrue(runCatching { packet(partial,partial.omitted161+title.box) }.isFailure)
        assertTrue(runCatching { packet(empty.copy(omitted161=partial.omitted161)) }.isFailure)
        val unknown=empty.copy(localOcrVeto=true,omitted161=listOf(Box60(0,0,350,740)))
        assertTrue(runCatching { packet(unknown) }.isFailure)
        assertTrue(runCatching { packet(partial,ops=setOf("wait")) }.isFailure)
    }

    @Test fun correctionNarrowsNavigationToOnePassiveRead() {
        val grant=Grant61("org.example.reference","signed",2,"Przewodnik",Access61.NAV)
        val task=Task50("Odczytaj opis.",listOf("app_"+grant.alias,"control61")).apply {
            supports70=true
            supports71=true
            acceptControl101(0)
        }
        val title=Item60("n01","Góry","View","",Box60(10,20,350,90),listOf("click"))
        val view=View60(grant.pkg,4,9,360,760,listOf(title))
        val passive=view.copy(items=listOf(title.copy(ops=emptyList())))
        val jpeg=jpeg(view)
        val stamp=Ground60.stamp(jpeg)
        val phase=JSONObject().put("next","").put("context",JSONArray().put("Korekta użytkownika: Tylko tytuł."))
        fun packet(seq:Int=2,offer:View60=passive,ops:Set<String> = emptySet()) =
            Wire60.packet(task,seq,grant.alias,view,emptyList(),
                Photo60(view,jpeg,stamp,SystemClock.uptimeMillis(),stamp),grant,phase,offer,ops,
                ownerImage106={true},hybrid149=true)
        val body=packet()
        assertEquals(task.goal,body.getString("text"))
        val screen=body.getJSONObject("screen")
        val line=screen.getJSONObject("phase").getJSONArray("context")
        fun answer(reply:String)=Wire60.authorized(reply,view,screen,
            ownerImage106=true,canvasGrant133=grant,hybrid149=true)
        assertEquals(Move60("done","n01"),answer("""{"op":"done","id":"n01"}"""))
        assertTrue(runCatching { packet(seq=1) }.isFailure)
        assertTrue(runCatching { packet(offer=view) }.isFailure)
        assertTrue(runCatching { packet(ops=setOf("wait")) }.isFailure)
        phase.getJSONArray("context").put(0,"Inny cel")
        assertTrue(runCatching { packet() }.isFailure)
        assertEquals("Korekta użytkownika: Tylko tytuł.",line.getString(0))
        screen.getJSONArray("ops").put("wait")
        assertTrue(runCatching { answer("""{"op":"wait"}""") }.isFailure)
    }
}
