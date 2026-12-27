package pl.accessos

import kotlin.math.abs

/**
 * A conservative shape detector for the isolated visual pilot. Does not read
 * characters or attest that a frame is public. null vetoes the entire capture.
 */
internal class Pixel63Scan private constructor(private val width: Int, private val height: Int,
    private val local: Boolean, private val hybrid149: Boolean, private val whole: Boolean = false) {
    constructor(width: Int, height: Int, hybrid149: Boolean = false) : this(width, height, false, hybrid149)
    companion object {
        private const val SIMPLE_CONTOURS = 1200
        // The local-only line reader keeps its independent texture limits.
        fun localLine(width: Int, height: Int) = Pixel63Scan(width, height, true, false)
        fun whole171(width: Int, height: Int) = Pixel63Scan(width, height, false, true, true)
    }
    var refusal = CaptureFailure106.PIXEL_SCAN
        private set
    private fun veto(reason: CaptureFailure106): Nothing? {
        if (BuildConfig.BUILD_TYPE == "mobileQa") refusal = reason
        return null
    }

    // At most 4x4 source pixels per cell under the 8 MP capture limit.
    // Keep x/y edge counts in separate bytes, no second colour bitmap.
    private val cell = (1..4).first { width * height <= 640_000 * it * it }
    private val stride = (width + cell - 1) / cell + 2
    private val edges = ShortArray(stride * ((height + cell - 1) / cell + 2))
    private val previous = IntArray(width)
    private val columnChanges = IntArray(width)
    private val runs = if (local || hybrid149) ShortArray(edges.size) else null
    private val vertical = if (runs != null) IntArray(width) else null
    private val finders = if (hybrid149) QrFinder157(width) else null
    // Opaque, mostly flat colours only for a public canvas.
    // A long run of non-flat pixels can be a photograph even at low contrast.
    // This veto supplements the public-window consent. It cannot certify it.
    private var textured = false

    fun erase() {
        previous.fill(0)
        columnChanges.fill(0)
        edges.fill(0)
        runs?.fill(0)
        vertical?.fill(0)
        finders?.erase()
    }

    // Consecutive changes in the same colour direction may be one
    // antialiased edge. A reversal always starts a separate transition.
    private fun direction(a: Int, b: Int): Int {
        var result = 0
        for (shift in 0..24 step 8) {
            val delta = (a ushr shift and 255) - (b ushr shift and 255)
            if (abs(delta) >= 32) result = result or ((if (delta > 0) 1 else 2) shl (shift / 4))
        }
        return result
    }

    private fun contrast(a: Int, b: Int) = a != b && (
        abs((a and 255) - (b and 255)) >= 32 ||
        abs((a ushr 8 and 255) - (b ushr 8 and 255)) >= 32 ||
        abs((a ushr 16 and 255) - (b ushr 16 and 255)) >= 32 ||
        abs((a ushr 24) - (b ushr 24)) >= 32)

    fun observe(y: Int, row: IntArray) {
        finders?.beginRow()
        val offset = (y / cell + 1) * stride + 1
        var horizontal = 0
        var changes = 0
        for (x in row.indices) {
            val pixel = row[x]
            changes = if (x != 0 && pixel != row[x - 1]) changes + 1 else 0
            columnChanges[x] = if (y != 0 && pixel != previous[x]) columnChanges[x] + 1 else 0
            // Full public-window permission covers gradients, never alpha.
            if (pixel ushr 24 != 255 || !hybrid149 && (changes >= 32 || columnChanges[x] >= 32)) textured = true
            var delta = if (x != 0 && contrast(row[x - 1], pixel)) 1 else 0
            if (y != 0 && contrast(previous[x], pixel)) delta += 256
            if (delta != 0) {
                val i = offset + x / cell
                edges[i] = (edges[i] + delta).toShort()
                if (runs != null && vertical != null) {
                    val dx = if (delta and 1 == 0) 0 else direction(pixel, row[x - 1])
                    val dy = if (delta < 256) 0 else direction(pixel, previous[x])
                    if (finders != null) {
                        if (dx != 0) finders.horizontal(x,y,pixel,row[x - 1])
                        if (dy != 0) finders.vertical(x,y,pixel,previous[x])
                    }
                    // For a whole capture count straight module boundaries:
                    // both colours must continue on the neighbouring scanline
                    // within the same contrast tolerance as the edge detector.
                    val count = if (whole) {
                        var aligned = 0
                        if (x > 0 && y > 0) {
                            if (dx != 0 && dy == 0 && !contrast(row[x-1], previous[x-1])) aligned++
                            if (dy != 0 && dx == 0 && !contrast(previous[x], previous[x-1])) aligned += 256
                        }
                        aligned
                    } else (if (dx != 0 && dx != horizontal) 1 else 0) +
                        (if (dy != 0 && dy != vertical[x]) 256 else 0)
                    runs[i] = (runs[i] + count).toShort()
                    horizontal = dx
                    vertical[x] = dy
                }
            } else if (vertical != null) {
                horizontal = 0
                vertical[x] = 0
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

    private fun Box60.transpose() = Box60(top, left, bottom, right)

    private fun hide(b: Box60, thickness: Int = b.h) {
        if (whole) return
        val pad = maxOf(3, minOf(width, height) / 80, thickness / 3)
        val area = Box60(maxOf(0, b.left - pad), maxOf(0, b.top - pad),
            minOf(width, b.right + pad), minOf(height, b.bottom + pad))
        if (hybrid149) Pixel63.addZone149(zones,area)
        else if (zones.none { HandsPolicy60.clear(area, it, emptyList()) }) zones += area
    }

    // Connected edge cells share a side or corner. A zero border bounds all
    // neighbour reads. Queue entries are marked on insertion, never enqueued twice.
    private fun contourFailure(): CaptureFailure106? {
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
                var horizontalRuns = 0
                var verticalRuns = 0
                var head = 0
                var tail = 0
                fun enqueue(i: Int) {
                    val counts = edges[i].toInt()
                    if (counts == 0) return
                    dx += counts and 255
                    dy += counts ushr 8
                    if (runs != null) {
                        horizontalRuns += runs[i].toInt() and 255
                        verticalRuns += runs[i].toInt() ushr 8
                    }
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
                if (dx >= 6*b.h && dy >= 6*b.w) {
                    if (whole) {
                        // A near-square lattice with sustained edges on both
                        // axes. QR finder marks are checked separately below.
                        if (abs(b.w - b.h) <= b.w / 5 && 2*horizontalRuns >= dx && 2*verticalRuns >= dy)
                            return CaptureFailure106.PIXEL_DENSE
                    } else if (hybrid149) {
                        // A smooth icon can have several shade changes per edge.
                        // Keep the square masked if either axis still has dense
                        // transitions after joining only same-direction gradients.
                        if (abs(b.w - b.h) <= b.w / 5 &&
                            (horizontalRuns >= 6*b.h || verticalRuns >= 6*b.w)) hide(b)
                    } else if (!local || horizontalRuns >= 6*b.h && verticalRuns >= 6*b.w)
                        return CaptureFailure106.PIXEL_DENSE
                }
                if (dx >= 14*b.h && dy < 2*b.w || dy >= 14*b.w && dx < 2*b.h) {
                    if (!hybrid149 || whole) return CaptureFailure106.PIXEL_STRIPES
                    hide(b, minOf(b.w, b.h))
                }
                if (b.w >= 2*b.h && dx >= 5*b.h) hide(b)
                if (b.h >= 2*b.w && dy >= 5*b.w) hide(b, b.w)
                shapes += b
                if ((!hybrid149 && shapes.size > SIMPLE_CONTOURS) || zones.size > Pixel63.MAX_ZONES)
                    return CaptureFailure106.PIXEL_COMPLEX
            }
            return null
        } finally { queue.fill(0) }
    }

    // A public image may have thousands of contours. Search the same
    // geometric tolerances without comparing every pair in the frame.
    private inline fun <T> List<T>.near(center: Int, radius: Int, axis: (T) -> Int,
                                        matches: (T) -> Boolean): Boolean {
        var low = 0
        var high = size
        while (low < high) {
            val mid = (low + high) / 2
            if (axis(get(mid)) < center - radius) low = mid + 1 else high = mid
        }
        for (i in low until size) {
            val item = get(i)
            if (axis(item) > center + radius) break
            if (matches(item)) return true
        }
        return false
    }

    private fun barcode(boxes: List<Box60>): Boolean {
        val bars = boxes.filter { it.h >= it.w * 3 }.sortedBy { it.top }
        return bars.any { a ->
            var count = 0
            bars.near(a.top,a.h/8,{ it.top }) { b ->
                abs(a.bottom - b.bottom) <= a.h / 8 && ++count >= 7
            }
        }
    }

    // A sparse matrix may only have its corner marks connected. Look for an
    // L of similar nested square contours without attempting to decode it.
    private fun cornerMarkers(): Boolean {
        val squares = shapes.filter { abs(it.w - it.h) <= it.w / 5 }.sortedBy { it.y }
        val markers = squares.filter { a ->
            var count = 0
            a.w >= 9 && squares.near(a.y,a.h/8,{ it.y }) { b ->
                b.w in a.w/3..4*a.w/5 && abs(a.x-b.x) <= a.w/8 && ++count >= 2
            }
        }
        val byX = markers.sortedBy { it.x }
        return markers.any { a ->
            markers.near(a.y,a.w/4,{ it.y }) { b -> abs(a.w-b.w) <= a.w/4 && abs(a.x-b.x) > a.w } &&
                byX.near(a.x,a.w/4,{ it.x }) { b -> abs(a.w-b.w) <= a.w/4 && abs(a.y-b.y) > a.w }
        }
    }

    private data class TripleRow(val left: Int, val y: Int, val pitch: Int)

    fun zones(): List<Box60>? {
        if (textured) return veto(if (local) CaptureFailure106.LOCAL_TEXTURE else CaptureFailure106.PIXEL_TEXTURE)
        contourFailure()?.let { return veto(it) }
        if (cornerMarkers() || finders?.blocked == true) return veto(CaptureFailure106.PIXEL_CORNERS)
        val columns = shapes.map { it.transpose() }
        if (barcode(shapes) || barcode(columns)) return veto(CaptureFailure106.PIXEL_BARS)
        rowFailure(shapes, false)?.let { return veto(it) }
        rowFailure(columns, true)?.let { return veto(it) }
        return zones.toList()
    }

    // If b can follow first, 3*abs(b.h-first.h) <= first.h, hence
    // abs(b.y-first.y) <= first.h/4 <= 3*b.h/8. Keep original left order,
    // including ties, and apply the exact tests below on this superset.
    private fun rowCandidates(sorted: List<Box60>, extent: Int): Array<IntArray> {
        val sizes = IntArray(extent)
        fun range(b: Box60) = maxOf(0,b.y-3*b.h/8)..minOf(extent-1,b.y+3*b.h/8)
        for (b in sorted) if (b.w <= 2*b.h) for (y in range(b)) sizes[y]++
        val rows = Array(extent) { IntArray(sizes[it]) }
        for (i in sorted.indices.reversed()) {
            val b = sorted[i]
            if (b.w <= 2*b.h) for (y in range(b)) rows[y][--sizes[y]] = i
        }
        return rows
    }

    private fun rowFailure(boxes: List<Box60>, transposed: Boolean): CaptureFailure106? {
        val sorted = boxes.sortedBy { it.left }
        val candidates = if (sorted.size > SIMPLE_CONTOURS)
            rowCandidates(sorted,if (transposed) width else height) else null
        val triples = mutableListOf<TripleRow>()
        for ((i, first) in sorted.withIndex()) {
            if (first.w > 2 * first.h) continue
            var last = first
            var pitch = 0
            var count = 1
            var split = false
            var splitPair = false
            var top = first.top
            var bottom = first.bottom
            val rowIndices = candidates?.get(first.y)
            val start = rowIndices?.binarySearch(i) ?: i
            for (j in start+1 until (rowIndices?.size ?: sorted.size)) {
                val b = sorted[rowIndices?.get(j) ?: j]
                if (b.left < last.right || b.w > 2*b.h || abs(b.h - first.h) * 3 > first.h ||
                    abs(b.y - first.y) * 4 > first.h) continue
                val step = b.x - last.x
                if (pitch == 0) pitch = step
                if (abs(step - pitch) > maxOf(1, pitch / 4)) {
                    // Also cover a PIN shown as two pairs on a web surface.
                    // A pair plus one stray glyph is not evidence of a grid.
                    if (split || step <= pitch || step > 5*pitch/2 || count < 3 && !hybrid149) break
                    splitPair = count == 2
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
            if (!splitPair) triples += TripleRow(first.x, first.y, pitch)
            if (count >= 4) {
                val row = Box60(first.left, top, last.right, bottom)
                // Return to source coordinates before clipping. Use glyph thickness
                // for the margin in either orientation, never the length of the row.
                hide(if (transposed) row.transpose() else row, row.h)
            }
            if (zones.size > Pixel63.MAX_ZONES) return CaptureFailure106.PIXEL_COMPLEX
        }
        triples.sortBy { it.left }
        for (row in triples) {
            var above = false
            var below = false
            val grid = triples.near(row.left,row.pitch/5,{ it.left }) {
                if (abs(it.pitch - row.pitch) <= row.pitch / 5) {
                    if (it.y < row.y - row.pitch / 4) above = true
                    if (it.y > row.y + row.pitch / 4) below = true
                }
                above && below
            }
            if (grid) {
                // Repeated lettering and key surfaces can have identical
                // contours. Report only the first matching axis, never skip it.
                return if (transposed) CaptureFailure106.PIXEL_GRID_VERTICAL else CaptureFailure106.PIXEL_GRID
            }
        }
        return null
    }
}
