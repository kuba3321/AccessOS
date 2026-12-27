package pl.accessos

import android.annotation.TargetApi
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import java.io.FileDescriptor
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

private const val PDF_PORT = "pl.accessos.PdfService100"
private const val DEADLINE = 10_000L
private const val MAX_BYTES = 32L * 1024 * 1024
private const val MAX_PAGES = 500
private const val MAX_TEXT = 12_000
private class Page100(val text: String, val total: Int)

/** Fingerprint of the bytes actually given to the sandbox, local to this one selection. */
internal class PdfRevision101 {
    private var pinned: ByteArray? = null
    fun snapshot(input:InputStream,output:OutputStream,size:Long,current:()->Boolean): ByteArray? {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        if (!PdfPage100.copy(input,java.security.DigestOutputStream(output,digest),size,current)) return null
        return digest.digest()
    }

    @Synchronized fun accept(observed: ByteArray?):Boolean {
        if (observed == null) return false
        val saved = pinned
        if (saved != null) return saved.contentEquals(observed)
        pinned = observed.copyOf()
        return true
    }
}

internal object PdfPage100 {
    private val magic = "%PDF-".toByteArray()
    private val unsafe = Regex("""[\p{Cs}\p{Cf}\p{Cc}&&[^\t\r\n]]""")

    fun index(page: Int, pages: Int): Int? =
        if (pages in 1..MAX_PAGES && page in 1..pages) page - 1 else null

    fun copy(input: InputStream, output: OutputStream, size: Long, current: () -> Boolean): Boolean {
        if (size !in magic.size.toLong()..MAX_BYTES || !current()) return false
        for (byte in magic) if (input.read() != byte.toInt()) return false
        output.write(magic)
        val buffer = ByteArray(32 * 1024)
        var left = size.toInt() - magic.size
        while (left > 0) {
            if (!current()) return false
            val n = input.read(buffer, 0, minOf(left, buffer.size))
            if (n <= 0 || !current()) return false
            output.write(buffer, 0, n)
            left -= n
        }
        return current() && input.read() == -1
    }

    fun text(parts: Sequence<String>): String? {
        val page = StringBuilder()
        for (part in parts) {
            if (part.length > MAX_TEXT - page.length || unsafe.containsMatchIn(part)) return null
            if (page.isNotEmpty()) page.append('\n')
            if (page.length + part.length > MAX_TEXT) return null
            page.append(part)
        }
        return page.toString().takeIf { it.isNotBlank() }
    }
}

/** Main-thread completion, with a read-only cancellation check for the worker. */
internal class PdfAttempt100(
    private val started: Long, private val device: Epoch90.Lease, done: (String?, Int) -> Unit
) {
    @Volatile private var reply: ((String?, Int) -> Unit)? = done
    @Volatile var interrupt: (() -> Unit)? = null
    fun current(now: Long) = reply != null && device.current && now - started in 0L until DEADLINE
    fun cancel() {
        reply = null
        val stop = interrupt
        interrupt = null
        stop?.let { runCatching(it) }
    }
    fun finish(now: Long, text: String?, total: Int) {
        val callback = reply ?: return
        val success = current(now) && text != null
        cancel()
        if (!device.current) return
        if (success) callback(text, total) else callback(null, 0)
    }
}

private fun readOnlySize(fd: FileDescriptor): Long {
    val stat = Os.fstat(fd)
    check(OsConstants.S_ISREG(stat.st_mode) && stat.st_size in 1L..MAX_BYTES)
    val mode = Os.fcntlInt(fd, OsConstants.F_GETFL, 0) and OsConstants.O_ACCMODE
    check(mode == OsConstants.O_RDONLY)
    return stat.st_size
}

/** One explicit user selection. The caller validates the provider and cancels on STOP or pause. */
internal class PdfRead100(context: Context) {
    private val app = context.applicationContext
    private val revision = PdfRevision101()
    private val main = Handler(Looper.getMainLooper())
    private var active: Read? = null

    companion object {
        private val serial = AtomicLong()
        // Never accumulate blocked file-provider calls, even across Activity recreation.
        private val busy = AtomicBoolean()
    }

    fun read(uri: Uri, page: Int, scan: Boolean = false, done: (String?, Int) -> Unit) {
        cancel()
        if (Build.VERSION.SDK_INT < 35 || uri.scheme != "content" || uri.authority.isNullOrBlank() ||
            page !in 1..MAX_PAGES || !app.dailyUnlocked()) return done(null, 0)
        val job = Read(uri, page, scan, PdfAttempt100(SystemClock.elapsedRealtime(), Identity90.lease(), done))
        active = job
        job.start()
    }

    fun cancel() {
        check(Looper.myLooper() == Looper.getMainLooper())
        val old = active ?: return
        active = null
        old.stop()
    }

    private inner class Read(
        val uri: Uri, val page: Int, val scan: Boolean, val attempt: PdfAttempt100
    ) : ServiceConnection {
        private val timeout = Runnable { complete(null) }
        private val signal = CancellationSignal()
        private var connected = false

        @TargetApi(35)
        fun start() {
            main.postDelayed(timeout, DEADLINE)
            val intent = Intent(app, PdfService100::class.java).putExtra(PDF_PORT, Process.myUid())
            val bound = runCatching {
                app.bindIsolatedService(intent, Context.BIND_AUTO_CREATE, "pdf${serial.incrementAndGet()}",
                    app.mainExecutor, this)
            }.getOrDefault(false)
            if (!bound) complete(null)
        }

        private fun current() = attempt.current(SystemClock.elapsedRealtime()) && app.dailyUnlocked()

        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            if (active !== this) return
            if (connected || !current() || !busy.compareAndSet(false, true)) return complete(null)
            connected = true
            thread(isDaemon = true) {
                val answer = try {
                    if (Build.VERSION.SDK_INT >= 35 && current()) extract(service) else null
                } catch (_: Exception) {
                    null
                } finally {
                    busy.set(false)
                }
                main.post { complete(answer) }
            }
        }

        override fun onServiceDisconnected(name: ComponentName) = complete(null)
        override fun onBindingDied(name: ComponentName) = complete(null)
        override fun onNullBinding(name: ComponentName) = complete(null)

        fun stop() {
            attempt.cancel()
            release()
        }

        private fun complete(answer: Page100?) {
            if (active !== this) return
            active = null
            release()
            if (!app.dailyUnlocked()) return attempt.cancel()
            attempt.finish(SystemClock.elapsedRealtime(), answer?.text, answer?.total ?: 0)
        }

        private fun release() {
            main.removeCallbacks(timeout)
            // Android requires unbind even when bindIsolatedService returned false.
            runCatching { app.unbindService(this) }
        }

        // Snapshot in anonymous RAM. Neither the URI nor the provider descriptor enters the parser.
        @TargetApi(35)
        private fun extract(service: IBinder): Page100? {
            val raw = Os.memfd_create("page", OsConstants.MFD_CLOEXEC)
            val memory = try { ParcelFileDescriptor.dup(raw) } finally { Os.close(raw) }
            memory.use {
                attempt.interrupt = { thread(isDaemon = true) { runCatching { signal.cancel() } } }
                val source = try {
                    if (!current()) return null
                    app.contentResolver.openFileDescriptor(uri, "r", signal) ?: return null
                } finally { attempt.interrupt = null }
                source.use {
                    val size = readOnlySize(source.fileDescriptor)
                    ParcelFileDescriptor.AutoCloseInputStream(source).use { input ->
                        attempt.interrupt = { thread(isDaemon = true) { runCatching { input.close() } } }
                        try {
                            ParcelFileDescriptor.AutoCloseOutputStream(memory.dup()).use { output ->
                                val digest = revision.snapshot(input, output, size, ::current)
                                if (!current() || !revision.accept(digest)) return null
                            }
                        } finally { attempt.interrupt = null }
                    }
                }
                if (!current()) return null
                // Hand off a disposable anonymous copy only. Never re-open /proc or
                // read the snapshot back in this process after sandbox dispatch.
                Os.lseek(memory.fileDescriptor, 0L, OsConstants.SEEK_SET)
                return send(service, memory.fileDescriptor)
            }
        }

        @TargetApi(35)
        private fun send(service: IBinder, fd: FileDescriptor): Page100? {
            val data = Parcel.obtain(service)
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(PDF_PORT)
                data.writeInt(page)
                data.writeBoolean(scan)
                data.writeFileDescriptor(fd)
                if (!current() || !service.transact(IBinder.FIRST_CALL_TRANSACTION, data, reply, 0)) return null
                if (!current() || reply.hasFileDescriptors() || reply.dataSize() > MAX_TEXT * 2 + 64) return null
                if (reply.readInt() != page || reply.readBoolean() != scan) return null
                val count = reply.readInt()
                if (PdfPage100.index(page, count) == null) return null
                val value = reply.readString() ?: return null
                val text = if (value.isEmpty()) "" else PdfPage100.text(sequenceOf(value)) ?: return null
                reply.enforceNoDataAvail()
                return Page100(text, count)
            } finally {
                data.recycle()
                reply.recycle()
            }
        }
    }
}

/** android:exported=false, android:isolatedProcess=true. One fresh sandbox per page. */
class PdfService100 : Service() {
    private val consumed = AtomicBoolean()

    override fun onBind(intent: Intent?): IBinder? {
        if (Build.VERSION.SDK_INT < 35 || !Process.isIsolated()) return null
        val owner = intent?.getIntExtra(PDF_PORT, -1) ?: return null
        if (owner < 0) return null
        Handler(Looper.getMainLooper()).postDelayed({ terminate() }, DEADLINE)
        return object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code != FIRST_CALL_TRANSACTION || reply == null || Binder.getCallingUid() != owner ||
                    !consumed.compareAndSet(false, true) || Build.VERSION.SDK_INT < 35) return false
                return try {
                    data.enforceInterface(PDF_PORT)
                    val page = data.readInt()
                    val scan = data.readBoolean()
                    val file = data.readFileDescriptor() ?: return false
                    val result = file.use {
                        data.enforceNoDataAvail()
                        val stat = Os.fstat(file.fileDescriptor)
                        check(OsConstants.S_ISREG(stat.st_mode) && stat.st_size in 1L..MAX_BYTES)
                        decode(file, page, scan)
                    } ?: return false
                    reply.writeInt(page)
                    reply.writeBoolean(scan)
                    reply.writeInt(result.total)
                    reply.writeString(result.text)
                    true
                } catch (_: Exception) { false }
            }
        }
    }

    @TargetApi(35)
    private fun decode(file: ParcelFileDescriptor, requested: Int, scan: Boolean): Page100? = PdfRenderer(file).use { pdf ->
        if (pdf.pdfFormType != PdfRenderer.PDF_FORM_TYPE_NONE) return null
        val total = pdf.pageCount
        val index = PdfPage100.index(requested, total) ?: return null
        pdf.openPage(index).use { page ->
            // A page without safe text may precede a readable one. Keep navigation available.
            val text = if (scan) PolishOcr101.recognize(assets,page).orEmpty()
                else PdfPage100.text(page.textContents.asSequence().map { it.text }).orEmpty()
            Page100(text, total)
        }
    }

    // PdfRenderer has no interrupt for native parsing. Never terminate the host process.
    private fun terminate() {
        if (Process.isIsolated()) Process.killProcess(Process.myPid())
    }

    override fun onUnbind(intent: Intent?): Boolean {
        terminate()
        return false
    }
}
