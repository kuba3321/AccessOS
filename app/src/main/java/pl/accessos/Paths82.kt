package pl.accessos

import java.security.MessageDigest

/** Only the caller owns consent, session lifetime and independently verified outcomes.
 * The encrypted store receives bounded aggregates. No command can be recovered from them. */
internal object Paths82 {
    private const val DAY = 86_400_000L
    private const val LIMIT = 30
    private val digest = Regex("[0-9a-f]{64}")
    private val nonce = Regex("[0-9a-f]{32}")
    private val node = Regex("n[0-9]{2,3}")
    private val scroll = setOf("up","down","left","right")
    private val scrollers = setOf("ListView","GridView","RecyclerView","ScrollView","HorizontalScrollView","ViewPager","View")
    private val roles = scrollers + setOf("Tab","TabWidget","TabLayout","TextView","TextClock","Chronometer",
        "LinearLayout","FrameLayout","RelativeLayout","ImageView","Button","ImageButton")
    private val flags = setOf("focused","heading","selected")
    private val motions = Motion63.entries.associateBy { it.name.lowercase() }

    private fun hash(input: String): String {
        val hex = "0123456789abcdef"
        return buildString(64) {
            for (byte in MessageDigest.getInstance("SHA-256").digest(input.toByteArray())) {
                append(hex[byte.toInt() ushr 4 and 15])
                append(hex[byte.toInt() and 15])
            }
        }
    }

    fun scope(grant: Grant61): String = with(grant) {
        val scheme = if (network) "public94/1" else "paths82/1"
        hash("$scheme/${pkg.length}:$pkg/${signer.length}:$signer/$version/$mode/$network/$autoTabs")
    }

    // IDs only resolve parent links in RAM. Sibling order and ephemeral focus do not enter the key.
    private class Page(val shape: String, val moves: Map<Move60,String>, val parents: Map<String,String>)

    private fun page(grant: Grant61, view: View60, networkApproved: Boolean): Page? {
        if (grant.network && (!networkApproved || !PublicLearning94.safe(grant, view))) return null
        if (!grant.allows("up") || grant.pkg != view.pkg || grant.signer.isBlank() ||
            grant.version < 0 || view.items.size !in 1..160 || !Mask62.allowed(view) ||
            Disclosure62.restricted(view).isNotEmpty()) return null
        val nodes = view.items.associateBy { it.id }
        if (nodes.size != view.items.size || nodes.keys.any { !node.matches(it) }) return null
        val parents = mutableMapOf<String,String>()
        val labels = mutableMapOf<String,String>()
        for (i in view.items) {
            if (i.role !in roles || i.slider != null || i.editable || i.emptyEditor || i.searchField ||
                i.editorText != null || i.editorHint != null || i.verifiedWrite ||
                i.ops.any { it !in scroll && it != "click" } || i.ops.distinct().size != i.ops.size ||
                Visual61.risky(i.text+" "+i.state)) return null
            val state = i.state.split(' ').filter(String::isNotEmpty)
            val parent = state.firstOrNull()?.takeIf { it.startsWith("parent=") }?.removePrefix("parent=")
            if (parent != null) {
                if (parent !in nodes) return null
                parents[i.id] = parent
            }
            val tags = if (parent == null) state else state.drop(1)
            if (tags.any { it !in flags } || (i.role == "Tab") != (i.verifiedTab xor i.externalTab) ||
                i.verifiedTab && i.externalTab) return null
            // Public visits retain just the hierarchy of roles, plus the single verified motion.
            labels[i.id] = if (grant.network) i.role else listOf(i.role,i.verifiedTab,i.externalTab,
                "selected" in tags, "heading" in tags,i.ops.sorted()).joinToString("/")
        }
        val children = nodes.keys.groupBy { parents[it] }
        fun tree(id: String): String = labels.getValue(id) +
            children[id].orEmpty().map(::tree).sorted().joinToString(",", "(", ")")
        val branches = mutableMapOf<String,String>()
        for (item in view.items) {
            val path = mutableListOf(item.role)
            var cursor = item.id
            while (true) {
                cursor = parents[cursor] ?: break
                if (path.size > 32) return null
                path += nodes.getValue(cursor).role
            }
            branches[item.id] = path.joinToString("/")
        }
        val shape = hash("page1/" + children[null].orEmpty().map(::tree).sorted().joinToString(","))
        val tabs = view.items.filter { it.role == "Tab" }
        val selected = Navigation61.selected(view)
        // Android exposes parent links only to visible nodes. Do not recover missing links from coordinates.
        val tabShapes = tabs.associate { it.id to tree(it.id) }
        val singleStrip = selected != null && tabs.size in 2..16 &&
            tabs.all { it.verifiedTab == selected.verifiedTab && parents[it.id] == parents[selected.id] &&
                it.text.isNotBlank() && (it == selected || (it.ops == listOf("click") && "selected" !in it.state.split(' '))) } &&
            tabs.map { it.text.trim().lowercase() }.distinct().size == tabs.size
        val moves = mutableMapOf<Move60,String>()
        for (item in view.items) for (op in item.ops) {
            if (op == "click") {
                if (!singleStrip || item.role != "Tab" || item == selected || !Guard60.distinct(view,item)) continue
            } else if (item.role !in scrollers || item.ops.any { it !in scroll }) continue
            val branch = if (op == "click") tabShapes else branches
            val target = branch.getValue(item.id)
            if (view.items.count { op in it.ops && branch[it.id] == target } != 1 ||
                Guard60.classify(item,op,grant,view) != Decision60.AUTO) continue
            moves[Move60(op,item.id)] = hash("move1/$shape/$target/$op")
        }
        return Page(shape,moves,parents)
    }

    // Keep parent links only for the current local observation. The learned keys
    // still contain no labels, Android IDs, coordinates or list positions.
    fun index105(grant: Grant61, view: View60): ScreenIndex105? {
        if (view.items.any { it.role == "ScrollView" } && view.items.any { it.role == "View" })
            return ScreenIndex105.rows106(grant,view)
        if (!PublicLearning94.safeDiscovery105(grant,view)) return null
        val page = page(grant,view,false) ?: return null
        return ScreenIndex105.read(view,page.parents,page.moves.keys)
    }

    fun structure(grant: Grant61, view: View60, networkApproved: Boolean = false): String? =
        page(grant,view,networkApproved)?.shape
    fun motion(grant: Grant61, view: View60, move: Move60, networkApproved: Boolean = false): String? =
        page(grant,view,networkApproved)?.moves?.get(move)

    // One row per source and movement. A conflict starts confirmation afresh.
    private data class Row(val move: String, val end: String, val success: Boolean, val session: String,
        val confirmed: Boolean, val at: Long) {
        fun live(now: Long) = now >= at && now - at < (if (success) 30 else 7) * DAY
        val score get() = if (!confirmed) 0 else if (success) -1 else 1
    }
    private data class Store(val scope: String, val rows: List<Row>) {
        fun encode(): ByteArray {
            if (rows.isEmpty()) return byteArrayOf()
            return buildString {
                append("82a|$scope")
                rows.takeLast(LIMIT).forEach {
                    append("\n${it.move}|${it.end}|${it.success}|${it.session}|${it.confirmed}|${it.at}")
                }
                append('!')
            }.toByteArray()
        }
    }

    private fun decode(data: ByteArray): Store? {
        if (data.size !in 1..8192) return null
        if (data.last() != '!'.code.toByte()) return null
        val lines = data.decodeToString(endIndex=data.lastIndex).split('\n')
        val scope = lines.first().removePrefix("82a|")
        if (lines.size !in 2..LIMIT+1 || !lines.first().startsWith("82a|") || !digest.matches(scope)) return null
        val rows = lines.drop(1).map { line ->
            val f = line.split('|')
            if (f.size != 6 || !digest.matches(f[0]) || !digest.matches(f[1]) || !nonce.matches(f[3])) return null
            Row(f[0],f[1],f[2].toBooleanStrictOrNull() ?: return null,f[3],
                f[4].toBooleanStrictOrNull() ?: return null,f[5].toLongOrNull()?.takeIf { it >= 0 } ?: return null)
        }
        if (rows.map { it.move }.distinct().size != rows.size) return null
        return Store(scope,rows)
    }

    fun count(data: ByteArray): Int = decode(data)?.rows?.size ?: 0

    fun prune(data: ByteArray, now: Long): ByteArray {
        val store = decode(data) ?: return byteArrayOf()
        return store.copy(rows=store.rows.filter { it.live(now) }).encode()
    }

    fun learn(data: ByteArray, grant: Grant61, before: View60, move: Move60, after: View60,
              success: Boolean, session: String, now: Long, networkApproved: Boolean = false): ByteArray {
        if (now < 0 || !nonce.matches(session) || before.window != after.window || after.revision < before.revision) return data
        if (grant.network && (!networkApproved || !success ||
                !PublicLearning94.verified(grant, before, after, move))) return data
        val source = page(grant,before,networkApproved) ?: return data
        val key = source.moves[move] ?: return data
        val end = structure(grant,after,networkApproved) ?: return data
        if (!success && end != source.shape) return data
        if (move.op == "click") {
            val expected = if (success) before.items.single { it.id == move.id } else Navigation61.selected(before)
            if (expected == null || Navigation61.selected(after)?.text != expected.text) return data
        }
        val scope = scope(grant)
        val store = if (data.isEmpty()) Store(scope,emptyList()) else decode(data) ?: return data
        if (store.scope != scope || store.rows.any { it.at > now }) return data
        val rows = store.rows.filter { it.live(now) }
        val stamp = hash("$scope/$key/$session").take(32)
        val previous = rows.singleOrNull { it.move == key }
        val agrees = previous != null && previous.end == end && previous.success == success
        if (agrees && previous?.session == stamp) return data
        val row = Row(key,end,success,stamp,agrees,now)
        return Store(scope,rows.filterNot { it.move == key } + row).encode()
    }

    private fun evidence(data: ByteArray, grant: Grant61, view: View60, choices: List<Move60>, now: Long, networkApproved: Boolean = false): Map<Move60,Row?> {
        val store = decode(data) ?: return emptyMap()
        if (store.scope != scope(grant) || store.rows.any { it.at > now }) return emptyMap()
        val moves = page(grant,view,networkApproved)?.moves ?: return emptyMap()
        val rows = store.rows.filter { it.live(now) }.associateBy { it.move }
        return choices.filter { it in moves }.associateWith { rows[moves.getValue(it)] }
    }

    fun score(data: ByteArray, grant: Grant61, view: View60, choices: List<Move60>, now: Long): Map<Move60,Int> =
        evidence(data,grant,view,choices,now).mapNotNull { (move,row) -> row?.let { move to it.score } }.toMap()

    fun destination(data:ByteArray,grant:Grant61,view:View60,move:Move60,now:Long):String? =
        evidence(data,grant,view,listOf(move),now)[move]?.takeIf{it.confirmed && it.success}?.end

    fun known(data: ByteArray, grant: Grant61, view: View60, choices: List<Move60>, now: Long, networkApproved: Boolean = false): Set<String> =
        evidence(data,grant,view,choices,now,networkApproved).filterValues { it != null }.keys.mapTo(mutableSetOf()) { it.id }

    fun hints(data: ByteArray, grant: Grant61, view: View60, choices: List<Move60>, now: Long): List<Move60> {
        val rows = evidence(data,grant,view,choices,now)
        if (rows.isEmpty()) return choices
        // The Learning63 slot belongs only to the current offer. Keep unrelated entries in place.
        val ways = choices.mapIndexedNotNull { index, move ->
            if (move in rows) Way63(motions.getValue(move.op),index) else null
        }
        val learning = Learning63 { options ->
            options.choices.sortedBy { rows[choices[it.slot]]?.score ?: 0 }
        }
        val order = learning.rank(Options63(0,emptyList(),ways))
        return choices.toMutableList().apply {
            ways.zip(order).forEach { (slot,source) -> this[slot.slot] = choices[source.slot] }
        }
    }
}
