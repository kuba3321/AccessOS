package pl.accessos

import java.text.Normalizer

/** An extra filter for explicit visits in the account-free pilot. Registry61 still owns the grant. */
internal object PublicLearning94 {
    private val node = Regex("n[0-9]{2,3}")
    private val listRoles = setOf("ListView", "RecyclerView")
    private val passive = setOf("TextView", "LinearLayout", "FrameLayout", "RelativeLayout", "TabLayout", "TabWidget")
    private val account = Regex("""profil|uzytkownik|account|konto|moje dane|rejestrac|sign.?up|register|logout|signout|wylog|zalog|logowan|user.?name|password|tozsamosc|identity""")
    private val accent = Regex("""\p{M}+""")
    private val label = Regex("""[\p{L}][\p{L}\p{M} -]{0,63}""")

    fun eligible(g: Grant61) = if (!g.network) g.mode != Access61.READ else
        !g.assisted95 && g.mode == Access61.NAV && g.allows("down") && g.pkg !in Apps60.packages.values &&
            Grant61.eligible(g.pkg, g.label, emptySet())

    fun allows(g: Grant61, explore: Boolean, listOnly: Boolean): Boolean {
        if (!eligible(g) || listOnly && !explore) return false
        if (!g.network) return true
        return explore && (listOnly || g.autoTabs)
    }

    // Pinned system apps can have exceptional grants. Keep the longer visit
    // limited to the ordinary, separately opted-in local navigation profile.
    fun extendedTabs(g:Grant61):Boolean = !g.network && !g.assisted95 && g.mode==Access61.NAV &&
        g.autoTabs && g.signer.isNotBlank() && g.version>=0 && g.pkg !in Apps60.packages.values &&
        Grant61.eligible(g.pkg,g.label,emptySet())

    fun admitted(g: Grant61, state: Snapshot80, key: String, visit: Visit82?, epoch: Long): Boolean =
        state.learning && key in state.paths && eligible(g) &&
            (!g.network || visit != null && visit.grant == g && visit.key == key &&
                visit.epoch == epoch && visit.revision == state.revision && allows(g, visit.explore, visit.listOnly))

    private fun safeText(text: String): Boolean {
        if (text.isEmpty()) return true
        return label.matches(text) && Ground60.safeLabel(text) && publicText(text)
    }

    private fun publicText(text: String): Boolean {
        if (!Guard71.safe(text) || Explore83.riskyTitle(text) || Mask62.risk(text)) return false
        val folded = Normalizer.normalize(text, Normalizer.Form.NFKD).replace(accent, "")
            .lowercase().replace('ł', 'l')
        return !account.containsMatchIn(folded) && !account.containsMatchIn(folded.replace(" ", "").replace("-", ""))
    }

    // A row may combine a title with short measurements. Only a separate
    // alphabetic line can be quoted. The complete label is matched in RAM.
    private val measurement = Regex("""[\p{L}\p{M}0-9 ,.'()·•-]{1,80}""")
    private val decimalUnit = Regex("""(?:[\p{L}\p{M} -]+[•·] *)?[0-9]{1,3}[.,][0-9]{1,5} *\p{L}{1,5}(?: *[•·][\p{L}\p{M} -]+)?""")
    fun title106(text: String): String? {
        if (text.length !in 1..256 || !publicText(text)) return null
        val lines = text.split('\n').map { it.trim(' ') }
        if (lines.size !in 1..10 || lines.any {
                !measurement.matches(it) || !publicText(it) || Mask62.forbidden(it) ||
                    !Ground60.safeLabel(it) && !decimalUnit.matches(it)
            }) return null
        return lines.filter(::safeText).maxByOrNull { it.length }
    }

    fun safe(g: Grant61, view: View60) = safe(g,view,listRoles)

    // The broader container set belongs solely to a local, extended visit.
    // A nested pager may map Android's logical "forward" to a change of page.
    fun safeDiscovery105(g: Grant61, view: View60) = extendedTabs(g) &&
        view.items.none { it.pager105 } && safe(g,view,listRoles + "ScrollView")

    private fun safe(g: Grant61, view: View60, containers: Set<String>): Boolean {
        if (!eligible(g) || view.pkg != g.pkg || g.signer.isBlank() || g.version < 0 ||
            view.revision < 0 || !Mask62.allowed(view) || Disclosure62.restricted(view).isNotEmpty() ||
            view.items.isEmpty() || view.items.distinctBy { it.id }.size != view.items.size) return false
        return view.items.all { i ->
            if (!node.matches(i.id) || i.editable || i.emptyEditor || i.searchField ||
                i.editorHint != null || i.editorText != null || i.verifiedWrite || i.slider != null ||
                !safeText(i.text) || i.verifiedTab || i.externalTab != (i.role == "Tab")) return@all false
            when (i.role) {
                "Tab" -> g.autoTabs && (i.ops.isEmpty() && "selected" in i.state.split(' ') ||
                    PublicAccess62.canSwitch(view, i, g))
                in containers -> i.ops.isNotEmpty() && i.ops.distinct().size == i.ops.size &&
                    i.ops.all { it == "up" || it == "down" }
                in passive -> i.ops.isEmpty()
                else -> false
            }
        }
    }

    // Only the source and immediate follow-up are compared in RAM. No label, label hash,
    // coordinate, row index or generated Android ID contributes to the stored shape.
    private class ListView(val container: Item60, val rows: List<Item60>)
    private fun list(g: Grant61, view: View60): ListView? {
        if (!safe(g, view) || view.items.any { it.pager105 }) return null
        val container = view.items.singleOrNull { it.role in listRoles } ?: return null
        if (container.state.isNotEmpty() || container.text.isNotEmpty()) return null
        val rows = view.items.filter { it != container }.sortedBy { it.box.top }
        if (rows.size !in 3..32 || rows.zipWithNext().any { (a, b) -> a.box.bottom > b.box.top }) return null
        for ((n, row) in rows.withIndex()) {
            if (row.role != "TextView" || row.state != "parent=" + container.id || row.text.isBlank() ||
                !HandsPolicy60.clear(row.box, container.box, emptyList()) ||
                rows.take(n).any { it.text.equals(row.text, ignoreCase = true) }) return null
        }
        return ListView(container, rows)
    }

    fun scroll(g: Grant61, view: View60): Move60? {
        val target = list(g, view)?.container ?: return null
        if (Guard60.classify(target, "down", g, view) != Decision60.AUTO) return null
        return Move60("down", target.id)
    }

    fun scrolled(g: Grant61, before: View60, after: View60, move: Move60): Boolean {
        if (move != scroll(g, before) || after.revision <= before.revision || before.window != after.window ||
            before.width != after.width || before.height != after.height) return false
        val old = list(g, before) ?: return false
        val fresh = list(g, after) ?: return false
        if (old.container.box != fresh.container.box || old.container.role != fresh.container.role) return false
        val first = old.rows.indexOfFirst { it.text == fresh.rows.first().text }
        if (first < 1) return false
        val overlap = old.rows.drop(first)
        if (overlap.size < 2 || overlap.size >= fresh.rows.size ||
            fresh.rows.drop(overlap.size).any { row -> old.rows.any { it.text == row.text } }) return false
        val delta = overlap.first().box.top - fresh.rows.first().box.top
        return delta > 0 && overlap.indices.all { i ->
            val a = overlap[i]
            val b = fresh.rows[i]
            a.text == b.text && a.box.copy(top = a.box.top - delta, bottom = a.box.bottom - delta) == b.box
        }
    }

    /** Recheck the transition even if the caller reported a successful dispatch. */
    fun verified(g: Grant61, before: View60, after: View60, move: Move60): Boolean {
        if (move.op == "down") return scrolled(g, before, after, move)
        if (move.op != "click") return false
        val check = Explore83(g, networkApproved = true)
        return check.next(before, listOf(move)) == move && check.confirmed(before, after, move)
    }
}
