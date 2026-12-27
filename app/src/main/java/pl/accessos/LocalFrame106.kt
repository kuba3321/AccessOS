package pl.accessos

import android.os.Parcel
import java.text.Normalizer
import kotlin.math.abs

/** Not a Photo60. A single unexportable, single-use grayscale caption for the
 * isolated OCR service plus a private fingerprint for a second observation. */
internal class LocalFrame106 private constructor(
    private val view: View60, private val at: Long, private val stamp: String,
    private val box: Box60, private var line: ByteArray?,
    private val labelId: String? = null
) {
    fun approved(request: LocalVision104, now: Long) =
        labelId == null && current(request, now)

    val labelOnly get() = labelId != null
    fun orientationAllowed(request: LocalVision104, announced: String, now: Long) =
        announced == labelId && request.word.isEmpty() && current(request, now)

    private fun current(request: LocalVision104, now: Long) =
        request.covers(view) && now - at in 0L until 10_000L

    fun remaining(now: Long) = 2_500L - (now - at)

    fun matches(next: LocalFrame106, now: Long) =
        view == next.view && labelId == next.labelId && stamp == next.stamp && box == next.box &&
            next.at - at in 1L until 10_000L && now - next.at in 0L..2_500L && now - at < 10_000L

    @Synchronized fun writeOnce(data: Parcel): Boolean {
        val pixels = line ?: return false
        try {
            data.writeInt(box.right - box.left)
            data.writeInt(box.bottom - box.top)
            data.writeByteArray(pixels)
            return true
        } finally { erase() }
    }

    @Synchronized fun erase() {
        line?.fill(0)
        line = null
    }

    companion object {
        private val privateSurface = Regex(
            "photo|gallery|galeri|album|zdjec|aparat|camera|document|dokument|private|prywatn|" +
            "account|kont[ao]|koncie|profil|login|logow|zalog|sekret|sejf|vault|bank|portfel|wallet|financ|finans|" +
            "auth|uwierzyt|password|hasl|contact|kontakt|message|wiadomosc|poczt|email|zdrow|health|" +
            "odzysk|fraz[aeuy]|recovery|challenge|verification|credentials|przywroc|passphrase")

        fun publicApp(grant: Grant61): Boolean {
            if (grant.pkg in Apps60.packages.values || !grant.publicLabel157())
                return false
            return publicText(grant.pkg + " " + grant.label)
        }

        fun publicText(name: String): Boolean = publicText(name,false)
        fun publicText(name:String, document:Boolean):Boolean {
            val folded = Normalizer.normalize(name.lowercase().replace('ł','l'), Normalizer.Form.NFKD)
                .replace(Regex("""\p{M}+"""), "")
            return !privateSurface.containsMatchIn(folded) && !Mask62.forbidden(name) &&
                !(if(document)Mask62.privateContent175(name) else Mask62.risk(name))
        }

        fun allowed(access: Access96, grant: Grant61, view: View60, anchor: String, scope: LocalVision104? = null) =
            !grant.network && !grant.assisted95 && !grant.autoTabs && grant.signer.isNotBlank() && grant.version >= 0 &&
            (access == Access96.DEV && visual(grant) ||
                access == Access96.OWNER && scope?.access == access && scope.grant == grant &&
                    scope.view == view && scope.word == anchor && (visual(grant) || Owner105.eligible(grant))) &&
            Privacy91.windowAllowed(grant.pkg, view) && LocalVision104.area(view) != null && publicApp(grant) &&
            (if (anchor.isEmpty()) scope != null && scope.word.isEmpty() && scope.view == view &&
                scope.grant == grant && scope.access == access else view.items.isEmpty() && Ocr105.localWord106(anchor))

        private fun visual(grant: Grant61) = grant.mode == Access61.VISUAL &&
            grant.allows("vision") && grant.allows("read_image")

        fun inspect(view: View60, at: Long, qaFailure: ((CaptureFailure106) -> Unit)?,
                    read: (Int, IntArray) -> Unit): LocalFrame106? = inspect(view,at,qaFailure,null,read)

        fun inspect(view: View60, at: Long, qaFailure: ((CaptureFailure106) -> Unit)?, announced: String?,
                    read: (Int, IntArray) -> Unit): LocalFrame106? {
            fun refused(reason: CaptureFailure106): LocalFrame106? {
                if (BuildConfig.BUILD_TYPE == "mobileQa") qaFailure?.invoke(reason)
                return null
            }
            val area = LocalVision104.area(view) ?: return refused(CaptureFailure106.LOCAL_GUARD)
            if (at <= 0) return refused(CaptureFailure106.LOCAL_GUARD)
            val scan = Pixel63Scan.localLine(view.width, view.height)
            val stamp: String
            try {
                stamp = Ground60.rawStamp(view.width, view.height, afterHash = scan::observe, read = read)
                // Every whole-frame veto is terminal. Unlike JPEG export, a
                // suspected text run can only enter the isolated caption check.
                if (scan.zones() == null) return refused(scan.refusal)
            } finally { scan.erase() }
            // Only a completed scan with too few strokes is eligible for
            // orientation. A rejection or OCR error is never a substitute.
            var noLine = false
            val box = locateChecked(view.width, view.height, area, { noLine = true }, read)
            if (box == null) {
                if (noLine && announced != null && LocalVision104.headingId(view) == announced &&
                    LocalVision104.heading(view) != null)
                    return LocalFrame106(view,at,stamp,area,null,announced)
                return refused(CaptureFailure106.LOCAL_LINE)
            }
            val w = box.right - box.left
            val h = box.bottom - box.top
            if (!Ocr105.size(w, h) || w.toLong() * h * 4 > view.width.toLong() * view.height ||
                !Ground60.unmapped(view, box)) return refused(CaptureFailure106.LOCAL_LINE)
            val row = IntArray(view.width)
            val pixels = ByteArray(w*h)
            var retained = false
            return try {
                for (y in 0 until h) {
                    read(y + box.top, row)
                    for (x in 0 until w) {
                        pixels[y*w+x] = luminance(row[x + box.left]).toByte()
                    }
                }
                if (!Ocr105.contrast(pixels,w,h,wrapped=true)) return refused(CaptureFailure106.LOCAL_CONTRAST)
                LocalFrame106(view, at, stamp, box, pixels).also { retained = true }
            } finally {
                row.fill(0)
                if (!retained) pixels.fill(0)
            }
        }

        private fun luminance(rgb: Int) = (77*(rgb ushr 16 and 255) + 150*(rgb ushr 8 and 255) +
            29*(rgb and 255)) ushr 8

        // Decide polarity once, inside the approved region. A split background
        // is not a reason to try both polarities and choose whichever "works".
        // Ocr105.contrast still validates every pixel of the cropped border.
        private fun background(area: Box60, row: IntArray, read: (Int, IntArray) -> Unit): Int? {
            val samples = IntArray(11 * 11)
            try {
                for (i in 0..10) {
                    read(area.top + (2*i+1)*(area.bottom-area.top)/22, row)
                    for (j in 0..10) {
                        val x = area.left + (2*j+1)*(area.right-area.left)/22
                        samples[11*i+j] = luminance(row[x])
                    }
                }
                samples.sort()
                val paper = samples[samples.size/2]
                return paper.takeIf { samples.count { abs(it-paper) <= 24 } * 4 >= samples.size * 3 }
            } finally { samples.fill(0) }
        }

        // A single, separated high-contrast caption. This supplies no hit
        // target, guessed wording, permission, or fallback to another line.
        fun locate(w: Int, h: Int, area: Box60 = Box60(0,0,w,h), read: (Int, IntArray) -> Unit) =
            locateChecked(w,h,area,{},read)

        private fun locateChecked(w: Int, h: Int, area: Box60, noLine: () -> Unit,
                                  read: (Int, IntArray) -> Unit): Box60? {
            if (!HandsPolicy60.clear(area,Box60(0,0,w,h),emptyList())) return null
            val row = IntArray(w)
            val gap = maxOf(4, minOf(w, h) / 24)
            val pad = maxOf(3, gap / 3)
            var best = 0
            var left = 0
            var right = 0
            var line = 0
            try {
                val paper = background(area, row, read) ?: return null
                fun ink(x: Int): Boolean {
                    val value = luminance(row[x])
                    return if (paper >= 128) paper-value >= 32 else value-paper >= 32
                }
                for (y in area.top until area.bottom) {
                    read(y, row)
                    var previous = -gap - 1
                    var start = 0
                    var strokes = 0
                    for (x in area.left until area.right) if (ink(x)) {
                        if (x - previous > gap) {
                            start = x
                            strokes = 0
                        }
                        if (x > previous + 1) strokes++
                        previous = x
                        if (strokes > best || strokes == best && x + 1 - start > right - left) {
                            best = strokes
                            left = start
                            right = x + 1
                            line = y
                        }
                    }
                    if (best >= 10 && y - line > gap) break
                }
                if (best < 10) { noLine(); return null }
                // Keep nearby aligned rows together, including overhanging
                // accents. The isolated recognizer will veto extra rows.
                val seedLeft = left
                val seedRight = right
                val overhang = maxOf(gap, (seedRight - seedLeft) / 2)
                fun edge(step: Int): Int? {
                    var last = line
                    var y = line
                    while (y in area.top until area.bottom && abs(last - y) <= gap + 1) {
                        read(y, row)
                        if ((seedLeft until seedRight).any(::ink)) {
                            last = y
                            for (x in area.left until area.right) if (ink(x)) {
                                if (x < seedLeft-overhang || x >= seedRight+overhang) return null
                                left = minOf(left,x)
                                right = maxOf(right,x+1)
                            }
                        }
                        y += step
                    }
                    return last + step * pad
                }
                val top = edge(-1) ?: return null
                val bottom = (edge(1) ?: return null) + 1
                return Box60(left - gap, top, right + gap, bottom)
                    .takeIf { it.left >= area.left && it.right <= area.right &&
                        it.top >= area.top && it.bottom <= area.bottom }
            } finally { row.fill(0) }
        }
    }
}
