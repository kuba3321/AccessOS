package pl.accessos

import android.app.Instrumentation
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.SystemClock
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Acceptance104 owns pairing, the pinned Atlas build and the live Control60
 * STOP overlay. Its operator connection stays blocked before opening a socket.
 * This checks the local image path, not a model decision or actual playback.
 */
internal object OcrWindow106 {
    fun run(host: Instrumentation, report: Bundle, service: NavService, grant: Grant61,
            localOnly: Boolean = false, unanchored: Boolean = false) {
        check(!unanchored || localOnly)
        fun stage(name: String) = report.putString("stage104", "ocr106_$name")
        fun <T> main(action: () -> T): T {
            var result: Result<T>? = null
            host.runOnMainSync { result = runCatching(action) }
            return checkNotNull(result).getOrThrow()
        }

        stage("consent")
        check(BuildConfig.BUILD_TYPE == "mobileQa" && service.packageName == "pl.accessos.qa")
        check(grant.pkg == "pl.test.atlas" && grant.version == 1L && grant.mode == Access61.VISUAL &&
            !grant.network && !grant.assisted95 && !grant.autoTabs && grant.allows("vision"))
        val started = SystemClock.elapsedRealtime()
        val runtime = Runtime60(2, 17_000, now = SystemClock::elapsedRealtime)
        val identity = Identity90.lease()
        val controller = main { checkNotNull(service.run60) }
        val observer = Hands60(service, permitted = { false }) { service.revision60 }
        val reader = ScreenOcr105(service)
        var closed = false
        fun allowed() = !closed && identity.current && !Handoff91.blocked &&
            NavService.current === service && service.run60 === controller && service.handoff91 == null &&
            SystemClock.elapsedRealtime() - started in 0L until 17_000L && service.dailyUnlocked() &&
            Access96.current(service) == Access96.DEV && Apps60.consented(service) &&
            !Registry61.microphone(service) && Registry61.current(service, grant)

        stage("tree")
        val view = main {
            check(allowed() && Registry61.grants(service).values.single() == grant)
            checkNotNull(observer.observe(grant.pkg))
        }
        check(Privacy91.windowAllowed(grant.pkg, view) && Mask62.allowed(view) &&
            Disclosure62.restricted(view).isEmpty() && view.items.none { it.text.isNotBlank() })
        val validity = AtomicReference("NOT_CHECKED")
        fun current(): Boolean {
            val status = when {
                !allowed() -> "SESSION"
                else -> {
                    val latest = observer.observe(grant.pkg)
                    when {
                        observer.handoffRequired -> "HANDOFF"
                        latest == null -> observer.observationFailure?.name ?: "NO_VIEW"
                        latest.window != view.window -> "WINDOW"
                        latest.revision != view.revision -> "REVISION"
                        latest != view -> "VIEW"
                        else -> "VALID"
                    }
                }
            }
            validity.set(status)
            return status == "VALID"
        }
        if (localOnly) {
            stage("local")
            val reply = CompletableFuture<String?>()
            val failure = AtomicReference<CaptureFailure106>()
            val vision = Vision60(service) { failure.compareAndSet(null, it) }
            report.putString("ocr106Local", "DECLINED")
            report.putBoolean("ocr106NewWord", false)
            try {
                main {
                    val goal = if (unanchored) "Jaki napis jest na ekranie?"
                        else "Przeczytaj napis od słowa Schroniska."
                    check(LocalVision104.offer(Access96.DEV,view,grant,goal,::allowed))
                    val move = if (unanchored) Move60("read_local") else Move60("read_local",value="Schroniska")
                    vision.readRequested104(Access96.DEV,view,grant,goal,move,::allowed,::current) { evidence ->
                        reply.complete(evidence?.take(observer.observe(grant.pkg),grant))
                    }
                }
                val spoken = checkNotNull(reply.get(11, TimeUnit.SECONDS))
                stage("caption")
                check(main { current() } && spoken.contains("„Schroniska górskie”") &&
                    spoken.contains("Mogę się mylić"))
                report.putBoolean("ocr106NewWord", true)
                report.putBoolean("ocr106NoHint", unanchored)
                report.putString("ocr106Local", "PASS")
                report.putString("screenOcr106", "PASS")
            } finally {
                main { closed = true; vision.cancelLocal106() }
                report.putString("ocr106Capture", failure.get()?.name ?: "LOCAL_ONLY")
                report.putString("ocr106Current", validity.get())
                report.putLong("ocr106TotalMs", SystemClock.elapsedRealtime() - started)
            }
            return
        }
        fun frame(): Photo60 {
            val reply = CompletableFuture<Photo60?>()
            val failure = AtomicReference<CaptureFailure106>()
            // The QA operator transport remains blocked. Only this explicitly
            // selected image test may receive a JPEG in the local harness.
            val capture = Vision60(service, imageAllowed = { access,g,v ->
                !localOnly && access == Access96.DEV && g == grant && v == view && allowed()
            }) { failure.compareAndSet(null, it) }
            main {
                capture.capture(view, ::current) { photo ->
                    if (!reply.complete(photo)) photo?.jpeg?.fill(0)
                }
            }
            var received = false
            return try {
                checkNotNull(reply.get(6, TimeUnit.SECONDS)).also { received = true }
            } finally {
                if (!received && !reply.cancel(false)) reply.getNow(null)?.jpeg?.fill(0)
                report.putString("ocr106Capture", if (received) "OK" else failure.get()?.name ?: "NO_FRAME")
                report.putString("ocr106Current", validity.get())
            }
        }

        val request = Move60("vision")
        check(runtime.observe(view, grant) && runtime.allows(view, request) &&
            request.op in Wire60.operations(view, grant.mode, false))
        runtime.sent(view, request)
        stage("capture")
        val first = frame()
        try {
            stage("mask")
            report.putInt("ocr106Zones", first.blocked63.size)
            check(first.intact() && first.view == view && first.blocked63.isEmpty() && Pixel63.valid(first))
            stage("line")
            // Only a single fixture word supplies the visual proposal. Its missing
            // second word must come from the live pixels, never the tree or hint.
            val box = captionBox(first)
            val move = Move60("read_image", value = "Schroniska", box = box)
            stage("proposal")
            check(main { current() } && grant.allows(move.op) &&
                runtime.observe(view, grant) && runtime.allows(view, move) &&
                Visual61.read(view, move)?.second == false &&
                Ocr105.eligible(Access96.DEV, grant, first, move, SystemClock.uptimeMillis()))
            stage("recognize")
            val reply = CompletableFuture<String?>()
            val reading = SystemClock.elapsedRealtime()
            main { reader.read(Access96.DEV, grant, first, move, ::current) { reply.complete(it) } }
            val spoken = try { checkNotNull(reply.get(Ocr105.TIMEOUT + 500, TimeUnit.MILLISECONDS)) }
            finally { report.putString("ocr106Current", validity.get()) }
            report.putLong("ocr106Ms", SystemClock.elapsedRealtime() - reading)
            stage("verify")
            val fresh = frame()
            try {
                val until = checkNotNull(Visual61.validThrough(first, fresh))
                check(Pixel63.clear(first, box) && Pixel63.clear(fresh, box) &&
                    main { current() && SystemClock.uptimeMillis() in fresh.capturedAt..until })
                stage("caption")
                check(spoken.contains("„Schroniska górskie”") && spoken.contains("Mogę się mylić"))
                report.putLong("ocr106TotalMs", SystemClock.elapsedRealtime() - started)
                report.putString("screenOcr106", "PASS")
            } finally { fresh.jpeg.fill(0) }
        } finally {
            main { closed = true; reader.cancel() }
            first.jpeg.fill(0)
            runtime.stop()
        }
    }

    // Locate the first dense line of dark strokes on a plain light background in this
    // test surface. No fixed coordinates or window image leave this process.
    private fun captionBox(photo: Photo60): Box60 {
        val image = checkNotNull(BitmapFactory.decodeByteArray(photo.jpeg, 0, photo.jpeg.size))
        val w = image.width
        val h = image.height
        try {
            val found = checkNotNull(LocalFrame106.locate(w, h) { y, pixels ->
                image.getPixels(pixels, 0, w, 0, y, w, 1)
            })
            val v = photo.view
            val target = Box60(found.left * v.width / w, found.top * v.height / h,
                found.right * v.width / w, found.bottom * v.height / h)
            checkNotNull(Ocr105.region(v, target, w, h))
            return target
        } finally {
            image.recycle()
        }
    }
}
