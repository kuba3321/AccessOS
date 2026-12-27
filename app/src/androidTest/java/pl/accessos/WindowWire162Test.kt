package pl.accessos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Synthetic window and model reply. The offset belongs only to the local observation. */
class WindowWire162Test {
    @Test fun hybridReadReturnsToTheSameNodeInsideAnOffsetWindow() {
        val grant = Grant61("org.example.reference","test",12,"Katalog",Access61.READ)
        val bounds = Box60(300,560,1100,1160)
        val title = Item60("n01","Kolory","TextView","",Box60(380,680,700,740),emptyList())
        val display = View60(grant.pkg,3,5,1440,2240,listOf(title))
        val view = requireNotNull(Window162.local(display,bounds))
        val local = Box60(80,120,400,180)
        assertEquals(bounds,view.window162)
        assertEquals(800,view.width)
        assertEquals(600,view.height)
        assertEquals(title.copy(box=local),view.items.single())
        assertTrue(ImageGate104.eligible(Access96.OWNER,grant,view,hybrid149=true))

        val task = Task50("Odczytaj tytuł.",listOf("app_"+grant.alias,"control61")).apply {
            supports70=true
            supports71=true
            acceptControl101(0L)
        }
        val bitmap = Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream()
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.drawText(title.text,90f,160f,Paint().apply { color=Color.BLACK; textSize=30f })
            check(bitmap.compress(Bitmap.CompressFormat.JPEG,80,bytes))
        } finally { bitmap.recycle() }
        val jpeg = bytes.toByteArray()
        val stamp = Ground60.stamp(jpeg)
        val frame = Photo60(view,jpeg,stamp,SystemClock.uptimeMillis(),stamp)
        val phase = JSONObject().put("context",JSONArray()).put("next","")
        val screen = Wire60.packet(task,1,grant.alias,view,emptyList(),frame,grant,phase,
            available=emptySet(),ownerImage106={true},hybrid149=true).getJSONObject("screen")
        assertFalse(screen.has("window162"))
        val node = screen.getJSONArray("nodes").getJSONObject(0)
        assertEquals(title.id,node.getString("id"))
        val region = node.getJSONArray("box")
        assertEquals("[100,200,500,300]",region.toString())
        assertEquals(Wire60.box(view,local).toString(),region.toString())
        assertNotEquals(Wire60.box(display,title.box).toString(),region.toString())

        val reply = JSONObject().put("op","read_image").put("text",title.text).put("box",region)
        val move = Wire60.authorized(reply.toString(),view,screen,ownerImage106=true,
            canvasGrant133=grant,hybrid149=true)
        assertEquals(Move60("read_image",value=title.text,box=local),move)
        assertEquals(view.items.single(),Ground60.reading(view,move.value,requireNotNull(move.box),hybrid149=true))
        assertTrue(Visual61.hybridRead149(frame,move)?.contains(title.text)==true)
        assertNull(Visual61.hybridRead149(frame.copy(blocked63=listOf(local)),move))
    }
}
