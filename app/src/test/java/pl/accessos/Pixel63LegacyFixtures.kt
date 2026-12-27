package pl.accessos

// Historical projection fixtures for JVM-only scanner and geometry tests.
// Neither these writes nor this partial-window policy are available to the app.
internal fun Mask62.redact(y: Int, row: IntArray): Boolean {
    var changed = false
    for (x in row.indices) if (!clear(Box60(x, y, x + 1, y + 1))) {
        row[x] = 0xff000000.toInt()
        changed = true
    }
    return changed
}

// A redacted copy can itself overlap an unrelated label with a distant
// mirror. Each pass covers at least one previously clear node (at most 160).
private fun Pixel63.protectCopies149(view: View60, detected: List<Box60>): List<Box60>? {
    val zones = detected.toMutableList()
    repeat(view.items.size + 1) {
        val more = copies(view,zones)
        if (more.isEmpty()) return zones
        for (box in more) {
            addZone149(zones,box)
            if (zones.size > MAX_ZONES) return null
        }
    }
    return null
}

internal fun Pixel63.prepare(view: View60, read: (Int, IntArray) -> Unit, write: (Int, IntArray) -> Unit,
    qaFailure: ((CaptureFailure106) -> Unit)? = null): Pixel63.Prepared? =
    prepare(view,read,write,false,qaFailure)

internal fun Pixel63.prepare(view: View60, read: (Int, IntArray) -> Unit, write: (Int, IntArray) -> Unit,
    hybrid149: Boolean, qaFailure: ((CaptureFailure106) -> Unit)? = null): Pixel63.Prepared? {
    fun refused(reason: CaptureFailure106): Pixel63.Prepared? {
        if (BuildConfig.BUILD_TYPE == "mobileQa") qaFailure?.invoke(reason)
        return null
    }
    val tree = Mask62.plan(view) ?: return refused(CaptureFailure106.TREE_MASK)
    if (!hybrid149 && view.omitted161.isNotEmpty()) return refused(CaptureFailure106.TREE_MASK)
    val omitted = view.omitted161.toList()
    // The private bitmap is owned by a single encoder. Discover entire patterns before
    // mutating any row, since the last row can invalidate or cover the first one.
    val scan = Pixel63Scan(view.width, view.height, hybrid149)
    val raw: String
    val zones: List<Box60>
    try {
        raw = Ground60.rawStamp(view.width, view.height, afterHash = scan::observe, read = read)
        val detected = scan.zones() ?: return refused(scan.refusal)
        // Keep a separate prefix for the already padded omissions, even
        // when a detected shape overlaps one. Match both on the next frame.
        zones = if (hybrid149) omitted + (protectCopies149(view,detected)
            ?: return refused(CaptureFailure106.PIXEL_MASK)) else detected + copies(view, detected)
    } finally { scan.erase() }
    val mask = tree.withPixels(zones) ?: return refused(CaptureFailure106.PIXEL_MASK)
    val row = IntArray(view.width)
    try {
        for (y in 0 until view.height) if (!mask.clear(Box60(0, y, view.width, y+1))) {
            read(y, row)
            if (!mask.redact(y, row)) return refused(CaptureFailure106.REDACTION)
            write(y, row)
        }
    } finally { row.fill(0) }
    if (omitted != view.omitted161) return refused(CaptureFailure106.TREE_MASK)
    return Pixel63.Prepared(raw, zones)
}
