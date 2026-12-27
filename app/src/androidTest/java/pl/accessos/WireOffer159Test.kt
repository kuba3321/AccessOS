package pl.accessos

import android.graphics.Bitmap
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Only the local wire contract. No service, model, real window or dispatch. */
class WireOffer159Test {
    private val grant = Grant61("org.example.reference","test",12,"Katalog",Access61.NAV)
    private fun entry(id:String,text:String,top:Int) =
        Item60(id,text,"View","",Box60(20,top,380,top+80),listOf("click"),
            browse106=BrowseNode106(BrowseNode106.Kind.NAVIGATION,4))
    private val page = View60(grant.pkg,3,5,400,400,listOf(
        Item60("n01","2026-01-02","TextView","",Box60(20,10,380,60),emptyList()),
        entry("n02","Kolory",100),entry("n03","Formy",220)))
    private val target = Move60("click","n02")
    private val tap = """{"op":"tap","box":[100,300,200,400],"value":"Koło"}"""

    private fun screen(mask:List<Box60>,withholdTarget:Boolean=false):JSONObject {
        val browse = Browse106(grant,true,hybrid149=true)
        assertTrue(Controller106.observe(grant,page,browse,local=false,image=true))
        assertEquals(Decision60.AUTO,Controller106.decision(grant,page,target,browse,false))
        val offer = Controller106.offer(grant,page,page,browse,false,Owner105.Scroll())
        assertEquals(listOf("click"),offer.items.single { it.id==target.id }.ops)
        val task = Task50("Otwórz kolory.",listOf("app_"+grant.alias,"control61")).apply {
            supports70=true
            supports71=true
            acceptControl101(0L)
        }
        val bitmap = Bitmap.createBitmap(page.width,page.height,Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream()
        try {
            check(bitmap.compress(Bitmap.CompressFormat.JPEG,80,bytes))
        } finally { bitmap.recycle() }
        val jpeg = bytes.toByteArray()
        val stamp = Ground60.stamp(jpeg)
        val frame = Photo60(page,jpeg,stamp,SystemClock.uptimeMillis(),stamp,mask)
        val phase = JSONObject().put("context",JSONArray()).put("next","")
        val allowed=if(withholdTarget)offer.copy(items=offer.items.filterNot { it.id==target.id }) else offer
        return Wire60.packet(task,1,grant.alias,page,emptyList(),frame,grant,phase,allowed,setOf("tap"),
            ownerImage106={true},hybrid149=true).getJSONObject("screen")
    }

    private fun resolve(body:String,screen:JSONObject) = Wire60.authorized(body,page,screen,
        ownerImage106=true,canvasGrant133=grant,hybrid149=true)

    @Test fun passivePublicDateDoesNotVetoAnOfferedNativeDestination() {
        val screen = screen(emptyList())
        assertEquals("tap",screen.getJSONArray("ops").getString(0))
        assertEquals(target,resolve("""{"op":"click","id":"n02"}""",screen))
        assertEquals(target,resolve(tap,screen))
    }

    @Test fun maskedDestinationVetoesTheEntireImage() {
        assertTrue(runCatching { screen(listOf(page.items[1].box)) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun withheldDestinationCannotBorrowTheOtherButtonsVisualSelector() {
        val screen = screen(emptyList(),withholdTarget=true)
        assertEquals("tap",screen.getJSONArray("ops").getString(0))
        assertEquals(Move60("click","n03"),resolve("""{"op":"click","id":"n03"}""",screen))
        assertTrue(runCatching { resolve("""{"op":"click","id":"n02"}""",screen) }.isFailure)
        assertTrue(runCatching { resolve(tap,screen) }.isFailure)
    }
}
