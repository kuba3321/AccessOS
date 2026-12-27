package pl.accessos

import android.Manifest
import android.accounts.AccountManager
import android.annotation.TargetApi
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** A real app-owned surface with synthetic ink. No external window, grant,
 * model, image export or pairing. This is separate from the Atlas test. */
@TargetApi(34)
internal object LocalWindow109Checks {
    private enum class Sample(val key: String, val caption: String, val ink: Int, val paper: Int) {
        LIGHT("Light", "Zielona góra", Color.BLACK, Color.WHITE),
        DARK("Dark", "Zimowa panorama", Color.WHITE, Color.BLACK)
    }

    private class Card(context: Context) : View(context) {
        var sample = Sample.LIGHT
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            isSaveEnabled = false
            isForceDarkAllowed = false
        }
        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(sample.paper)
            paint.color = sample.ink
            paint.textSize = minOf(width / 12f, 64f)
            canvas.drawText(sample.caption,width/2f,(height-paint.ascent()-paint.descent())/2f,paint)
        }
    }

    fun run(host: Instrumentation, report: Bundle) {
        val context = host.targetContext
        fun stage(name: String) = report.putString("stage109",name)
        stage("ISOLATION")
        check(BuildConfig.BUILD_TYPE == "mobileQa" && context.packageName == "pl.accessos.qa" &&
            Build.VERSION.SDK_INT == 36 && Build.HARDWARE == "ranchu")
        fun isolated() = context.dailyUnlocked() && !Handoff91.blocked && !MilaVault.configured(context) &&
            AccountManager.get(context).accounts.isEmpty() &&
            Settings.Global.getInt(context.contentResolver,Settings.Global.AIRPLANE_MODE_ON,0) == 1 &&
            checkNotNull(context.getSystemService(ConnectivityManager::class.java)).activeNetwork == null &&
            Settings.Secure.getString(context.contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).isNullOrEmpty() &&
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_DENIED
        check(isolated())
        val activity = host.startActivitySync(Intent(context,PracticeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        fun <T> main(action: () -> T): T {
            var result: Result<T>? = null
            host.runOnMainSync { result = runCatching(action) }
            return checkNotNull(result).getOrThrow()
        }
        try {
            stage("WINDOW")
            val automation = host.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            val retired = AtomicBoolean()
            val card = main {
                LiveSetup.interruptHome?.invoke()
                Card(activity).also { activity.setContentView(it) }
            }
            host.waitForIdleSync()
            automation.waitForIdle(150,3_000)
            val lease = Identity90.lease()
            val started = SystemClock.elapsedRealtime()
            val window = activity.window
            val owner = checkNotNull(automation.rootInActiveWindow)
            check(owner.packageName?.toString()==context.packageName && owner.windowId>=0)
            var surface = main {
                check(activity.hasWindowFocus() && card.isShown && card.isHardwareAccelerated)
                card.viewTreeObserver.addOnWindowFocusChangeListener { if (!it) retired.set(true) }
                card.setOnClickListener { retired.set(true) }
                View60(context.packageName,owner.windowId,1,
                    window.decorView.width,window.decorView.height,emptyList())
            }
            fun View.bounds(screen: Boolean): Box60 {
                val location = IntArray(2)
                if (screen) getLocationOnScreen(location) else getLocationInWindow(location)
                return Box60(location[0], location[1], location[0]+width, location[1]+height)
            }
            fun current(sample: Sample) {
                check(lease.current && !retired.get() && isolated() && SystemClock.elapsedRealtime()-started in 0L until 10_000L)
                val root = checkNotNull(automation.rootInActiveWindow)
                check(root.packageName?.toString()==surface.pkg && surface.window>=0 && root.windowId==surface.window &&
                    !root.isEditable && !root.isPassword && !root.isAccessibilityDataSensitive)
                main {
                    val content = activity.findViewById<ViewGroup>(android.R.id.content)
                    check(!activity.isFinishing && !activity.isDestroyed && activity.hasWindowFocus() &&
                        window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE == 0 &&
                        content.childCount==1 && content.getChildAt(0)===card && card.isShown &&
                        card.sample == sample && window.decorView.width==surface.width && window.decorView.height==surface.height &&
                        !retired.get())
                    surface.window162?.let { bounds ->
                        check(window.decorView.bounds(true)==bounds)
                        check(Window162.box(surface,card.bounds(true))==card.bounds(false))
                    }
                }
            }
            fun capture(sample: Sample): LocalFrame106 {
                current(sample)
                val view = surface.copy(revision = surface.revision + sample.ordinal)
                val drawn = CountDownLatch(1)
                val margin = IntArray(2)
                main {
                    card.getLocationInWindow(margin)
                    margin[0] += card.width / 2
                    margin[1] += card.height / 4
                    card.viewTreeObserver.registerFrameCommitCallback { drawn.countDown() }
                    card.invalidate()
                }
                check(drawn.await(2,TimeUnit.SECONDS))
                current(sample)
                val image = Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
                val copied = CompletableFuture<Int>()
                val at = SystemClock.uptimeMillis()
                var requested = false
                try {
                    main {
                        PixelCopy.request(window,image,{ status ->
                            if (!copied.complete(status)) image.recycle()
                        },Handler(Looper.getMainLooper()))
                    }
                    requested = true
                    check(copied.get(2,TimeUnit.SECONDS)==PixelCopy.SUCCESS)
                    current(sample)
                    check(image.getPixel(margin[0],margin[1]) == sample.paper)
                    val captureKey = if (view.window162 == null) "capture109" else "capture162"
                    return checkNotNull(LocalFrame106.inspect(view,at,{ report.putString(captureKey,it.name) }) { y,row ->
                        check(!retired.get())
                        image.getPixels(row,0,row.size,0,y,row.size,1)
                    })
                } finally {
                    // A late PixelCopy callback owns the bitmap until copying ends.
                    if (!requested || !copied.cancel(false)) image.recycle()
                }
            }
            fun verify(sample: Sample) {
                val sampleStart = SystemClock.elapsedRealtime()
                val shifted = surface.window162 != null
                fun phase(name: String) {
                    if (shifted) report.putString("stage162",name) else stage(name + "_" + sample.name)
                }
                phase("FIRST")
                main { card.sample = sample }
                val first = capture(sample)
                try {
                    phase("OCR")
                    val text = ScreenOcr105DeviceChecks.atlas(context,first) { current(sample) }
                    phase("VERIFY")
                    val next = capture(sample)
                    try {
                        current(sample)
                        check(first.matches(next,SystemClock.uptimeMillis()))
                        check(text == sample.caption)
                        val spoken = checkNotNull(Ocr105.localSpoken104("",text))
                        check(spoken.contains(sample.caption) && spoken.contains("Mogę się mylić"))
                    } finally { next.erase() }
                } finally { first.erase() }
                current(sample)
                val key = if (shifted) "162" else "${sample.key}109"
                report.putLong("ocr${key}Ms",SystemClock.elapsedRealtime()-sampleStart)
                if (!shifted) report.putString("window${key}","VERIFIED")
            }
            for (sample in Sample.entries) verify(sample)
            report.putLong("ocr109Ms",SystemClock.elapsedRealtime()-started)
            report.putString("window109","VERIFIED")

            // Move the actual app window. PixelCopy must still sample only its local surface.
            report.putString("stage162","LAYOUT")
            current(Sample.DARK)
            val original = main { WindowManager.LayoutParams().apply { copyFrom(window.attributes) } }
            val initial = main { window.decorView.bounds(true) }
            val resized = CountDownLatch(1)
            val restored = CountDownLatch(1)
            val layout = View.OnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
                val w = initial.right-initial.left
                val h = initial.bottom-initial.top
                if (r-l < w && b-t < h) resized.countDown()
                if (resized.count==0L && r-l == w && b-t == h) restored.countDown()
            }
            try {
                main {
                    window.decorView.addOnLayoutChangeListener(layout)
                    window.attributes = WindowManager.LayoutParams().apply {
                        copyFrom(original)
                        gravity = Gravity.CENTER
                        x = 0
                        y = 0
                        width = surface.width * 4 / 5
                        height = surface.height * 4 / 5
                    }
                }
                check(resized.await(2,TimeUnit.SECONDS))
                host.waitForIdleSync()
                automation.waitForIdle(150,3_000)
                report.putString("stage162","BOUNDS")
                val bounds = main { window.decorView.bounds(true) }
                report.putString("bounds162",bounds.toString())
                check(bounds.left > initial.left && bounds.top > initial.top &&
                    bounds.right < initial.right && bounds.bottom < initial.bottom)
                surface = checkNotNull(Window162.local(surface.copy(revision=3),bounds))
                check(surface.window162 == bounds)
                verify(Sample.LIGHT)
                report.putString("stage162","RESTORE")
            } finally {
                try {
                    main { if (!activity.isDestroyed) window.attributes = original }
                    val returned = resized.count==0L && restored.await(2,TimeUnit.SECONDS) &&
                        main { window.decorView.bounds(true)==initial }
                    report.putBoolean("restored162",returned)
                } finally { main { window.decorView.removeOnLayoutChangeListener(layout) } }
            }
            check(report.getBoolean("restored162") && retired.compareAndSet(false,true))
            report.putString("window162","VERIFIED")
        } finally {
            main { if (!activity.isFinishing && !activity.isDestroyed) activity.finish() }
        }
    }
}
