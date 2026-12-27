package pl.accessos

import java.text.Normalizer

internal enum class VisualEffect61 { INVALID, UNCHANGED, REGION_CHANGED }
internal data class Stroke61(val x: Int, val y: Int, val endX: Int, val endY: Int)

internal fun Photo60.intact() = capturedAt > 0 && rawStamp.length == 44 &&
    jpeg.size in 1..240_000 && stamp == Ground60.stamp(jpeg)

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
        return view.omitted161.isEmpty() && !view.dialog && view.pkg.isNotBlank() && view.window >= 0 &&
            view.width in 1..16384 && view.height in 1..16384 && view.width.toLong() * view.height <= 8_000_000 &&
            Guard60.safe(view) && move.id.isEmpty() && Ground60.safeLabel(move.value) &&
            Mask62.clear(view, box)
    }

    // Apply the same spoken-data boundary to the proposed wording and the
    // locally recognised line. A rejected OCR result may leave the former.
    fun restrictedCaption(text: String): Boolean {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC).replace(Regex("""\p{Zs}+"""), " ")
        return VoicePrivacy96.secret(normalized) || Mask62.risk(normalized)
    }

    fun read(view: View60, move: Move60): Pair<String, Boolean>? {
        if (move.op != "read_image" || move.value.length > 180 || !valid(view, move) ||
            restrictedCaption(move.value)) return null
        val box = move.box ?: return null
        val item = Ground60.reading(view, move.value, box) ?: return null
        if (item.role != "ocr") return move.value to true
        // Control60 can still speak the visual proposal when the isolated
        // recognizer declines. Apply the same gate to that unverified text.
        val caption = Ocr105.caption(item.text) ?: return null
        return ("Odczytuję z obrazu. Mogę się mylić. " + caption) to false
    }

    // A picture describes an area, never a dispatch receipt. Even a matching
    // native label cannot turn the rest of a model's description into proof.
    // The controller rechecks the grant and the complete frame before playback.
    fun readable173(photo:Photo60,box:Box60) = Pixel63.clear(photo,box) ||
        photo.blocked63 == photo.view.omitted161 && Pixel63.valid(photo) && Ground60.citation173(photo.view,box)

    fun hybridRead149(photo: Photo60, move: Move60): String? {
        val box = move.box ?: return null
        if (move != Move60("read_image", value = move.value, box = box, track = move.track)) return null
        val caption = hybridCaption149(photo, move, box) ?: return null
        val place = place149(photo.view, box)
        val track = move.track
        val speech = if (photo.view.omitted161.isNotEmpty() && Partial161.verified173(photo.view)) {
            "Odczytuję z obrazu, mogę się mylić — $place widzę „$caption”."
        } else if (photo.view.omitted161.isNotEmpty()) {
            // Keep the warning and the full caption in one expiring clip.
            "Mogę się mylić, bo część obrazu jest zasłonięta — $place widzę „$caption”."
        } else if (track != null) {
            // Do not echo a model's estimate of a setting alongside measured geometry.
            val position = Shape63.position149(photo.view, box, track) ?: return null
            "Mogę się mylić, ale $place obrazu widzę suwak, skali nie znam — " +
                "według pomiaru na telefonie od lewej do uchwytu jest około $position procent długości toru."
        } else "Mogę się mylić, ale $place obrazu widzę „$caption”."
        return privateChunks(speech).singleOrNull()
    }

    fun hybridChart149(photo: Photo60, move: Move60): String? {
        val box = move.box ?: return null
        val chart = move.chart ?: return null
        if (move != Move60("read_chart", value = move.value, box = box, chart = chart) ||
            move.value.length > 96 || risky(move.value) || hybridCaption149(photo, move, box) == null) return null
        // Only Shape63.measure supplies these relative heights. Never speak the
        // proposed title, axis labels or an interpretation of the underlying data.
        if (!chartHeights149.matches(chart)) return null
        val heights = chart.split(", ")
        if ("100" !in heights) return null
        val values = heights.joinToString(", ") { if (it == "0") "mniej niż jeden" else it }
        val place = place149(photo.view, box)
        val speech = "Mogę się mylić, ale $place obrazu widzę słupki, nie znam skali osi — " +
            "przybliżone wysokości od lewej w procentach najwyższego słupka to $values."
        return privateChunks(speech).singleOrNull()
    }

    private val chartHeights149 = Regex("""(?:100|[1-9]?[0-9])(?:, (?:100|[1-9]?[0-9])){1,11}""")

    private fun hybridCaption149(photo: Photo60, move: Move60, box: Box60): String? {
        val view = photo.view
        // A partial frame supports only a description of its visible region.
        // Require the original omission mask as well as a clear cited box.
        if (view.omitted161.isNotEmpty() && (!view.localOcrVeto || view.items.isNotEmpty() ||
                move.op != "read_image" || move.track != null || !Pixel63.valid(photo))) return null
        if (view.dialog || view.revision < 0 || move.value.length !in 1..180 ||
            box == Box60(0, 0, view.width, view.height) || !photo.intact() || !readable173(photo, box)) return null
        val caption = Ocr105.hybridCaption158(view,move.value) ?: return null
        val normalized = Normalizer.normalize(caption, Normalizer.Form.NFKC)
        val folded = Normalizer.normalize(normalized.lowercase().replace('ł', 'l'), Normalizer.Form.NFD)
            .replace(marks, "")
        if (actionClaim.containsMatchIn(folded)) return null
        if ((!Values96.safeResult(normalized) || !LocalFrame106.publicText(normalized)) &&
            !PublicNumbers149.hybridValue158(view,caption)) return null
        val source = Ground60.reading(view, caption, box,hybrid149=true) ?: return null
        if (source.role != "ocr" && (source !in Pixel63.exposed(photo) || source == Navigation61.selected(view))) return null
        return caption
    }

    // Locate the centre of the cited rectangle independently of the caption.
    private fun place149(view: View60, box: Box60): String {
        fun band(start: Int, end: Int, limit: Int) = (start + end) * 3 / (2 * limit)
        val horizontal = band(box.left, box.right, view.width)
        val vertical = band(box.top, box.bottom, view.height)
        return areas[vertical][horizontal]
    }

    private val areas = listOf(
        listOf("w lewym górnym rogu", "u góry", "w prawym górnym rogu"),
        listOf("po lewej stronie", "na środku", "po prawej stronie"),
        listOf("w lewym dolnym rogu", "u dołu", "w prawym dolnym rogu")
    )
    // Veto reports of completed work in untrusted output only. This check
    // cannot select an action, interpret the user's intent or attest a result.
    private val actionClaim = Regex(
        """\b(?:(?:wykona|zapisa|wysla|wpisa|doda|przekaza|zrealizowa|anulowa)[ln]\p{L}*|""" +
            """(?:zrob|zatwierdz|utworz|zmien|wlacz|wylacz|ustaw|ukoncz|zakoncz|otworz)(?:[iy]l\p{L}*|i?ono)|""" +
            """(?:klikne|nacisne|przesune|usune)l\p{L}*|gotowe|sukces|powiodlo sie|done|completed|success)\b""")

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
        if (gestureTarget(view, move) == null) return null
        return "Na obrazie rozpoznaję „" + move.value + "”. Mogę się mylić. $verb w tym miejscu?"
    }

    // Keep the new pixel gestures distinct from the older tap-to-native
    // contract. Only the local geometry is shared, never its authorisation.
    private fun geometry174(m:Move60) = when (m.op) {
        "tap_image","hold_image" -> m.copy(op="tap")
        else -> m
    }

    private val unsafePrompt174 = Regex(
        """[.!?„”"«»]|\b(?:tak|nie|stop|anuluj|wznow|potwierdz|zgoda|yes|no|cancel|approve|pay|purchase|save|reset)\b""")

    fun proposal174(view:View60, move:Move60):Boolean {
        val box=move.box ?: return false
        val text=move.value
        if (text.length !in 1..96 || text.none(Char::isLetter) || view.localOcrVeto ||
            view.omitted161.isNotEmpty() || !Mask62.whole171(view)) return false
        val folded=Normalizer.normalize(text.lowercase().replace('ł','l'),Normalizer.Form.NFKD).replace(marks,"")
        if (Ocr105.caption(text)!=text || !LocalFrame106.publicText(text) ||
            !Values96.safeResult(text) || !PrivacyText157.safe(text) ||
            actionClaim.containsMatchIn(folded) || unsafePrompt174.containsMatchIn(folded)) return false
        if (move.op=="drag_slider") {
            if (move.percent==null || move.percent !in 1..99 || move.id.isNotEmpty() || move.chart!=null ||
                !valid(view,move) || !Shape63.candidate174(view,box)) return false
            val track=move.track ?: return true // proposal only, before local measurement
            return Shape63.position149(view,box,track)!=null && Shape63.question(view,move)!=null
        }
        return move.op!="tap" && move==Move60(move.op,value=text,box=box) &&
            gestureTarget(view,geometry174(move))!=null
    }

    fun question174(view:View60, move:Move60):String? {
        if (!proposal174(view,move)) return null
        val place=place149(view,move.box ?: return null)
        val action=when(move.op) {
            "tap_image" -> "dotknąć tego miejsca"
            "hold_image" -> "przytrzymać palec w tym miejscu"
            "drag_slider" -> {
                if (move.track==null) return null
                "przesunąć uchwyt na "+move.percent+" procent długości toru od lewej"
            }
            else -> verbs[move.op]?.lowercase() ?: return null
        }
        return privateChunks("Mogę się mylić, ale $place obrazu rozpoznaję „"+move.value+
            "” — czy jeden raz $action?").singleOrNull()
    }

    private fun gestureTarget(view: View60, move: Move60): Box60? {
        val box = move.box ?: return null
        if (move.op !in verbs || !valid(view, move) || move.value.length > 96 || risky(move.value) ||
            !Ground60.unmapped(view, box)) return null
        val width = box.right - box.left
        val height = box.bottom - box.top
        val unit = minOf(view.width, view.height)
        val margin = maxOf(1, unit / 40)
        val minSide = maxOf(3, unit / 60)
        if (box.left < margin || box.top < margin || box.right > view.width - margin ||
            box.bottom > view.height - margin || minOf(width, height) < minSide ||
            width * height > view.width * view.height / (if (move.op == "tap") 4 else 2)) return null
        if (move.op != "tap") {
            val axis = if (move.op in listOf("swipe_left", "swipe_right")) width else height
            if (axis < maxOf(8, unit / 8)) return null
        }
        // Reject controls with unsupported actions, nested scrollers and conflicting labels.
        // No node is required. One unambiguous passive caption within the region is allowed.
        var caption: Box60? = null
        for (item in view.items) {
            val b = item.box
            val touches = b.left < box.right && b.right > box.left && b.top < box.bottom && b.bottom > box.top
            val same = item.text.trim().equals(move.value.trim(), true)
            if (!touches) {
                if (same) return null
                continue
            }
            if (caption != null || !same || item.ops.isNotEmpty() || item.role !in setOf("TextView", "ImageView", "View") ||
                item.state.isNotBlank() || !HandsPolicy60.clear(b, box, emptyList())) return null
            caption = b
        }
        // An off-centre caption is a better tap target than blank space.
        // Swipes still traverse the proposed axis, never a shrunken caption.
        if (move.op != "tap") return box
        val target = caption ?: return box
        return target.takeIf { minOf(it.right - it.left, it.bottom - it.top) >= minSide }
    }

    // A description inferred only from pixels needs the entire context, including
    // regions removed from the JPEG. Only the local process sees rawStamp.
    fun validThrough(before: Photo60, latest: Photo60): Long? =
        regionThrough(before, latest)?.takeIf {
            before.rawStamp == latest.rawStamp && before.jpeg.contentEquals(latest.jpeg)
        }

    // Called on the main thread immediately before AudioTrack.play, after synthesis.
    fun allowStart(until: Long, clock: () -> Long, current: () -> Boolean): Boolean =
        current() && clock() in 0..until

    // A region match also expires, even when unrelated pixels can change.
    fun regionThrough(before: Photo60, latest: Photo60): Long? {
        if (before.view != latest.view || !before.intact() || !latest.intact() ||
            !Pixel63.valid(before) || !Pixel63.valid(latest) || before.blocked63 != latest.blocked63 ||
            before.capturedAt > Long.MAX_VALUE - 60_000L || latest.capturedAt > Long.MAX_VALUE - 2_500L ||
            latest.capturedAt - before.capturedAt !in 1L..60_000L) return null
        return minOf(before.capturedAt + 60_000L, latest.capturedAt + 2_500L)
    }

    // Strict check immediately before a gesture. A moving clock can veto a gesture.
    fun plan(before: Photo60, latest: Photo60, fresh: View60, m: Move60,
        area: Box60, blocked: List<Box60>, inner: Box60, now: Long, granted: Boolean): Stroke61? {
        if (fresh.window162!=null) return null
        return localStroke(before,latest,fresh,m,area,blocked,inner,now,granted)
    }

    fun plan174(before: Photo60, latest: Photo60, fresh: View60, m: Move60,
        area: Box60, blocked: List<Box60>, inner: Box60, now: Long, granted: Boolean): Stroke61? {
        if (!granted || before.blocked63.isNotEmpty() || latest.blocked63.isNotEmpty() ||
            question174(fresh,m)==null) return null
        return localStroke(before,latest,fresh,geometry174(m),area,blocked,inner,now,granted)
    }

    private fun localStroke(before: Photo60, latest: Photo60, fresh: View60, m: Move60,
        area: Box60, blocked: List<Box60>, inner: Box60, now: Long, granted: Boolean): Stroke61? {
        if (!granted || fresh.omitted161.isNotEmpty() || fresh != latest.view || fresh != before.view ||
            area != Box60(0, 0, fresh.width, fresh.height) || !HandsPolicy60.clear(inner, area, emptyList()) ||
            now !in latest.capturedAt..(validThrough(before, latest) ?: return null)) return null
        val proposal = m.box ?: return null
        if (!Pixel63.clear(before, proposal) || !Pixel63.clear(latest, proposal) ||
            !HandsPolicy60.clear(proposal, area, blocked, inner)) return null
        if (m.op == "drag_slider") {
            if (Shape63.question(fresh, m) == null) return null
            return Shape63.stroke(fresh, m)
        }
        val b = gestureTarget(fresh, m) ?: return null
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

    // Use the area actually targeted by plan(). The entire proposal must
    // still be clear on both frames, even if only its caption was tapped.
    fun effectTarget(before: Photo60, after: Photo60, m: Move60): Box60? {
        val box = m.box ?: return null
        if (m.op == "drag_slider") {
            // The same window can now host another page with a similar rail.
            // Control60 independently remeasures the thumb on the new frame.
            return box.takeIf { before.view.items == after.view.items }
        }
        val target = if (m.op=="tap_image" || m.op=="hold_image") {
            if (question174(before.view,m)==null) return null
            gestureTarget(before.view,geometry174(m))
        } else gestureTarget(before.view,m)
        if (target != null) {
            if (target != box && (!Pixel63.clear(before, box) || !Pixel63.clear(after, box))) return null
            return target
        }
        val icon = Ground60.match(before.view, box) ?: return null
        return box.takeIf { iconQuestion(before.view, m) != null &&
            Pixel63.clear(before, icon.box) && Pixel63.clear(after, icon.box) }
    }

    // Only the planner can check the next observation against the original goal.
    fun effect(before: Photo60, after: Photo60, m: Move60): VisualEffect61 {
        if (before.view.revision < 0 || !Guard60.sameObservationWindow(before.view, after.view) ||
            !Guard60.safe(after.view) ||
            !before.intact() || !after.intact() || after.capturedAt <= before.capturedAt) return VisualEffect61.INVALID
        val target = effectTarget(before, after, m) ?: return VisualEffect61.INVALID
        return when (Ground60.sameCrop(before, after, target)) {
            null -> VisualEffect61.INVALID
            true -> VisualEffect61.UNCHANGED
            false -> if (before.rawStamp != after.rawStamp) VisualEffect61.REGION_CHANGED else VisualEffect61.INVALID
        }
    }
}
