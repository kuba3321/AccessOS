package pl.accessos

// Interpret corrections only for the local veto. The original utterance
// remains intact for the conversation and for the selected interpreter.
internal object MilaLanguage {
    private val punctuation = Regex("""[^\p{L}\d]+""")
    private const val QUESTION = "(?:ile|czy|jak[iąa]|któr[ayą])"
    private val plural = Regex("""\b(jak[iąa]|któr[aą]) mamy (?=\p{L})""")
    private val correction = Regex(
        """\b(?:nie )?(?:jednak|wróć|poprawka|to znaczy)(?: chodzi(?:ło)? mi o)?\b|\bnie (?=$QUESTION )"""
    )
    private val declined = Regex("""nie potrzebuję (.+?) ((?:$QUESTION|podaj|powiedz|sprawdź) .+)""")
    private val contrast = Regex("""nie (.+?) (?:tylko|ale) (.+)""")
    private val suffix = Regex("""(.+?) (?:bez|a nie) (.+)""")
    private val negative = Regex("""\b(?:nie|bez|zakaz|zabraniam|przestań|anuluj|stop)\b""")
    private val foreign = Regex(
        """\b(?:drug|inn|cudz|twoj|służbow)\p{L}* (?:telefon|smartfon|komórk)\p{L}*|""" +
            """\b(?:telefon|smartfon|komórk)\p{L}* (?:mamy|taty|kolegi|siostry|brata)\b"""
    )
    private val photoPurpose = Regex("""\bna (?:(?:nowe|kolejne) )?zdjęcia\b""")
    private val nounForms = mapOf("daty" to "data", "godziny" to "godzina",
        "wersji" to "wersja", "modelu" to "model", "ładowania" to "ładowany")

    private val definition = Regex("""(?:czym jest|co oznacza|co to(?: jest)?) (?:godzina|data|bateria|android|ładowanie)|ile godzin (?:ma|liczy|trwa) (?:doba|dzień|tydzień|rok)""")
    private val currentFact = Regex("""\b(?:która (?:już |teraz )?jest|ile mam|czy mam|czy jestem|jaki mam|jaki mamy czas|godzin|dzisiaj|dat[ęya]\b|bateri|akumulator|naładowan|ładowan|ładuje|ładowark|wersj|miejs[ct]|pamięci|model telefonu)""")
    fun needsRead(text: String): Boolean {
        if (DiagnosticLanguage.related(text)) return true
        val q = text.lowercase().replace(punctuation, " ").trim()
        return !definition.matches(q) && (currentFact.containsMatchIn(q) || offline(q) != null)
    }

    fun offline(text: String): String? {
        if (text.length !in 1..500) return null
        if (DiagnosticLanguage.related(text)) return DiagnosticLanguage.field(text)
        return request(text)?.let { PhoneScope.offline(it) }
    }

    fun permits(text: String, field: String): Boolean {
        if (text.length !in 1..500) return false
        if (DiagnosticLanguage.related(text)) return DiagnosticLanguage.permits(text,field)
        return request(text)?.let { PhoneScope.permits(it, field) } == true
    }

    private fun request(text: String): String? {
        if (text.length !in 1..500) return null
        val query = text.lowercase().replace(punctuation, " ").trim().removePrefix("a ")
        if (definition.matches(query) || foreign.containsMatchIn(query)) return null
        if (query in setOf("która teraz jest", "która już jest", "jaki mamy czas")) return "która godzina"
        val excluded = declined.matchEntire(query) ?: contrast.matchEntire(query)
        val trailing = suffix.matchEntire(query)
        val (discarded, rest) = when {
            excluded != null -> excluded.destructured.let { (a, b) -> a to b }
            trailing != null -> trailing.destructured.let { (a, b) -> b to a }
            else -> null to query
        }

        // Never skip an unknown source, prohibition or operation before a
        // correction. Each discarded request must be safe even offline.
        val parts = correction.split(rest).map { normalize(it.trim()) }
        if (parts.dropLast(1).any { PhoneScope.offline(it) == null }) return null
        val goal = parts.last()
        if (goal.isBlank() || negative.containsMatchIn(goal)) return null
        if (discarded != null) {
            val noun = discarded.split(' ').joinToString(" ") { nounForms[it] ?: it }
            val dropped = PhoneScope.offline(noun) ?: return null
            val retained = PhoneScope.offline(goal) ?: return null
            if (dropped == retained) return null
        }
        return goal
    }

    private fun normalize(text: String): String {
        val q = text.replace("mojego telefonu", "tego telefonu")
            .replace(plural, "podaj ")
            .replace("trwa ładowanie", "jest ładowany")
            .let { if ("bateria" in it || "telefon" in it) it.replace("w tej chwili", "teraz") else it }
            .replace("dzisiejszą datę", "datę")
            .replace("u siebie", "w telefonie")
            .replace("powiesz mi", "powiedz mi")
            .replace("przypomnij mi datę", "podaj datę")
            .replace("dokładnie ", "")
        if ("ile procent" in q && "zostało" in q && "w telefonie" in q && "bateri" !in q)
            return q.replace("ile procent", "ile procent baterii")
        // A purpose for free space is admissible only for a quantity in
        // this phone's storage. No access to files, counts or photo data.
        if (!photoPurpose.containsMatchIn(q)) return q
        val local = q.replace("w pamięci telefonu", "w telefonie")
        if ("w telefonie" !in local && "wolnego miejsca" !in local) return q
        if ("ile " !in local || "miejsca" !in local) return q
        val amount = local.replaceFirst(photoPurpose, "").replace("  ", " ").trim()
        return if (PhoneScope.offline(amount) == "storage") amount else q
    }
}
