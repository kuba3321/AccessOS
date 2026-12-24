package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PhoneDiagnosticsTest {
    private val fields = listOf("supply", "saver", "wifi", "network", "internet", "airplane",
        "ring", "media", "bluetooth", "outputs", "microphone", "connection")
    private val reads = mutableListOf<String>()
    private var failure: Exception? = null
    private var supply = PowerSupply("usb", "charging")
    private var saver = true
    private var wifi = "on"
    private var link = NetworkState("wifi", validated = true, internet = true)
    private var nextLink: NetworkState? = null
    private var airplane = false
    private var ring = Ringer(VolumeLevel(3, 7, false), "normal", "all")
    private var media = VolumeLevel(12, 15, false)
    private var bluetooth = "off"
    private var outputs = setOf("speaker", "earpiece")
    private var permission = true
    private var connection = ConnectionMode.LOCAL

    private fun <T> read(name: String, value: T): T {
        reads += name
        failure?.let { throw it }
        return value
    }

    private val phone = PhoneDiagnostics(object : DiagnosticSource {
        override fun powerSupply() = read("supply", supply)
        override fun powerSaving() = read("saver", saver)
        override fun wifiState() = read("wifi", wifi)
        override fun activeNetwork() = read("network", link).also { nextLink?.let { link = it } }
        override fun airplaneMode() = read("airplane", airplane)
        override fun ringVolume() = read("ring", ring)
        override fun mediaVolume() = read("media", media)
        override fun adapterState() = read("bluetooth", bluetooth)
        override fun audioOutputs() = read("outputs", outputs)
        override fun microphoneGranted() = read("microphone", permission)
        override fun connectionMode() = read("connection", connection)
    })

    private fun expect(field: String, vararg phrases: String) {
        reads.clear()
        val answer = phone.spoken(field)
        for (phrase in phrases) assertTrue("$field: $answer / missing $phrase", answer.contains(phrase, true))
        if (field != "internet") assertEquals(listOf(field), reads)
    }

    @Test fun chargerPresenceAndActualChargingAreSeparate() {
        expect("supply", "USB", "bateria się ładuje")
        supply = PowerSupply("wireless", "full")
        expect("supply", "bezprzewodowe", "pełna")
        supply = PowerSupply("ac", "idle")
        expect("supply", "ładowarkę", "nie ładuje")
        supply = PowerSupply("dock", "unknown")
        expect("supply", "stację", "nie wiem")
        supply = PowerSupply("battery", "idle")
        expect("supply", "z baterii")
        supply = PowerSupply("battery", "charging")
        expect("supply", "zmienił")
    }

    @Test fun saverDoesNotReadBatteryOrInteractiveState() {
        expect("saver", "oszczędzanie energii", "włączone")
        saver = false
        expect("saver", "wyłączone")
    }

    @Test fun wifiSwitchDoesNotClaimInternetOrReadANetwork() {
        expect("wifi", "Wi-Fi", "włączone")
        wifi = "off"
        expect("wifi", "wyłączone")
        wifi = "enabling"
        expect("wifi", "włącza")
        wifi = "disabling"
        expect("wifi", "wyłącza")
    }

    @Test fun networkReportsTheActiveTransportAlone() {
        expect("network", "Wi-Fi")
        link = NetworkState("cellular", false)
        expect("network", "komórkowej")
        link = NetworkState("vpn", true)
        expect("network", "VPN")
        link = NetworkState("none", false)
        expect("network", "brak aktywnej sieci")
    }

    @Test fun onlyAndroidValidationConfirmsInternetAndIsNotASiteGuarantee() {
        expect("internet", "potwierdził dostęp", "stron")
        assertEquals(listOf("network"), reads)
        link = NetworkState("wifi", false, internet = true)
        expect("internet", "Wi-Fi", "nie potwierdził dostępu")
        assertEquals(listOf("network"), reads)
        link = NetworkState("wifi", false, portal = true)
        expect("internet", "zalogowania")
        link = NetworkState("cellular", true, suspended = true)
        expect("internet", "wstrzymane")
    }

    @Test fun noDefaultNetworkChecksOnlyRelevantSwitches() {
        link = NetworkState("none", false)
        expect("internet", "brak aktywnej sieci", "Wi-Fi jest włączone")
        assertEquals(listOf("network", "airplane", "wifi", "network"), reads)
        airplane = true
        expect("internet", "tryb samolotowy", "brak aktywnej sieci")
        assertEquals(listOf("network", "airplane", "network"), reads)
    }

    @Test fun aValidatedLocalOnlyNetworkDoesNotEstablishInternetAccess() {
        link = NetworkState("ethernet", validated = true, internet = false)
        expect("internet", "sieci przewodowej", "nie potwierdził dostępu")
    }

    @Test fun airplaneModeDoesNotGuessWifiState() {
        expect("airplane", "tryb samolotowy", "wyłączony")
        airplane = true
        expect("airplane", "włączony")
    }

    @Test fun aNetworkAppearingDuringDiagnosisInvalidatesTheExplanation() {
        link = NetworkState("none", false)
        nextLink = NetworkState("cellular", true, internet = true)
        expect("internet", "zmienił")
        expect("internet", "potwierdził dostęp")
    }

    @Test fun ringLevelAccountsForVibrateMuteAndDoNotDisturb() {
        expect("ring", "dzwonka", "3 na 7")
        ring = ring.copy(mode = "vibrate")
        expect("ring", "wibracj")
        ring = ring.copy(mode = "silent")
        expect("ring", "dzwonek jest wyciszony")
        ring = ring.copy(mode = "normal", filter = "priority")
        expect("ring", "3 na 7", "Nie przeszkadzać")
        ring = ring.copy(level = VolumeLevel(0, 7, true))
        expect("ring", "wyciszony")
    }

    @Test fun mediaUsesItsOwnScaleAndRejectsImpossibleLevels() {
        expect("media", "multimediów", "12 na 15")
        media = VolumeLevel(0, 15, false)
        expect("media", "wyciszone")
        media = VolumeLevel(6, 15, true)
        expect("media", "wyciszone")
        media = VolumeLevel(16, 15, false)
        expect("media", "nie udało")
    }

    @Test fun bluetoothStateIsNotInferredFromAnAudioDevice() {
        expect("bluetooth", "Bluetooth", "wyłączony")
        bluetooth = "on"
        expect("bluetooth", "włączony")
        bluetooth = "unsupported"
        expect("bluetooth", "nie obsługuje")
        bluetooth = "unknown"
        expect("bluetooth", "nie udało")
    }

    @Test fun onlyConfirmedHeadsetsAreNamedAndNoRouteIsPromised() {
        expect("outputs", "głośnik", "słuchawkę telefonu", "nie wykryłam", "słuchawek",
            "nie wiem, które wyjście teraz gra")
        outputs = setOf("speaker", "wired_headset")
        expect("outputs", "słuchawki przewodowe", "nie wiem")
        outputs = setOf("bluetooth", "speaker")
        expect("outputs", "Bluetooth", "nie wiem, czy to słuchawki")
        outputs = setOf("usb_headset", "ble_headset")
        expect("outputs", "słuchawki USB", "słuchawki Bluetooth")
        outputs = emptySet()
        expect("outputs", "nie udało")
    }

    @Test fun permissionIsNotTheRecordingState() {
        expect("microphone", "mam zgodę", "mikrofon")
        permission = false
        expect("microphone", "nie mam zgody", "uprawnienia")
    }

    @Test fun configurationIsNotConnectionOrConsent() {
        expect("connection", "lokalnie")
        connection = ConnectionMode.CONFIGURED
        expect("connection", "zapisany", "nie sprawdzałam")
        connection = ConnectionMode.BLOCKED
        expect("connection", "zapisany", "niedostępne")
    }

    @Test fun everyReadDistinguishesDenialUnsupportedChangedAndMissingWithoutLeakingDetails() {
        for ((cause, wording) in listOf(
            SecurityException("synthetic") to "uprawnień",
            UnsupportedOperationException("synthetic") to "nie obsługuje",
            DiagnosticChanged() to "zmienił",
            IllegalStateException("synthetic") to "nie udało"
        )) {
            failure = cause
            for (field in fields) {
                val answer = phone.spoken(field)
                assertFalse(answer.contains("synthetic"))
                assertTrue("$field: $answer", answer.contains(wording, true))
            }
        }
    }

    @Test fun unrecognizedFieldsNeverReachAndroid() {
        for (bad in listOf("", "wifi.ssid", "outputs/name", "volume", "apps", "ring ", "NETWORK"))
            assertThrows(IllegalArgumentException::class.java) { phone.spoken(bad) }
        assertTrue(reads.isEmpty())
    }
}
