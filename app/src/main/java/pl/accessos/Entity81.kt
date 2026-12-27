package pl.accessos

import java.text.Normalizer

// Never put the query, records or local identifiers in an error message.
internal class Ambiguous81 : IllegalStateException()
internal class Expired81 : IllegalStateException()
internal class Conflict81 : IllegalStateException()

/** Local reference candidates only. An entry cannot verify an action, grant access or supply a live measurement. */
internal object Entity81 {
    private val kinds = setOf("person", "place", "device", "fact")
    private val id = Regex("[a-f0-9]{32}")
    private val controls = Regex("""[\p{Cc}\p{Cf}\p{Cs}\p{Zl}\p{Zp}]""")
    private val spaces = Regex("""\p{Zs}+""")
    private val marks = Regex("""\p{M}+""")
    private val word = Regex("""[\p{L}\p{N}]+""")

    private fun canonical(value: String) = Normalizer.normalize(value, Normalizer.Form.NFD)
        .lowercase().trim().replace(spaces, " ")
    private fun key(value: String) = canonical(value).replace(marks, "").replace('ł', 'l')

    private fun selector(value: String, limit: Int): String {
        require(value.length in 1..limit && !controls.containsMatchIn(value))
        return key(value).also { require(word.containsMatchIn(it)) }
    }

    private fun words(key: String) = word.findAll(key).map { it.value }.toSet()
    private fun Entry80.names() = (aliases + name).map(::key)
    private fun Entry80.live(now: Long) = now >= changedAt && (expiresAt == 0L || now < expiresAt)
    private fun Entry80.scope() = canonical(name) to related.toSet()

    // Each phrase is an alternative description. All its words must occur together
    // in a single name or alias, optionally supplemented by that entry's own detail.
    private fun Entry80.rank(phrases: Map<String, Set<String>>): Int {
        if (phrases.isEmpty()) return 1
        val names = names()
        if (names.any { it in phrases }) return 3
        val labels = names.map(::words)
        if (labels.any { label -> phrases.values.any(label::containsAll) }) return 2
        val extra = words(key(detail))
        return if (labels.any { label -> phrases.values.any((label + extra)::containsAll) }) 1 else 0
    }

    fun find(snapshot: Snapshot80, kind: String, terms: List<String>, related: String, now: Long): List<Entry80> {
        require(kind == "any" || kind in kinds)
        require(terms.size <= 4 && (terms.isNotEmpty() || related.isNotEmpty()))
        val phrases = terms.map { selector(it, 36) }.associateWith(::words)
        val link = related.takeIf { it.isNotEmpty() }?.let { selector(it, 48) }
        if (!snapshot.personal) return emptyList()
        val entries = snapshot.entries
        if (entries.distinctBy { it.id }.size != entries.size ||
            entries.any { !id.matches(it.id) || it.version < 1 || it.kind !in kinds }) throw Conflict81()

        // Resolve the other end independently. Seeing just one device with the requested
        // feature cannot disambiguate two places sharing an alias.
        val target = link?.let { label ->
            val matches = entries.filter { e -> e.kind != "fact" && label in e.names() }
            if (matches.isEmpty()) return emptyList()
            val active = matches.filter { e -> e.live(now) }
            if (active.isEmpty()) throw Expired81()
            if (active.size > 1) throw Ambiguous81()
            active.single().id
        }

        val ranked = mutableListOf<Pair<Entry80, Int>>()
        var expired = false
        var left = 64 * 1024
        for (entry in entries) {
            if (kind != "any" && entry.kind != kind) continue
            if (target != null && (entry.id == target || target !in entry.related)) continue
            val score = entry.rank(phrases)
            if (score == 0) continue
            if (!entry.live(now)) {
                expired = true
                continue
            }
            // Never truncate an ambiguous result into a plausible unique match.
            left -= MemoryRows94.size(entry)
            if (ranked.size == 64 || left < 0) throw Ambiguous81()
            ranked.add(entry to score)
        }
        if (expired && ranked.isEmpty()) throw Expired81()
        val candidates = ranked.sortedByDescending { it.second }.map { it.first }

        // A model-provided term may mention just one of two contradictory values.
        // Look for conflicts in the full live scope before returning either one.
        val facts = candidates.filter { it.kind == "fact" }
        if (facts.isNotEmpty()) {
            val scope = entries.filter { it.kind == "fact" && it.live(now) }.groupBy { it.scope() }
            if (facts.any { fact -> scope.getValue(fact.scope()).any { it.detail != fact.detail } }) throw Conflict81()
        }
        return candidates
    }
}
