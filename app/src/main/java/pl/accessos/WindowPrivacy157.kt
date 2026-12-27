package pl.accessos

import android.annotation.TargetApi
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.BitmapFactory
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.Process
import android.os.SystemClock
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

private const val PORT157 = "pl.accessos.WindowPrivacyService157"
private const val MAX_JPEG157 = 240_000
private val serial157 = AtomicLong()

/** Missing accessibility information requires independent legible evidence
 * in that exact region. Only the original full JPEG may be exported. */
internal class Gap173(private val width:Int,private val height:Int,private val box:Box60) {
    fun scaled(w:Int,h:Int):Box60? {
        if(w !in 1..1536 || h !in 1..1536 || width !in 1..16384 || height !in 1..16384 ||
            !HandsPolicy60.clear(box,Box60(0,0,width,height),emptyList()))return null
        return Box60(box.left*w/width,box.top*h/height,(box.right*w+width-1)/width,
            (box.bottom*h+height-1)/height)
    }
}

/** One local veto on Vision60's masked first sample. Vision60 retains the
 * buffer and must still match a second independent sample before export. */
internal class WindowPrivacy157(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var active: Scan? = null

    fun inspect(photo: Photo60, current: () -> Boolean, done: (Boolean) -> Unit) {
        cancel()
        if (Build.VERSION.SDK_INT < 34) return done(false)
        val scan = Scan(photo,current,done)
        active = scan
        scan.start()
    }

    fun cancel() {
        check(Looper.myLooper() == Looper.getMainLooper())
        val scan = active ?: return
        active = null
        scan.release()
    }

    @TargetApi(34)
    private inner class Scan(val photo: Photo60, val current: () -> Boolean, val done: (Boolean) -> Unit) :
        ServiceConnection {
        private val lease = Identity90.lease()
        private val started = SystemClock.elapsedRealtime()
        private val timeout = Runnable { complete(false) }
        private var binding = false
        private var connected = false

        private fun valid() = lease.current && !Handoff91.blocked &&
            SystemClock.elapsedRealtime() - started in 0L until Ocr105.TIMEOUT
        private fun live() = active === this && valid()

        // The controller's grant, window and STOP checks run only on main.
        private fun allowed() = runCatching {
            live() && current() && photo.intact() && Pixel63.valid(photo) && live()
        }.getOrDefault(false)

        fun start() {
            if (!allowed() || !main.postDelayed(timeout,Ocr105.TIMEOUT)) return complete(false)
            val intent = Intent(app,WindowPrivacyService157::class.java).putExtra(PORT157,Process.myUid())
            binding = true
            val bound = runCatching {
                app.bindIsolatedService(intent,Context.BIND_AUTO_CREATE,"window"+serial157.incrementAndGet(),
                    app.mainExecutor,this)
            }.getOrDefault(false)
            if (!bound) complete(false)
        }

        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            if (active !== this) return
            if (connected || !allowed()) return complete(false)
            connected = true
            runCatching {
                thread(name="Mila-window-privacy",isDaemon=true) {
                    val safe = runCatching { live() && inspect(service) }.getOrDefault(false)
                    main.post { complete(safe) }
                }
            }.onFailure { complete(false) }
        }

        override fun onServiceDisconnected(name: ComponentName) = complete(false)
        override fun onBindingDied(name: ComponentName) = complete(false)
        override fun onNullBinding(name: ComponentName) = complete(false)

        private fun complete(safe: Boolean) {
            if (active !== this) return
            val ok = safe && allowed()
            if (active !== this) return
            active = null
            val released = release()
            done(ok && released && valid())
        }

        fun release(): Boolean {
            main.removeCallbacks(timeout)
            return binding && runCatching { app.unbindService(this) }.isSuccess
        }

        private fun inspect(service: IBinder): Boolean {
            val data = Parcel.obtain(service)
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(PORT157)
                val view=photo.view
                if(view.omitted161.isEmpty()) data.writeInt(0) else {
                    if(!Partial161.verified173(view) || photo.blocked63!=view.omitted161)return false
                    val gap=view.omitted161.singleOrNull() ?: return false
                    data.writeInt(1)
                    data.writeInt(view.width)
                    data.writeInt(view.height)
                    data.writeInt(gap.left)
                    data.writeInt(gap.top)
                    data.writeInt(gap.right)
                    data.writeInt(gap.bottom)
                }
                data.writeInt(photo.jpeg.size)
                data.writeByteArray(photo.jpeg)
                return live() && service.transact(IBinder.FIRST_CALL_TRANSACTION,data,reply,0) &&
                    live() && !reply.hasFileDescriptors() && reply.dataSize() == 4 && reply.readInt() == 1
            } finally {
                data.recycle()
                reply.recycle()
            }
        }
    }
}

/** A different isolated process for every frame. Only a single bit of
 * information can be returned. No OCR string, confidence, paths or descriptors. */
class WindowPrivacyService157 : Service() {
    override fun onBind(intent: Intent?): IBinder? {
        if (Build.VERSION.SDK_INT < 34 || !Process.isIsolated()) return null
        val owner = intent?.getIntExtra(PORT157,-1) ?: return null
        if (owner < 0) return null
        val used = AtomicBoolean()
        Handler(Looper.getMainLooper()).postDelayed({ terminate() },Ocr105.TIMEOUT)
        return object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code != FIRST_CALL_TRANSACTION || reply == null || flags and IBinder.FLAG_ONEWAY != 0 ||
                    Binder.getCallingUid() != owner || data.hasFileDescriptors() ||
                    data.dataSize() !in 1..MAX_JPEG157+256 || !used.compareAndSet(false,true)) return false
                return runCatching {
                    data.enforceInterface(PORT157)
                    val gap=when(data.readInt()) {
                        0 -> null
                        1 -> Gap173(data.readInt(),data.readInt(),
                            Box60(data.readInt(),data.readInt(),data.readInt(),data.readInt()))
                        else -> return false
                    }
                    val size = data.readInt()
                    if (size !in 4..MAX_JPEG157) return false
                    val jpeg = ByteArray(size)
                    try {
                        data.readByteArray(jpeg)
                        data.enforceNoDataAvail()
                        reply.writeInt(if (safe(jpeg,gap)) 1 else 0)
                        true
                    } finally { jpeg.fill(0) }
                }.getOrDefault(false)
            }
        }
    }

    private fun safe(jpeg: ByteArray,gap:Gap173?): Boolean {
        if (jpeg[0] != 0xff.toByte() || jpeg[1] != 0xd8.toByte() ||
            jpeg[jpeg.lastIndex-1] != 0xff.toByte() || jpeg.last() != 0xd9.toByte()) return false
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg,0,jpeg.size,bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (bounds.outMimeType != "image/jpeg" || w !in 1..1536 || h !in 1..1536) return false
        val pixels = ByteArray(w*h)
        try {
            val bitmap = BitmapFactory.decodeByteArray(jpeg,0,jpeg.size) ?: return false
            val row = IntArray(w)
            var dark = 0
            try {
                if (bitmap.width != w || bitmap.height != h) return false
                for (y in 0 until h) {
                    bitmap.getPixels(row,0,w,0,y,w,1)
                    for (x in row.indices) {
                        val rgb = row[x]
                        val light = (77*(rgb ushr 16 and 255) + 150*(rgb ushr 8 and 255) +
                            29*(rgb and 255)) ushr 8
                        if (light < 128) dark++
                        pixels[y*w+x] = light.toByte()
                    }
                }
            } finally {
                row.fill(0)
                bitmap.recycle()
            }
            // Present a predominantly dark window as dark text on light.
            if (dark > pixels.size/2) for (i in pixels.indices) pixels[i] = pixels[i].toInt().inv().toByte()
            if(!PolishOcr101.safeWindow157(assets,pixels,w,h))return false
            if(gap==null)return true
            val b=gap.scaled(w,h)?:return false
            val width=b.right-b.left
            val height=b.bottom-b.top
            val local=ByteArray(width*height)
            try {
                for(y in 0 until height) {
                    val start=(y+b.top)*w+b.left
                    pixels.copyInto(local,y*width,start,start+width)
                }
                return PolishOcr101.safeWindow157(assets,local,width,height,requireLegible173=true)
            } finally { local.fill(0) }
        } finally { pixels.fill(0) }
    }

    private fun terminate() {
        if (Process.isIsolated()) Process.killProcess(Process.myPid())
    }

    override fun onUnbind(intent: Intent?): Boolean {
        terminate()
        return false
    }
}

/** Applied to all recognized text inside the disposable process, before any
 * confidence or caption filter could discard a sensitive word. */
internal object PrivacyText157 {
    private val marks = Regex("""[\p{M}\p{Cf}]""")
    private val spaces = Regex("""[\p{Zs}\t]+""")
    private val privateLabel = Regex(
        """(?<!\p{L})(?:k[\s.-]*[o0][\s.-]*d(?:u|y|em|ow)?|code|p[\s.-]*[i1][\s.-]*n|""" +
            """t?[o0][\s.-]*t[\s.-]*p|sms|blik|pesel|nip|iban|cv[cv]|""" +
            """bank|saldo|balance|recovery|verification|passphrase|captcha|tel|e[\s.-]*mail|""" +
            """has[l1]o|passw[o0]rd|l[o0]g[\s.-]*in|sign[\s.-]*in)(?!\p{L})""")
    private val digits = Regex("""\p{Nd}(?:[\s\p{Zs}\p{Pd}.,/()·•]*\p{Nd}){5}""")
    // OCR often separates characters or puts each group on its own line.
    private val shortCode = Regex("""(?m)^[\p{Zs}\t]*\p{Nd}(?:[\s\p{Zs}\p{Pd}·•]*\p{Nd}){3,4}[\p{Zs}\t]*$""")
    private val hidden = Regex("""(?:[•●*]\s*){4}""")
    private val yearDigits = Regex("[0-9]{4}")
    private val digitPrefix = Regex("""^[\s\p{Zs}\p{Pd}.,/()·•]*\p{Nd}""")
    private val fourDigits = Regex("""\p{Nd}(?:[\s\p{Zs}\p{Pd}.,/()·•]*\p{Nd}){3}""")
    private val nonLetters = Regex("""[^\p{L}]+""")
    private val credentialContext = Regex(
        """(?<!\p{L})(?:weryfikac\p{L}*|autoryzac\p{L}*|uwierzytel\p{L}*|jednorazow\p{L}*|""" +
            """zabezpieczen\p{L}*|karty|kart[ae]|passcode|secret|authentication|security)(?!\p{L})""")

    // Sparse OCR can split a single label over several lines. Keep outer
    // word boundaries so e.g. "id" inside an ordinary word is not a veto.
    private val splitLabel = Regex(listOf(
        "login","logowanie","haslo","password","passkey","pin","otp","sms","kod","code",
        "weryfikacja","autoryzacja","verification","authentication","passcode","recovery",
        "klucz","kluczapi","kluczdostepu","apikey","privatekey","bearer","token","secret","sekret","otpauth","2fa","mfa",
        "id","identyfikator","userid","username","konto","konta","account","accountid","customerid","rachunku",
        "klienta","uzytkownika","pesel","iban","blik","cvv","cvc","email"
    ).joinToString("|", """(?<!\p{L})(?:""", """)(?!\p{L})""") { word ->
        word.toList().joinToString("""[\s\p{Z}\p{Pd}._]*""") { if (it == 'o') "[o0]" else it.toString() }
    })
    private val keyMaterial = Regex(
        """(?<![a-z0-9])(?:sk-|gh[pousr]_|github_pat_|akia|aiza)\s*[a-z0-9_-]{12,}|""" +
            """eyj[a-z0-9_-]{6,}\.[a-z0-9_-]{6,}\.|-----begin [a-z0-9 ]*private key-----|""" +
            """(?<![a-z0-9_-])(?=[a-z0-9_-]{32,})(?=[a-z_-]*[0-9])[0-9_-]*[a-z]""")
    // Only the complete error label disambiguates "code". Keep its value
    // visible to the same whole-window context checks as any other amount.
    private val errorLabel = Regex(
        """^[ \t]*(?:kod b[łl][eę]du|error code)(?: +|: *)([0-9]{3,8})[ \t]*$""",
        setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE))
    private val namedValue = Regex(
        """(?:kwota|cena|koszt|wartość|wartosc|pomiar|amount|price|cost|value|measurement|błąd|blad|error)(?: |: ?)([0-9].*)""",
        RegexOption.IGNORE_CASE)
    private val amount = Regex(
        """(?:0|[1-9][0-9]{0,7}|[1-9][0-9]? [0-9]{3} [0-9]{3}|[1-9][0-9]{0,2} [0-9]{3})(?:[.,][0-9]{1,2})?""")

    private fun publicValue(line:String):Boolean {
        if (PublicNumbers149.qualifiedMeasure157(line)) return true
        val value = namedValue.matchEntire(line)?.groupValues?.get(1) ?: return false
        return amount.matches(value) || PublicNumbers149.qualifiedMeasure157(value)
    }

    private fun fold(text: String) = Normalizer.normalize(text,Normalizer.Form.NFKD).lowercase(Locale.ROOT)
        .replace('ł','l').replace(marks,"")

    fun safe(text: String): Boolean {
        if (text.length > 16_384 || '\uFFFD' in text) return false
        if (text.isBlank()) return true
        // Inspect the entire window before replacing any public numeric label.
        val normalized = Normalizer.normalize(text,Normalizer.Form.NFKC).replace(errorLabel,"Error $1")
        val whole = fold(normalized)
        if ('@' in whole || privateLabel.containsMatchIn(whole) || hidden.containsMatchIn(whole) ||
            splitLabel.containsMatchIn(whole) || keyMaterial.containsMatchIn(whole)) return false
        var measured = false
        var previous = ""
        var afterYear = false
        val remaining = buildString {
            for ((index,raw) in normalized.lineSequence().withIndex()) {
                val line = raw.trim().replace(spaces," ")
                // Sparse OCR provides no coordinates. Never skip a blank or
                // intervening line, or join pieces of the number itself.
                val year = yearDigits.matches(line) && PublicNumbers149.labelledYear160("$previous $line")
                val qualified = year || publicValue(line)
                if (afterYear && !qualified && digitPrefix.containsMatchIn(line)) return false
                if (line.isNotEmpty()) afterYear = year
                previous = line
                if (qualified) measured = true
                if (index != 0) append('\n')
                append(if (qualified) "|" else line)
            }
        }
        if ((measured || fourDigits.containsMatchIn(whole)) &&
            (PublicNumbers149.identifying157(whole.replace(nonLetters," ")) ||
                credentialContext.containsMatchIn(whole))) return false
        val folded = fold(remaining)
        return !Mask62.forbidden(folded,16_384) && !Mask62.privateContent175(folded) &&
            !digits.containsMatchIn(folded) && !shortCode.containsMatchIn(folded) && !PublicNumbers149.separatedCode157(folded)
    }
}
