package pl.accessos

import android.os.IBinder
import java.text.Normalizer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

internal class OcrPort105(private val owner:Int) {
    private val used = AtomicBoolean()
    fun take(caller:Int,flags:Int,size:Int,files:Boolean) =
        owner >= 0 && caller == owner && flags and IBinder.FLAG_ONEWAY == 0 && !files && size in 1..Ocr105.MAX_BYTES+256 &&
            used.compareAndSet(false,true)
}

// Main-thread completion, worker-readable cancellation. The controller checks
// the actual grant, active window and fresh pixels again before local speech.
internal class OcrAttempt105(private val started:Long, private val lease:Epoch90.Lease, done:(String?)->Unit) {
    @Volatile private var reply: ((String?) -> Unit)? = done
    fun cancel() { reply = null }
    fun current(now:Long) = reply != null && lease.current && now-started in 0L until Ocr105.TIMEOUT
    fun finish(now:Long, result:String?) {
        val callback = reply ?: return
        val live = current(now)
        cancel()
        if (lease.current) callback(if (live) result else null)
    }
}

/** A local, unverified reading of one caption. This is never an action,
 * a model input, evidence for a plan or a replacement for a native node. */
internal object Ocr105 {
    const val TIMEOUT = 4_000L
    const val MAX_BYTES = 160_000
    private val spaces = Regex("""\p{Zs}+""")
    private val word106 = Regex("[A-Za-zĄĆĘŁŃÓŚŹŻąćęłńóśźż][a-ząćęłńóśźż]{3,30}")
    private val unsafe106 = Regex(
        "zer(?:[aoeuy]|$)|jed[eyn]|dw[aio]|trz|troj|czter|czwor|piec|piat|szesc|szost|siedem|siod|osiem|ose?m|" +
        "dziew|dzies|nasc|sto|tysi|milion|pierwsz|drug|czwart|" +
        "one|two|three|four|five|six|seven|eight|nine|ten|teen|hundred|thousand|" +
        "kod|hasl|klucz|dostep|tajn|sekret|odzysk|zabezp|kontrol|ratunk|awaryjn|potwier|logow|autoryz|uwierzyt|" +
        "weryf|blokad|fraz|slowo|szyfr|token|konto|tozsam|zapasow|pin|otp|mfa|pass|key|auth|secret|sign|login|" +
        "code|verif|access|recovery|backup|seed|phrase|account|unlock|credential|" +
        "pytani|odpowiedz|tymczasow|pomocnicz|challenge|question|answer|reset|bezpiecz|security")

    fun localWord106(word: String): Boolean {
        if (!word106.matches(word) || caption(word) != word || !LocalFrame106.publicText(word)) return false
        val flat = Normalizer.normalize(word.lowercase().replace('ł','l'), Normalizer.Form.NFD)
            .replace(Regex("""\p{M}+"""), "")
        return !unsafe106.containsMatchIn(flat)
    }

    // Both the isolated recognizer and its caller apply this policy. Keep
    // numbers out of anchors. A measurement needs a label, a physical unit
    // and at most three ASCII digits in total, including the fraction.
    private val measure = Regex("""([−-]?(?:0|[1-9][0-9]{0,2})(?:[,.][0-9]{1,2})?) ?(mm|cm|m|km|g|kg|ml|l|°C|%|m/s|km/h|W|kW)""")

    fun localCaption106(anchor: String, raw: String): String? {
        if (!localWord106(anchor)) return null
        return localLine104(anchor,raw)
    }

    fun localLine104(anchor: String, raw: String): String? {
        if (anchor.isNotEmpty() && !localWord106(anchor)) return null
        val text = caption(raw) ?: return null
        val first = text.substringBefore(' ')
        val rest = text.substringAfter(' ', "")
        if (!localWord106(first) || anchor.isNotEmpty() && !first.equals(anchor,true) ||
            !LocalFrame106.publicText(text)) return null
        if (localWord106(rest) && rest.first().isLowerCase() && !rest.equals(first,true)) return text
        return text.takeIf { measure.matches(rest) && rest.count(Char::isDigit) <= 3 }
    }

    fun localSpoken104(anchor: String, raw: String) = localLine104(anchor,raw)?.let { line ->
        val value = measure.matchEntire(line.substringAfter(' '))
        uncertain(if (value == null) line else LabelSpeech105.render(
            line.substringBefore(' ') + "\n" + value.groupValues[1] + " " + value.groupValues[2]).replace('\n',' '))
    }
    private fun uncertain(line: String) = "Z obrazu odczytuję „$line”. Mogę się mylić."

    fun eligible(access:Access96,grant:Grant61,photo:Photo60,move:Move60,now:Long):Boolean {
        val view = photo.view
        val box = move.box ?: return false
        if (access != Access96.DEV || grant.mode != Access61.VISUAL || !grant.allows("vision") ||
            grant.network || grant.assisted95 || grant.signer.isBlank() || grant.version < 0 ||
            grant.pkg != view.pkg || move != Move60("read_image",value=move.value,box=box) ||
            !photo.intact() || now-photo.capturedAt !in 0L..(60_000L-TIMEOUT) ||
            photo.blocked63.isNotEmpty() || !Pixel63.clear(photo,box) ||
            Disclosure62.restricted(view).isNotEmpty() || !Ground60.unmapped(view,box) ||
            caption(move.value) == null || Visual61.read(view,move)?.second != false) return false
        val width = box.right - box.left
        val height = box.bottom - box.top
        return width >= 2*height && height >= 10 && width.toLong()*height*4 <= view.width.toLong()*view.height &&
            view.items.none { it.role.endsWith("WebView") || it.editorText != null || it.editorHint != null ||
                it.role == "ocr" || it.text.isNotBlank() && !HandsPolicy60.clear(it.box,it.box,listOf(box)) }
    }

    fun size(width:Int,height:Int) = width in 24..1536 && height in 10..192 &&
        width >= 2*height && width*height <= MAX_BYTES

    // Unlike pixel comparison, recognition rounds inwards at the source boundaries.
    fun region(view:View60,box:Box60,width:Int,height:Int):Box60? {
        val crop = Ground60.crop(view,box,width,height) ?: return null
        fun partial(n:Int,pixels:Int,total:Int) = if (n.toLong()*pixels % total == 0L) 0 else 1
        val inner = Box60(crop.left + partial(box.left,width,view.width),
            crop.top + partial(box.top,height,view.height),crop.right - partial(box.right,width,view.width),
            crop.bottom - partial(box.bottom,height,view.height))
        return inner.takeIf { size(it.right-it.left,it.bottom-it.top) }
    }

    fun caption(raw:String):String? {
        if (raw.length !in 1..182) return null
        val line = Normalizer.normalize(raw.trimEnd('\n','\r'),Normalizer.Form.NFC)
        if (!Ground60.safeLabel(line) || line.length > 180 || !Guard71.safe(line,answer=true) ||
            Visual61.restrictedCaption(line) || Explore83.riskyTitle(line)) return null
        return line.trim().replace(spaces," ")
    }

    // Keep caption() strict for ordinary OCR, DEV and the older image contract.
    fun hybridCaption158(view:View60,raw:String):String? {
        if (raw.length !in 1..180) return null
        if (PublicNumbers149.qualifiedMeasure157(raw))
            return raw.takeIf { PublicNumbers149.hybridValue158(view,it) }
        return if (Ground60.safeLabel(raw)) caption(raw) else null
    }

    fun spoken(expected:String,observed:String):String? {
        val anchor = caption(expected) ?: return null
        val local = caption(observed) ?: return null
        // A description of a picture need not be its caption. Never guess a
        // correspondence from a substring of a word or a similar-looking number.
        if (!local.equals(anchor,true) && (anchor.count { it.isLetter() } < 3 ||
            !(" $local ").contains(" $anchor ",ignoreCase=true))) return null
        return uncertain(local)
    }

    // A compact caption on a uniform border. Only local OCR can split rows.
    // Convert either polarity to dark text on white without saving a bitmap.
    fun contrast(pixels:ByteArray,width:Int,height:Int,wrapped:Boolean=false):Boolean {
        if (!size(width,height) || pixels.size != width*height) return false
        fun value(index:Int) = pixels[index].toInt() and 255
        val background = (value(0)+value(width-1)+value(pixels.size-width)+value(pixels.lastIndex))/4
        for (x in 0 until width) if (abs(value(x)-background) > 48 ||
            abs(value(pixels.size-width+x)-background) > 48) return false
        for (y in 0 until height) if (abs(value(y*width)-background) > 48 ||
            abs(value(y*width+width-1)-background) > 48) return false
        fun ink(index:Int) = if (background >= 128) background-value(index) else value(index)-background
        val range = pixels.indices.maxOf(::ink)
        if (range < 64) return false
        var first = -1
        var last = -1
        var count = 0
        for (i in pixels.indices) {
            val depth = ink(i).coerceAtLeast(0)
            if (depth*2 >= range) {
                val y = i/width
                if (first < 0) first = y
                if (!wrapped && last >= 0 && y-last > maxOf(2,height/5)) return false
                last = y
                count++
            }
            pixels[i] = (255-depth*255/range).toByte()
        }
        return last-first >= 5 && count in pixels.size/100..pixels.size/2
    }

    // Only the local, non-exportable frame may contain one wrapped caption.
    // Split on white space before single-line OCR. Never retry as one line
    // after either half fails, or let a partial transcript leave the service.
    fun recognizeLocal(anchor:String, pixels:ByteArray, w:Int, h:Int,
                       recognize:(ByteArray,Int,Int)->String?):String? {
        if (!size(w,h) || pixels.size != w*h) return null
        // Include faint strokes when deciding how many rows are present.
        // Each candidate still has to meet the per-row contrast threshold.
        fun ink(i:Int) = (pixels[i].toInt() and 255) < 207
        var top = -1
        var last = -1
        var split = -1
        for (y in 0 until h) {
            if ((y*w until (y+1)*w).none(::ink)) continue
            if (top < 0) top = y
            val gap = y - last - 1
            if (last >= 0 && gap >= 3) {
                if (split >= 0 || last-top < 5 || gap > last-top+1) return null
                split = (last+1+y)/2
            }
            last = y
        }
        if (last-top < 5) return null
        // Do not join text from different columns, or feed a second
        // disconnected horizontal run to Tesseract as part of this label.
        fun span(start:Int,end:Int):IntRange? {
            var left = -1
            var right = -1
            for (x in 0 until w) {
                if ((start until end).none { y -> ink(y*w+x) }) continue
                if (left < 0) left = x
                if (right >= 0 && x-right > end-start) return null
                right = x
            }
            return (left..right).takeIf { left >= 0 }
        }
        if (split < 0) {
            span(0,h) ?: return null
            return localLine104(anchor,recognize(pixels,w,h) ?: return null)
        }
        val a = span(0,split) ?: return null
        val b = span(split,h) ?: return null
        val overlap = minOf(a.last,b.last) - maxOf(a.first,b.first) + 1
        if (2*overlap < minOf(a.count(),b.count())) return null
        fun part(start:Int,end:Int):String? {
            if (!size(w,end-start)) return null
            val line = pixels.copyOfRange(start*w,end*w)
            return try {
                if (!contrast(line,w,end-start)) return null
                recognize(line,w,end-start)?.let(::caption)
            } finally { line.fill(0) }
        }
        val first = part(0,split) ?: return null
        if (!localWord106(first) || anchor.isNotEmpty() && !first.equals(anchor,true)) return null
        val second = part(split,h) ?: return null
        return localLine104(anchor,"$first $second")
    }
}
