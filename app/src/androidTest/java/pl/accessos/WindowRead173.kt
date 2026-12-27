package pl.accessos

import android.accessibilityservice.AccessibilityService
import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** Offline, pinned public window. Local OCR is the source of the proposed caption.
 * The native node serves as an independent geometry and exact-content oracle. */
internal class WindowRead173(private val host:Instrumentation, private val service:NavService,
    private val report:Bundle, private val view:View60, private val stopped:()->Boolean,
    private val current:()->Boolean) {
    private val pace=CapturePace132(SystemClock::uptimeMillis)
    private fun stage(name:String)=report.putString("windowStage173",name)

    private fun onCurrent(action:()->Unit={}) {
        var result:Result<Unit>?=null
        host.runOnMainSync {
            result=runCatching { check(NavService.current===service && current()); action() }
        }
        checkNotNull(result).getOrThrow()
    }

    // Surface170Test and WindowRead173Test share the same single-window capture.
    fun capture(use:(Bitmap,Long)->Unit) {
        val pending=CompletableFuture<Pair<Bitmap,Long>?>()
        fun Bitmap.erase() { eraseColor(0); recycle() }
        awaitSlot174()
        onCurrent {
            pace.request({!stopped()},{error("Capture unavailable")},{_,_->false}) {
                val start=SystemClock.uptimeMillis()
                service.takeScreenshotOfWindow(view.window,service.mainExecutor,
                    object:AccessibilityService.TakeScreenshotCallback {
                        override fun onFailure(errorCode:Int) {
                            report.putInt("captureError173",errorCode); pending.completeExceptionally(IllegalStateException())
                        }
                        override fun onSuccess(s:AccessibilityService.ScreenshotResult) {
                            try {
                                s.hardwareBuffer.use { hw ->
                                    report.putString("capture173","w="+hw.width+" h="+hw.height+" delta="+(s.timestamp-start))
                                    check(!stopped() && !pending.isDone && s.timestamp>=start &&
                                        hw.width==view.width && hw.height==view.height)
                                    val tmp=checkNotNull(Bitmap.wrapHardwareBuffer(hw,s.colorSpace))
                                    val copy=try { checkNotNull(tmp.copy(Bitmap.Config.ARGB_8888,true)) }
                                        finally { tmp.recycle() }
                                    if(!pending.complete(copy to s.timestamp))copy.erase()
                                }
                            } catch(e:Exception) { pending.completeExceptionally(e) }
                        }
                    })
            }
        }
        try {
            val (bitmap,at)=checkNotNull(pending.get(4,TimeUnit.SECONDS))
            onCurrent()
            use(bitmap,at)
        } finally {
            if(!pending.cancel(false) && !pending.isCompletedExceptionally)pending.getNow(null)?.first?.erase()
        }
    }

    private fun geometry(item:Item60) {
        val origin=view.window162 ?: Box60(0,0,view.width,view.height)
        if(view.pkg==ExternalApp109.HOURS.pkg) check(origin.left>0 || origin.top>0)
        val window=service.windows.single { it.id==view.window }
        val bounds=Rect().also(window::getBoundsInScreen)
        check(bounds==Rect(origin.left,origin.top,origin.right,origin.bottom))
        val node=checkNotNull(window.getRoot(0)).findAccessibilityNodeInfosByText(item.text).single {
            it.windowId==view.window && it.packageName?.toString()==view.pkg && it.isVisibleToUser &&
                it.text?.toString()==item.text && !it.isEditable && !it.isPassword
        }
        val screen=Rect().also(node::getBoundsInScreen)
        val local=Rect().also(node::getBoundsInWindow)
        check(bounds.contains(screen) && (screen!=local)==(origin.left>0 || origin.top>0))
        screen.offset(-bounds.left,-bounds.top)
        check(screen==local && Box60(local.left,local.top,local.right,local.bottom)==item.box)
        report.putString("origin173",bounds.toShortString())
        report.putString("local173",local.toShortString())
    }

    fun inspect(frame:Photo60) {
        val verifier=WindowPrivacy157(service)
        val result=CompletableFuture<Boolean>()
        try {
            val start=SystemClock.elapsedRealtime()
            onCurrent { verifier.inspect(frame,current) { report.putLong("privacyMs173",SystemClock.elapsedRealtime()-start);result.complete(it) } }
            check(result.get(Ocr105.TIMEOUT+1000L,TimeUnit.MILLISECONDS))
        } finally { host.runOnMainSync { verifier.cancel() } }
    }

    // Reserve room for one observation during the gesture, before dispatch.
    fun awaitSlot174() {
        var delay=0L
        onCurrent { delay=pace.remaining() }
        if(delay>0)SystemClock.sleep(delay)
    }

    fun sample(use:(Photo60,Bitmap)->Unit) = capture { bitmap,at ->
        val photo=checkNotNull(Gesture115Checks.encode(view,bitmap,at,{ !stopped() && !Handoff91.blocked }) {
            report.putString("refusal173",it.name)
        })
        try {
            check(photo.intact() && Pixel63.valid(photo) && photo.blocked63.isEmpty())
            onCurrent()
            use(photo,bitmap)
        } finally { photo.jpeg.fill(0) }
    }

    // Check the production pre-audio capture, without opening a microphone,
    // creating a model request, or retaining any pixels. Cancel between reads.
    private fun resume181(grant:Grant61) {
        check(grant.pkg==view.pkg && grant.mode==Access61.READ && !grant.network)
        val runtime=Runtime60(12,control101=ControlProfile101.STANDARD,owner106=true,
            now=SystemClock::elapsedRealtime)
        val speech=Voice61Gate()
        val window=SpeechWindow178()
        var last=-1L
        fun observeAgain() {
            SystemClock.sleep(450)
            sample { frame,_ ->
                onCurrent {
                    check(runtime.observe(view,grant))
                    check(frame.capturedAt>last)
                    check(runtime.attachFrame149(view,grant,frame) {
                        !stopped() && !Handoff91.blocked && service.revision60==view.revision
                    })
                    last=frame.capturedAt
                }
            }
        }
        observeAgain()
        val vision=Vision60(service,qaFailure={ report.putString("refusal181",it.name) })
        repeat(3) { index ->
            stage("PRE_AUDIO_$index")
            SystemClock.sleep(450)
            val start=SystemClock.uptimeMillis()
            val result=CompletableFuture<Boolean>()
            var valid=true
            val input=checkNotNull(speech.arm(null,index==1))
            check(speech.detect(input) && window.sample(view,grant,index))
            try {
                onCurrent {
                    vision.beforeAudio171(view,{
                        valid && !stopped() && NavService.current===service &&
                            !Handoff91.blocked && service.revision60==view.revision
                    }) { result.complete(it) }
                    if(index==2)valid=false
                }
                val accepted=result.get(12,TimeUnit.SECONDS)
                report.putString("check181_$index","accepted=$accepted ms="+(SystemClock.uptimeMillis()-start))
                check(accepted==(index!=2))
                onCurrent {
                    if (index==2) {
                        runtime.stop()
                        check(!runtime.observe(view,grant))
                    } else {
                        check(window.approve(view,grant,index))
                        check(!window.current(view,grant,index-1))
                        // Local adapter supplies only the transcript and intent.
                        val action=if(index==0)"pause" else "resume"
                        val turn=checkNotNull(speech.finish(input,if(index==0)"Pauza" else "Wznów"))
                        check(speech.resolve(turn,action)==action)
                        check(if(index==0)runtime.pause() else runtime.resume())
                    }
                }
            } finally {
                host.runOnMainSync { window.reset(); vision.cancelLocal106() }
            }
            if(index==1) {
                stage("REOBSERVE")
                observeAgain()
                report.putString("runtime181","NEW_FRAME_AFTER_RESUME")
            }
        }
        report.putString("resume181","VERIFIED")
    }

    // Distinct from reading a public window. Only Android's explicit
    // secure-window refusal counts here, never a timeout or missing tree.
    fun verifyProtected181(grant:Grant61) {
        check(view.pkg==ExternalApp109.STOIC.pkg && grant.pkg==view.pkg &&
            grant.mode==Access61.READ && !grant.network)
        stage("SECURE_WINDOW")
        var canceled=0
        var refusal:CaptureFailure106?=null
        val gate=Voice61Gate()
        val pending=checkNotNull(gate.arm(null,false))
        check(gate.detect(pending))
        val turn=checkNotNull(gate.finish(pending,"Pytanie testowe"))
        val vision=Vision60(service,onSecureWindow={
            gate.close()
            canceled++
        },qaFailure={refusal=it})
        try {
            val result=CompletableFuture<Boolean>()
            onCurrent {
                vision.beforeAudio171(view,{!stopped() && service.revision60==view.revision}) {
                    result.complete(it)
                }
            }
            check(!result.get(8,TimeUnit.SECONDS))
            host.runOnMainSync {
                report.putString("refusal181",refusal?.name)
                report.putInt("stops181",canceled)
            }
            check(vision.protectedWindow170 && refusal==CaptureFailure106.SECURE_WINDOW && canceled==1)
            check(gate.resolve(turn,"status")==null)
            report.putString("protected181","ANDROID_REFUSED_PENDING_TURN_DROPPED")
        } finally {
            host.runOnMainSync { gate.close(); vision.cancelLocal106() }
        }
    }

    fun verify(grant:Grant61) {
        stage("GEOMETRY")
        val texts=view.items.filter { it.role=="TextView" && it.text.isNotBlank() && it.ops.isEmpty() }
        check(texts.isNotEmpty())
        val title=texts.minBy { it.box.top }
        onCurrent { geometry(title) }
        if (view.pkg==ExternalApp109.HOURS.pkg && !Ocr105.size(title.box.right-title.box.left,title.box.bottom-title.box.top)) {
            stage("OFFSET_CAPTURE")
            sample { frame,_ -> inspect(frame) }
            resume181(grant)
            report.putString("offset173","VERIFIED")
            return
        }
        stage("FIRST")
        sample { first,bitmap ->
            stage("PRIVACY")
            check(title in Pixel63.exposed(first) && Pixel63.clear(first,title.box))
            inspect(first)
            stage("CROP")
            val line=LocalFrame106.locate(view.width,view.height,title.box) { y,row ->
                bitmap.getPixels(row,0,row.size,0,y,row.size,1)
            } ?: title.box
            check(Pixel63.clear(first,line) && Ocr105.region(view,line,bitmap.width,bitmap.height)==line)
            report.putString("line173",Rect(line.left,line.top,line.right,line.bottom).toShortString())
            stage("OCR")
            val text=ScreenOcr105DeviceChecks.window173(service,bitmap,line) { onCurrent() }
            stage("ORACLE")
            check(text==title.text)
            val move=Move60("read_image",value=text,box=line)
            check(Visual61.read(view,move)==(text to true))
            stage("SECOND")
            sample { fresh,_ ->
                onCurrent { geometry(title) }
                check(Pixel63.matches149(first,fresh,SystemClock::uptimeMillis))
                stage("READ_IMAGE")
                val answer=checkNotNull(Visual61.hybridRead149(first,move))
                onCurrent()
                check(answer.contains(text) && Pixel63.matches149(first,fresh,SystemClock::uptimeMillis))
            }
        }
        resume181(grant)
        report.putString("windowRead173","VERIFIED")
    }
}
