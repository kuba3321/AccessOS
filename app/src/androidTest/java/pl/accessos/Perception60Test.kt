package pl.accessos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.io.ByteArrayOutputStream
import org.junit.Test
import org.junit.Assert.*

/** Real Android pixels, fixed model response. No accessibility service, accounts or network. */
class Perception60Test {
    @Test fun viewToVisionToFreshTarget() {
        val target=Box60(32,32,144,104)
        val view=View60("com.android.deskclock",44,10,320,480,listOf(
            Item60("n01","Lato","Button","",target,listOf("click"))))
        val r=Runtime60{10L}
        val task=Task50("Odczytaj napis.",listOf("app_clock"))
        fun picture(accent:Int):Photo60{
            val bmp=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            val canvas=Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            val p=Paint()
            p.color=accent
            canvas.drawRect(32f,32f,144f,104f,p)
            p.color=Color.WHITE
            p.textSize=28f
            canvas.drawText("Lato",48f,78f,p)
            val raw=ByteArrayOutputStream()
            check(bmp.compress(Bitmap.CompressFormat.JPEG,82,raw))
            bmp.recycle()
            val jpeg=raw.toByteArray()
            return Photo60(view,jpeg,Ground60.stamp(jpeg))
        }
        assertTrue(r.observe(view))
        val first=Wire60.packet(task,1,"clock",view,r.history(),null)
        assertEquals("",first.getJSONObject("screen").getString("image"))
        val vision=Wire60.parse("""{"op":"vision"}""",view)
        assertTrue(r.allows(view,vision))
        r.sent(view,vision)
        assertTrue(r.observe(view))
        val photo=picture(Color.BLACK)
        val packet=Wire60.packet(task,2,"clock",view,r.history(),photo)
        assertTrue(packet.getJSONObject("screen").getString("image").startsWith("/9j/"))
        val m=Wire60.parse("""{"op":"tap","box":[125,90,420,205]}""",view)
        assertTrue(r.allows(view,m))
        val region=checkNotNull(m.box)
        assertEquals("n01",Ground60.match(view,region)?.id)
        assertTrue(Ground60.sameTarget(photo,picture(Color.BLACK),region))
        assertFalse(Ground60.sameTarget(photo,picture(Color.RED),region))
        assertFalse(Ground60.sameTarget(photo,photo.copy(view=view.copy(window=45)),region))
        r.stop()
        assertFalse(r.allows(view,m))
    }
}