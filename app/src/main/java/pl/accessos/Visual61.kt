package pl.accessos

import java.text.Normalizer

internal enum class VisualEffect61 { INVALID, UNCHANGED, REGION_CHANGED }
internal data class Stroke61(val x: Int, val y: Int, val endX: Int, val endY: Int)

/** A visual proposal is untrusted. Never turn its OCR text into an Android action. */
internal object Visual61 {
    private val verbs = mapOf("tap" to "Dotknąć", "swipe_up" to "Przesunąć palcem w górę",
        "swipe_down" to "Przesunąć palcem w dół", "swipe_left" to "Przesunąć palcem w lewo",
        "swipe_right" to "Przesunąć palcem w prawo")
    private val highRisk = Regex(
        """(?i)kup|platn|zaplac|przelew|transakc|subskry|usun|wyslij|udostepni|pozwol|uprawnien|""" +
        """autoryz|haslo|zalog|wylog|akceptuj|zgadzam|zatwierdz|potwierdz|confirm|accept|agree|subscribe|""" +
        """checkout|transfer|permission|sign out|log out|zamow|download|pobierz|odblokuj|unlock""")
    private val marks = Regex("""\p{M}+""")
    private fun risky(text: String): Boolean {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
        val folded = Normalizer.normalize(normalized.lowercase().replace('ł', 'l'), Normalizer.Form.NFD)
            .replace(marks, "")
        return Guard60.blockedLabel(normalized) || highRisk.containsMatchIn(folded)
    }

    private fun valid(view: View60, move: Move60): Boolean {
        val box = move.box ?: return false
        return !view.dialog && view.pkg.isNotBlank() && view.window >= 0 &&
            view.width in 1..16384 && view.height in 1..16384 && view.width.toLong() * view.height <= 8_000_000 &&
            Guard60.safe(view) && move.id.isEmpty() && Ground60.safeLabel(move.value) &&
            HandsPolicy60.clear(box, Box60(0, 0, view.width, view.height), emptyList())
    }

    fun read(view: View60, move: Move60): Pair<String, Boolean>? {
        if (move.op != "read_image" || move.value.length > 180 || !valid(view, move)) return null
        val box = move.box ?: return null
        val item = Ground60.reading(view, move.value, box) ?: return null
        if (item.role != "ocr") return move.value to true
        return ("Odczytuję z obrazu. Mogę się mylić. " + item.text) to false
    }

    fun question(view: View60, move: Move60): String? {
        val verb = verbs[move.op] ?: return null
        val box = move.box ?: return null
        if (!valid(view, move) || move.value.length > 96 || risky(move.value) ||
            !Ground60.unmapped(view, box)) return null
        val width = box.right - box.left
        val height = box.bottom - box.top
        val unit = minOf(view.width, view.height)
        val margin = maxOf(1, unit / 40)
        if (box.left < margin || box.top < margin || box.right > view.width - margin ||
            box.bottom > view.height - margin || minOf(width, height) < maxOf(3, unit / 60) ||
            width * height > view.width * view.height / (if (move.op == "tap") 4 else 2)) return null
        if (move.op != "tap") {
            val axis = if (move.op in listOf("swipe_left", "swipe_right")) width else height
            if (axis < maxOf(8, unit / 8)) return null
        }
        // Reject controls with unsupported actions, nested scrollers and conflicting labels.
        // No node is required. One unambiguous passive caption within the region is allowed.
        var caption = false
        for (item in view.items) {
            val b = item.box
            val touches = b.left < box.right && b.right > box.left && b.top < box.bottom && b.bottom > box.top
            val same = item.text.trim().equals(move.value.trim(), true)
            if (!touches) {
                if (same) return null
                continue
            }
            if (caption || !same || item.ops.isNotEmpty() || item.role == "ocr" ||
                item.state.isNotBlank() || !HandsPolicy60.clear(b, box, emptyList())) return null
            caption = true
        }
        return "Na obrazie rozpoznaję „" + move.value + "”. Mogę się mylić. $verb w tym miejscu?"
    }

    private fun Photo60.intact() = capturedAt > 0 && rawStamp.length == 44 &&
        jpeg.size in 1..240_000 && stamp == Ground60.stamp(jpeg)

    // Strict check immediately before a gesture. A moving clock can veto a gesture.
    fun plan(before: Photo60, latest: Photo60, fresh: View60, m: Move60,
        area: Box60, blocked: List<Box60>, inner: Box60, now: Long, granted: Boolean): Stroke61? {
        if (!granted || fresh != latest.view || fresh != before.view || question(fresh, m) == null ||
            !before.intact() || !latest.intact() || latest.capturedAt <= before.capturedAt ||
            now - latest.capturedAt !in 0L..2500L || now - before.capturedAt !in 1L..60_000L ||
            before.rawStamp != latest.rawStamp || !before.jpeg.contentEquals(latest.jpeg)) return null
        val b = m.box ?: return null
        if (!HandsPolicy60.clear(b, area, blocked, inner)) return null
        val x = (b.left + b.right) / 2
        val y = (b.top + b.bottom) / 2
        val dx = (b.right - b.left) / 3
        val dy = (b.bottom - b.top) / 3
        return when (m.op) {
            "tap" -> Stroke61(x, y, x, y)
            "swipe_left" -> Stroke61(x + dx, y, x - dx, y)
            "swipe_right" -> Stroke61(x - dx, y, x + dx, y)
            "swipe_up" -> Stroke61(x, y + dy, x, y - dy)
            "swipe_down" -> Stroke61(x, y - dy, x, y + dy)
            else -> null
        }
    }

    // Only the planner can check the next observation against the original goal.
    fun effect(before: Photo60, after: Photo60, m: Move60): VisualEffect61 {
        val b = m.box ?: return VisualEffect61.INVALID
        if (question(before.view, m) == null || !Guard60.safe(after.view) ||
            !before.intact() || !after.intact() || after.capturedAt <= before.capturedAt) return VisualEffect61.INVALID
        return when (Ground60.sameCrop(before, after, b)) {
            null -> VisualEffect61.INVALID
            true -> VisualEffect61.UNCHANGED
            false -> if (before.rawStamp != after.rawStamp) VisualEffect61.REGION_CHANGED else VisualEffect61.INVALID
        }
    }
}
