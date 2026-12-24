package pl.accessos

import java.text.Normalizer
import java.util.Locale

// Only the caller can establish the test account, package and visibility of each row.
// These strings are untrusted list descriptions, never commands or action targets.
internal object GmailRows {
    private const val MAX_ROWS = 12
    private const val MAX_TEXT = 2400
    private val unsafe = Regex("""[\p{Cf}\p{Cs}\p{Co}\p{Zl}\p{Zp}\uFFFD]""")
    private val spaces = Regex("""[\p{Zs}\t\n]+""")
    private val accents = Regex("""\p{M}+""")
    private val sensitive = Regex(
        """(?<!\p{L})(?:kod(?:y|u|em|ow|ami)?|codes?|pin|otp|totp|[2m]fa|g[- ]?\d{6})(?!\p{L})|""" +
            """(?<!\p{L})(?:has(?:l|el)|pass(?:word|code|key)|security|bezpieczenstw|z?weryfik|verif|""" +
            """uwierzytelni|authentic|jednorazow|one[ -]?time|log[ -]?in|sign[ -]?in|""" +
            """(?:za|wy)?logowa|(?:za)?loguj|dwuetap|dwuskladnik|tozsamos|recovery|odzysk)"""
    )
    private val link = Regex(
        """(?:[a-z][a-z0-9+.-]*://|www\.|(?:mailto|tel|sms|intent|data):|""" +
            """[\p{L}\p{Nd}][.。][\p{L}]{2,}|(?:\d{1,3}\.){3}\d{1,3})""", RegexOption.IGNORE_CASE
    )
    private val grouped = Regex("""(?<!\S)\S*\p{Nd}(?:[ ()+./\p{Pd}]*\p{Nd}){4,}\S*""")

    fun frame(labels: List<String>): NavFrame? {
        val rows = mutableListOf<NavItem>()
        val seen = mutableSetOf<String>()
        var remaining = MAX_TEXT
        for (raw in labels.take(40)) {
            val label = header(raw) ?: continue
            if (!seen.add(label.lowercase(Locale.ROOT))) continue
            if (label.length > remaining) break
            rows.add(NavItem("n" + (rows.size + 1).toString().padStart(2, '0'), label, clickable = false))
            remaining -= label.length
            if (rows.size == MAX_ROWS) break
        }
        if (rows.isEmpty()) return null
        return NavFrame(rows.toList(), scroll = false, opened = true).takeIf(NavPolicy::valid)
    }

    private fun header(raw: String): String? {
        if (raw.length !in 1..600 || unsafe.containsMatchIn(raw) ||
            raw.any { it.isISOControl() && it !in "\t\n" }) return null
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        if (normalized.length > 600) return null
        val line = spaces.replace(normalized, " ").trim()
        val folded = Normalizer.normalize(line.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace('ł', 'l').replace(accents, "")
        if (sensitive.containsMatchIn(folded)) return null

        // Never clip a row or leave the ends of a redacted token in the model input.
        // A broken-up address has no safe token boundary, so omit the whole row.
        if (" @" in line || "@ " in line) return null
        val words = line.split(' ').joinToString(" ") { word ->
            when {
                '@' in word -> "[adres]"
                link.containsMatchIn(word) -> "[link]"
                else -> word
            }
        }
        val safe = grouped.replace(words, "[numer]").split(' ').joinToString(" ") { word ->
            if (word.count { it.isDigit() } >= 5) "[numer]" else word
        }
        if (safe.length !in 1..320) return null
        val rest = safe.replace("[adres]", "").replace("[link]", "").replace("[numer]", "")
        return safe.takeIf { rest.any(Char::isLetter) }
    }
}
