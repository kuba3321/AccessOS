package pl.accessos

import java.text.Normalizer
import kotlin.math.ln

/** Unverified reading candidate. Offset counts UTF-16 units from the start
 * of the original page. No normalization is applied to the cited text. */
internal class PassagePick103(val page: Int, val text: String, val offset: Int, private val pageStamp: ByteArray) {
    // In-memory page stamp, never exposed even to the model. A surviving line
    // alone is insufficient if the surrounding page has since been replaced.
    fun bind103(count:Int, raw:String?, live:()->Boolean):MailFragment101? {
        if(page !in 1..count || !live() || raw==null || !raw.startsWith(text,offset) ||
            !java.security.MessageDigest.isEqual(pageStamp,stamp(raw)))return null
        return MailFragment101("Strona $page z $count, znak "+(offset+1)+".", text,
            offset,page,count,false,page==count && offset+text.length==raw.length,current=live)
    }
    companion object {
        fun stamp(raw:String)=java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
    }
    override fun toString() = "[lokalny fragment PDF]"
}

/** Single owner, one question and one pinned PDF revision. The caller drops
 * this index on STOP or revision loss. Lexical overlap cannot prove an answer. */
internal class PassageIndex103(question: String, total: Int) {
    private companion object {
        const val LIMIT = 900
        val words = Regex("""[\p{L}\p{N}][\p{L}\p{N}\p{M}]*""")
        val marks = Regex("""\p{M}+""")
        val spaces = Regex("""\s+""")
        fun fold(value: String): String {
            val lower = value.lowercase()
            return if (lower.all { it.code < 128 }) lower else
                Normalizer.normalize(lower, Normalizer.Form.NFD).replace(marks, "").replace('ł', 'l')
        }
    }

    init { require(total in 1..500 && question.length <= 500) }

    private val terms = words.findAll(question).map { it.value }
        .filter { it.length >= 3 || it.any(Char::isDigit) || it.length >= 2 && it.all(Char::isUpperCase) }
        .map(::fold).distinct().toList()
    private val exact = terms.indices.associateBy { terms[it] }
    private val roots = terms.indices.filter { terms[it].length >= 4 && terms[it].all(Char::isLetter) }
        .groupBy { terms[it].take(4) }
    private val frequency = IntArray(terms.size)
    private val pages = arrayOfNulls<List<Candidate>>(total)
    var missing = total
        private set

    private class Candidate(val source: PassagePick103, val quality: IntArray)

    // At most one contribution per query word, regardless of repetition.
    // Overlapping windows keep context when a match lands near an edge.
    private class Window(val start: Int, val end: Int, size: Int) {
        val quality = IntArray(size)
        var first = end
        var last = start
        val margin get() = minOf(first-start, end-last)
        fun include(from: Int, until: Int, term: Int, points: Int) {
            if (from < start || until > end) return
            first = minOf(first, from)
            last = maxOf(last, until)
            quality[term] = maxOf(quality[term], points)
        }

        fun candidate(page: Int, raw: String): Candidate {
            var left = start
            var right = end
            // Drop cut words. Never trim into a hit or split a surrogate pair.
            if (left > 0) while (left < first && !raw[left-1].isWhitespace()) left++
            if (right < raw.length) while (right > last && !raw[right].isWhitespace()) right--
            while (left < first && raw[left].isWhitespace()) left++
            while (right > last && raw[right-1].isWhitespace()) right--
            return Candidate(PassagePick103(page,raw.substring(left,right),left,PassagePick103.stamp(raw)), quality)
        }
    }

    fun add(page: Int, raw: String?) {
        require(page in 1..pages.size)
        if (pages[page-1] != null || raw == null || PdfPage100.text(sequenceOf(raw)) == null) return
        val finalStart = (raw.length - LIMIT).coerceAtLeast(0)
        val windows = ((0 until finalStart step 400).toList() + finalStart)
            .map { Window(it,minOf(it+LIMIT,raw.length),terms.size) }
        val seen = BooleanArray(terms.size)
        for (match in words.findAll(raw)) {
            val key = fold(match.value)
            var term = exact[key] ?: -1
            var points = if (term >= 0) 100 else 0
            // Only lexical stems. Numeric identifiers require full equality.
            if (term < 0 && key.length >= 4 && key.all(Char::isLetter)) {
                for (i in roots[key.take(4)].orEmpty()) {
                    val common = key.commonPrefixWith(terms[i]).length
                    val longer = maxOf(key.length,terms[i].length)
                    if (longer-common > 4 || common*3 < longer*2) continue
                    val score = common*90 / longer
                    if (score > points) { term = i; points = score }
                }
            }
            if (term < 0) continue
            seen[term] = true
            for (window in windows) window.include(match.range.first,match.range.last+1,term,points)
        }
        for (i in seen.indices) if (seen[i]) frequency[i]++
        // Retain a short, diverse shortlist per page until final document
        // frequencies are known. No page, token stream or full PDF is cached.
        val covered = IntArray(terms.size)
        pages[page-1] = buildList {
            repeat(3) {
                fun gain(w: Window) = terms.indices.sumOf { (w.quality[it]-covered[it]).coerceAtLeast(0) }
                val best = windows.maxWithOrNull(compareBy<Window>(::gain).thenBy { it.margin }) ?: return@buildList
                if (gain(best) == 0) return@buildList
                add(best.candidate(page,raw))
                for (i in covered.indices) covered[i] = maxOf(covered[i],best.quality[i])
            }
        }
        missing--
    }

    fun picks(): List<PassagePick103> {
        val readable = pages.size - missing
        val weights = DoubleArray(terms.size) { 1.0 + ln((readable+1.0)/(frequency[it]+1.0)) }
        val seen = mutableSetOf<String>()
        val used = mutableSetOf<Int>()
        return pages.asSequence().filterNotNull().flatten()
            .sortedByDescending { hit -> weights.indices.sumOf { weights[it]*hit.quality[it] } }
            .map { it.source }.filter { it.page !in used }
            .filter { seen.add(Normalizer.normalize(it.text.lowercase(),Normalizer.Form.NFC).replace(spaces," ")) }
            .onEach { used.add(it.page) }
            .take(3).toList()
    }
}
