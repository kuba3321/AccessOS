package pl.accessos

import android.graphics.BitmapFactory
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Base64
import kotlin.math.abs

// Based on the hit testing and duplicate detection of Google ARTEMIS Explorer,
// screen_index.py (Copyright 2026 Google LLC, Apache 2.0). See docs/Vision060.md.
// Keep separate Android nodes and never give OCR text an action.
internal object Ground60 {
    // Hash original ARGB on the encoder thread. Never keep a second copy of the full bitmap.
    fun rawStamp(width: Int, height: Int, afterHash: (Int, IntArray) -> Unit = { _, _ -> },
        read: (Int, IntArray) -> Unit): String {
        require(width in 1..16384 && height in 1..16384 && width.toLong() * height <= 8_000_000)
        val digest = MessageDigest.getInstance("SHA-256")
        val row = IntArray(width)
        val bytes = ByteArray(width * 4)
        try {
            for (y in 0 until height) {
                read(y, row)
                for (i in row.indices) {
                    val pixel = row[i]
                    bytes[i * 4] = (pixel ushr 24).toByte()
                    bytes[i * 4 + 1] = (pixel ushr 16).toByte()
                    bytes[i * 4 + 2] = (pixel ushr 8).toByte()
                    bytes[i * 4 + 3] = pixel.toByte()
                }
                digest.update(bytes)
                afterHash(y, row)
            }
            return Base64.getEncoder().encodeToString(digest.digest())
        } finally {
            row.fill(0)
            bytes.fill(0)
        }
    }

    private val spaces = Regex("[\\s\\p{Z}]+")
    private fun clean(text: String) = text.trim().replace(spaces, " ")

    private fun Box60.inside(view: View60) =
        left >= 0 && top >= 0 && left < right && top < bottom && right <= view.width && bottom <= view.height

    private val Box60.area get() = (right - left).toLong() * (bottom - top)

    private fun Box60.intersection(other: Box60): Long {
        val w = minOf(right, other.right).toLong() - maxOf(left, other.left)
        val h = minOf(bottom, other.bottom).toLong() - maxOf(top, other.top)
        return if (w > 0 && h > 0) w * h else 0
    }

    // Scroll containers are not tap controls. A different interactive
    // element, including a disabled one, must not become a raw gesture.
    private fun Item60.control() = editable || slider != null || verifiedTab || externalTab ||
        ops.any { it !in scrollOps } || state.split(' ').any {
            it in listOf("disabled", "editable", "interactive") || it.startsWith("range=") || it.startsWith("checked=")
        }
    private val scrollOps = setOf("up", "down", "left", "right")

    fun unmapped(view: View60, box: Box60) = Mask62.clear(view, box) &&
        view.items.none { it.control() && it.box.intersection(box) > 0 }

    fun equalRows(region: Box60, read: (Int, IntArray, IntArray) -> Unit): Boolean {
        val width = region.right - region.left
        val rowA = IntArray(width)
        val rowB = IntArray(width)
        try {
            for (y in region.top until region.bottom) {
                read(y, rowA, rowB)
                if (!rowA.contentEquals(rowB)) return false
            }
            return true
        } finally {
            rowA.fill(0)
            rowB.fill(0)
        }
    }

    fun match(view: View60, box: Box60): Item60? {
        val mask = Mask62.plan(view) ?: return null
        if (!mask.clear(box)) return null
        val node = view.items.singleOrNull { it.control() && it.box.intersection(box) > 0 } ?: return null
        if ("click" !in node.ops || !mask.clear(node.box) || node.role == "ocr" || node.id.isBlank() ||
            view.items.count { it.id == node.id } != 1) return null
        // A native click acts on the entire node, not only the proposed caption.
        if (view.items.any { it !== node && it.control() && it.box.intersection(node.box) > 0 }) return null
        // A small caption can name a large control. Its centre and most of
        // the caption must be inside that one control, not just touch it.
        val x = box.left + (box.right - box.left) / 2
        val y = box.top + (box.bottom - box.top) / 2
        return node.takeIf {
            x in it.box.left until it.box.right && y in it.box.top until it.box.bottom &&
                it.box.intersection(box) >= box.area * 0.75
        }
    }

    private val unsafe = Regex("""[\p{C}\p{Zl}\p{Zp}\uFFFD@]""")
    private val grouped = Regex("""\p{Nd}(?:[\p{Zs}\p{Pd}./()]*\p{Nd}){5}""")

    fun safeLabel(text: String): Boolean {
        if (text.isBlank() || text.length > 256 || unsafe.containsMatchIn(text)) return false
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
        return normalized.length <= 256 && !unsafe.containsMatchIn(normalized) &&
            !Mask62.forbidden(normalized) && !grouped.containsMatchIn(normalized)
    }

    // A verified omission is missing metadata. The complete window was
    // inspected locally before export. This exception is for citations only.
    fun citation173(view:View60,box:Box60) = view.omitted161.isNotEmpty() &&
        Partial161.verified173(view) && HandsPolicy60.clear(box,Box60(0,0,view.width,view.height),emptyList())

    fun reading(view: View60, text: String, box: Box60, hybrid149:Boolean=false): Item60? {
        if (view.items.distinctBy { it.id }.size != view.items.size) return null
        val mask = Mask62.plan(view) ?: return null
        if ((!mask.clear(box) && !(hybrid149 && citation173(view,box))) || !safeLabel(text) && !(hybrid149 && PublicNumbers149.hybridValue158(view,text))) return null
        val label = clean(text)
        // A visual fallback cannot contradict a complete, co-located native
        // measurement. Allow a wider row or a spoken value without its heading.
        if (hybrid149 && PublicNumbers149.qualifiedMeasure157(label)) {
            val value=label.filter(Char::isDigit)
            if (view.items.any { item ->
                    item.role!="ocr" && item.ops.isEmpty() && mask.clear(item.box) &&
                        item.box.intersection(box)>=minOf(item.box.area,box.area)*0.75 &&
                        PublicNumbers149.qualifiedMeasure157(item.text) &&
                        item.text.filter(Char::isDigit)!=value
                }) return null
        }
        // A whole-screen OCR box that happens to contain one matching caption is
        // insufficient evidence. Require most of this line in one matching node.
        return view.items.singleOrNull { item ->
            item.role != "ocr" && mask.clear(item.box) && clean(item.text).equals(label, ignoreCase = true) &&
                item.box.intersection(box) >= box.area * 0.75
        } ?: Item60("", label, "ocr", "", box, emptyList())
    }

    fun ocr(view: View60, lines: List<Item60>): List<Item60> {
        val mask = Mask62.plan(view) ?: return view.items
        val merged = view.items.toMutableList()
        var next = 1
        for (line in lines.take(40)) {
            if (!mask.clear(line.box) || !safeLabel(line.text)) continue
            val label = clean(line.text)
            if (merged.any { item ->
                    item.box.inside(view) && clean(item.text).equals(label, ignoreCase = true) &&
                        item.box.intersection(line.box) >= minOf(item.box.area, line.box.area) * 0.5
                }) continue
            while (merged.any { it.id == "o$next" }) next++
            merged.add(Item60("o${next++}", label, "ocr", "", line.box, emptyList()))
        }
        return merged
    }

    // A read can survive layout outside its region. It still needs a second capture
    // and exact pixel comparison. This exemption never authorises gestures.
    fun sameRegion(before: View60, after: View60, box: Box60): Boolean {
        if (citation173(before,box)) return before==after && Partial161.verified173(after)
        if (!Mask62.clear(before, box) || !Mask62.sameZones(before, after) || before.copy(items=after.items) != after ||
            before.items.size != after.items.size) return false
        return before.items.indices.all { i ->
            val old = before.items[i]
            val now = after.items[i]
            old == now || old.copy(box=now.box) == now &&
                old.box.intersection(box) == 0L && now.box.intersection(box) == 0L
        }
    }

    fun sameTarget(before: Photo60, after: Photo60, box: Box60): Boolean {
        if (!Pixel63.clear(before, box) || !Pixel63.clear(after, box)) return false
        val node = match(before.view, box) ?: return false
        return node == match(after.view, box) && samePixels(before, after, node.box)
    }

    fun stamp(bytes: ByteArray): String =
        Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes))

    // Images are produced locally. For a changing clock outside the target
    // compare the entire target rectangle, never just its centre pixel.
    fun samePixels(before: Photo60, after: Photo60, box: Box60): Boolean {
        val view = before.view
        if (view.copy(items = after.view.items) != after.view ||
            (before.capturedAt != 0L || after.capturedAt != 0L) && after.capturedAt <= before.capturedAt) return false
        return sameCrop(before, after, box) == true
    }

    // Post-action comparison allows a later revision, never an unrelated window.
    // An invalid comparison is distinct from a change.
    fun sameCrop(before: Photo60, after: Photo60, box: Box60): Boolean? {
        val view = before.view
        if (view.copy(items = after.view.items, revision = after.view.revision) != after.view ||
            before.blocked63 != after.blocked63 || !Pixel63.clear(before, box) || !Pixel63.clear(after, box) ||
            !Mask62.sameZones(view, after.view) ||
            before.jpeg.size !in 1..240_000 || after.jpeg.size !in 1..240_000 ||
            before.stamp != stamp(before.jpeg) || after.stamp != stamp(after.jpeg)) return null
        if (before.stamp == after.stamp) return before.jpeg.contentEquals(after.jpeg)
        return try {
            val a = BitmapFactory.decodeByteArray(before.jpeg, 0, before.jpeg.size) ?: return null
            try {
                val region = crop(view, box, a.width, a.height) ?: return null
                val b = BitmapFactory.decodeByteArray(after.jpeg, 0, after.jpeg.size) ?: return null
                try {
                    if (a.width != b.width || a.height != b.height) return null
                    equalRows(region) { y, rowA, rowB ->
                        a.getPixels(rowA, 0, rowA.size, region.left, y, rowA.size, 1)
                        b.getPixels(rowB, 0, rowB.size, region.left, y, rowB.size, 1)
                    }
                } finally { b.recycle() }
            } finally { a.recycle() }
        } catch (_: RuntimeException) { null }
    }

    fun crop(view: View60, box: Box60, width: Int, height: Int): Box60? {
        if (width !in 1..view.width || height !in 1..view.height) return null
        // Allow one pixel of rounding on the shorter side.
        if (abs(width.toLong() * view.height - height.toLong() * view.width) >
            maxOf(view.width, view.height)) return null
        return Window162.scaled(view,box,width,height)
    }
}
