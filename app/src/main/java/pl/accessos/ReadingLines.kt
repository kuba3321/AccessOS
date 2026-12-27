package pl.accessos

/**
 * A public read-only view can expose individual lines of the very same label.
 * These are citations, never new Android nodes. Keep the original label first,
 * including its position and surrounding text, for ScreenReading60 to recheck.
 */
internal object ReadingLines {
    private val sourceState = Regex("""(?:parent=n[0-9]{2,3} ?)?(?:heading)?""")
    private val forbidden = Regex("""[\p{Cf}\p{Zl}\p{Zp}]""")
    fun project(grant: Grant61, view: View60): View60 {
        if (grant.mode != Access61.READ || grant.network || grant.assisted95 || grant.pkg != view.pkg ||
            view.dialog || view.items.size >= 160 || view.items.none { '\n' in it.text } ||
            !Owner105.eligible(grant) || !Guard60.safe(view) ||
            view.items.any { it.role.endsWith("WebView") || it.editable || it.editorText != null || it.editorHint != null } ||
            Disclosure62.restricted(view).isNotEmpty()) return view

        val parts = mutableListOf<Item60>()
        // Do not let splitting an article crowd out any real node. The same
        // physical rectangle is deliberately retained for evidence, never tapping.
        var left = 900
        val ids = view.items.mapTo(mutableSetOf()) { it.id }
        for (item in view.items) {
            if (item.text.length > 300 || '\n' !in item.text || forbidden.containsMatchIn(item.text) ||
                item.text.any { it.isISOControl() && it!='\n' && it!='\r' } ||
                !sourceState.matches(item.state) || item.role == "ocr" || item.role=="Tab" ||
                item.display104!=null || item.verifiedTab || item.externalTab || item.slider!=null ||
                item.ops.any { it !in setOf("click","long") } || Guard60.privateText(item.text)) continue
            val lines = item.text.lines()
            if (lines.size !in 2..12) continue
            for ((index,raw) in lines.withIndex()) {
                val line = raw.trim()
                if (line.length !in 2..left || line.none { it.isLetter() } ||
                    Guard60.privateText(line) || Mask62.risk(line) || Mask62.forbidden(line)) continue
                if (parts.size>=12 || parts.size+view.items.size>=160) break
                val id = "n"+(900+parts.size)
                if (!ids.add(id)) return view
                parts += Item60(id,line,"TextLine","parent="+item.id+" part="+(index+1)+"/"+lines.size,
                    item.box,emptyList())
                left -= line.length
            }
        }
        if (parts.isEmpty()) return view
        val result = view.copy(items=view.items+parts)
        return if (Guard60.safe(result) && Disclosure62.restricted(result).isEmpty()) result else view
    }
}
