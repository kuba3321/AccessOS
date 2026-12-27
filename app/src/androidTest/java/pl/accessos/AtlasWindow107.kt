package pl.accessos

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accounts.AccountManager
import android.annotation.TargetApi
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** The signed Atlas fixture or a separate one-shot Frame116 probe of a
 * pre-opened, pinned public window. No provider profile is created. */
@TargetApi(34)
internal class AtlasWindow107(
    private val host: Instrumentation, private val service: NavService,
    private val automation: UiAutomation, private val report: Bundle, private val grant: Grant61
) {
    companion object {
        fun isolated(app: Context) =
            BuildConfig.BUILD_TYPE == "mobileQa" && app.packageName == "pl.accessos.qa" &&
            Build.HARDWARE == "ranchu" && Build.VERSION.SDK_INT == 36 && app.dailyUnlocked() &&
            Settings.Global.getInt(app.contentResolver,Settings.Global.AIRPLANE_MODE_ON,0) == 1 &&
            Settings.Secure.getString(app.contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ==
                "pl.accessos.qa/pl.accessos.NavService" &&
            app.getSystemService(ConnectivityManager::class.java).activeNetwork == null &&
            app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_DENIED &&
            AccountManager.get(app).accounts.isEmpty() && app.getSharedPreferences("mila42",0).all.isEmpty()
    }

    private val pace=CapturePace132(SystemClock::uptimeMillis)
    private val stopped = AtomicBoolean()
    private val failure = AtomicReference<CaptureFailure106>()
    private val observer = Hands60(service, permitted = { false }) { service.revision60 }

    fun run(ownedWithStop: () -> Boolean, gesture115: Boolean = false, frame116: ExternalApp109? = null,
            trace132:Boolean=false,hold174:Boolean=false) {
        check(!trace132 || !gesture115 && frame116==ExternalApp109.TOUCH)
        check(!hold174 || !trace132 && !gesture115 && frame116==ExternalApp109.TOUCH)
        if (frame116 == null) check(grant.pkg == "pl.test.atlas" && grant.version == 1L)
        else {
            report.putString("capture116","REFUSED")
            check(!gesture115 && frame116 in Frame116.apps && grant.pkg == frame116.pkg &&
                grant.version == frame116.version && grant.signer == frame116.signer)
        }
        check(LocalFrame106.publicApp(grant) && !grant.network && !grant.assisted95 && !grant.autoTabs)
        if(hold174)check(grant.mode==Access61.NAV && !grant.publicOnly157)
        else check(grant.mode==Access61.VISUAL && grant.allows("vision") && grant.allows("read_image"))
        val connection = checkNotNull(NavService.connection106)
        val lease = Identity90.lease()
        val started = SystemClock.elapsedRealtime()
        val panel = main { ControlPanel50(service) { stopped.set(true) } }
        fun gestureIsolation() = !(gesture115 || trace132 || hold174) || service.getSystemService(UserManager::class.java)?.isSystemUser == true &&
            Settings.Global.getInt(service.contentResolver,Settings.Global.WIFI_ON,-1) == 0 &&
            !MilaVault.configured(service)
        fun active() = !stopped.get() && lease.current && SystemClock.elapsedRealtime()-started in 0L until 10_000L &&
            NavService.connection106 === connection && NavService.current === service && !service.isCacheEnabled &&
            !Handoff91.blocked && service.handoff91 == null && service.run60 == null && service.run50 == null &&
            isolated(service) && gestureIsolation() && (frame116 == null || Frame116.isolated(service,frame116)) &&
            Apps60.consented(service) && !Registry61.microphone(service) &&
            Registry61.grants(service).values.singleOrNull() == grant
        try {
            report.putString("stage104",if (frame116 != null) "frame116_stop" else "atlas107_stop")
            check(main { active() && panel.show() })
            while (!main { check(active()); panel.ready && ownedWithStop() }) {
                check(SystemClock.elapsedRealtime()-started < 3_000)
                SystemClock.sleep(60)
            }
            automation.waitForIdle(200,2_000)
            // No run60 means no controller event stream. Retire on a new window
            // or target app event, including a change back to an earlier surface.
            automation.setOnAccessibilityEventListener { event ->
                if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
                    event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                    event.packageName?.toString() == grant.pkg) stopped.set(true)
            }
            report.putString("stage104",if (frame116 != null) "frame116_tree" else "atlas107_tree")
            fun observe(): View60 {
                check(active() && panel.ready && ownedWithStop())
                val view = observer.observe(grant.pkg)
                if (frame116 != null && view == null)
                    report.putString("capture116",observer.observationFailure?.name ?: "UNAVAILABLE")
                checkNotNull(view)
                check(!observer.handoffRequired && !view.dialog && Privacy91.windowAllowed(grant.pkg,view))
                if (frame116 == null) check(view.items.isEmpty() && LocalVision104.area(view) != null)
                val window = service.windows.single { it.id == view.window }
                check(window.type == AccessibilityWindowInfo.TYPE_APPLICATION && window.isActive &&
                    window.isFocused && window.root?.packageName?.toString() == grant.pkg &&
                    Rect().apply { window.getBoundsInScreen(this) } == Rect(0,0,view.width,view.height))
                check(!stopped.get())
                return view
            }
            val view = main { observe() }
            fun current() { check(observe() == view) }
            if(hold174) {
                check(OwnerSurface133.eligible174(grant,view) && LocalVision104.onlyAppTitle(view,grant.label))
                report.putString("capture116","PUBLIC")
                val sampler=WindowRead173(host,service,report,view,stopped::get) { observe()==view }
                fun authorized()=active() && panel.ready && ownedWithStop() && service.revision60==view.revision
                val unused=AtomicBoolean(true)
                Hold174Checks.run(report,sampler,grant,view) { first,fresh,move,observed ->
                    main {
                        current()
                        check(unused.compareAndSet(true,false) && move.op=="hold_image" &&
                            first.view==view && fresh.view==view && OwnerSurface133.permits174(grant,view,move))
                        val actuator=Hands60(service,permitted=::authorized,browse106=true,
                            visual174={grant.takeIf { authorized() }}) { service.revision60 }
                        actuator.performVisual(first,fresh,move,observed=observed,authorized=::authorized)
                    }
                }
                main { current(); check(stopped.compareAndSet(false,true)) }
                return
            }
            if (frame116 != null) {
                report.putString("capture116",if (view.items.isEmpty()) "TREE_EMPTY" else "INELIGIBLE")
                check(main { current(); Frame116.eligible(report,grant,view) })
                if(trace132) {
                    check(view.items.singleOrNull()?.let { it.role=="TextView" && it.ops.isEmpty() &&
                        it.box.bottom < view.height/4 && it.text.isNotBlank() }==true)
                    report.putString("capture116","PUBLIC")
                } else {
                    mask116(view,::current)
                    return
                }
            }
            if (gesture115 || trace132) {
                check(grant.allows(if (trace132) "swipe_left" else "tap"))
                fun photo() = capture(view,::current,{ it: Photo60 -> it.jpeg.fill(0) }) { bitmap,at,live ->
                    Gesture115Checks.encode(view,bitmap,at,live) { failure.compareAndSet(null,it) }
                }
                fun authorized() = active() && panel.ready && ownedWithStop() && service.revision60 == view.revision
                val actuator = Hands60(service,permitted=::authorized) { service.revision60 }
                val unused = AtomicBoolean(true)
                Gesture115Checks.run(report,::photo,trace132,pace::remaining) { first,latest,move,observed ->
                    main {
                        current()
                        val allowed=if (trace132) "swipe_left" else "tap"
                        check(unused.compareAndSet(true,false) && move.op==allowed && first.view==view)
                        actuator.performVisual(first,latest,move,observed=observed) { authorized() }
                    }
                }
                main { current(); check(stopped.compareAndSet(false,true)) }
                return
            }
            report.putString("stage104","atlas107_first")
            val first = capture(view,::current)
            try {
                report.putString("stage104","atlas107_ocr")
                val text = ScreenOcr105DeviceChecks.atlas(service.applicationContext,first) { main { current() } }
                report.putString("stage104","atlas107_verify")
                val second = capture(view,::current)
                try {
                    main {
                        current()
                        check(first.matches(second,SystemClock.uptimeMillis()))
                        check(text == "Schroniska górskie" && Ocr105.localSpoken104("",text)?.contains("Mogę się mylić") == true)
                        check(stopped.compareAndSet(false,true))
                    }
                } finally { second.erase() }
            } finally { first.erase() }
        } finally {
            stopped.set(true)
            try { automation.setOnAccessibilityEventListener(null) } finally { main { panel.close() } }
            failure.get()?.let { report.putString(if (frame116 != null) "capture116" else "capture107",it.name) }
            val timing = if (frame116 != null) "frame116Ms" else if (gesture115) "gesture115Ms" else "ocr107Ms"
            report.putLong(timing,SystemClock.elapsedRealtime()-started)
        }
    }

    private fun mask116(view: View60,current:()->Unit) {
        report.putString("stage104","frame116_mask")
        report.putString("capture116","STALE")
        val texture = AtomicReference<String>()
        val result = try {
            capture(view,current,{ _: Frame116.Counts -> }) { bitmap,at,live ->
                Frame116.mask(view,bitmap,texture::set,{ live() && SystemClock.uptimeMillis()-at in 0L..2_500L }) {
                    failure.compareAndSet(null,it)
                }
            }
        } catch (expired: TimeoutException) {
            failure.compareAndSet(null,CaptureFailure106.TIMEOUT)
            throw expired
        } finally {
            texture.get()?.let { report.putString("texture116",it) }
        }
        main { current(); check(stopped.compareAndSet(false,true)) }
        report.putInt("zones116",result.zones)
        report.putInt("items116",result.items)
        report.putInt("ops116",result.ops)
        report.putString("capture116",if (result.zones == 0) "CLEAR" else "REDACTED")
    }

    private fun capture(view: View60, current: () -> Unit): LocalFrame106 =
        capture(view,current,LocalFrame106::erase) { image,at,live ->
            LocalFrame106.inspect(view,at,{ failure.compareAndSet(null,it) }) { y,row ->
                check(live())
                image.getPixels(row,0,row.size,0,y,row.size,1)
            }
        }

    private fun <T: Any> capture(view: View60, current: () -> Unit, erase: (T) -> Unit,
                                process: (Bitmap, Long, () -> Boolean) -> T?): T {
        val reply = CompletableFuture<T?>()
        val worker = Executor { action -> thread(isDaemon=true,name="Atlas107") { action.run() } }
        val delay=main { pace.remaining() }
        if(delay>0)SystemClock.sleep(delay)
        main {
            current()
            pace.request({ !stopped.get() },{ error("capture unavailable") },{ _,_->false }) {}
            val start = SystemClock.uptimeMillis()
            service.takeScreenshotOfWindow(view.window,worker,object : AccessibilityService.TakeScreenshotCallback {
                override fun onFailure(errorCode: Int) {
                    failure.compareAndSet(null,when (errorCode) {
                        AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT -> CaptureFailure106.RATE_LIMIT
                        AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW -> CaptureFailure106.SECURE_WINDOW
                        else -> CaptureFailure106.ANDROID
                    })
                    reply.complete(null)
                }
                override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                    val frame = try {
                        screenshot.hardwareBuffer.use { buffer ->
                            if (stopped.get() || reply.isDone || screenshot.timestamp < start ||
                                buffer.width != view.width || buffer.height != view.height) return@use null
                            main { current() }
                            val hardware = Bitmap.wrapHardwareBuffer(buffer,screenshot.colorSpace) ?: return@use null
                            val image = try { hardware.copy(Bitmap.Config.ARGB_8888,true) }
                                finally { hardware.recycle() }
                            if (image == null) return@use null
                            try {
                                process(image,screenshot.timestamp) { !stopped.get() && !reply.isDone }
                            } finally { image.recycle() }
                        }
                    } catch (_: RuntimeException) { null }
                    if (!reply.complete(frame)) frame?.let(erase)
                }
            })
        }
        var accepted = false
        try {
            val frame = checkNotNull(reply.get(2_500,TimeUnit.MILLISECONDS))
            main { current() }
            accepted = true
            return frame
        } finally {
            if (!accepted && !reply.cancel(false)) reply.getNow(null)?.let(erase)
        }
    }

    private fun <T> main(action: () -> T): T {
        var result: Result<T>? = null
        host.runOnMainSync { result = runCatching(action) }
        return checkNotNull(result).getOrThrow()
    }
}
