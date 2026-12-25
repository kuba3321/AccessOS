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
    fun risky(text: String): Boolean {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC).replace(Regex("""\p{Cf}"""), "")
        val folded = Normalizer.normalize(normalized.lowercase().replace('ł', 'l'), Normalizer.Form.NFD)
            .replace(marks, "")
        return Guard60.blockedLabel(normalized) || highRisk.containsMatchIn(folded)
    }

    private fun valid(view: View60, move: Move60): Boolean {
        val box = move.box ?: return false
        return !view.dialog && view.pkg.isNotBlank() && view.window >= 0 &&
            view.width in 1..16384 && view.height in 1..16384 && view.width.toLong() * view.height <= 8_000_000 &&
            Guard60.safe(view) && move.id.isEmpty() && Ground60.safeLabel(move.value) &&
            Mask62.clear(view, box)
    }

    fun read(view: View60, move: Move60): Pair<String, Boolean>? {
        if (move.op != "read_image" || move.value.length > 180 || !valid(view, move)) return null
        val box = move.box ?: return null
        val item = Ground60.reading(view, move.value, box) ?: return null
        if (item.role != "ocr") return move.value to true
        return ("Odczytuję z obrazu. Mogę się mylić. " + item.text) to false
    }

    // A native unlabelled button gets a local one-shot confirmation. Its
    // visual description never substitutes for the node in performAction.
    fun iconQuestion(view: View60, move: Move60): String? {
        if (move.op != "tap" || !valid(view, move) || move.value.length !in 1..72 ||
            risky(move.value) || Mask62.risk(move.value)) return null
        val b = move.box ?: return null
        val hit = Ground60.match(view, b) ?: return null
        if (hit.role !in setOf("ImageButton","ImageView","Button","View") || hit.text.isNotBlank() ||
            hit.ops != listOf("click") || hit.slider != null || hit.editable || hit.verifiedTab || hit.externalTab ||
            hit.state.split(' ').any{it.isNotBlank() && !it.startsWith("parent=")} ||
            !HandsPolicy60.clear(b, hit.box, emptyList())) return null
        fun area(x: Box60) = (x.right - x.left).toLong() * (x.bottom - x.top)
        if (area(hit.box) * 6 > view.width.toLong() * view.height || area(b) * 8 < area(hit.box)) return null
        if (view.items.any { it != hit && it.text.isNotBlank() &&
                !HandsPolicy60.clear(hit.box, Box60(0,0,view.width,view.height), listOf(it.box)) }) return null
        return "Przycisk nie ma podpisu. Na obrazie rozpoznaję „" + move.value + "”. Mogę się mylić. Nacisnąć?"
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

    // A description inferred only from pixels needs the entire context, including
    // regions removed from the JPEG. Only the local process sees rawStamp.
    fun validThrough(before: Photo60, latest: Photo60): Long? {
        if (before.view != latest.view || !before.intact() || !latest.intact() ||
            !Pixel63.valid(before) || before.blocked63 != latest.blocked63 ||
            latest.capturedAt - before.capturedAt !in 1L..60_000L ||
            before.rawStamp != latest.rawStamp || !before.jpeg.contentEquals(latest.jpeg)) return null
        return minOf(before.capturedAt + 60_000L, latest.capturedAt + 2_500L)
    }

    // Strict check immediately before a gesture. A moving clock can veto a gesture.
    fun plan(before: Photo60, latest: Photo60, fresh: View60, m: Move60,
        area: Box60, blocked: List<Box60>, inner: Box60, now: Long, granted: Boolean): Stroke61? {
        if (!granted || fresh != latest.view || fresh != before.view ||
            (if(m.op=="drag_slider") Shape63.question(fresh,m) else question(fresh,m)) == null ||
            now !in latest.capturedAt..(validThrough(before, latest) ?: return null)) return null
        val b = m.box ?: return null
        if (!Pixel63.clear(before, b) || !Pixel63.clear(latest, b) ||
            !HandsPolicy60.clear(b, area, blocked, inner)) return null
        if(m.op=="drag_slider")return Shape63.stroke(fresh,m)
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
        // A slider still needs independent evidence of thumb motion. Only compare the crop here.
        if (m.op != "drag_slider" && question(before.view, m) == null) {
            val icon = Ground60.match(before.view, b) ?: return VisualEffect61.INVALID
            if (iconQuestion(before.view, m) == null || !Pixel63.clear(before, icon.box) ||
                !Pixel63.clear(after, icon.box)) return VisualEffect61.INVALID
        }
        if (!Guard60.safe(after.view) ||
            !before.intact() || !after.intact() || after.capturedAt <= before.capturedAt) return VisualEffect61.INVALID
        return when (Ground60.sameCrop(before, after, b)) {
            null -> VisualEffect61.INVALID
            true -> VisualEffect61.UNCHANGED
            false -> if (before.rawStamp != after.rawStamp) VisualEffect61.REGION_CHANGED else VisualEffect61.INVALID
        }
    }
}
