package pl.accessos

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.annotation.TargetApi
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityWindowInfo
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import kotlin.math.roundToInt

// Only the main thread may decide whether an image can leave the capturer.
internal class Shot60(private val current: () -> Boolean, private val done: (Photo60?) -> Unit) {
    private var finished = false
    private var retried = false
    fun claimTimeoutRetry(): Boolean {
        if (retried || !allowed()) return false
        retried = true
        return true
    }
    fun allowed() = !finished && try { current() } catch (_: RuntimeException) { false }

    fun finish(photo: Photo60?) {
        val deliver = photo != null && allowed()
        if (!deliver) photo?.jpeg?.fill(0)
        if (finished) return
        finished = true
        done(if (deliver) photo else null)
    }
}

internal class Vision60(private val service: AccessibilityService) {
    private val main = Handler(Looper.getMainLooper())

    fun capture(view: View60, current: () -> Boolean, done: (Photo60?) -> Unit) {
        main.post {
            val shot = Shot60({ current() && active(view) }, done)
            if (Build.VERSION.SDK_INT < 34 || !shot.allowed()) shot.finish(null)
            else request(view, shot)
        }
    }

    private fun active(view: View60): Boolean {
        if (!Mask62.allowed(view)) return false
        val window = service.windows.singleOrNull { it.id == view.window } ?: return false
        if (!window.isActive || !window.isFocused || window.type != AccessibilityWindowInfo.TYPE_APPLICATION ||
            window.root?.packageName?.toString() != view.pkg) return false
        val bounds = Rect()
        window.getBoundsInScreen(bounds)
        return bounds == Rect(0, 0, view.width, view.height)
    }

    @TargetApi(34)
    private fun request(view: View60, shot: Shot60) {
        val start = SystemClock.uptimeMillis()
        // One missing callback may be retried locally, never a rejection or gesture.
        // Old callbacks cannot complete a later attempt, even on the same window.
        var expired = false
        val timeout = Runnable {
            expired = true
            if (shot.claimTimeoutRetry()) {
                android.util.Log.i("MilaAndroid", "capture=retry")
                request(view, shot)
            } else shot.finish(null)
        }
        main.postDelayed(timeout, 2_500)
        fun finish(result: Photo60?) {
            main.post {
                main.removeCallbacks(timeout)
                if (expired) result?.jpeg?.fill(0) else shot.finish(result)
            }
        }
        try {
            service.takeScreenshotOfWindow(view.window, encoder, object : TakeScreenshotCallback {
                override fun onFailure(errorCode: Int) = finish(null)
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val photo = try {
                        screenshot.hardwareBuffer.use { buffer ->
                            if (screenshot.timestamp < start || buffer.width != view.width ||
                                buffer.height != view.height) return@use null
                            val hardware = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace) ?: return@use null
                            try {
                                val bitmap = hardware.copy(Bitmap.Config.ARGB_8888, true) ?: return@use null
                                try { encode(view, bitmap, screenshot.timestamp) } finally { bitmap.recycle() }
                            } finally { hardware.recycle() }
                        }
                    } catch (_: RuntimeException) { null }
                    finish(photo)
                }
            })
        } catch (_: RuntimeException) { finish(null) }
    }

    private fun encode(view: View60, bitmap: Bitmap, capturedAt: Long): Photo60? {
        val mask = Mask62.plan(view) ?: return null
        if (!bitmap.isMutable || bitmap.width != view.width || bitmap.height != view.height) return null
        // Keep the original fingerprint local. Redact at source resolution before any filtering or JPEG.
        val raw = Ground60.rawStamp(view.width, view.height, afterHash = { y, row ->
            if (mask.redact(y, row)) bitmap.setPixels(row, 0, row.size, 0, y, row.size, 1)
        }) { y, row ->
            bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
        }
        for (limit in intArrayOf(1536, 1024, 768)) {
            val scale = minOf(1.0, limit.toDouble() / maxOf(bitmap.width, bitmap.height))
            val scaled = Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).roundToInt(),
                (bitmap.height * scale).roundToInt(), true)
            try {
                val out = ByteArrayOutputStream()
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, if (limit == 1536) 85 else 68, out)) return null
                if (out.size() in 1..240_000) {
                    val jpeg = out.toByteArray()
                    return Photo60(view, jpeg, Ground60.stamp(jpeg), capturedAt, raw)
                }
            } finally { if (scaled !== bitmap) scaled.recycle() }
        }
        return null
    }

    private companion object {
        val encoder = Executors.newSingleThreadExecutor()
    }
}
