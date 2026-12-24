package pl.accessos

/** A veto on a proposed system read. The offline subset accepts only a single
 * unambiguous present-tense phone fact and cannot launch or modify anything. */
internal object PhoneScope {
    private val fields = mapOf(
        "model" to Regex("model|mark[aię]"),
        "android" to Regex("android|wersj|wydani"),
        "time" to Regex("godzin|która( jest)?( teraz)?$"),
        "date" to Regex("dat[ęya]|dzień|dnia"),
        "battery" to Regex("bateri|akumulator|naładowan"),
        "charging" to Regex("\\bładowan|ładuje|ładowark"),
        "storage" to Regex("miejsc|przestrze|pamięci|dysku")
    )
    private val blocked = Regex("kalendar|ustawieni|google|mail|słuchaw|zegark|zegara|zegaru|table|laptop|komputer|w aplikacji|jutr|wczoraj|będzie|był|ustaw|zmień|wyślij|usuń|włącz|wyłącz|hasł|zamiast|nie chcę|nie podawaj|ile czasu|zdrowi|kondycj|ważnoś|gwarancj|zdję|\\bplik|alarm|budzik|sd\\b|ram\\b|całkowit|zajęt|numer(?! (?:której )?wersji)|aktualizac")
    private fun normalize(text: String) = text.lowercase().replace(Regex("[^a-ząćęłńóśźż0-9]+"), " ").trim()
    private fun candidate(q: String): String? {
        if (blocked.containsMatchIn(q) || "procent" in q && "bateri" !in q && "naładowan" !in q ||
            "wersj" in q && "android" !in q && "system" !in q ||
            "godzin" in q && " w " in q) return null
        val found = fields.filterValues { it.containsMatchIn(q) }.keys.toMutableSet()
        if ("android" in found && "model" in found) return null
        if ("charging" in found && "procent" !in q) found.remove("battery")
        return found.singleOrNull()
    }

    fun permits(text: String, field: String) = candidate(normalize(text)) == field

    private val offlineWords = """ile mam ma czy jest teraz obecnie aktualnie mi bateria baterii procent
        zostało jeszcze w na mój jaki jaka jaką jakiś ten tego to model telefonu telefon telefonie
        systemu którą wersję wersja android androida godzinę godzina która dzisiaj dziś datę data dzień
        tygodnia miejsca wolnego dla aplikacji podaj powiedz sprawdź proszę mila się ładuje ładowany""".split(Regex("\\s+")).toSet()

    fun offline(text: String): String? {
        val q = normalize(text)
        if (q.split(" ").any { it !in offlineWords }) return null
        return candidate(q)
    }
}
