package pl.accessos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class PostGesturePixelsTest {
    private val page = View60("org.example.canvas",3,5,400,192,emptyList())
    private val target = Box60(48,48,128,112)

    private fun frame(x: Int, at: Long): Photo60 {
        val bitmap = Bitmap.createBitmap(page.width,page.height,Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.drawRect(x.toFloat(),64f,x+32f,96f,Paint().apply { color = Color.BLACK })
            val out = ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.JPEG,85,out))
            val jpeg = out.toByteArray()
            return Photo60(page,jpeg,Ground60.stamp(jpeg),at,Ground60.stamp(x.toString().toByteArray()))
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun onlyAChangedTargetCountsAndAChangedCropAloneCannotConfirmASlider() {
        val original = frame(256,100)
        val tap = Move60("tap",value="Kwadrat",box=target)
        fun compare(move: Move60, x: Int): Boolean {
            val after = frame(x,120)
            val changed = PostGestureCapture.compare(original,move,after)
            assertTrue(after.jpeg.all { it == 0.toByte() })
            assertTrue(original.intact())
            return changed
        }
        try {
            assertFalse(compare(tap,288))
            assertTrue(compare(tap,64))
            val drag = Move60("drag_slider",value="Poziom",box=target,percent=80,
                track=Track63(52,122,80,62,SliderProfile63(80,64,2,10)))
            assertFalse(compare(drag,64))
        } finally {
            original.jpeg.fill(0)
        }
    }
}
