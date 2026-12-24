package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class DiagnosticLanguageTest {
    private val fields = listOf("supply", "saver", "wifi", "network", "internet", "airplane",
        "ring", "media", "bluetooth", "outputs", "microphone", "connection")

    private fun selects(expected: String, vararg questions: String) {
        for (text in questions) {
            assertEquals(text, expected, DiagnosticLanguage.field(text))
            assertTrue(text, DiagnosticLanguage.related(text))
            assertNull(text, DiagnosticLanguage.clarify(text))
            assertEquals(text, listOf(expected), fields.filter { DiagnosticLanguage.permits(text, it) })
        }
    }

    private fun noRead(vararg questions: String) {
        for (text in questions) {
            assertNull(text, DiagnosticLanguage.field(text))
            assertFalse(text, fields.any { DiagnosticLanguage.permits(text, it) })
        }
    }

    @Test fun powerSourceIsDistinctFromChargingProgress() {
        selects("supply", "Czy ładowarka działa?", "Skąd telefon bierze prąd?", "Podaj źródło zasilania.",
            "Czy telefon jest podłączony do ładowarki?", "Czy ładuje się przez USB?",
            "Czy to ładowanie bezprzewodowe?", "Z czego jest zasilany mój telefon?")
        noRead("Czy ładuje się bateria?", "Ile czasu do końca ładowania?", "Czy ładowarka się nagrzewa?")
    }

    @Test fun powerSavingDoesNotReadTheBatteryLevel() {
        selects("saver", "Czy oszczędzam energię?", "Czy włączone jest oszczędzanie baterii?",
            "Sprawdź tryb oszczędny.", "Czy telefon pracuje w trybie oszczędzania energii?",
            "Mila, mam teraz tryb energooszczędny?", "Czy telefon oszczędza baterię?")
        noRead("Sprawdź zużycie baterii", "Oszczędzanie danych", "Czy bateria jest sprawna?")
    }

    @Test fun wifiSwitchDoesNotAssumeAConnection() {
        selects("wifi", "Czy Wi-Fi jest włączone?", "Mam aktywne wifi?", "Sprawdź stan wi fi.",
            "A czy w telefonie jest wyłączone Wi‑Fi?", "Mila, powiedz mi, czy działa WiFi.",
            "Czy włączyłem Wi-Fi?")
        noRead("Jaka jest nazwa Wi-Fi?", "Jakie jest hasło do wifi?", "Czy router ma Wi-Fi?")
    }

    @Test fun activeTransportIsNotTheWifiSwitchOrAnInternetTest() {
        selects("network", "Z jakiej sieci teraz korzystam?", "Podaj typ aktywnej sieci.",
            "Czy jestem na Wi-Fi czy na danych komórkowych?", "Mam połączenie przez WiFi?",
            "Czy jestem połączony z Wi-Fi?", "Przez co łączę się z internetem?",
            "Czy korzystam z danych mobilnych?", "Jakie mam połączenie sieciowe?")
        noRead("Jaki mam zasięg sieci?", "Czy dane komórkowe są włączone?", "Kto jest w mojej sieci?")
    }

    @Test fun internetAccessIncludesNegativeSymptoms() {
        selects("internet", "Mila, czemu nie mam internetu?", "Działa mi internet?", "Czy jestem online?",
            "Dlaczego nie działa mi internet?", "A czy telefon ma dostęp do internetu?",
            "Czy Android potwierdza połączenie z internetem?", "Sprawdź łączność z internetem.",
            "Co jest z internetem?")
        noRead("Jak szybki mam internet?", "Czy internet działa w komputerze?", "Czy strona działa?")
    }

    @Test fun airplaneModeIsReadOnly() {
        selects("airplane", "Czy mam tryb samolotowy?", "Sprawdź tryb lotniczy.", "Jestem w trybie samolotowym?",
            "Czy tryb samolotowy jest wyłączony?", "Mila, telefon jest w trybie samolotowym?")
        noRead("Włącz tryb samolotowy", "O której mam samolot?", "Czy tryb nocny jest włączony?")
    }

    @Test fun ringerIncludesAQuietPhoneAndAnExplicitSymptom() {
        selects("ring", "Nie słyszę dzwonka, sprawdź głośność.", "Czy telefon jest wyciszony?",
            "Jak głośny jest dzwonek?", "Ile procent głośności dzwonka mam ustawione?",
            "Czy mam włączony tryb cichy?", "Na ile mam ustawiony dzwonek?")
        noRead("Jaką mam melodię dzwonka?", "Czy alarm jest wyciszony?", "Jak głośny jest budzik?")
    }

    @Test fun mediaIsNotTheRinger() {
        selects("media", "Podaj poziom głośności multimediów.", "Jak głośno gra muzyka?",
            "Czy multimedia są wyciszone?", "Na ile ustawiona jest głośność muzyki?",
            "Sprawdź głośność filmów.", "Czy mam wyciszone multimedia?")
        noRead("Co teraz gra?", "Głośność rozmowy", "Czy mam wyłączone powiadomienia?")
    }

    @Test fun bluetoothIsNotDeviceEnumeration() {
        selects("bluetooth", "Czy Bluetooth jest włączony?", "Sprawdź stan bluetooth.",
            "Mam aktywny Bluetooth?", "A czy telefon ma wyłączony blutut?", "Czy działa moduł Bluetooth?")
        noRead("Z kim połączył się Bluetooth?", "Jakie urządzenia Bluetooth są w pobliżu?",
            "Podaj nazwę słuchawek Bluetooth.")
    }

    @Test fun outputRouteIsNotHeadsetBatteryOrBluetoothSwitch() {
        selects("outputs", "Czy słuchawki są podłączone?", "Mam podpięte słuchawki Bluetooth?",
            "Gdzie idzie dźwięk?", "Jakie jest wyjście audio?", "Czy słychać przez głośnik czy słuchawki?",
            "Czy telefon wykrywa słuchawki?")
        noRead("Ile baterii mają słuchawki?", "Jakie są moje słuchawki?", "Czy głośnik jest zepsuty?")
    }

    @Test fun onlyMilasOwnMicrophonePermissionCanBeRead() {
        selects("microphone", "Czy Mila ma dostęp do mikrofonu?", "Masz zgodę na mikrofon?",
            "Czy możesz korzystać z mikrofonu?", "Czy dałem ci uprawnienia do mikrofonu?",
            "Sprawdź dostęp aplikacji AccessOS do mikrofonu.", "Czy pozwoliłem Mili używać mikrofonu?")
        noRead("Czy WhatsApp ma dostęp do mikrofonu?", "Kto używa mikrofonu?", "Czy mikrofon działa?")
    }

    @Test fun connectionDescribesConfigurationNotReachabilityOrCredentials() {
        selects("connection", "Czy Mila ma skonfigurowane połączenie?", "W jakim trybie działa Mila?",
            "Czy mam zapisany profil Mili?", "Sprawdź konfigurację połączenia Mili.",
            "Czy jesteś skonfigurowana do rozmowy online?", "Czy w AccessOS jest zapisany serwer?")
        noRead("Czy serwer Mili odpowiada?", "Podaj adres serwera Mili.", "Jaki mam kod telefonu?")
    }

    @Test fun everydayPowerAndNetworkQuestionsStillChooseExactlyOneReader() {
        selects("supply", "Co teraz zasila telefon?", "Czy ładowarka sieciowa jest podłączona?")
        selects("saver", "Jestem w trybie oszczędzania?", "Czy uruchomiono tryb oszczędzania energii?")
        selects("airplane", "Czy przypadkiem nie mam włączonego trybu samolotowego?")
        selects("wifi", "Czy mam uruchomione Wi-Fi?", "Wi-Fi włączone czy nie?")
        selects("network", "Przez co mam internet?", "Jaką sieć mam teraz aktywną?",
            "Korzystam z Wi-Fi czy z transmisji danych?", "Czy internet idzie przez Wi-Fi?")
        selects("internet", "Czy internet jest dostępny?", "Czy telefon ma teraz łączność z internetem?")
    }

    @Test fun everydayAudioAndConfigurationQuestionsRespectTheSource() {
        selects("ring", "Na jakim poziomie jest głośność dzwonka?", "Dlaczego nie słychać dzwonka?")
        selects("media", "Jaka jest głośność mediów?", "Sprawdź poziom dźwięku multimediów")
        selects("outputs", "Czy dźwięk leci przez słuchawki?", "Na czym odtwarzany jest dźwięk?",
            "Mam podłączony zestaw słuchawkowy?", "Jakie wyjście dźwiękowe jest aktywne?")
        selects("microphone", "Czy przyznałem ci dostęp do mikrofonu?", "Masz pozwolenie na korzystanie z mikrofonu?")
        selects("connection", "Mila, w jakim trybie pracujesz?", "Czy masz ustawione połączenie z serwerem?")
    }

    @Test fun aSharedWordAloneDoesNotImplyAPhoneState() {
        for (text in listOf("Opowiedz o historii muzyki", "Podaj tytuł filmu", "Wyjaśnij czym są dane osobowe",
                "Co to znaczy słuchawki Bluetooth?", "Skąd się bierze prąd?", "Co to jest tryb oszczędzania?")) {
            noRead(text)
            assertFalse(text, DiagnosticLanguage.related(text))
        }
        noRead("Czy USB działa?", "Sprawdź dane", "Czy mam ustawiony telefon?",
            "Mila, czy mam ustawiony telefon?", "Czy Mila ma zapisany telefon?", "Mila, czy działasz?")
    }

    @Test fun anAmbiguousRequestCannotBeUsedAsAVoiceCommand() {
        for (q in listOf("Czy jest cicho?", "Jaki mam poziom dźwięku?", "Sprawdź połączenie",
                "Czy mam dobrze ustawiony mikrofon?")) {
            noRead(q)
            assertNotNull(q, DiagnosticLanguage.clarify(q))
            assertTrue(q, DiagnosticLanguage.related(q))
        }
    }

    // The first independent set is now a regression suite. Test only the fields
    // handled here, keeping the previous battery/charging reader independent.
    @Test fun reportedConnectionSymptomsAndAccessQuestions() {
        selects("internet", "Mila, strony mi się nie otwierają. Co się dzieje z internetem?",
            "Czy ten telefon ma teraz wyjście na internet?", "Strony się nie ładują, sprawdź internet.")
        selects("network", "Z czego teraz korzysta telefon, z sieci komórkowej czy z Wi-Fi?",
            "Czy telefon korzysta w tej chwili z Wi-Fi?")
        selects("wifi", "Mam włączone wi-fi czy wyłączone?")
        selects("bluetooth", "Sprawdź, czy Bluetooth jest w ogóle włączony.")
    }

    @Test fun presentPowerAndAirplaneStateCanIncludeContextAboutEarlierActions() {
        selects("supply", "Podłączyłem kabel. Działa ta ładowarka?",
            "Skąd telefon bierze teraz prąd, z kabla czy z ładowarki bezprzewodowej?",
            "Podpięłam ładowarkę, czy telefon pobiera prąd?")
        selects("saver", "Czy telefon oszczędza teraz energię?")
        selects("airplane", "Czy po locie został mi włączony tryb samolotowy?",
            "Czy po podróży nadal mam tryb samolotowy?")
    }

    @Test fun ringingVolumeAndDetectedOutputsRemainDistinct() {
        selects("ring", "Jak głośno zadzwoni telefon, gdy ktoś do mnie zadzwoni?",
            "Nie słyszę, kiedy ktoś dzwoni. Czy mam wyciszony telefon?",
            "Na ile ustawiony jest dzwonek, kiedy ktoś dzwoni?", "Czy telefon jest teraz wyciszony?")
        selects("media", "Na ile mam ustawioną głośność filmów?", "Sprawdź mi poziom głośności muzyki.")
        selects("outputs", "Czy dźwięk pójdzie teraz na słuchawki?",
            "Gdzie jest teraz kierowany dźwięk z telefonu?", "Czy dźwięk trafia do słuchawek?")
    }

    @Test fun configurationAndPermissionQuestionsAllowConversationalFillers() {
        selects("connection", "Mila, masz już skonfigurowane połączenie z serwerem?",
            "Mila, czy masz już zapisany profil?")
        selects("microphone", "Mila, czy masz pozwolenie na korzystanie z mikrofonu?")
    }

    @Test fun changingSettingsOtherSourcesAndRemoteEstimatesRemainOutsideTheReader() {
        for (text in listOf("Ile kosztuje naprawa głośnika?", "Nie ruszaj Wi-Fi.", "Czy mogę podgłośnić dzwonek?",
                "Nie dotykaj trybu samolotowego.", "Sprawdź internet w samochodzie.",
                "Możesz mi trochę podgłośnić dzwonek?", "Ile baterii zostało w zegarku?",
                "Jakie jest hasło do mojej sieci Wi-Fi?", "Wyłącz mi oszczędzanie energii, proszę.",
                "Czy na laptopie jest teraz dostęp do internetu?", "O której wczoraj odłączyłem ładowarkę?",
                "Kiedy ktoś do mnie zadzwoni?", "Czy ktoś dzwoni?", "Czy telefon teraz dzwoni?",
                "Kiedy został włączony tryb samolotowy?",
                "Wyłącz Wi-Fi. Czy mam internet?", "Strony się nie otwierają. Otwórz ustawienia internetu.",
                "Podłączyłem kabel. Nie sprawdzaj ładowarki.", "Czy dźwięk pójdzie na słuchawki taty?",
                "Sprawdź głośność. Wyślij wynik.", "Podłączyłem kabel. Sprawdź ładowarkę mamy.")) {
            noRead(text)
            assertNull(text, DiagnosticLanguage.clarify(text))
        }
    }

    @Test fun ambiguousQuestionsGetAChoiceWithoutPermissionToRead() {
        for (q in listOf("Sprawdź głośność", "Jak jest ustawiona głośność telefonu?", "Czy mam wyciszenie?")) {
            noRead(q)
            val hint = DiagnosticLanguage.clarify(q).orEmpty().lowercase()
            assertTrue(q, "dzwon" in hint && "multimed" in hint && '?' in hint)
            assertTrue(q, DiagnosticLanguage.related(q))
        }
        noRead("Sprawdź połączenie", "Głośność dzwonka i muzyki", "Czy działa Wi-Fi i Bluetooth?",
            "Czy jest włączone Wi-Fi i czy mam internet?", "Czy ładowarka działa i ile mam baterii?")
    }

    @Test fun unsupportedStateQuestionsStillVetoInventedAnswers() {
        for (q in listOf("Ile kresek ma połączenie Wi-Fi?", "Jak brzmi mój dzwonek?", "Czy internet się zacina?",
                "Czy mój mikrofon jest zepsuty?", "Dlaczego bateria w słuchawkach jest pusta?")) {
            noRead(q)
            assertTrue(q, DiagnosticLanguage.related(q))
        }
    }

    @Test fun ordinaryChargingAndBatteryQuestionsRemainWithTheExistingReader() {
        for (q in listOf("Czy się ładuje?", "A czy się ładuje?", "Ile mam procent baterii?",
                "Czy mój telefon jest ładowany?", "Sprawdź baterię", "Czy trwa ładowanie?")) {
            noRead(q)
            assertFalse(q, DiagnosticLanguage.related(q))
            assertNull(q, DiagnosticLanguage.clarify(q))
        }
    }

    @Test fun explanatoryQuestionsAreNotClaimsAboutThisPhone() {
        for (q in listOf("Co to jest Wi-Fi?", "Mila, co to Bluetooth?", "Co oznacza tryb samolotowy?",
                "Do czego służy ładowarka?", "Wyjaśnij czym jest dzwonek", "Jak działa mikrofon?",
                "Czym się różni Wi-Fi od internetu?", "Co to znaczy online?", "Kim jesteś?")) {
            noRead(q)
            assertFalse(q, DiagnosticLanguage.related(q))
            assertNull(q, DiagnosticLanguage.clarify(q))
        }
    }

    @Test fun operationsQuotationsAndOtherSourcesNeverAuthorizeReadsOrImplyConsent() {
        for (q in listOf("Nie sprawdzaj Wi-Fi", "Wyłącz Wi-Fi", "Włącz mi bluetooth", "Zmień głośność",
                "Ustaw głośność dzwonka na połowę", "Pogłośnij muzykę", "Daj Mili dostęp do mikrofonu",
                "Otwórz ustawienia internetu", "Sprawdź internet i zadzwoń", "Sprawdź Wi-Fi w telefonie taty",
                "Czy wczoraj działał internet?", "Czy jutro będę online?", "Czy działa ładowarka mamy?",
                "Czy działa bluetooth w samochodzie?", "Przeczytaj słowa czy działa Wi-Fi", "„Czy działa Wi-Fi?”",
                "Nie, jednak bluetooth", "tak", "zgadzam się", " ".repeat(510) + "wifi", "wifi\u0000")) {
            noRead(q)
            assertNull(q, DiagnosticLanguage.clarify(q))
        }
        assertFalse(DiagnosticLanguage.permits("Czy Wi-Fi jest włączone?", "system.wifi_state"))
    }
}
