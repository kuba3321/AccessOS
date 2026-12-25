package pl.accessos

/** Source-pixel zones are local to the capture, never part of a remote command. */
internal object Pixel63 {
    const val MAX_ZONES = 96

    private fun mask(photo: Photo60) = Mask62.plan(photo.view)?.withPixels(photo.blocked63)
    fun valid(photo: Photo60) = mask(photo) != null
    fun clear(photo: Photo60, box: Box60) = mask(photo)?.clear(box) == true

    fun exposed(photo: Photo60): List<Item60> {
        val mask = mask(photo) ?: return emptyList()
        val visible = Disclosure62.exposed(photo.view)
        val copies = copies(photo.view, photo.blocked63)
        return visible.filter { mask.clear(it.box) && it.box !in copies }
    }

    // Mark overlapped sources only in a local copy for the existing sibling
    // filter. Never change the actual role, label, operations or on-device view.
    private fun copies(view: View60, zones: List<Box60>): List<Box60> {
        if (zones.isEmpty()) return emptyList()
        val screen = Box60(0, 0, view.width, view.height)
        val tagged = view.copy(items = view.items.map {
            if (HandsPolicy60.clear(it.box, screen, zones)) it else it.copy(state = it.state + " masked")
        })
        return Disclosure62.restricted(tagged).map { it.box }
            .filter { HandsPolicy60.clear(it, screen, zones) }.distinct()
    }

    data class Prepared(val raw: String, val zones: List<Box60>)

    fun prepare(view: View60, read: (Int, IntArray) -> Unit, write: (Int, IntArray) -> Unit): Prepared? {
        val tree = Mask62.plan(view) ?: return null
        // The private bitmap is owned by a single encoder. Discover entire patterns before
        // mutating any row, since the last row can invalidate or cover the first one.
        val scan = Pixel63Scan(view.width, view.height)
        val raw: String
        val zones: List<Box60>
        try {
            raw = Ground60.rawStamp(view.width, view.height, afterHash = scan::observe, read = read)
            val detected = scan.zones() ?: return null
            zones = detected + copies(view, detected)
        } finally { scan.erase() }
        val mask = tree.withPixels(zones) ?: return null
        val row = IntArray(view.width)
        try {
            for (y in 0 until view.height) if (mask.covers(y)) {
                read(y, row)
                if (!mask.redact(y, row)) return null
                write(y, row)
            }
        } finally { row.fill(0) }
        return Prepared(raw, zones)
    }
}
