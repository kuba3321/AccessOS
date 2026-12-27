package pl.accessos

import kotlin.math.abs

/** Supplement contour checks for matrix codes touching a border, a graph or
 * another image. Work at source resolution before edge cells are coalesced.
 * No decoding, bitmap copy or persistent state. */
internal class QrFinder157(private val width: Int) {
    // Six signed edge positions per column, plus one rolling horizontal line.
    private val edges = IntArray((width + 1) * 6)
    private val lastRow = IntArray(width)
    private val span = IntArray(width)
    private data class Mark(val x: Int, val y: Int, val size: Int)
    private val marks = mutableListOf<Mark>()
    var blocked = false
        private set

    fun beginRow() = edges.fill(0,width * 6)

    fun erase() {
        edges.fill(0)
        lastRow.fill(0)
        span.fill(0)
        marks.clear()
    }

    fun horizontal(x: Int, y: Int, pixel: Int, previous: Int) = edge(width,x,y,pixel,previous)
    fun vertical(x: Int, y: Int, pixel: Int, previous: Int) = edge(x,y,x,pixel,previous)

    private fun light(c: Int) = (c ushr 16 and 255) * 3 + (c ushr 8 and 255) * 6 + (c and 255)

    private fun edge(line: Int, at: Int, across: Int, pixel: Int, previous: Int) {
        if (blocked) return
        val delta = light(pixel) - light(previous)
        if (delta == 0) return
        val start = line * 6
        // Join consecutive, same-direction steps of an antialiased edge.
        if ((edges[start+5] > 0) != (delta > 0) || edges[start+5] == 0)
            for (i in start until start+5) edges[i] = edges[i+1]
        edges[start+5] = if (delta > 0) at else -at
        if (edges[start] == 0) return
        val size = at - abs(edges[start])
        if (size < 7) return
        // Both light-on-dark and dark-on-light 1:1:3:1:1 finder cross sections.
        for (i in 0..4) {
            val length = abs(edges[start+i+1]) - abs(edges[start+i])
            val expected = if (i == 2) 3 * size else size
            if (2 * abs(7 * length - expected) > expected) return
        }
        val center = (abs(edges[start+2]) + abs(edges[start+3])) / 2
        if (line == width) {
            lastRow[center] = across
            span[center] = size
        } else if (abs(lastRow[line]-center) * 4 <= size && abs(span[line]-size) * 4 <= size) {
            record(Mark(line,center,size))
        }
    }

    private fun record(p: Mark) {
        if (marks.any { abs(it.x-p.x)*4 <= p.size && abs(it.y-p.y)*4 <= p.size }) return
        marks += p
        // Bound work on patterned graphics. Three aligned, similarly sized
        // cross-checked markers suffice even without a separate square outline.
        blocked = marks.size > Pixel63.MAX_ZONES || marks.any { a ->
            marks.any { b -> abs(a.size-b.size)*4 <= a.size &&
                abs(a.x-b.x) > a.size && abs(a.y-b.y)*4 <= a.size } &&
            marks.any { b -> abs(a.size-b.size)*4 <= a.size &&
                abs(a.y-b.y) > a.size && abs(a.x-b.x)*4 <= a.size }
        }
    }
}
