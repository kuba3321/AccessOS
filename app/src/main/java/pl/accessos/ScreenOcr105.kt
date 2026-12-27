package pl.accessos

import android.annotation.TargetApi
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.Process
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

private const val PORT = "pl.accessos.ScreenOcrService105"
private const val LOCAL_LINE106 = IBinder.FIRST_CALL_TRANSACTION + 1

/** Host for one local caption, patterned after PdfRead100. It cannot capture
 * the screen. The controller owns the existing photo and final fresh-frame check. */
internal class ScreenOcr105(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var active: Read? = null

    fun read(access: Access96, grant: Grant61, photo: Photo60, move: Move60,
             current: () -> Boolean, done: (String?) -> Unit) {
        cancel()
        if (Build.VERSION.SDK_INT < 34 || !Ocr105.eligible(access,grant,photo,move,SystemClock.uptimeMillis()))
            return done(null)
        val attempt = OcrAttempt105(SystemClock.elapsedRealtime(),Identity90.lease(),done)
        val job = Read(grant,photo,move,current,attempt)
        active = job
        job.start()
    }

    fun local106(request: LocalVision104, frame: LocalFrame106,
                 current: () -> Boolean, done: (String?) -> Unit) {
        cancel()
        if (Build.VERSION.SDK_INT < 34 || !request.current() ||
            !frame.approved(request,SystemClock.uptimeMillis()))
            return done(null)
        val attempt = OcrAttempt105(SystemClock.elapsedRealtime(), Identity90.lease(), done)
        val job = Read(request.grant, null, Move60("read_local", value=request.word), current, attempt, frame, request)
        active = job
        job.start()
    }

    fun cancel() {
        check(Looper.myLooper() == Looper.getMainLooper())
        val job = active ?: return
        active = null
        job.release(cancelled=true)
    }

    @TargetApi(34)
    private inner class Read(
        val grant: Grant61, val photo: Photo60?, val move: Move60,
        val current: () -> Boolean, val attempt: OcrAttempt105, val local: LocalFrame106? = null,
        val request: LocalVision104? = null
    ) : ServiceConnection {
        private val timeout = Runnable { complete(null) }
        private var connected = false
        private var binding = false
        private fun live() = attempt.current(SystemClock.elapsedRealtime()) && !Handoff91.blocked
        private fun scoped() = if (request != null) {
            local != null && photo == null && Access96.current(app) == request.access && request.current()
        } else local == null && photo != null && Access96.current(app) == Access96.DEV

        private fun allowed() = runCatching {
            live() && app.dailyUnlocked() && scoped() && Apps60.consented(app) &&
                Registry61.current(app,grant) && current()
        }.getOrDefault(false)

        fun start() {
            if (!allowed()) return complete(null)
            main.postDelayed(timeout,Ocr105.TIMEOUT)
            val intent = Intent(app,ScreenOcrService105::class.java).putExtra(PORT,Process.myUid())
            binding = true
            val bound = runCatching {
                app.bindIsolatedService(intent,Context.BIND_AUTO_CREATE,"ocr${serial.incrementAndGet()}",
                    app.mainExecutor,this)
            }.getOrDefault(false)
            if (!bound) complete(null)
        }

        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            if (active !== this) return
            if (connected || !allowed() || !busy.compareAndSet(false,true)) return complete(null)
            connected = true
            thread(name="Mila-local-line",isDaemon=true) {
                val answer = try {
                    if (live()) recognize(service) else null
                } catch (_: Exception) { null } finally { busy.set(false) }
                main.post { complete(answer) }
            }
        }

        override fun onServiceDisconnected(name: ComponentName) = complete(null)
        override fun onBindingDied(name: ComponentName) = complete(null)
        override fun onNullBinding(name: ComponentName) = complete(null)

        private fun complete(caption: String?) {
            if (active !== this) return
            val result = when {
                caption == null || !allowed() -> null
                local != null && request != null && local.approved(request,SystemClock.uptimeMillis()) ->
                    Ocr105.localLine104(request.word,caption)
                photo != null && Ocr105.eligible(Access96.DEV,grant,photo,move,SystemClock.uptimeMillis()) ->
                    Ocr105.spoken(move.value,caption)
                else -> null
            }
            if (active !== this) return
            active = null
            release(cancelled=false)
            attempt.finish(SystemClock.elapsedRealtime(),result)
        }

        fun release(cancelled: Boolean) {
            if (cancelled) attempt.cancel()
            local?.erase()
            main.removeCallbacks(timeout)
            if (binding) runCatching { app.unbindService(this) }
        }

        // The input is Vision60's own sealed, redacted JPEG. Decode only the
        // interior of the authorised box and send neither JPEG nor coordinates.
        private fun recognize(service: IBinder): String? {
            if (local != null) return send(service)
            val photo = this.photo ?: return null
            val box = move.box ?: return null
            val decoder = BitmapRegionDecoder.newInstance(photo.jpeg,0,photo.jpeg.size) ?: return null
            val region: Box60
            val bitmap = try {
                region = Ocr105.region(photo.view,box,decoder.width,decoder.height) ?: return null
                if (!live()) return null
                decoder.decodeRegion(Rect(region.left,region.top,region.right,region.bottom),null)
                    ?: return null
            } finally { decoder.recycle() }
            val w = region.right - region.left
            val h = region.bottom - region.top
            val row = IntArray(w)
            val pixels = ByteArray(w*h)
            try {
                try {
                    if (bitmap.width != w || bitmap.height != h) return null
                    for (y in 0 until h) {
                        if (!live()) return null
                        bitmap.getPixels(row,0,w,0,y,w,1)
                        for (x in row.indices) {
                            val rgb = row[x]
                            pixels[y*w+x] = ((77*(rgb ushr 16 and 255) + 150*(rgb ushr 8 and 255) +
                                29*(rgb and 255)) ushr 8).toByte()
                        }
                    }
                } finally {
                    row.fill(0)
                    bitmap.recycle()
                }
                if (!live() || !Ocr105.contrast(pixels,w,h)) return null
                return send(service,w,h,pixels)
            } finally { pixels.fill(0) }
        }

        private fun send(service: IBinder, w: Int = 0, h: Int = 0, pixels: ByteArray? = null): String? {
            val data = Parcel.obtain(service)
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(PORT)
                val code = if (local != null) {
                    if (request == null || !local.approved(request,SystemClock.uptimeMillis()) || !live())
                        return null
                    data.writeString(request.word)
                    if (!local.writeOnce(data)) return null
                    LOCAL_LINE106
                } else {
                    if (pixels == null) return null
                    data.writeInt(w)
                    data.writeInt(h)
                    data.writeByteArray(pixels)
                    pixels.fill(0)
                    IBinder.FIRST_CALL_TRANSACTION
                }
                if (!live() || !app.dailyUnlocked() || !Registry61.current(app,grant) ||
                    Access96.current(app) != (request?.access ?: Access96.DEV) || !live() ||
                    !service.transact(code,data,reply,0)) return null
                if (!live() || reply.hasFileDescriptors() || reply.dataSize() !in 1..512) return null
                val text = reply.readString() ?: return null
                reply.enforceNoDataAvail()
                return Ocr105.caption(text)
            } finally {
                data.recycle()
                reply.recycle()
            }
        }
    }

    private companion object {
        val serial = AtomicLong()
        val busy = AtomicBoolean()
    }
}

/** Non-exported, one isolated process per approved line. No file descriptors,
 * packages, external service calls or persisted OCR data in this process. */
class ScreenOcrService105 : Service() {
    override fun onBind(intent: Intent?): IBinder? {
        if (Build.VERSION.SDK_INT < 34 || !Process.isIsolated()) return null
        val uid = intent?.getIntExtra(PORT,-1) ?: return null
        if (uid < 0) return null
        val permit = OcrPort105(uid)
        Handler(Looper.getMainLooper()).postDelayed({ terminate() },Ocr105.TIMEOUT)
        return object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if ((code != FIRST_CALL_TRANSACTION && code != LOCAL_LINE106) || reply == null ||
                    !permit.take(Binder.getCallingUid(),flags,data.dataSize(),data.hasFileDescriptors())) return false
                return try {
                    data.enforceInterface(PORT)
                    val anchor = if (code == LOCAL_LINE106)
                        data.readString()?.takeIf { it.isEmpty() || Ocr105.localWord106(it) } ?: return false else null
                    val w = data.readInt()
                    val h = data.readInt()
                    if (!Ocr105.size(w,h)) return false
                    val pixels = ByteArray(w*h)
                    try {
                        data.readByteArray(pixels)
                        data.enforceNoDataAvail()
                        val safe = if (anchor == null) PolishOcr101.recognizeScreen105(assets,pixels,w,h)
                            else Ocr105.recognizeLocal(anchor,pixels,w,h) { line,width,height ->
                                PolishOcr101.recognizeScreen105(assets,line,width,height)
                            }
                        if (safe == null) return false
                        reply.writeString(safe)
                        true
                    } finally { pixels.fill(0) }
                } catch (_: Exception) { false }
            }
        }
    }

    private fun terminate() {
        if (Process.isIsolated()) Process.killProcess(Process.myPid())
    }

    override fun onUnbind(intent: Intent?): Boolean {
        terminate()
        return false
    }
}
