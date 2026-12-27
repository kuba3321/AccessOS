package pl.accessos

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.annotation.TargetApi
import android.graphics.Bitmap
import android.graphics.Rect
import android.hardware.HardwareBuffer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityWindowInfo
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import java.util.concurrent.Executors

// The same consent follows both samples, the privacy scan and match149.
// Losing the voice grant cannot silently convert a pending frame to a silent one.
internal class CaptureAudio168(private val controller:Any, private val withMic:Boolean,
                               access:Access96, hybrid149:Boolean, view:View60) {
    private var valid = !withMic || hybrid149 && access==Access96.OWNER &&
        view.omitted161.isEmpty() && ImageGate104.public149(view,hybrid149=true)

    fun current(active:Any?, mic:Boolean, voice:()->Boolean):Boolean {
        valid = valid && active===controller && mic==withMic &&
            (!withMic || runCatching(voice).getOrDefault(false))
        return valid
    }
}

// Only the main thread may decide whether an image can leave the capturer.
internal class Shot60(private val current: () -> Boolean, private val done: (Photo60?) -> Unit) {
    private var finished = false
    private var retryAvailable = true
    private var revoked = false
    // A replacement request shares this shot with the first attempt.
    // Even a late refusal must take precedence over a queued success.
    fun platformRefused() {
        revoked=true
        retryAvailable=false
    }

    fun claimTimeoutRetry(): Boolean {
        if (!retryAvailable || !allowed()) return false
        retryAvailable = false
        return true
    }

    fun onResponse(): Boolean {
        // A slow encoder is not a missing Android callback.
        retryAvailable = false
        return allowed()
    }

    fun allowed(): Boolean {
        if (finished || revoked) return false
        revoked = !runCatching { current() }.getOrDefault(false)
        return !revoked
    }

    fun finish(photo: Photo60?, fresh: (Photo60) -> Boolean = { true }) {
        val deliver = photo != null && allowed() && runCatching { fresh(photo) }.getOrDefault(false)
        if (!deliver) photo?.jpeg?.fill(0)
        if (finished) return
        finished = true
        done(if (deliver) photo else null)
    }
}

// Optional QA diagnostic. Only a fixed reason code crosses the capture boundary.
internal enum class CaptureFailure106 {
    API, CURRENT, CHECK_EXCEPTION, WINDOW_MASK, WINDOW_MISSING, WINDOW_FOCUS, WINDOW_OWNER,
    WINDOW_BOUNDS, TIMEOUT, REQUEST, ANDROID, RATE_LIMIT, SECURE_WINDOW, TIMESTAMP, SIZE,
    WRAP, COPY, ENCODE, BITMAP, TREE_MASK, PIXEL_SCAN, PIXEL_MASK, REDACTION, JPEG, JPEG_SIZE,
    PIXEL_DENSE, PIXEL_STRIPES, PIXEL_COMPLEX, PIXEL_CORNERS, PIXEL_BARS, PIXEL_GRID, PIXEL_GRID_VERTICAL, PIXEL_TEXTURE,
    IMAGE_CONSENT,
    LOCAL_LINE, LOCAL_CONTRAST, LOCAL_GUARD, LOCAL_REFUSED, LOCAL_STALE, LOCAL_TEXTURE
}

// Android 16 AOSP refuses two window requests at <=333 ms. Leave scheduling
// headroom. Share the slot across controllers, without retaining any window.
// Main looper only. One wait before submission, never retry an OS refusal.
internal class CapturePace132(private val now:()->Long) {
    private var next=0L
    fun remaining()=(next-now()).coerceAtLeast(0L)

    fun request(live:()->Boolean, refuse:()->Unit,
                schedule:(Long,()->Unit)->Boolean, approvalMs:Long=2500L, send:()->Unit) {
        val requested=now()
        fun submit() {
            if(!runCatching(live).getOrDefault(false) || remaining()!=0L ||
                now()-requested !in 0L until approvalMs)return refuse()
            next=now()+400L
            send()
        }
        val delay=remaining()
        if(delay==0L)submit()
        else if(!schedule(delay,::submit))refuse()
    }
}

// Android's callback and the age of the pixels have different origins on the
// same uptime clock. Permission checks, the encoder and UI posting must not
// make an old image current by restarting either clock.
internal object FrameDeadline181 {
    const val LIMIT = 2500L
    fun expires(start:Long,received:Long,captured:Long,now:Long):Long? {
        if (start<0L || received-start !in 0L..LIMIT || captured !in start..received ||
            now < received || now-captured !in 0L..LIMIT || captured>Long.MAX_VALUE-LIMIT) return null
        return captured+LIMIT
    }
}

// Screenshot callbacks run on the main looper. A secure-window refusal
// belongs to the whole controller, including an already queued voice turn.
internal class CapturePrivacy181 {
    @Volatile var blocked=false
        private set

    fun refused(origin:Any, current:Any, reason:CaptureFailure106, stop:()->Unit) {
        if (origin!==current || blocked || reason!=CaptureFailure106.SECURE_WINDOW) return
        blocked=true
        stop()
    }
}

internal class Vision60(private val service: AccessibilityService,
    private val imageAllowed: (Access96, Grant61, View60) -> Boolean = { _,_,_ -> false },
    ownerGesture127: (Grant61, View60) -> Boolean = { _,_ -> false },
    private val observeHybrid170: ((Grant61) -> View60?)? = null,
    private val ownerGesture174: (Grant61, View60) -> Boolean = { _,_ -> false },
    private val onSecureWindow: () -> Unit = {},
    private val qaFailure: ((CaptureFailure106) -> Unit)? = null) {
    private val main = Handler(Looper.getMainLooper())
    private val effects = PostGestureCapture { grant,original ->
        Looper.myLooper() == Looper.getMainLooper() && Owner106.gestureLab() &&
            ownerGesture127(grant,original)
    }

    private val privacy181=CapturePrivacy181()
    val protectedWindow170 get()=privacy181.blocked

    private fun reject(reason: CaptureFailure106): Nothing? {
        if (BuildConfig.BUILD_TYPE == "mobileQa") qaFailure?.invoke(reason)
        return null
    }

    private fun inactive(reason: CaptureFailure106): Boolean {
        reject(reason)
        return false
    }

    private class Consent(val access: Access96, val grant: Grant61,
                          val live: () -> Boolean, val export: () -> Boolean)

    private fun imageConsent(view: View60, hybrid149: Boolean = false): Consent? {
        val nav = service as? NavService ?: return null
        val controller = nav.run60 ?: return null
        val identity = Identity90.lease()
        val access = Access96.current(nav)
        val grant = Registry61.grants(nav).values.singleOrNull { it.pkg == view.pkg } ?: return null
        val gate = ImageGate104(access,grant,view,hybrid149=hybrid149,imageAllowed=imageAllowed)
        val audio = CaptureAudio168(controller,Registry61.anyMic(nav),access,hybrid149,view)
        val live = {
            identity.current && !Handoff91.blocked && nav.handoff91 == null && NavService.current === nav &&
                nav.run60 === controller && nav.dailyUnlocked() && Apps60.consented(nav) &&
                Registry61.current(nav,grant) && Access96.current(nav) == access &&
                audio.current(nav.run60,Registry61.anyMic(nav)) {
                    !Registry61.microphone(nav) && controller.liveImageVoice168(view,grant)
                }
        }
        val partial = { hybrid149 && access==Access96.OWNER && view.omitted161.isNotEmpty() &&
            live() && imageAllowed(access,grant,view) && Owner106.windowImages() }
        val observer = Hands60(nav,permitted=partial,browse106=access==Access96.OWNER,
            publicNetwork157={access==Access96.OWNER && grant.network},partial161=partial,
            window162={ hybrid149 && access==Access96.OWNER && live() && imageAllowed(access,grant,view) },
            webTabs165={ hybrid149 && live() && controller.webTabs165(grant) },
            webScroll175={ hybrid149 && live() && controller.webScroll175(grant) }) { nav.revision60 }
        return Consent(access,grant,live) {
            if (!live() || hybrid149 && !Owner106.windowImages()) false
            else {
                // A failed observation is final. No second observer may override
                // the controller's handoff or a revoked window pin.
                val fresh = if (hybrid149 && observeHybrid170 != null) observeHybrid170.invoke(grant)
                    else observer.observe(grant.pkg)
                gate.current(access,grant,fresh,hybrid149=hybrid149) && !observer.handoffRequired &&
                    (!hybrid149 || fresh == view)
            }
        }
    }

    fun capture(view: View60, current: () -> Boolean, effect: Pair<Photo60,Move60>? = null,
                done: (Photo60?) -> Unit) = capture(view,current,effect,null,done)

    fun capture(view: View60, current: () -> Boolean, effect: Pair<Photo60,Move60>? = null,
                hybrid149: (() -> Boolean)?, done: (Photo60?) -> Unit) {
        if (hybrid149 != null) {
            if (effect != null) return done(reject(CaptureFailure106.IMAGE_CONSENT))
            return capture149(view,null,current,hybrid149,done)
        }
        val epoch = localEpoch
        main.post {
            // A hybrid stroke consumes the original proved image in place of
            // match149. Never mint a fresh legacy consent for that frame.
            val hybrid = effect?.let { pair -> source149?.takeIf { it.first.get() === pair.first }?.second }
            if (hybrid != null) source149 = null
            val approved = hybrid ?: runCatching { imageConsent(view) }.getOrNull()
            val initial = if (effect == null && approved != null) runCatching {
                effects.approval(view,approved.access,approved.grant,approved.live)
            }.getOrNull() else null
            val refresh = if (effect != null && approved != null && view == effect.first.view) runCatching {
                effects.begin(effect.first,approved.access,approved.grant,effect.second,SystemClock.uptimeMillis())
            }.getOrNull() else null
            val target = effect?.let { (before,move) ->
                if (refresh == null || refresh.gesture174 != (hybrid != null)) return@post done(null)
                runCatching { PostGestureCapture.target(before,move) }.getOrNull() ?: return@post done(null)
            }
            val live = {
                try {
                    when {
                        epoch !== localEpoch || cancelLine != null || !current() -> inactive(CaptureFailure106.CURRENT)
                        approved?.export?.invoke() != true -> inactive(CaptureFailure106.IMAGE_CONSENT)
                        effect != null && refresh?.eligible(effect.first,effect.second,view,
                            SystemClock.uptimeMillis()) != true -> inactive(CaptureFailure106.IMAGE_CONSENT)
                        else -> {
                            // Latch an early refusal without narrowing ordinary image reads.
                            if (initial?.access == Access96.OWNER) initial.current()
                            active(view)
                        }
                    }
                } catch (_: RuntimeException) { inactive(CaptureFailure106.CHECK_EXCEPTION) }
            }
            val shot = Shot60(live) complete@{ photo ->
                if (effect != null && photo != null) {
                    val bound = runCatching {
                        approved != null && target != null && effects.bind(effect.first,approved.grant,photo,target)
                    }.getOrDefault(false)
                    if (!bound) {
                        photo.jpeg.fill(0)
                        return@complete done(null)
                    }
                } else if (photo != null) {
                    // Older image profiles must pass the same local-only review as hybrid.
                    val buffers = buffers149 ?: Buffers149().also { buffers149 = it }
                    if (!buffers.track(photo.jpeg)) return@complete done(null)
                    privacy157.inspect(photo,live) checked@{ safe ->
                        if (!safe || epoch !== localEpoch || !live() || !photo.intact()) {
                            photo.jpeg.fill(0)
                            if (epoch === localEpoch) done(reject(CaptureFailure106.IMAGE_CONSENT))
                            return@checked
                        }
                        val confirm = Shot60(live) second@{ fresh ->
                            val match = fresh != null && epoch === localEpoch && live() &&
                                runCatching { Pixel63.matches149(photo,fresh,SystemClock::uptimeMillis) }.getOrDefault(false)
                            photo.jpeg.fill(0)
                            if (!match || !buffers.track(fresh.jpeg)) {
                                fresh?.jpeg?.fill(0)
                                if (epoch === localEpoch) done(null)
                                return@second
                            }
                            cleared171 = WeakReference(fresh)
                            effects.approved(fresh,initial)
                            done(fresh)
                        }
                        request(view,confirm,null,retryOnTimeout=false)
                    }
                    return@complete
                }
                done(photo)
            }
            if (Build.VERSION.SDK_INT < 34) shot.finish(reject(CaptureFailure106.API))
            else if (!shot.allowed()) shot.finish(null)
            else request(view, shot, target, retryOnTimeout=refresh?.access != Access96.OWNER)
        }
    }

    // STOP must reach both the first sample waiting for comparison and an
    // encoder racing with cancellation. Never retain a JPEG just for cleanup.
    private class Buffers149 {
        private val frames = WeakHashMap<ByteArray, Unit>()
        @Volatile var stopped = false
            private set
        @Synchronized fun track(bytes: ByteArray): Boolean {
            if (stopped) bytes.fill(0) else frames[bytes] = Unit
            return !stopped
        }
        @Synchronized fun stop() {
            stopped = true
            frames.keys.forEach { it.fill(0) }
            frames.clear()
        }
    }

    private var buffers149: Buffers149? = null
    private var capturing149 = false
    private val privacy157 = WindowPrivacy157(service)
    private val audioPrivacy171 = WindowPrivacy157(service)

    // A voice claim on an image-enabled visit can precede the per-task
    // export prompt. These two samples never earn an image export permit.
    fun beforeAudio171(view: View60, current: () -> Boolean, held:Photo60?=null, done: (Boolean) -> Unit) {
        check(Looper.myLooper() == Looper.getMainLooper())
        val epoch = localEpoch
        val buffers = buffers149 ?: Buffers149().also { buffers149 = it }
        fun live() = runCatching {
            epoch === localEpoch && !buffers.stopped && !Handoff91.blocked &&
                service.dailyUnlocked() && current() && active(view)
        }.getOrDefault(false)
        if (Build.VERSION.SDK_INT < 34 || !Mask62.whole171(view) || !live()) return done(false)
        // The current decision may already own the exact two locally inspected
        // captures. Recheck the window without consuming its movement permit.
        // On any mismatch stop the upload. A previously refused frame is never retried.
        if (held!=null) {
            fun bound()=held.view==view && cleared171?.get()===held && source149?.first?.get()===held &&
                live() && held.intact() && !VoicePrivacy96.local(service)
            if(!bound())return done(false)
            val check=Shot60(::bound) { fresh ->
                val ok=fresh!=null && runCatching { bound() &&
                    SpeechWindow178.sameFrame(held,cleared171?.get(),fresh,SystemClock.uptimeMillis()) }.getOrDefault(false)
                fresh?.jpeg?.fill(0)
                if(BuildConfig.BUILD_TYPE=="mobileQa")android.util.Log.i("MilaAndroid","qaSpeechPixels178=$ok")
                done(ok)
            }
            return request(view,check,null,retryOnTimeout=false,hybrid149=buffers)
        }
        val shot = Shot60(::live) first@{ initial ->
            if (initial == null) return@first done(false)
            audioPrivacy171.inspect(initial,::live) checked@{ safe ->
                if (!safe || !live()) {
                    initial.jpeg.fill(0)
                    return@checked done(false)
                }
                val confirm = Shot60(::live) { fresh ->
                    val matched = fresh != null && runCatching {
                        Pixel63.matches149(initial,fresh,SystemClock::uptimeMillis) && live()
                    }.getOrDefault(false)
                    initial.jpeg.fill(0)
                    fresh?.jpeg?.fill(0)
                    done(matched)
                }
                request(view,confirm,null,retryOnTimeout=false,hybrid149=buffers)
            }
        }
        request(view,shot,null,retryOnTimeout=false,hybrid149=buffers)
    }
    @Volatile private var cleared171: WeakReference<Photo60>? = null

    fun exportable171(photo: Photo60) = cleared171?.get() === photo &&
        !VoicePrivacy96.local(service) && !Handoff91.blocked &&
        photo.blocked63 == photo.view.omitted161 &&
        (photo.view.omitted161.isEmpty() || Partial161.verified173(photo.view)) &&
        Mask62.whole171(photo.view) && photo.intact() && service.dailyUnlocked() &&
        runCatching { active(photo.view) }.getOrDefault(false)
    // Keep only the live grant and the identity of the last issued frame.
    // A JPEG from a different task or capture path cannot be promoted here.
    private var source149: Pair<WeakReference<Photo60>, Consent>? = null

    fun match149(before: Photo60, current: () -> Boolean, hybrid149: () -> Boolean, done: (Photo60?) -> Unit) =
        capture149(before.view,before,current,hybrid149,done)

    private fun capture149(view: View60, before: Photo60?, current: () -> Boolean,
                           hybrid149: () -> Boolean, done: (Photo60?) -> Unit) {
        val epoch = localEpoch
        main.post {
            if (epoch !== localEpoch || capturing149 || !Owner106.windowImages())
                return@post done(reject(CaptureFailure106.IMAGE_CONSENT))
            val approved = if (before == null) runCatching { imageConsent(view,hybrid149=true) }.getOrNull()
                else source149?.takeIf { it.first.get() === before }?.second
            source149 = null
            if (approved == null) return@post done(reject(CaptureFailure106.IMAGE_CONSENT))
            if (before != null && (!before.intact() || SystemClock.uptimeMillis() - before.capturedAt !in 0L..60_000L))
                return@post done(reject(CaptureFailure106.TIMESTAMP))
            val gesture = if (before == null) runCatching {
                effects.approval174(view,approved.access,approved.grant) {
                    approved.live() && ownerGesture174(approved.grant,view)
                }
            }.getOrNull() else null
            val buffers = buffers149 ?: Buffers149().also { buffers149 = it }
            capturing149 = true
            fun live() = when {
                epoch !== localEpoch || cancelLine != null || !current() -> inactive(CaptureFailure106.CURRENT)
                !hybrid149() || !approved.export() -> inactive(CaptureFailure106.IMAGE_CONSENT)
                else -> {
                    gesture?.current() // latch a revocation without preventing a separately authorised read
                    active(view) && epoch === localEpoch
                }
            }

            // A web canvas can change without an accessibility event. Compare
            // two independent captures before export, then again before use.
            fun sample(reference: Photo60?) {
                val shot = Shot60(::live) finish@{ image ->
                    if (reference == null && image != null) {
                        // Scan the exact unredacted frame locally. A new capture must match both its
                        // raw pixels and its exact JPEG before it can leave the phone.
                        // Give pending STOP and microphone checks a turn. inspect
                        // revalidates the live window before binding and sending.
                        val queued = main.post inspect@{
                            if (epoch !== localEpoch) {
                                image.jpeg.fill(0)
                                return@inspect
                            }
                            privacy157.inspect(image,::live) privacy@{ clear ->
                                if (BuildConfig.BUILD_TYPE=="mobileQa")
                                    android.util.Log.i("MilaAndroid","qaPrivacy="+clear)
                                // complete() just checked live, and request() checks it
                                // again immediately before the next OS capture.
                                if (clear && epoch === localEpoch && image.intact() &&
                                    main.post { if (epoch === localEpoch) sample(image) else image.jpeg.fill(0) }) {
                                    return@privacy
                                } else {
                                    image.jpeg.fill(0)
                                    if (epoch === localEpoch) {
                                        capturing149 = false
                                        done(reject(CaptureFailure106.IMAGE_CONSENT))
                                    }
                                }
                            }
                        }
                        if (!queued) {
                            image.jpeg.fill(0)
                            capturing149 = false
                            done(null)
                        }
                        return@finish
                    }
                    val valid = reference != null && image != null && runCatching {
                        Pixel63.matches149(reference,image,SystemClock::uptimeMillis)
                    }.getOrDefault(false)
                    if (reference !== before) reference?.jpeg?.fill(0)
                    if (epoch === localEpoch) capturing149 = false
                    if (!valid || epoch !== localEpoch) {
                        image?.jpeg?.fill(0)
                        return@finish done(null)
                    }
                    if (before == null) {
                        cleared171 = WeakReference(requireNotNull(image))
                        effects.approved(image,gesture)
                    }
                    source149 = WeakReference(image) to approved
                    done(image)
                }
                // CapturePace132 invokes shot.allowed at dispatch, even with no delay.
                if (Build.VERSION.SDK_INT < 34) shot.finish(null)
                else request(view,shot,null,retryOnTimeout=reference==null && before==null,hybrid149=buffers)
            }
            sample(before)
        }
    }

    // The controller supplies the live dispatch receipt. The original approval
    // binds the identity, app and any OWNER gesture right to the original canvas.
    // Only the new window is observed here. Never request another export.
    // A changed target is evidence only until the *capture* expires, including
    // time spent validating the result and preparing local speech.
    // Reserve room for one in-stroke observation in the opt-in lab only.
    // The sample uses the same rate limiter, redaction and liveness as the
    // normal capture. It cannot replace the independent post-action checker.
    internal fun qaDelay170()=pace.remaining()
    internal fun qaStroke170(before:Photo60,m:Move60,current:()->Boolean,mark:(Boolean)->Unit) {
        if(BuildConfig.BUILD_TYPE!="mobileQa" || !m.op.startsWith("swipe_"))return
        val started=SystemClock.uptimeMillis()
        val epoch=localEpoch
        main.postDelayed({
            val shot=Shot60({
                epoch===localEpoch && cancelLine==null && current() && active(before.view)
            }) { after ->
                if(after==null) {
                    android.util.Log.i("MilaAndroid","qaSample174=unavailable")
                    mark(false)
                } else try {
                    val delay=after.capturedAt-started
                    val effect=Visual61.effect(before,after,m)
                    android.util.Log.i("MilaAndroid","qaSample174=$delay effect=$effect")
                    mark(delay in 1L..320L && effect==VisualEffect61.REGION_CHANGED)
                } finally { after.jpeg.fill(0) }
            }
            // CapturePace132 checks shot.allowed immediately before submission.
            // Avoid a second synchronous accessibility traversal during the 320 ms swipe.
            request(before.view,shot,null,retryOnTimeout=false)
        },48L)
    }

    fun verifyEffect(before: Photo60, move: Move60, view: View60, current: () -> Boolean, done: (validThrough: Long?) -> Unit) {
        val epoch = localEpoch
        main.post {
            val session = effects.take(before) ?: return@post done(null)
            val baseline = session.baseline(move) ?: return@post done(null)
            val target = runCatching { PostGestureCapture.target(before,move) }.getOrNull()
                ?: return@post done(null)
            val nav = service as? NavService ?: return@post done(null)
            val observer = Hands60(nav, permitted={ false }, browse106=session.access == Access96.OWNER,
                window162={ session.gesture174 && session.current() }) { nav.revision60 }
            fun observed() = if (session.gesture174 && observeHybrid170!=null)
                observeHybrid170.invoke(session.grant) else observer.observe(view.pkg)
            fun live() = runCatching {
                epoch === localEpoch && cancelLine == null && current() &&
                    session.eligible(before,move,view,SystemClock.uptimeMillis()) &&
                    observed() == view && !observer.handoffRequired && active(view)
            }.getOrDefault(false)
            val shot = Shot60(::live) { after ->
                if (after == null) done(null)
                else if (!runCatching { baseline.changed(before,after,target) }.getOrDefault(false)) {
                    after.jpeg.fill(0)
                    done(null)
                } else compareEffect(before,move,after,epoch,::live,done)
            }
            if (Build.VERSION.SDK_INT < 34 || !shot.allowed()) shot.finish(null)
            else request(view,shot,target,retryOnTimeout=false)
        }
    }

    private fun compareEffect(before: Photo60, move: Move60, after: Photo60, epoch: Any,
                              current: () -> Boolean, done: (validThrough: Long?) -> Unit) {
        val captured = after.capturedAt
        try {
            encoder.execute {
                val changed = if (epoch === localEpoch) PostGestureCapture.compare(before,move,after)
                else {
                    after.jpeg.fill(0)
                    false
                }
                main.post {
                    val fresh = changed && current() && SystemClock.uptimeMillis() - captured in 0L..CAPTURE_LIMIT_MS
                    done(if (fresh) captured + CAPTURE_LIMIT_MS else null)
                }
            }
        } catch (_: RuntimeException) {
            after.jpeg.fill(0)
            done(null)
        }
    }

    private fun active(view: View60): Boolean {
        if (protectedWindow170) return false
        if (!Mask62.allowed(view)) return inactive(CaptureFailure106.WINDOW_MASK)
        val window = service.windows.singleOrNull { it.id == view.window }
            ?: return inactive(CaptureFailure106.WINDOW_MISSING)
        if (!window.isActive || !window.isFocused || window.type != AccessibilityWindowInfo.TYPE_APPLICATION)
            return inactive(CaptureFailure106.WINDOW_FOCUS)
        if (window.root?.packageName?.toString() != view.pkg) return inactive(CaptureFailure106.WINDOW_OWNER)
        val bounds = Rect()
        window.getBoundsInScreen(bounds)
        val frame=view.window162 ?: Box60(0,0,view.width,view.height)
        return Window162.valid(view) && bounds==Rect(frame.left,frame.top,frame.right,frame.bottom) ||
            inactive(CaptureFailure106.WINDOW_BOUNDS)
    }

    @TargetApi(34)
    private fun request(view: View60, shot: Shot60, target: PostGestureCapture.Target?,
                        retryOnTimeout: Boolean = true, hybrid149: Buffers149? = null) {
        // One missing callback may be retried locally, never a rejection or gesture.
        // Old callbacks cannot complete a later attempt, even on the same window.
        var expired = false
        val qa=BuildConfig.BUILD_TYPE=="mobileQa"
        val queuedAt=SystemClock.uptimeMillis()
        var submittedAt=0L
        var checkedAt=0L
        fun timing(state:String) {
            if(qa) {
                val now=SystemClock.uptimeMillis()
                val wait=if(submittedAt==0L)now-queuedAt else submittedAt-queuedAt
                val check=if(submittedAt==0L)0L else (if(checkedAt==0L)now else checkedAt)-submittedAt
                val age=if(checkedAt==0L)0L else now-checkedAt
                android.util.Log.i("MilaAndroid","qaTimings185=$state wait=$wait check=$check encodeAndPost=$age")
            }
        }
        val timeout = Runnable {
            expired = true
            timing(if(checkedAt==0L)"CALLBACK_TIMEOUT" else "PIXEL_TIMEOUT")
            if (retryOnTimeout && shot.claimTimeoutRetry()) {
                android.util.Log.i("MilaAndroid", "capture=retry")
                request(view, shot, target, retryOnTimeout=false, hybrid149=hybrid149)
            } else shot.finish(reject(CaptureFailure106.TIMEOUT))
        }
        fun finish(result: Photo60?) {
            val posted = main.post {
                main.removeCallbacks(timeout)
                timing(if(expired)"LATE" else if(result==null)"REFUSAL" else "RETURN")
                if (expired) result?.jpeg?.fill(0)
                else shot.finish(result) {
                    SystemClock.uptimeMillis() - it.capturedAt in 0L..CAPTURE_LIMIT_MS ||
                        inactive(CaptureFailure106.TIMESTAMP)
                }
            }
            if (!posted) result?.jpeg?.fill(0)
        }
        screenshot(view, { !expired && shot.allowed() }, { !expired && shot.onResponse() },
            { bitmap, at -> encode(view, bitmap, at, target, hybrid149) },
            // A fresh user-authorized window check can take most of the
            // capture interval. Give Android its own deadline only once
            // submitted. Photo freshness still counts from screenshot time.
            arm = { submittedAt=SystemClock.uptimeMillis(); main.postDelayed(timeout, CAPTURE_LIMIT_MS) },
            refusal = {
                shot.platformRefused()
                if(expired) shot.finish(null)
            },
            pixelDeadline = { until ->
                checkedAt=SystemClock.uptimeMillis()
                main.removeCallbacks(timeout)
                !expired && main.postAtTime(timeout,until)
            }, finish = ::finish)
    }

    // Explicit local request from an already active controller. Its anchor
    // must come from the user's current instruction. Never run on a capture
    // rejection, never expose the frame, never complete a planner milestone.
    private var cancelLine: (() -> Unit)? = null
    @Volatile private var localEpoch = Any()
    fun cancelLocal106() {
        check(Looper.myLooper() == Looper.getMainLooper())
        localEpoch = Any()
        cleared171 = null
        audioPrivacy171.cancel()
        privacy157.cancel()
        buffers149?.stop()
        buffers149 = null
        capturing149 = false
        source149 = null
        effects.clear()
        cancelLine?.invoke()
    }

    fun readRequested104(access: Access96, view: View60, grant: Grant61, goal: String, move: Move60,
                         permitted: () -> Boolean, current: () -> Boolean, announced: String? = null,
                         done: (LocalReading104?) -> Unit) {
        cancelLocal106()
        val epoch = localEpoch
        val nav = service as? NavService ?: return done(null)
        val controller = nav.run60 ?: return done(null)
        val identity = Identity90.lease()
        val started = SystemClock.elapsedRealtime()
        val request = LocalVision104.request(access,view,grant,goal,move) {
            epoch === localEpoch && identity.current && !Handoff91.blocked && nav.handoff91 == null &&
                NavService.current === nav && nav.run60 === controller && nav.dailyUnlocked() &&
                Access96.current(nav) == access && Apps60.consented(nav) &&
                (!Registry61.anyMic(nav) || access==Access96.OWNER && controller.silentCaption123(view,grant)) &&
                Registry61.current(nav,grant) && permitted()
        } ?: return done(reject(CaptureFailure106.LOCAL_GUARD))
        val observer = Hands60(nav, permitted = { false }, browse106=access==Access96.OWNER,
            localCaption={ it==request.view }) { nav.revision60 }
        val reader = ScreenOcr105(nav)
        var closed = false
        var held: LocalFrame106? = null
        fun valid() = runCatching {
            !closed && request.current() && SystemClock.elapsedRealtime() - started in 0L until 10_000L &&
                current() && observer.observe(grant.pkg) == request.view && !observer.handoffRequired
        }.getOrDefault(false)
        val watch = Any()
        fun finish(result: LocalReading104?, notify: Boolean = true) {
            if (closed) return
            closed = true
            cancelLine = null
            main.removeCallbacksAndMessages(watch)
            reader.cancel()
            held?.erase()
            held = null
            if (notify && identity.current && nav.run60 === controller) done(result)
        }
        fun checkStop() {
            if (closed) return
            if (!identity.current || Handoff91.blocked || nav.run60 !== controller || NavService.current !== nav)
                finish(null, false)
            else main.postDelayed(::checkStop, watch, 75)
        }
        cancelLine = { finish(null, false) }
        checkStop()
        if (!valid()) return finish(reject(CaptureFailure106.LOCAL_GUARD))
        local106(view, ::valid, announced) first@{ frame ->
            if (frame == null || !valid()) {
                frame?.erase()
                return@first finish(null)
            }
            held = frame
            if (frame.labelOnly) {
                if (announced == null || !frame.orientationAllowed(request, announced, SystemClock.uptimeMillis()))
                    return@first finish(reject(CaptureFailure106.LOCAL_GUARD))
                // No OCR process to separate captures here. Respect the
                // platform throttle without retrying a refused screenshot.
                main.postDelayed(verify@{
                    if (closed) return@verify
                    if (!valid()) return@verify finish(reject(CaptureFailure106.LOCAL_GUARD))
                    local106(view, ::valid, announced) { fresh ->
                        val result = try {
                            if (fresh == null || !valid()) null else LocalReading104.orientation(
                                request,frame,fresh,announced,SystemClock.uptimeMillis(),SystemClock::elapsedRealtime)
                        } finally { fresh?.erase() }
                        finish(result ?: reject(CaptureFailure106.LOCAL_STALE))
                    }
                }, watch, 400L)
                return@first
            }
            reader.local106(request, frame, ::valid) read@{ text ->
                if (text == null || !valid()) return@read finish(reject(CaptureFailure106.LOCAL_REFUSED))
                local106(view, ::valid) { fresh ->
                    val reading = try {
                        if (fresh == null || !valid()) null else LocalReading104.confirm(
                            request,frame,fresh,text,SystemClock.uptimeMillis(),SystemClock::elapsedRealtime)
                    } finally { fresh?.erase() }
                    finish(reading ?: reject(CaptureFailure106.LOCAL_STALE))
                }
            }
        }
    }

    // No JPEG, generic image callback, or retry on timeout or rejection.
    @TargetApi(34)
    private fun local106(view: View60, current: () -> Boolean, announced: String? = null, done: (LocalFrame106?) -> Unit) {
        check(Looper.myLooper() == Looper.getMainLooper())
        fun valid() = runCatching { current() && active(view) }.getOrDefault(false)
        if (Build.VERSION.SDK_INT < 34 || !valid()) return done(reject(CaptureFailure106.CURRENT))
        var closed = false
        val timeout = Runnable {
            closed = true
            done(reject(CaptureFailure106.TIMEOUT))
        }
        main.postDelayed(timeout, CAPTURE_LIMIT_MS)
        screenshot(view, { !closed && valid() }, { !closed && valid() }, { bitmap, at ->
            LocalFrame106.inspect(view, at, qaFailure, announced) { y, row ->
                bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
            }
        }) { frame ->
            val posted = main.post {
                if (closed) frame?.erase()
                else {
                    closed = true
                    main.removeCallbacks(timeout)
                    if (frame == null || valid()) done(frame)
                    else {
                        frame.erase()
                        done(reject(CaptureFailure106.CURRENT))
                    }
                }
            }
            if (!posted) frame?.erase()
        }
    }

    @TargetApi(34)
    private fun <T> screenshot(view: View60, live: () -> Boolean, onResponse: () -> Boolean,
                               transform: (Bitmap, Long) -> T?, arm: () -> Boolean = { true },
                               refusal: () -> Unit = {}, pixelDeadline: ((Long) -> Boolean)? = null,
                               finish: (T?) -> Unit) {
        check(Looper.myLooper() == Looper.getMainLooper())
        val epoch = localEpoch
        pace.request({ epoch===localEpoch && live() }, { finish(null) },
            { delay, fire -> main.postDelayed({ fire() },delay) }) {
            if (arm()) submit(view,epoch,onResponse,transform,refusal,pixelDeadline,finish) else finish(null)
        }
    }

    @TargetApi(34)
    private fun <T> submit(view: View60, epoch: Any, onResponse: () -> Boolean,
                           transform: (Bitmap, Long) -> T?, refusal: () -> Unit, pixelDeadline: ((Long) -> Boolean)?,
                           finish: (T?) -> Unit) {
        val start = SystemClock.uptimeMillis()
        try {
            service.takeScreenshotOfWindow(view.window, service.mainExecutor, object : TakeScreenshotCallback {
                override fun onFailure(errorCode: Int) {
                    if(epoch !== localEpoch) return finish(null)
                    val reason=when (errorCode) {
                        AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT -> CaptureFailure106.RATE_LIMIT
                        AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW -> CaptureFailure106.SECURE_WINDOW
                        else -> CaptureFailure106.ANDROID
                    }
                    privacy181.refused(epoch,localEpoch,reason,onSecureWindow)
                    reject(reason)
                    refusal()
                    finish(null)
                }

                override fun onSuccess(screenshot: ScreenshotResult) {
                    // Recheck the live window on the main looper before any pixel copy.
                    val received = SystemClock.uptimeMillis()
                    val buffer = screenshot.hardwareBuffer
                    var queued = false
                    try {
                        if (!onResponse()) return finish(null)
                        val until=FrameDeadline181.expires(start,received,screenshot.timestamp,SystemClock.uptimeMillis())
                            ?: return finish(reject(CaptureFailure106.TIMESTAMP))
                        if (pixelDeadline?.invoke(until)==false) return finish(reject(CaptureFailure106.CURRENT))
                        encoder.execute { process(screenshot, buffer) }
                        queued = true
                    } catch (_: RuntimeException) {
                        finish(reject(CaptureFailure106.ENCODE))
                    } finally {
                        if (!queued) buffer.close()
                    }
                }

                private fun process(screenshot: ScreenshotResult, source: HardwareBuffer) {
                    val origin = if (pixelDeadline==null) start else screenshot.timestamp
                    fun live() = epoch === localEpoch && !protectedWindow170 &&
                        SystemClock.uptimeMillis() - origin in 0L..CAPTURE_LIMIT_MS
                    val photo = try {
                        source.use { buffer ->
                            if (!live()) return@use reject(CaptureFailure106.CURRENT)
                            if (buffer.width != view.width || buffer.height != view.height)
                                return@use reject(CaptureFailure106.SIZE)
                            val hardware = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                                ?: return@use reject(CaptureFailure106.WRAP)
                            try {
                                val bitmap = hardware.copy(Bitmap.Config.ARGB_8888, true)
                                    ?: return@use reject(CaptureFailure106.COPY)
                                try {
                                    if (live()) transform(bitmap, screenshot.timestamp)
                                    else reject(CaptureFailure106.CURRENT)
                                } finally { bitmap.recycle() }
                            } finally { hardware.recycle() }
                        }
                    } catch (_: RuntimeException) { reject(CaptureFailure106.ENCODE) }
                    finish(photo)
                }
            })
        } catch (_: RuntimeException) {
            // A synchronous OS refusal is a response too. Retire the timeout
            // retry before posting completion, even if the looper is late.
            if(onResponse()) finish(reject(CaptureFailure106.REQUEST)) else finish(null)
        }
    }

    private fun encode(view: View60, bitmap: Bitmap, capturedAt: Long, target: PostGestureCapture.Target?,
                       hybrid149: Buffers149?): Photo60? {
        if (hybrid149?.stopped == true) return reject(CaptureFailure106.CURRENT)
        if (!bitmap.isMutable || bitmap.width != view.width || bitmap.height != view.height)
            return reject(CaptureFailure106.BITMAP)
        // A frame travels whole or is refused. No pixel replacement before encoding.
        val prepared = Pixel63.whole171(view, read = { y, row ->
            bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
        }, qaFailure = qaFailure) ?: return null
        if (target != null && !target.sample(view,prepared.zones,capturedAt) { x,y,row ->
                bitmap.getPixels(row,0,row.size,x,y,row.size,1)
            }) return reject(CaptureFailure106.PIXEL_MASK)
        for (limit in intArrayOf(1536, 1024, 768)) {
            if (hybrid149?.stopped == true) return reject(CaptureFailure106.CURRENT)
            val (w,h) = Window162.jpegSize(view,limit) ?: return reject(CaptureFailure106.SIZE)
            val scaled = Bitmap.createScaledBitmap(bitmap,w,h,true)
            val out = object : ByteArrayOutputStream() { fun erase() = buf.fill(0) }
            try {
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, if (limit == 1536) 85 else 68, out))
                    return reject(CaptureFailure106.JPEG)
                if (out.size() in 1..240_000) {
                    val jpeg = out.toByteArray()
                    if (hybrid149 != null && !hybrid149.track(jpeg)) return reject(CaptureFailure106.CURRENT)
                    return Photo60(view, jpeg, Ground60.stamp(jpeg), capturedAt, prepared.raw, prepared.zones)
                }
            } finally {
                out.erase()
                if (scaled !== bitmap) scaled.recycle()
            }
        }
        return reject(CaptureFailure106.JPEG_SIZE)
    }

    private companion object {
        val pace=CapturePace132(SystemClock::uptimeMillis)
        const val CAPTURE_LIMIT_MS = FrameDeadline181.LIMIT
        val encoder = Executors.newSingleThreadExecutor()
    }
}
