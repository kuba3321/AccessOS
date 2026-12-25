package pl.accessos

import kotlin.math.abs

/**
 * A conservative shape detector for the isolated visual pilot. Does not read
 * characters or attest that a frame is public. null vetoes the entire capture.
 */
internal class Pixel63Scan(private val width: Int, private val height: Int) {
    // At most 4x4 source pixels per cell under the 8 MP capture limit.
    // Keep x/y edge counts in separate bytes, no second colour bitmap.
    private val cell = (1..4).first { width * height <= 640_000 * it * it }
    private val stride = (width + cell - 1) / cell + 2
    private val edges = ShortArray(stride * ((height + cell - 1) / cell + 2))
    private val previous = IntArray(width)

    fun erase() {
        previous.fill(0)
        edges.fill(0)
    }

    private fun contrast(a: Int, b: Int) = a != b && (
        abs((a and 255) - (b and 255)) >= 32 ||
        abs((a ushr 8 and 255) - (b ushr 8 and 255)) >= 32 ||
        abs((a ushr 16 and 255) - (b ushr 16 and 255)) >= 32 ||
        abs((a ushr 24) - (b ushr 24)) >= 32)

    fun observe(y: Int, row: IntArray) {
        val offset = (y / cell + 1) * stride + 1
        for (x in row.indices) {
            val pixel = row[x]
            var delta = if (x != 0 && contrast(row[x - 1], pixel)) 1 else 0
            if (y != 0 && contrast(previous[x], pixel)) delta += 256
            if (delta != 0) {
                val i = offset + x / cell
                edges[i] = (edges[i] + delta).toShort()
            }
        }
        row.copyInto(previous)
    }

    private val Box60.w get() = right - left
    private val Box60.h get() = bottom - top
    private val Box60.x get() = (left + right) / 2
    private val Box60.y get() = (top + bottom) / 2
    private val shapes = mutableListOf<Box60>()
    private val zones = mutableListOf<Box60>()

    private fun hide(b: Box60) {
        val pad = maxOf(3, minOf(width, height) / 80, b.h / 3)
        val area = Box60(maxOf(0, b.left - pad), maxOf(0, b.top - pad),
            minOf(width, b.right + pad), minOf(height, b.bottom + pad))
        if (zones.none { HandsPolicy60.clear(area, it, emptyList()) }) zones += area
    }

    // Connected edge cells share a side or corner. A zero border bounds all
    // neighbour reads. Queue entries are marked on insertion, never enqueued twice.
    private fun contours(): Boolean {
        val queue = IntArray(edges.size)
        val offsets = intArrayOf(-stride-1, -stride, -stride+1, -1, 1, stride-1, stride, stride+1)
        try {
            for (start in edges.indices) {
                if (edges[start] == 0.toShort()) continue
                var left = width
                var top = height
                var right = 0
                var bottom = 0
                var dx = 0
                var dy = 0
                var head = 0
                var tail = 0
                fun enqueue(i: Int) {
                    val counts = edges[i].toInt()
                    if (counts == 0) return
                    dx += counts and 255
                    dy += counts ushr 8
                    edges[i] = 0
                    queue[tail++] = i
                }
                enqueue(start)
                while (head < tail) {
                    val i = queue[head++]
                    val x = (i % stride - 1) * cell
                    val y = (i / stride - 1) * cell
                    left = minOf(left, x)
                    top = minOf(top, y)
                    right = maxOf(right, x + cell)
                    bottom = maxOf(bottom, y + cell)
                    for (offset in offsets) enqueue(i + offset)
                }
                val b = Box60(left, top, minOf(width, right), minOf(height, bottom))
                if (minOf(b.w, b.h) < 2) continue
                // Many transitions in both directions suggest a matrix. Tightly
                // packed bars can coalesce into one contour on large screens.
                if (dx >= 6*b.h && dy >= 6*b.w ||
                    dx >= 14*b.h && dy < 2*b.w || dy >= 14*b.w && dx < 2*b.h) return false
                if (b.w >= 2*b.h && dx >= 5*b.h) hide(b)
                shapes += b
                if (shapes.size > 1200 || zones.size > Pixel63.MAX_ZONES) return false
            }
            return true
        } finally { queue.fill(0) }
    }

    private fun barcode(boxes: List<Box60>): Boolean {
        val bars = boxes.filter { it.h >= it.w * 3 }
        return bars.any { a ->
            bars.count { b -> abs(a.top - b.top) <= a.h / 8 && abs(a.bottom - b.bottom) <= a.h / 8 } >= 7
        }
    }

    // A sparse matrix may only have its corner marks connected. Look for an
    // L of similar nested square contours without attempting to decode it.
    private fun cornerMarkers(): Boolean {
        val squares = shapes.filter { abs(it.w - it.h) <= it.w / 5 }
        val markers = squares.filter { a ->
            a.w >= 9 && squares.count { b ->
                b.w in a.w/3..4*a.w/5 && abs(a.x-b.x) <= a.w/8 && abs(a.y-b.y) <= a.h/8
            } >= 2
        }
        return markers.any { a ->
            markers.any { b -> abs(a.w-b.w) <= a.w/4 && abs(a.x-b.x) > a.w && abs(a.y-b.y) <= a.w/4 } &&
                markers.any { b -> abs(a.w-b.w) <= a.w/4 && abs(a.y-b.y) > a.w && abs(a.x-b.x) <= a.w/4 }
        }
    }

    private data class TripleRow(val left: Int, val y: Int, val pitch: Int)

    fun zones(): List<Box60>? {
        if (!contours() || cornerMarkers() || barcode(shapes) ||
            barcode(shapes.map { Box60(it.top, it.left, it.bottom, it.right) }))
            return null
        val sorted = shapes.sortedBy { it.left }
        val triples = mutableListOf<TripleRow>()
        for ((i, first) in sorted.withIndex()) {
            if (first.w > 2 * first.h) continue
            var last = first
            var pitch = 0
            var count = 1
            var split = false
            var top = first.top
            var bottom = first.bottom
            for (j in i+1 until sorted.size) {
                val b = sorted[j]
                if (b.left < last.right || b.w > 2*b.h || abs(b.h - first.h) * 3 > first.h ||
                    abs(b.y - first.y) * 4 > first.h) continue
                val step = b.x - last.x
                if (pitch == 0) pitch = step
                if (abs(step - pitch) > maxOf(1, pitch / 4)) {
                    // A code may be split into two groups with a wider gap.
                    if (split || count < 3 || step <= pitch || step > 5*pitch/2) break
                    split = true
                }
                top = minOf(top, b.top)
                bottom = maxOf(bottom, b.bottom)
                last = b
                count++
            }
            if (count < 3) continue
            // Three aligned rows suggest a keypad or pattern lock. Refuse even
            // if the rectangular target requested later would avoid those keys.
            triples += TripleRow(first.x, first.y, pitch)
            if (count >= 4) hide(Box60(first.left, top, last.right, bottom))
            if (zones.size > Pixel63.MAX_ZONES) return null
        }
        for (row in triples) {
            val aligned = triples.filter { abs(it.left - row.left) <= row.pitch / 5 &&
                abs(it.pitch - row.pitch) <= row.pitch / 5 }
            if (aligned.any { it.y < row.y - row.pitch / 4 } &&
                aligned.any { it.y > row.y + row.pitch / 4 }) return null
        }
        return zones.toList()
    }
}
