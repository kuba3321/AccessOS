package pl.accessos

import android.graphics.BitmapFactory
import java.security.MessageDigest
import java.util.Base64
import kotlin.math.abs

// Based on the hit testing and duplicate detection of Google ARTEMIS Explorer,
// screen_index.py (Copyright 2026 Google LLC, Apache 2.0). See docs/Vision060.md.
// Keep separate Android nodes and never give OCR text an action.
internal object Ground60 {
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
    private fun Item60.control() = ops.any { it !in scrollOps } || "disabled" in state.split(' ')
    private val scrollOps = setOf("up", "down", "left", "right")

    fun unmapped(view: View60, box: Box60) = box.inside(view) &&
        view.items.none { it.control() && it.box.intersection(box) > 0 }

    fun equalRows(region: Box60, read: (Int, IntArray, IntArray) -> Unit): Boolean {
        val width = region.right - region.left
        val rowA = IntArray(width)
        val rowB = IntArray(width)
        for (y in region.top until region.bottom) {
            read(y, rowA, rowB)
            if (!rowA.contentEquals(rowB)) return false
        }
        return true
    }

    fun match(view: View60, box: Box60): Item60? {
        if (!box.inside(view)) return null
        val node = view.items.singleOrNull { it.control() && it.box.intersection(box) > 0 } ?: return null
        if ("click" !in node.ops || !node.box.inside(view) || node.role == "ocr" || node.id.isBlank() ||
            view.items.count { it.id == node.id } != 1) return null
        // A small caption can name a large control. Its centre and most of
        // the caption must be inside that one control, not just touch it.
        val x = box.left + (box.right - box.left) / 2
        val y = box.top + (box.bottom - box.top) / 2
        return node.takeIf {
            x in it.box.left until it.box.right && y in it.box.top until it.box.bottom &&
                it.box.intersection(box) >= box.area * 0.75
        }
    }

    fun ocr(view: View60, lines: List<Item60>): List<Item60> {
        val merged = view.items.toMutableList()
        var next = 1
        for (line in lines.take(40)) {
            if (!line.box.inside(view) || line.text.length !in 1..256) continue
            val label = clean(line.text)
            if (label.isEmpty() || label.any { it.isISOControl() }) continue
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
        if (!box.inside(before) || before.copy(items=after.items) != after ||
            before.items.size != after.items.size) return false
        return before.items.indices.all { i ->
            val old = before.items[i]
            val now = after.items[i]
            old == now || old.copy(box=now.box) == now &&
                old.box.intersection(box) == 0L && now.box.intersection(box) == 0L
        }
    }

    fun sameTarget(before: Photo60, after: Photo60, box: Box60): Boolean {
        val node = match(before.view, box) ?: return false
        return node == match(after.view, box) && samePixels(before, after, node.box)
    }

    fun stamp(bytes: ByteArray): String =
        Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes))

    // Images are produced locally. For a changing clock outside the target
    // compare the entire target rectangle, never just its centre pixel.
    fun samePixels(before: Photo60, after: Photo60, box: Box60): Boolean {
        val view = before.view
        if (view.copy(items = after.view.items) != after.view || !box.inside(view) ||
            before.jpeg.size !in 1..240_000 || after.jpeg.size !in 1..240_000 ||
            before.stamp != stamp(before.jpeg) || after.stamp != stamp(after.jpeg)) return false
        if (before.stamp == after.stamp) return before.jpeg.contentEquals(after.jpeg)
        return try {
            val a = BitmapFactory.decodeByteArray(before.jpeg, 0, before.jpeg.size) ?: return false
            try {
                val region = crop(view, box, a.width, a.height) ?: return false
                val b = BitmapFactory.decodeByteArray(after.jpeg, 0, after.jpeg.size) ?: return false
                try {
                    if (a.width != b.width || a.height != b.height) return false
                    equalRows(region) { y, rowA, rowB ->
                        a.getPixels(rowA, 0, rowA.size, region.left, y, rowA.size, 1)
                        b.getPixels(rowB, 0, rowB.size, region.left, y, rowB.size, 1)
                    }
                } finally { b.recycle() }
            } finally { a.recycle() }
        } catch (_: RuntimeException) { false }
    }

    fun crop(view: View60, box: Box60, width: Int, height: Int): Box60? {
        if (!box.inside(view) || width !in 1..view.width || height !in 1..view.height) return null
        // Allow one pixel of rounding on the shorter side.
        if (abs(width.toLong() * view.height - height.toLong() * view.width) >
            maxOf(view.width, view.height)) return null
        return Box60((box.left.toLong() * width / view.width).toInt(),
            (box.top.toLong() * height / view.height).toInt(),
            ((box.right.toLong() * width + view.width - 1) / view.width).toInt(),
            ((box.bottom.toLong() * height + view.height - 1) / view.height).toInt())
    }
}
