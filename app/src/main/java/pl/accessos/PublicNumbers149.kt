package pl.accessos

import java.text.Normalizer
import java.time.DateTimeException
import java.time.LocalDate
import java.util.Locale

/** Only a complete, passive Android label can establish a public quantity.
 * Never strip digits out of a larger string or infer a unit from another node. */
internal object PublicNumbers149 {
    enum class Kind { ORDINARY, QUANTITY, LOCAL, BLOCKED }

    private const val number = """(?:[1-9][0-9]{5,7}|[1-9][0-9]{0,2} [0-9]{3}(?: [0-9]{3})?)(?:[.,][0-9]{1,2})?"""
    private const val axis = """(?:oś [xy]|[xy] axis|wykres|chart)"""
    private const val caption = """(?:odległość|dystans|masa|długość|wysokość|cena|distance|length|weight|height|price|$axis)"""
    private const val unit = """(?:mm|cm|m|km|mg|g|kg|ml|l|s|min|h|hz|khz|mhz|w|kw|kwh|°c|°f|%|m/s|km/h|zł|pln|eur|usd|€|[$]|£)"""
    private val quantity = Regex("""(?:$caption(?: |: ?))?$number ?$unit|$axis(?: |: ?)$number""")
    private val shortMeasure = Regex("""(?:$caption(?: |: ?))?(?:0|[1-9][0-9]{0,4}|[1-9][0-9]? [0-9]{3})(?:[.,][0-9]{1,2})? ?$unit""")
    // Server 149 counts punctuation-separated digits, including fractions.
    // Use this stricter shape only for window disclosure, never to change
    // interpretation of unrelated readings or enable new control actions.
    private val wireSeries = Regex("""\p{Nd}(?:[\p{Zs}\p{Pd}.,/()·•]*\p{Nd}){5}""")
    private const val decimal157 = """(?:[1-9][0-9]{3,4}|[1-9][0-9]? [0-9]{3})[.,][0-9]{1,2}"""
    private val fraction = Regex("""(?:$caption(?: |: ?))?$decimal157 ?$unit|$axis(?: |: ?)$decimal157""")
    // Match a whole passive label. An unqualified year or four-digit group
    // can still be a PIN. Never join parts of a date from separate nodes.
    private val date158 = Regex("""(?:(?:data|date|pomiar|measurement|wykres|chart)(?: |: ?))?""" +
        """(?:([0-9]{1,2})([./-])([0-9]{1,2})\2((?:19|20)[0-9]{2})|((?:19|20)[0-9]{2})-([0-9]{2})-([0-9]{2}))""")
    private val year160 = Regex(
        """(?:rok|year|styczeń|stycznia|luty|lutego|marzec|marca|kwiecień|kwietnia|maj|maja|czerwiec|czerwca|""" +
            """lipiec|lipca|sierpień|sierpnia|wrzesień|września|październik|października|listopad|listopada|grudzień|grudnia|""" +
            """january|february|march|april|may|june|july|august|september|october|november|december)(?: |: ?)(?:19|20)[0-9]{2}"""
    )
    private const val short158 = """(?:[1-9][0-9]{3,4}|[1-9][0-9]? [0-9]{3})(?:[.,][0-9]{1,2})?"""
    private val labelled158 = Regex("""$axis(?: |: ?)$short158|(?:trasa|route|pomiar|measurement)(?: |: ?)$short158 ?$unit""")
    private val personal158 = Regex(
        """(?<!\p{L})(?:urodzenia|urodzin|urodzony|urodzona|birth|birthdate|birthday|born|dob|""" +
            """nazwisko|surname|imię|imie|firstname|lastname|pacjent|patient|ssn|passport|paszport)(?!\p{L})"""
    )

    fun labelledYear160(text:String):Boolean =
        year160.matches(Normalizer.normalize(text,Normalizer.Form.NFKC).lowercase(Locale.ROOT))

    private fun calendar158(label:String):Boolean {
        val groups=date158.matchEntire(label)?.groupValues ?:return false
        return try {
            if(groups[1].isNotEmpty())LocalDate.of(groups[4].toInt(),groups[3].toInt(),groups[1].toInt())
            else LocalDate.of(groups[5].toInt(),groups[6].toInt(),groups[7].toInt())
            true
        }catch (_:DateTimeException) { false }
    }
    private val bare = Regex(number)
    private val series = Regex(
        """\p{Nd}{6}|\p{Nd}{3}[\p{Zs}\p{Pd}]+\p{Nd}{3}|(?:\p{Nd}[\p{Zs}\p{Pd}]){5}\p{Nd}|""" +
            """(?<!\p{Nd})(?:\p{Nd}{2}[\p{Zs}\p{Pd}]){2}\p{Nd}{2}(?!\p{Nd})"""
    )
    private val longSeries = Regex("""\p{Nd}(?:[\p{Zs}\p{Pd}./()]*\p{Nd}){8}""")
    private val format = Regex("""\p{Cf}""")
    private val state = Regex("""(?:parent=n[0-9]{2,3} ?)?(?:focused ?)?(?:heading)?""")
    private val sensitive = Regex(
        """(?iu)\b(?:kod(?:u|em|y)?|code|pin|otp|totp|sms|blik|pesel|nip|regon|iban|id|identyfikator|""" +
            """konto|account|card|karta|bank|saldo|balance|recovery|verification|passphrase|security)\b"""
    )

    fun kind(text:String):Kind {
        if (text.length < 6 || text.none(Char::isDigit)) return Kind.ORDINARY
        val normalized = Normalizer.normalize(text,Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val compact = normalized.replace(format,"")
        if (!series.containsMatchIn(compact) && !longSeries.containsMatchIn(compact)) return Kind.ORDINARY
        if (compact != normalized || normalized.count(Char::isDigit) > 8) return Kind.BLOCKED
        return when {
            quantity.matches(normalized) -> Kind.QUANTITY
            bare.matches(normalized) -> Kind.LOCAL
            else -> Kind.BLOCKED
        }
    }

    private val splitCode = Regex("""(?<!\p{Nd})\p{Nd}(?:[\s\p{Zs}\p{Pd}·•.,]*\p{Nd}){3,4}(?!\p{Nd})""")

    fun separatedCode157(text:String)=splitCode.findAll(text).any { match ->
        // A decimal separator by itself is ordinary. Two groups such as
        // 12 34 or four digits split by punctuation may be a single code.
        val separators=match.value.filterNot(Char::isDigit)
        separators.isNotEmpty() && separators!="," && separators!="."
    }

    fun windowKind157(text:String, hybrid149:Boolean=true):Kind {
        val base=kind(text)
        if(base!=Kind.ORDINARY || text.length<4 || text.none(Char::isDigit))return base
        val normalized=Normalizer.normalize(text,Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val plain=normalized.replace(format,"")
        if(hybrid149 && (calendar158(normalized) || labelled158.matches(normalized) || year160.matches(normalized)))
            return Kind.QUANTITY
        if(wireSeries.containsMatchIn(plain))return if(fraction.matches(normalized))Kind.QUANTITY else Kind.BLOCKED
        if(separatedCode157(plain))return if(shortMeasure.matches(normalized))Kind.QUANTITY else Kind.BLOCKED
        return base
    }

    fun identifying157(text:String):Boolean {
        val normalized=Normalizer.normalize(text,Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        return sensitive.containsMatchIn(normalized) || personal158.containsMatchIn(normalized)
    }

    fun restricted(text:String) = when (kind(text)) {
        Kind.LOCAL, Kind.BLOCKED -> true
        else -> false
    }

    fun plainState(value:String) = state.matches(value)

    // Presence of a public label in a WebView, after the normal disclosure
    // checks. A unit symbol can be meaningful even without any letters.
    // This does not reclassify text for voice, identity or other protocols.
    fun webMeasure(item:Item60):Boolean {
        if (item.ops.isNotEmpty() || item.slider!=null || item.editable || !plainState(item.state)) return false
        return qualifiedMeasure157(item.text)
    }

    fun qualifiedMeasure157(text:String):Boolean = when (windowKind157(text)) {
        Kind.QUANTITY -> true
        Kind.ORDINARY -> shortMeasure.matches(Normalizer.normalize(text,Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT))
        else -> false
    }

    // A numeric exception is for public hybrid reading only, never a tool
    // argument, visual gesture, editor value or standalone OCR permission.
    fun hybridValue158(view:View60,text:String):Boolean = text.length in 1..180 &&
        text.none(Char::isISOControl) && qualifiedMeasure157(text) &&
        view.items.none(::sensitiveContext)

    fun sensitiveContext(item:Item60):Boolean {
        val label = item.role + " " + item.text + " " + item.state
        return "masked" in item.state.split(' ') || Mask62.risk(label) ||
            identifying157(label) ||
            kind(item.text)==Kind.ORDINARY && Mask62.forbidden(label)
    }
}
