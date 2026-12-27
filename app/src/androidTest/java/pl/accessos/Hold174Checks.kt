package pl.accessos

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/** One opt-in QA hold on the permissionless Touch Detector canvas.
 * The only claim is a temporary mark at the chosen point and its disappearance. */
internal object Hold174Checks {
    fun run(report:Bundle, sampler:WindowRead173, grant:Grant61, view:View60,
            dispatch:(Photo60,Photo60,Move60,(Boolean)->Unit)->Dispatch60) {
        fun stage(name:String)=report.putString("stage104","hold174_"+name)
        report.putString("dispatch174","NOT_SENT")
        stage("first")
        sampler.sample { first,image ->
            stage("privacy")
            sampler.inspect(first)
            stage("target")
            val row=IntArray(image.width)
            val band=try { Gesture115Checks.plainBand(first,image,row) } finally { row.fill(0) }
            val x=(band.left+band.right)/2
            val y=(band.top+band.bottom)/2
            val r=minOf(band.right-band.left,band.bottom-band.top)*2/5
            val box=Box60(x-r,y-r,x+r,y+r)
            val background=image.getPixel(x,y)
            check(changes(image,box,background)==0)
            val move=Move60("hold_image",value="Jednolite pole",box=box)
            check(Ground60.unmapped(view,box) && Pixel63.clear(first,box) &&
                OwnerSurface133.permits174(grant,view,move) && Visual61.question174(view,move)!=null)
            stage("fresh")
            sampler.sample { fresh,_ ->
                sampler.awaitSlot174()
                check(Pixel63.matches149(first,fresh,SystemClock::uptimeMillis))
                val count=AtomicInteger()
                val done=CountDownLatch(1)
                val completed=AtomicLong()
                stage("dispatch")
                report.putString("dispatch174","UNKNOWN")
                val receipt=dispatch(first,fresh,move) { ok ->
                    count.incrementAndGet()
                    if(ok && Looper.myLooper()==Looper.getMainLooper())
                        completed.compareAndSet(0,SystemClock.uptimeMillis())
                    done.countDown()
                }
                val sent=SystemClock.uptimeMillis()
                report.putString("dispatch174",receipt.name)
                check(receipt==Dispatch60.ACCEPTED)
                stage("during")
                var observedAt=0L
                try {
                    SystemClock.sleep(80)
                    sampler.sample { during,marked ->
                        observedAt=during.capturedAt
                        report.putLong("delay174",observedAt-sent)
                        val pixels=changes(marked,box,background)
                        report.putInt("markPixels174",pixels)
                        check(pixels>=25 && Visual61.effect(fresh,during,move)==VisualEffect61.REGION_CHANGED)
                    }
                } finally {
                    val ok=done.await(2,TimeUnit.SECONDS) && count.get()==1 && completed.get()>0
                    report.putBoolean("completed174",ok)
                    check(ok)
                }
                check(observedAt in sent+1 until completed.get())
                stage("release")
                SystemClock.sleep(80)
                sampler.sample { released,plain ->
                    check(released.capturedAt>completed.get() && count.get()==1 &&
                        changes(plain,box,background)==0 &&
                        Visual61.effect(fresh,released,move)==VisualEffect61.UNCHANGED)
                }
            }
        }
    }

    // Work on original window pixels, independently of the JPEG effect checker.
    // Require either the exact uniform background or a high-contrast mark
    // spanning all quadrants with its centre close to the commanded point.
    private fun changes(image:Bitmap,box:Box60,background:Int):Int {
        val side=box.right-box.left
        val row=IntArray(side)
        var differences=0
        var marked=0
        var quadrants=0
        var dx=0L
        var dy=0L
        try {
            for(y in 0 until side) {
                image.getPixels(row,0,side,box.left,box.top+y,side,1)
                for(x in row.indices) {
                    val c=row[x]
                    if(c==background)continue
                    differences++
                    if(abs(Color.red(c)-Color.red(background))+abs(Color.green(c)-Color.green(background))+
                        abs(Color.blue(c)-Color.blue(background))<=90)continue
                    marked++
                    val i=x-side/2
                    val j=y-side/2
                    dx+=i
                    dy+=j
                    quadrants=quadrants or (1 shl ((if(i<0)1 else 0)+(if(j<0)2 else 0)))
                }
            }
        } finally { row.fill(0) }
        if(differences==0)return 0
        check(quadrants==15 && differences<side*side*3/4 &&
            maxOf(abs(dx),abs(dy))*8<=marked.toLong()*side)
        return marked
    }
}
