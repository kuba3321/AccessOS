package pl.accessos

/** Only a complete, single-source question may authorize a current phone read. */
internal object DiagnosticLanguage {
    private val punctuation = Regex("""[^\p{L}\d]+""")
    private val wifi = Regex("""\b(?:wi fi|łaj faj|waj faj)\b""")
    private val bluetooth = Regex("""\b(?:blu ?tut|blu tooth|blutuf|blututh|bt)\b""")
    // A symptom may precede the question. Keep both clauses for validation.
    private val plain = Regex("""[\p{L} ,\-‑–]+(?:\. [\p{L} ,\-‑–]+)?[?!.]?""")
    private val explanation = Regex(
        """^(?:(?:mila|a|proszę|powiedz|mi|wyjaśnij) )*(?:co (?:to|oznacza|znaczy)|czym |""" +
            """do czego |jak (?:działa|włączyć|wyłączyć|sprawdzić)|skąd się bierze|jaka jest różnica|zdefiniuj)\b"""
    )
    private val prohibited = Regex(
        """(?<!czy )\bnie\b(?! (?:mam|ma|działa|słyszę|słychać|jest|otwierają|ładują|wczytują)\b)"""
    )

    private fun normalize(text: String) = text.lowercase().replace(punctuation, " ").trim()
        .replace(wifi, "wifi").replace(bluetooth, "bluetooth")

    private fun question(text: String): String? {
        if (text.length !in 1..500 || !plain.matches(text.trim(' '))) return null
        val q = normalize(text)
        if (q.isEmpty() || explanation.containsMatchIn(q) || prohibited.containsMatchIn(q)) return null
        return q
    }

    private val space = Regex("""\s+""")
    private fun words(text: String) = text.trim().split(space).toSet()
    private val common = words("""
        mila proszę sprawdź powiedz pokaż podaj zobacz mi czy a na w do z ze od przez u się to
        który której jaki jaka jaką jakie jak jakim ile czym co czego skąd czemu dlaczego ten tego tym ta
        mój moja moje mojego moim mnie telefon telefonu telefonie smartfon smartfonie teraz obecnie aktualnie
        mam ma jest jestem są działa nie stan status poziom poziomie tryb trybie trybu pracuje korzystam przypadkiem
        nadal dalej już jeszcze ogóle tej chwili właśnie
    """)
    private val switch = """włączony włączone włączona wyłączony wyłączone wyłączona
        aktywny aktywne aktywna nieaktywny nieaktywne nieaktywna włączyłem włączyłam wyłączyłem wyłączyłam
        włączonego wyłączonego uruchomiony uruchomione uruchomiona uruchomiono włączono wyłączono"""
    private val plugged = """podłączony podłączona podłączone podłączoną podpięty
        podpięta podpiętą podpięte połączony połączona połączone wpięte wykrywa widzi"""
    private val volume = """głośność głośności głośno głośny głośna głośne ustawiony ustawiona
        ustawione ustawioną procent wyciszony wyciszona wyciszone wyciszenie słychać słyszę"""

    // Each topic owns its vocabulary. A second topic, operation, other device
    // or unknown qualifier cannot ride along with a known keyword.
    private class Reading(val name: String, topic: String, extra: String, evidence: String? = null) {
        val anchors = words(topic)
        private val allowed = anchors + words(extra)
        private val requires = evidence?.let { Regex("""\b(?:$it)\b""") }

        fun matches(q: String, terms: Set<String>) = terms.any { it in anchors } &&
            terms.all { it in common || it in allowed } && requires?.containsMatchIn(q) != false
    }

    private val readings = listOf(
        Reading("supply", """ładowarka ładowarkę ładowarki ładowarką zasilanie zasilania zasilany zasila
            prąd prądu prądem kabla kabel kablu kablem gniazdka gniazdko bezprzewodowo
            bezprzewodowe przewodowo przewodowe usb""",
            """$plugged źródło sposób rodzaj bierze pobiera sieciowa sieciowej ładuje ładowania ładowanie ładowany
                podłączyłem podłączyłam podpiąłem podpięłam bezprzewodowej przewodowej""",
            """ładowark\p{L}+|zasil\p{L}+|prąd\p{L}*|kabl\p{L}+|gniazdk\p{L}+|podłączon\p{L}+|ładuje|ładowan\p{L}+"""),
        Reading("saver", "oszczędzanie oszczędzania oszczędzam oszczędza oszczędny oszczędnym energooszczędny energooszczędnym",
            "$switch energii energię baterii baterię akumulatora akumulator",
            """energi[ęi]|bateri[ęi]|akumulatora?|tryb(?:ie)? (?:energo)?oszczęd\p{L}+"""),
        Reading("wifi", "wifi", "$switch moduł modułu siebie"),
        Reading("network", """sieć sieci sieciowe sieciowego wifi dane danych komórkowa komórkowej
            mobilna mobilnej internet internetem""",
            """typ rodzaj aktywnej aktywne aktywna aktywną aktualnej siecią jakiej połączenie połączenia
            połączony połączona łączę łączy mobilnych mobilne komórkowych komórkowe po idzie transmisja transmisji korzysta""",
            """sieć|sieci|sieciowe\p{L}*|połączon[ya] z wifi|korzystam?|łącz[ęy]|na wifi|po wifi|przez (?:wifi|co)|""" +
                """dane (?:mobilne|komórkowe)|danych (?:mobilnych|komórkowych)|transmisj[ai] danych"""),
        Reading("internet", "internet internetu internetem online offline łączność",
            """dostęp dostępu dostępny połączenie połączenia android potwierdza połączony połączona
                strony otwierają ładują wczytują dzieje stało wyjście korzysta"""),
        Reading("airplane", "samolotowy samolotowym samolotowego lotniczy lotniczym lotniczego",
            "$switch po locie podróży został pozostał"),
        Reading("ring", "dzwonek dzwonka dzwonienia dzwoni zadzwoni cichy cichym wyciszony",
            "$switch $volume dźwięk dźwięku gdy kiedy ktoś że",
            """dzwonek|dzwonka|dzwonienia|cichy|cichym|wyciszony .*telefon|telefon .*wyciszony|głośno|nie słyszę"""),
        Reading("media", "multimedia multimediów mediów muzyka muzyki muzykę filmów filmu",
            "$volume gra grają odtwarzania dźwięku", """głoś\p{L}*|wycisz\p{L}*|ustawion\p{L}*|poziom"""),
        Reading("bluetooth", "bluetooth", "$switch moduł modułu"),
        Reading("outputs", "słuchawki słuchawek słuchawkach słuchawkowy głośnik głośnika głośniku wyjście wyjścia dźwięk audio",
            """$plugged jakieś bluetooth przewodowe bezprzewodowe dźwięku dźwiękowe gdzie idzie leci słychać
                wyjściem gra odtwarzany zestaw aktywne pójdzie kierowany trafia popłynie""",
            """podłączon\p{L}+|podpięt\p{L}+|połączone|wpięte|wykrywa|widzi|wyjści\p{L}+|gdzie|słychać|""" +
                """gra|mam słuchawki|idzie|leci|odtwarzany|pójdzie|kierowany|trafia|popłynie"""),
        Reading("microphone", "mikrofon mikrofonu",
            """mili aplikacja aplikacji accessos zgodę zgoda dostęp dostępu uprawnienie uprawnienia
            pozwolenie pozwoliłem pozwoliłam ci dałem dałam masz możesz może używać korzystać używania korzystania
            przyznałem przyznałam korzystanie zgodziłem zgodziłam używanie milę""",
            """zgod\p{L}+|zgodził\p{L}+|dostęp\p{L}*|uprawnie\p{L}+|pozwol\p{L}+|możesz|może"""),
        Reading("connection", "profil serwer serwera serwerem połączenie połączenia online offline lokalnie trybie",
            """aplikacji mili accessos działasz rozmowy skonfigurowane skonfigurowany skonfigurowana skonfigurowaną
            zapisane zapisany zapisaną konfigurację konfiguracja konfiguracji skonfigurowałem jesteś masz
            pracujesz ustawione ustawiony""",
            """skonfigurow\p{L}+|zapis\p{L}+|konfiguracj\p{L}+|działa mila|działasz|pracujesz|ustawion[ey]""")
    )

    fun field(text: String): String? {
        val q = question(text) ?: return null
        val terms = words(q)
        val candidates = readings.filter { it.matches(q, terms) }.map { it.name }
        // "Na Wi-Fi" asks about the active transport. The switch can be on
        // without an active Wi-Fi connection.
        if ("network" in candidates && candidates.all { it in transport }) return "network"
        return candidates.singleOrNull()
    }

    fun permits(text: String, field: String): Boolean = field(text) == field

    private val other = Regex(
        """\b(?:głośnoś|wycisz|cicho|sieci|dźwięk|słuchawk|mikrofon|dzwon|multimedi|połączen|serwer)\p{L}*"""
    )
    private val general = setOf("dane", "danych", "muzyka", "muzyki", "muzykę", "filmów", "filmu", "mediów")

    // Broader than permission. A question outside our supported measurements
    // is still not evidence for a model-generated answer about the device.
    fun related(text: String): Boolean {
        if (text.length !in 1..500) return false
        val q = normalize(text)
        if (explanation.containsMatchIn(q)) return false
        val terms = words(q)
        return other.containsMatchIn(q) || readings.any { reading ->
            reading.matches(q, terms) ||
                reading.name != "connection" && terms.any { it !in general && it in reading.anchors }
        }
    }

    fun clarify(text: String): String? {
        val q = question(text) ?: return null
        val terms = words(q)
        if (terms.any { it in vagueLevel } && terms.all { it in common || it in levels || it in vagueLevel })
            return "Chodzi o głośność dzwonka czy multimediów?"
        if ("połączenie" in terms && terms.all { it in common || it == "połączenie" })
            return "Chodzi o dostęp do internetu czy o konfigurację Mili?"
        if ("mikrofon" in terms && terms.all { it in common || it in vagueMic })
            return "Czy chodzi o dostęp Mili do mikrofonu?"
        return null
    }

    private val levels = words(volume)
    private val transport = setOf("wifi", "network", "internet")
    private val vagueLevel = words("głośność głośności wyciszenie cicho dźwięku")
    private val vagueMic = words("mikrofon ustawiony dobrze")
}
