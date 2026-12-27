package pl.accessos

import java.text.Normalizer
import java.time.DateTimeException
import java.time.LocalDate
import java.util.Locale

/** Format and disclosure checks only. These never choose a tool or interpret an intent. */
internal object Values96 {
    private val disallowed = Regex("""[^\p{L}\p{M}0-9 ,.'’"()?!–—+−:%°/€$£·-]|\S{32,}""")
    private val identifiers = Regex("""[a-z]\.[a-z]|https?:|www\.|[a-z][0-9]|[0-9][a-z]""")
    private val sensitive = Regex(
        """\b(?:sekret|klucz[ -]?api|api[ -]?key|bearer|hasl|login|password|passcode|poswiadczen|recovery)""" +
            """|\b(?:p[ .-]*i[ .-]*n|o[ .-]*t[ .-]*p|mfa|cvv|cvc|2fa)\b"""
    )
    private val joinedSecret = Regex("token|secret|sekret|bearer|apikey|kluczapi|pass(?:word|key|code)|hasl|credential|authenticat|uwierzytel|login|zalog|logowan|username|nazwauzytkownika|twofactor|kod(?:weryfik|jednoraz|pin)|onetimecode|verificationcode|cvv|cvc|iban|email|phone|cardnumber")
    private val numberSeries = Regex("""[0-9](?:[^\p{L}0-9]*[0-9]){3}""")
    private val accents = Regex("""\p{M}""")
    private val invalidClock = Regex("""[0-9]:[0-9]""")
    private val date = Regex("""(?<![a-z0-9])(?:([0-9]{1,2})([./-])([0-9]{1,2})\2((?:19|20)[0-9]{2})|((?:19|20)[0-9]{2})-([0-9]{2})-([0-9]{2}))(?![a-z0-9])""")
    private val year = Regex(
        """\b(?:w|stycznia|lutego|marca|kwietnia|maja|czerwca|lipca|sierpnia|wrzesnia|pazdziernika|listopada|grudnia) (?:19|20)[0-9]{2}\b""" +
            """|\b(?:19|20)[0-9]{2} (?:roku|rok|r\.)"""
    )
    private val time = Regex("""(?<![a-z0-9:])(?:[01]?[0-9]|2[0-3]):[0-5][0-9](?::[0-5][0-9])?(?![a-z0-9:])""")
    private val amount = Regex(
        """(?<![a-z0-9])(?:[0-9]{1,2} [0-9]{3}|[0-9]{1,5})(?:[,.][0-9]{1,2})? ?(?:zl(?:otych|ote|oty)?\b|pln\b|eur\b|usd\b|[€$£])"""
    )
    private val measure = Regex(
        """(?<![a-z0-9])[0-9]{1,4}(?:[.,][0-9]{1,2})? ?(?:° ?[cf]\b|%|(?:km|cm|mm|m|kg|g|mg|l|ml|min|h|kwh|kw|hz)\b)"""
    )

    fun safeGoal(q: String) = safe(q, 500)
    fun safeResult(q: String) = safe(q, 512)

    // Re-evaluate the boundaries too. Short individual utterances could spell a
    // sensitive term or carry fragments of a single code. Each was checked first.
    fun safeTogether(turns: List<String>) = turns.size < 2 ||
        turns.zipWithNext().none { (a, b) -> Mask62.forbidden("$a $b") } &&
        safeContent(turns.joinToString(" "))

    // Routing a control utterance grants nothing. Apply the full secret checks
    // both standalone and across the boundary of earlier accepted corrections.
    fun safeControl179(previous:List<String>,q:String):Boolean {
        if(!safe(q,500,control=true))return false
        if(previous.isEmpty())return true
        return !Mask62.forbidden(previous.last()+" "+q) &&
            safeContent((previous+q).joinToString(" "),control=true)
    }

    private fun safe(q: String, limit: Int, control:Boolean=false): Boolean =
        q.length in 1..limit && q.trim() == q && q.any(Char::isLetterOrDigit) &&
            !disallowed.containsMatchIn(q) && !Mask62.forbidden(q) && safeContent(q,control)

    private fun safeContent(q: String, control:Boolean=false): Boolean {
        if (Guard60.blockedLabel(q)) return false
        if (control && !Guard71.safeControl(q) || !control && !Guard71.safe(q)) return false
        val normalized = Normalizer.normalize(q, Normalizer.Form.NFKD).replace(accents, "")
            .lowercase(Locale.ROOT).replace('ł', 'l')
        if (sensitive.containsMatchIn(normalized) || joinedSecret.containsMatchIn(normalized.filter(Char::isLetterOrDigit))) return false
        val dates = date.replace(normalized) { match ->
            val g = match.groupValues
            try {
                if (g[1].isNotEmpty()) LocalDate.of(g[4].toInt(), g[3].toInt(), g[1].toInt())
                else LocalDate.of(g[5].toInt(), g[6].toInt(), g[7].toInt())
                " "
            } catch (_: DateTimeException) {
                match.value
            }
        }
        // Check the whole remainder instead of counting all digits in the utterance.
        // Leave standalone short amounts in place to catch split codes such as 1 2 3 4 zł.
        val ordinary = year.replace(time.replace(dates, " "), " ")
        fun quantity(match: MatchResult): String {
            val digits = match.value.filter(Char::isDigit)
            return if (digits.length >= 4) " " else "$digits unit "
        }
        val rest = measure.replace(amount.replace(ordinary, ::quantity), ::quantity)
        return !Mask62.risk(rest) && !identifiers.containsMatchIn(rest) &&
            !numberSeries.containsMatchIn(rest) && !invalidClock.containsMatchIn(rest)
    }
}
