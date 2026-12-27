package pl.accessos

import android.annotation.TargetApi
import android.app.Instrumentation
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.ConnectivityManager
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Offline instrumentation on the empty QA emulator. run() uses only synthetic
 * pixels. The Atlas and shifted-window probes share its isolated, single-use OCR transport. */
internal object ScreenOcr105DeviceChecks {
    private const val PORT = "pl.accessos.ScreenOcrService105"
    private const val WIDTH = 512
    private const val HEIGHT = 100
    private const val LABEL = "Zielona Góra"

    @TargetApi(34)
    fun run(host: Instrumentation, report: Bundle) {
        val app = host.targetContext.applicationContext
        check(Build.VERSION.SDK_INT >= 34 && BuildConfig.BUILD_TYPE == "mobileQa" &&
            app.packageName == "pl.accessos.qa" && Build.HARDWARE in setOf("ranchu","goldfish"))
        check(Settings.Global.getInt(app.contentResolver,Settings.Global.AIRPLANE_MODE_ON,0) == 1 &&
            app.getSystemService(ConnectivityManager::class.java).activeNetwork == null)
        val pixels = ByteArray(WIDTH*HEIGHT)
        try {
            draw(pixels)
            check(Ocr105.contrast(pixels,WIDTH,HEIGHT)) { "Synthetic contrast rejected" }
            val started = SystemClock.elapsedRealtime()
            val epoch = Epoch90()
            val calls = mutableListOf<String?>()
            var lateCalls = 0
            val onTime = OcrAttempt105(started,epoch.now()) { calls.add(it) }
            val cancelled = OcrAttempt105(started,epoch.now()) { lateCalls++ }
            try {
                isolated(app) { service ->
                    val line = checkNotNull(recognize(service,pixels)) { "No OCR result" }
                    check(line == LABEL) { "Incorrect Polish label" }
                    val spoken = checkNotNull(Ocr105.spoken("Zielona",line))
                    // Exercise the race when the native reply is ready but the
                    // controller cancels before the main thread delivers it.
                    host.runOnMainSync {
                        val now = SystemClock.elapsedRealtime()
                        cancelled.cancel()
                        cancelled.finish(now,spoken)
                        onTime.finish(now,spoken)
                        onTime.finish(now,spoken)
                    }
                    check(lateCalls == 0) { "Late OCR result delivered" }
                    check(calls.single() == spoken && spoken.contains(LABEL) && spoken.contains("Mogę się mylić"))
                    report.putLong("ocr105Ms",SystemClock.elapsedRealtime()-started)
                    check(recognize(service,pixels) == null) { "Isolated OCR accepted a second transaction" }
                }
            } finally {
                cancelled.cancel()
                onTime.cancel()
            }
            report.putString("screenOcr105","PASS isolated Polish OCR, cancelled delivery, single use, unbind")
        } finally { pixels.fill(0) }
    }

    @TargetApi(34)
    private fun <T> isolated(app: Context, use: (IBinder) -> T): T {
        val connected = CountDownLatch(1)
        val remote = AtomicReference<IBinder>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                if (name == ComponentName(app,ScreenOcrService105::class.java)) remote.set(service)
                connected.countDown()
            }
            override fun onServiceDisconnected(name: ComponentName) = connected.countDown()
            override fun onNullBinding(name: ComponentName) = connected.countDown()
            override fun onBindingDied(name: ComponentName) = connected.countDown()
        }
        val died = CountDownLatch(1)
        val intent = Intent(app,ScreenOcrService105::class.java).putExtra(PORT,Process.myUid())
        val name = "probe" + SystemClock.elapsedRealtime()
        check(app.bindIsolatedService(intent,Context.BIND_AUTO_CREATE,name,app.mainExecutor,connection))
        val result = try {
            check(connected.await(Ocr105.TIMEOUT,TimeUnit.MILLISECONDS)) { "OCR service did not bind" }
            val service = checkNotNull(remote.get())
            check(service !is Binder && service.isBinderAlive)
            service.linkToDeath({ died.countDown() },0)
            use(service)
        } finally { app.unbindService(connection) }
        check(died.await(Ocr105.TIMEOUT+500,TimeUnit.MILLISECONDS) && !remote.get().isBinderAlive) {
            "OCR process survived unbind"
        }
        return result
    }

    @TargetApi(34)
    fun atlas(app: Context, frame: LocalFrame106, checkCurrent: () -> Unit): String {
        val started = SystemClock.elapsedRealtime()
        checkCurrent()
        return isolated(app) { service ->
            val line = transact(service,IBinder.FIRST_CALL_TRANSACTION+1) { data ->
                data.writeString("") // no hint or expected word
                check(frame.writeOnce(data))
                checkCurrent()
                check(SystemClock.elapsedRealtime()-started in 0L until Ocr105.TIMEOUT)
            }
            checkCurrent()
            check(SystemClock.elapsedRealtime()-started in 0L until Ocr105.TIMEOUT)
            checkNotNull(Ocr105.localLine104("",checkNotNull(line)))
        }
    }

    /** Only the luminance of the approved window-local rectangle crosses the IPC boundary.
     * Neither a text hint nor the expected result is sent to the recognizer. */
    @TargetApi(34)
    fun window173(app:Context, image:Bitmap, area:Box60, checkCurrent:()->Unit):String {
        val w=area.right-area.left
        val h=area.bottom-area.top
        check(Ocr105.size(w,h))
        val row=IntArray(w)
        val pixels=ByteArray(w*h)
        try {
            checkCurrent()
            for(y in 0 until h) {
                image.getPixels(row,0,w,area.left,area.top+y,w,1)
                for(x in row.indices) {
                    val c=row[x]
                    pixels[y*w+x]=((77*Color.red(c)+150*Color.green(c)+29*Color.blue(c)) ushr 8).toByte()
                }
            }
            check(Ocr105.contrast(pixels,w,h))
            val start=SystemClock.elapsedRealtime()
            return isolated(app) { service ->
                val line=transact(service,IBinder.FIRST_CALL_TRANSACTION) { data ->
                    data.writeInt(w)
                    data.writeInt(h)
                    data.writeByteArray(pixels)
                    pixels.fill(0)
                    checkCurrent()
                    check(SystemClock.elapsedRealtime()-start in 0L until Ocr105.TIMEOUT)
                }
                checkCurrent()
                check(SystemClock.elapsedRealtime()-start in 0L until Ocr105.TIMEOUT)
                checkNotNull(Ocr105.caption(checkNotNull(line)))
            }
        } finally { row.fill(0); pixels.fill(0) }
    }

    private fun draw(pixels: ByteArray) {
        val bitmap = Bitmap.createBitmap(WIDTH,HEIGHT,Bitmap.Config.ARGB_8888)
        val row = IntArray(WIDTH)
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 58f
                textAlign = Paint.Align.CENTER
            }
            check(paint.measureText(LABEL) < WIDTH-24)
            bitmap.eraseColor(Color.WHITE)
            Canvas(bitmap).drawText(LABEL,WIDTH/2f,(HEIGHT-paint.ascent()-paint.descent())/2f,paint)
            for (y in 0 until HEIGHT) {
                bitmap.getPixels(row,0,WIDTH,0,y,WIDTH,1)
                for (x in row.indices) pixels[y*WIDTH+x] = Color.red(row[x]).toByte()
            }
        } finally {
            row.fill(0)
            bitmap.recycle()
        }
    }

    @TargetApi(34)
    private fun recognize(service: IBinder,pixels: ByteArray) =
        transact(service,IBinder.FIRST_CALL_TRANSACTION) { data ->
            data.writeInt(WIDTH)
            data.writeInt(HEIGHT)
            data.writeByteArray(pixels)
        }

    @TargetApi(34)
    private fun transact(service: IBinder, code: Int, write: (Parcel) -> Unit): String? {
        val data = Parcel.obtain(service)
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(PORT)
            write(data)
            if (!service.transact(code,data,reply,0)) return null
            check(!reply.hasFileDescriptors() && reply.dataSize() in 1..512)
            val line = checkNotNull(reply.readString())
            reply.enforceNoDataAvail()
            return line
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}
