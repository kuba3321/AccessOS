package pl.accessos

import android.Manifest.permission.RECORD_AUDIO
import android.accounts.AccountManager
import android.app.Instrumentation
import android.content.pm.PackageManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** QA only. The caller separately authorises and stages synthetic 16 kHz mono
 * PCM. No file names, user text, model requests or pairing logic live here. */
internal object OwnerScribe106 {
    // Match VoiceProbe103 size limits. Reject a recording which the production
    // gate would cut into multiple requests, including a trailing correction.
    fun prepare(samples:ShortArray,longTurn:Boolean=false,alreadyListening:Boolean=false):ShortArray {
        var retained:ShortArray?=null
        try {
            require(samples.size in INPUT_RATE/2..INPUT_RATE*15)
            // A live image intervention already has the recorder's own silent lead-in.
            val lead=if(alreadyListening)0 else INPUT_RATE/2
            val pcm=ShortArray(lead+samples.size)
            retained=pcm
            samples.copyInto(pcm,lead)
            val gate=CloudGate(longTurn=longTurn)
            val frame=ShortArray(INPUT_RATE/25)
            val unused=ByteArray(0)
            var committed=false
            try {
                for(at in 0 until pcm.size+INPUT_RATE*3 step frame.size) {
                    frame.fill(0)
                    if(at<pcm.size)pcm.copyInto(frame,0,at,minOf(at+frame.size,pcm.size))
                    val rms=milaRms(frame)
                    if(committed)require(rms<=150.0)
                    else committed=gate.frame(rms,false,unused){}
                }
                check(committed)
            } finally { frame.fill(0) }
            retained=null
            return pcm
        } finally {
            samples.fill(0)
            retained?.fill(0)
        }
    }

    fun safe(gate:Privacy91,epoch:Any?,text:String)=text.isNotBlank() && text.trim()==text &&
        transcriptFits101(text,true) && milaInterruption(text)==null && VoicePrivacy96.receive(gate,epoch,text){}

    /** Run on the instrumentation thread. isCurrent must be safe to query from
     * the audio worker as well. The original, live vault object is required. */
    fun transcribe(host:Instrumentation,profile:MilaProfile,samples:ShortArray,isCurrent:()->Boolean):String {
        val pcm=prepare(samples,longTurn=true)
        val active=AtomicBoolean(true)
        val opened=AtomicBoolean()
        val released=CountDownLatch(1)
        val done=CountDownLatch(1)
        val answer=AtomicReference<String?>()
        var microphone:MilaCloudEar?=null
        try {
            check(Looper.myLooper()!=Looper.getMainLooper())
            val c=host.targetContext
            check(BuildConfig.BUILD_TYPE=="mobileQa" && c.packageName=="pl.accessos.qa" &&
                Build.HARDWARE=="ranchu" && Build.VERSION.SDK_INT==36 && !MilaEndpoint.provisionable &&
                BuildConfig.MILA_ORIGIN==OwnerConsent106.ORIGIN && profile.owner106 && profile.scribe &&
                AccountManager.get(c).accounts.isEmpty())
            val gate=Handoff91.audio
            val epoch=checkNotNull(gate.permit())
            fun current()=active.get() && gate.valid(epoch) &&
                c.checkSelfPermission(RECORD_AUDIO)==PackageManager.PERMISSION_DENIED &&
                OwnerConsent106.current(c,profile) && runCatching(isCurrent).getOrDefault(false)
            check(current())
            host.runOnMainSync {
                runCatching {
                    check(current())
                    val ear=MilaCloudEar(c,profile,ownerValid105=::current,openRecorder={
                        check(current() && opened.compareAndSet(false,true))
                        val clip=MilaSample(pcm)
                        object:MilaInput by clip {
                            override fun close() {
                                try { clip.close() } finally { pcm.fill(0); released.countDown() }
                            }
                        }
                    })
                    microphone=ear
                    ear.start({},{},{},{ text ->
                        if(current() && safe(gate,epoch,text))answer.compareAndSet(null,text)
                        done.countDown()
                    },{done.countDown()})
                }.onFailure { done.countDown() }
            }
            val until=SystemClock.elapsedRealtime()+36_000
            while(!done.await(100,TimeUnit.MILLISECONDS))check(current() && SystemClock.elapsedRealtime()<until)
            check(current() && opened.get() && released.count==0L)
            return checkNotNull(answer.getAndSet(null))
        } finally {
            active.set(false)
            answer.set(null)
            pcm.fill(0)
            if(microphone!=null)host.runOnMainSync { microphone?.stop() }
            if(opened.get())check(released.await(2_500,TimeUnit.MILLISECONDS))
        }
    }
}
