package pl.accessos

/** Source-pixel zones are local to the capture, never part of a remote command. */
internal object Pixel63 {
    const val MAX_ZONES = 96

    private fun mask(photo: Photo60) = Mask62.plan(photo.view)?.withPixels(photo.blocked63)
    fun valid(photo: Photo60) = mask(photo) != null
    fun clear(photo: Photo60, box: Box60) = mask(photo)?.clear(box) == true

    // Include every original pixel. Matching the JPEG or
    // observing the same Android revision alone cannot attest a web surface.
    fun matches149(before: Photo60, fresh: Photo60, now: () -> Long): Boolean {
        val until = Visual61.validThrough(before, fresh) ?: return false
        return now() in fresh.capturedAt..until
    }

    fun exposed(photo: Photo60): List<Item60> {
        val mask = mask(photo) ?: return emptyList()
        val visible = Disclosure62.exposed(photo.view)
        val copies = copies(photo.view, photo.blocked63)
        return visible.filter { mask.clear(it.box) && it.box !in copies }
    }

    // Mark overlapped sources only in a local copy for the existing sibling
    // filter. Never change the actual role, label, operations or on-device view.
    internal fun copies(view: View60, zones: List<Box60>): List<Box60> {
        if (zones.isEmpty()) return emptyList()
        val screen = Box60(0, 0, view.width, view.height)
        val tagged = view.copy(items = view.items.map {
            if (HandsPolicy60.clear(it.box, screen, zones)) it else it.copy(state = it.state + " masked")
        })
        return Disclosure62.restricted(tagged).map { it.box }
            .filter { HandsPolicy60.clear(it, screen, zones) }.distinct()
    }

    data class Prepared(val raw: String, val zones: List<Box60>)

    // At high DPI several contours can describe the same band. Count the
    // exact rectangular union, never drop pixels or fill a gap between bands.
    internal fun addZone149(zones: MutableList<Box60>, area: Box60) {
        var merged = area
        var i = 0
        while (i < zones.size) {
            val old = zones[i]
            if (HandsPolicy60.clear(merged,old,emptyList())) return
            if (HandsPolicy60.clear(old,merged,emptyList())) {
                zones.removeAt(i)
                continue
            }
            val row = old.top == merged.top && old.bottom == merged.bottom &&
                old.left <= merged.right && old.right >= merged.left
            val column = old.left == merged.left && old.right == merged.right &&
                old.top <= merged.bottom && old.bottom >= merged.top
            if (!row && !column) {
                i++
                continue
            }
            merged = Box60(minOf(old.left,merged.left),minOf(old.top,merged.top),
                maxOf(old.right,merged.right),maxOf(old.bottom,merged.bottom))
            zones.removeAt(i)
            i = 0
        }
        zones += merged
    }

    // Only the owner of the source bitmap can read it. This stage neither
    // alters pixels nor authorises export: local OCR and live consent follow.
    fun whole171(view: View60, read: (Int, IntArray) -> Unit,
                 qaFailure: ((CaptureFailure106) -> Unit)? = null): Prepared? {
        fun refused(reason: CaptureFailure106): Prepared? {
            if (BuildConfig.BUILD_TYPE == "mobileQa") qaFailure?.invoke(reason)
            return null
        }
        if (view.items.size > 160 || view.omitted161.size > 1) return refused(CaptureFailure106.TREE_MASK)
        val source = view.copy(items = view.items.map { it.copy(ops = it.ops.toList()) },
            omitted161 = view.omitted161.toList())
        if (!Mask62.whole171(source)) return refused(CaptureFailure106.TREE_MASK)
        val scan = Pixel63Scan.whole171(view.width, view.height)
        return try {
            val raw = Ground60.rawStamp(view.width, view.height, afterHash = scan::observe) { y, row ->
                // Clear only the scratch row: any incomplete read leaves alpha
                // zero and must fail even if the previous row was opaque.
                row.fill(0)
                read(y, row)
            }
            val zones = scan.zones() ?: return refused(scan.refusal)
            if (zones.isNotEmpty()) return refused(CaptureFailure106.PIXEL_MASK)
            if (view != source) return refused(CaptureFailure106.TREE_MASK)
            // Only local geometry travels with the frame. The scan and
            // fingerprint include every source pixel, including the gap.
            Prepared(raw, source.omitted161)
        } catch (_: RuntimeException) {
            refused(CaptureFailure106.BITMAP)
        } finally {
            scan.erase()
        }
    }
}
