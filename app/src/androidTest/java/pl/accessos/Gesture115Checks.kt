package pl.accessos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** One opt-in tap on the pinned, permissionless Atlas board. The OS receipt
 * and the independently observed effect have separate failure modes. */
internal object Gesture115Checks {
    fun encode(view: View60, bitmap: Bitmap, at: Long, live: () -> Boolean,
               failure: (CaptureFailure106) -> Unit): Photo60? {
        check(bitmap.isMutable && bitmap.width == view.width && bitmap.height == view.height)
        val original = bitmap.generationId
        val prepared = Pixel63.whole171(view,read={ y,row ->
            check(live())
            bitmap.getPixels(row,0,row.size,0,y,row.size,1)
        },qaFailure=failure) ?: return null
        check(bitmap.generationId==original && prepared.zones.isEmpty())
        val out = object : ByteArrayOutputStream() { fun erase() = buf.fill(0) }
        try {
            check(live())
            val (w,h) = checkNotNull(Window162.jpegSize(view,1536))
            val image = Bitmap.createScaledBitmap(bitmap,w,h,true)
            val encoded=try { image.compress(Bitmap.CompressFormat.JPEG,85,out) }
                finally { if(image!==bitmap)image.recycle() }
            if (!encoded) {
                failure(CaptureFailure106.JPEG)
                return null
            }
            if (out.size() !in 1..240_000) {
                failure(CaptureFailure106.JPEG_SIZE)
                return null
            }
            check(live())
            val bytes = out.toByteArray()
            return Photo60(view,bytes,Ground60.stamp(bytes),at,prepared.raw,prepared.zones)
        } finally { out.erase() }
    }

    fun run(report: Bundle, capture: () -> Photo60, trace:Boolean, untilCapture:()->Long,
            dispatch: (Photo60,Photo60,Move60,(Boolean) -> Unit) -> Dispatch60) {
        fun stage(name: String) = report.putString("stage104","gesture115_"+name)
        report.putString("dispatch115","NOT_SENT")
        stage("first")
        val first = capture()
        try {
            stage("target")
            val box = if(trace) surface(first) else target(first)
            val move = if(trace) Move60("swipe_left",value="Jednolite pole",box=box)
                else Move60("tap",value="Zielone pole",box=box)
            check(Visual61.question(first.view,move)!=null && Pixel63.clear(first,box))
            stage("fresh")
            val fresh = capture()
            try {
                check(Visual61.validThrough(first,fresh)?.let { SystemClock.uptimeMillis() <= it } == true)
                val count = AtomicInteger()
                val reply = AtomicReference<String>()
                val done = CountDownLatch(1)
                stage("dispatch")
                report.putString("dispatch115","UNKNOWN")
                // Keep the new frame eligible during the stroke. The actuator
                // checks the timestamp, source pixels and the live window again.
                if (trace) SystemClock.sleep(untilCapture())
                val started = SystemClock.uptimeMillis()
                val result = dispatch(first,fresh,move) { completed ->
                    count.incrementAndGet()
                    reply.compareAndSet(null,when {
                        Looper.myLooper() != Looper.getMainLooper() -> "WRONG_THREAD"
                        completed -> "COMPLETED"
                        else -> "CANCELLED"
                    })
                    done.countDown()
                }
                report.putString("dispatch115",result.name)
                check(result == Dispatch60.ACCEPTED)
                fun completed() {
                    val status = if (done.await(2,TimeUnit.SECONDS)) reply.get() else "TIMEOUT"
                    report.putString("callback115",status)
                    check(status == "COMPLETED" && count.get() == 1)
                }
                // Touch marks can vanish on release. Observe during the stroke and
                // record the OS completion separately, even on a rejected frame.
                if (trace) SystemClock.sleep(60) else completed()
                stage("effect")
                try {
                    val after = capture()
                    try {
                        val effect = Visual61.effect(fresh,after,move)
                        report.putString("effect115",effect.name)
                        if (trace) {
                            report.putLong("frameDelay132",after.capturedAt-started)
                            check(effect==VisualEffect61.REGION_CHANGED && mark(fresh,after,box))
                            report.putString("trace132","VISIBLE_MARK")
                        } else check(effect==VisualEffect61.REGION_CHANGED && selected(after,box) && count.get()==1)
                    } finally { after.jpeg.fill(0) }
                } finally { if (trace) completed() }
            } finally { fresh.jpeg.fill(0) }
        } finally { first.jpeg.fill(0) }
    }

    private fun <T> pixels(photo: Photo60, inspect: (Bitmap,IntArray) -> T): T {
        check(photo.intact() && Pixel63.valid(photo))
        val bitmap = checkNotNull(BitmapFactory.decodeByteArray(photo.jpeg,0,photo.jpeg.size))
        val row = IntArray(photo.view.width)
        try {
            check(bitmap.width == photo.view.width && bitmap.height == photo.view.height)
            return inspect(bitmap,row)
        } finally { row.fill(0); bitmap.recycle() }
    }

    // Isolated QA only. Find the largest continuous plain band below the
    // app title. Never prescribe a device coordinate or try a second gesture.
    private fun surface(photo:Photo60):Box60 = pixels(photo) { bitmap,row ->
        plainBand(photo,bitmap,row)
    }

    fun plainBand(photo:Photo60,bitmap:Bitmap,row:IntArray):Box60 {
        val width=bitmap.width
        val height=bitmap.height
        check(width==photo.view.width && height==photo.view.height && row.size==width)
        val header=photo.view.items.single()
        val left=width/8
        val right=width-left
        var start=0
        var end=0
        var peak=0
        var colour=0
        for (y in header.box.bottom until height) {
            bitmap.getPixels(row,0,width,0,y,width,1)
            if (row[left]!=colour || (left until right).any { row[it]!=row[left] }) {
                colour=row[left]
                start=y+1
            } else if (start>0 && y-start>peak) {
                peak=y-start
                end=y
            }
        }
        check(peak>height/2)
        val center=end-peak/2
        return Box60(left,center-width/5,right,center+width/5).also {
            check(Pixel63.clear(photo,it) && Ground60.unmapped(photo.view,it))
        }
    }

    private fun mark(before:Photo60,after:Photo60,box:Box60) = pixels(before) { baseline,_ ->
        pixels(after) { changed,row ->
            val x=(box.left+box.right)/2
            val y=(box.top+box.bottom)/2
            val reference=baseline.getPixel(x,y)
            val tolerance=(box.bottom-box.top)/4
            var count=0
            for (j in y-tolerance..y+tolerance) {
                changed.getPixels(row,0,row.size,0,j,row.size,1)
                for (i in box.left until box.right) {
                    val c=row[i]
                    if (kotlin.math.abs(Color.red(reference)-Color.red(c))+
                        kotlin.math.abs(Color.green(reference)-Color.green(c))+
                        kotlin.math.abs(Color.blue(reference)-Color.blue(c))>90) count++
                }
            }
            count in 25..((box.right-box.left)*tolerance)
        }
    }

    // Locate the repeated unselected panels from the protected frame, without
    // a coordinate fixture. Never try another panel after a veto.
    private fun target(photo: Photo60): Box60 = pixels(photo) { bitmap,row ->
        val panels = mutableListOf<Box60>()
        var band: Box60? = null
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row,0,row.size,0,y,row.size,1)
            val previous = band
            var left = row.size
            var right = 0
            var green = 0
            for (x in row.indices) {
                // Follow the panel edges through the caption, excluding
                // disconnected lettering in other parts of the same row.
                if (previous != null && x !in previous.left-3..previous.right+3) continue
                val c = row[x]
                if (Color.green(c) in 40..100 && Color.red(c) + 22 < Color.green(c) && Color.blue(c) < 100) {
                    left = minOf(left,x)
                    right = x+1
                    green++
                }
            }
            if (green >= row.size/5 && right-left <= row.size/2) {
                band = if (previous == null) Box60(left,y,right,y+1)
                    else Box60(minOf(previous.left,left),previous.top,maxOf(previous.right,right),y+1)
            } else if (previous != null) {
                if (previous.bottom-previous.top >= row.size/12) panels += previous
                band = null
            }
        }
        check(panels.size == 3 && panels.all {
            kotlin.math.abs(it.left-panels.first().left) <= row.size/32 &&
                kotlin.math.abs(it.right-panels.first().right) <= row.size/32
        })
        panels.first()
    }

    // The test board changes an unselected green panel to gold on release.
    private fun selected(photo: Photo60, box: Box60) = pixels(photo) { bitmap,row ->
        val width = box.right-box.left
        var gold = 0
        for (y in box.top until box.bottom) {
            bitmap.getPixels(row,0,width,box.left,y,width,1)
            for (x in 0 until width) {
                val c = row[x]
                if (Color.red(c)>220 && Color.green(c)>165 && Color.blue(c)<150) gold++
            }
        }
        gold > width*(box.bottom-box.top)/2
    }
}
