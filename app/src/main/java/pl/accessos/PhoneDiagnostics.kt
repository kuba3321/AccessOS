package pl.accessos

import android.content.Context

internal data class PowerSupply(val source: String, val charge: String)
internal data class NetworkState(val transport: String, val validated: Boolean,
    val portal: Boolean = false, val suspended: Boolean = false, val metered: Boolean = false,
    val internet: Boolean = false)
internal data class VolumeLevel(val value: Int, val maximum: Int, val muted: Boolean)
internal data class Ringer(val level: VolumeLevel, val mode: String, val filter: String)
internal enum class ConnectionMode { LOCAL, CONFIGURED, BLOCKED }
internal class DiagnosticChanged : IllegalStateException()

/** Only system facts used by local speech. No input names, settings keys or identifiers. */
internal interface DiagnosticSource {
    fun powerSupply(): PowerSupply
    fun powerSaving(): Boolean
    fun wifiState(): String
    fun activeNetwork(): NetworkState
    fun airplaneMode(): Boolean
    fun ringVolume(): Ringer
    fun mediaVolume(): VolumeLevel
    fun adapterState(): String
    fun audioOutputs(): Set<String>
    fun microphoneGranted(): Boolean
    fun connectionMode(): ConnectionMode
}

internal class PhoneDiagnostics(private val source: DiagnosticSource) {
    constructor(context: Context) : this(DeviceTools(context))

    fun spoken(field: String): String {
        require(field in diagnosticNames)
        return report { measured(field) }
    }

    fun measured(field: String): String = when (field) {
        "supply" -> supply(source.powerSupply())
        "saver" -> {
            if (source.powerSaving()) "Oszczędzanie energii jest włączone." else "Oszczędzanie energii jest wyłączone."
        }
        "wifi" -> wifi()
        "network" -> transport(source.activeNetwork())
        "internet" -> internet(source.activeNetwork())
        "airplane" -> {
            if (source.airplaneMode()) "Tryb samolotowy jest włączony." else "Tryb samolotowy jest wyłączony."
        }
        "ring" -> ringer(source.ringVolume())
        "media" -> {
            val volume = source.mediaVolume()
            val level = scale(volume)
            if (volume.muted || volume.value == 0) "Multimedia są wyciszone. Poziom $level."
            else "Głośność multimediów to $level."
        }
        "bluetooth" -> {
            when (source.adapterState()) {
                "on" -> "Bluetooth jest włączony."
                "off" -> "Bluetooth jest wyłączony."
                "enabling" -> "Bluetooth właśnie się włącza."
                "disabling" -> "Bluetooth właśnie się wyłącza."
                "unsupported" -> throw UnsupportedOperationException()
                else -> error("Unknown adapter state")
            }
        }
        "outputs" -> outputs(source.audioOutputs())
        "microphone" -> {
            if (source.microphoneGranted()) "Mam zgodę na korzystanie z mikrofonu."
            else "Nie mam zgody na mikrofon. Możesz ją nadać w uprawnieniach aplikacji."
        }
        "connection" -> {
            when (source.connectionMode()) {
                ConnectionMode.LOCAL -> "Nie ma zapisanego profilu połączenia. Działam lokalnie."
                ConnectionMode.CONFIGURED -> "Profil połączenia jest zapisany. Nie sprawdzałam, czy serwer odpowiada."
                ConnectionMode.BLOCKED -> "Profil jest zapisany, ale połączenie w tej wersji jest niedostępne."
            }
        }
        else -> throw IllegalArgumentException("Unknown diagnostic")
    }

    private inline fun report(read: () -> String): String = try {
        read()
    } catch (e: Exception) {
        failure(e)
    }

    fun failure(e: Exception) = when (e) {
        is DiagnosticChanged -> "Stan telefonu zmienił się podczas odczytu. Zapytaj jeszcze raz."
        is SecurityException -> "Nie mam uprawnień, żeby to sprawdzić."
        is UnsupportedOperationException -> "Ten telefon nie obsługuje tego odczytu."
        else -> "Nie udało mi się tego sprawdzić. Spróbuj ponownie."
    }

    private fun supply(power: PowerSupply): String {
        val source = when (power.source) {
            "battery" -> {
                if (power.charge == "charging") throw DiagnosticChanged()
                return "Telefon korzysta z baterii. Nie wykrywa zewnętrznego zasilania."
            }
            "ac" -> "ładowarkę sieciową"
            "usb" -> "zasilanie przez USB"
            "wireless" -> "zasilanie bezprzewodowe"
            "dock" -> "stację dokującą"
            "other" -> "zewnętrzne zasilanie"
            else -> error("Unknown power source")
        }
        val charge = when (power.charge) {
            "charging" -> "Bateria się ładuje."
            "full" -> "Bateria jest pełna."
            "idle" -> "Bateria się nie ładuje."
            else -> "Nie wiem, czy bateria się ładuje."
        }
        return "Telefon wykrywa $source. $charge"
    }

    private fun wifi() = when (source.wifiState()) {
        "on" -> "Wi-Fi jest włączone."
        "off" -> "Wi-Fi jest wyłączone."
        "enabling" -> "Wi-Fi właśnie się włącza."
        "disabling" -> "Wi-Fi właśnie się wyłącza."
        else -> error("Unknown Wi-Fi state")
    }

    private fun transport(link: NetworkState) = when (link.transport) {
        "none" -> "Brak aktywnej sieci."
        "wifi" -> "Telefon korzysta z Wi-Fi."
        "cellular" -> "Telefon korzysta z sieci komórkowej."
        "vpn" -> "Aktywne jest połączenie VPN."
        "ethernet" -> "Telefon korzysta z sieci przewodowej."
        "other" -> "Jest aktywne połączenie z siecią. Nie znam jej rodzaju."
        else -> error("Unknown network")
    }

    private fun internet(link: NetworkState): String {
        val connection = transport(link)
        if (link.transport == "none") {
            val reason = report { if (source.airplaneMode()) "Tryb samolotowy jest włączony." else wifi() }
            // The default route can change while reading the two independent switches.
            if (source.activeNetwork() != link) throw DiagnosticChanged()
            return "$connection $reason"
        }
        val result = when {
            link.suspended -> "Przesyłanie danych jest chwilowo wstrzymane."
            link.portal -> "Ta sieć może wymagać zalogowania."
            !link.internet || !link.validated -> "Android nie potwierdził dostępu do internetu."
            else -> "Android potwierdził dostęp do internetu. Nie sprawdzałam poszczególnych stron."
        }
        return "$connection $result"
    }

    private fun scale(level: VolumeLevel): String {
        check(level.maximum in 1..10000 && level.value in 0..level.maximum)
        return "${level.value} na ${level.maximum}"
    }

    private fun ringer(ring: Ringer): String {
        val level = scale(ring.level)
        val status = when (ring.mode) {
            "vibrate" -> "Telefon jest w trybie wibracji. Dzwonek jest wyciszony."
            "silent" -> "Telefon jest w trybie cichym. Dzwonek jest wyciszony."
            "normal" -> if (ring.level.muted || ring.level.value == 0) "Dzwonek jest wyciszony."
                else "Głośność dzwonka to $level."
            else -> error("Unknown ringer mode")
        }
        return when (ring.filter) {
            "all" -> status
            "priority", "none", "alarms" -> "$status Tryb Nie przeszkadzać może ograniczać dzwonienie."
            else -> "$status Nie znam stanu trybu Nie przeszkadzać."
        }
    }

    private fun outputs(available: Set<String>): String {
        val headsets = listOfNotNull(
            "słuchawki przewodowe".takeIf { "wired_headset" in available },
            "słuchawki USB".takeIf { "usb_headset" in available },
            "słuchawki Bluetooth".takeIf { "ble_headset" in available }
        )
        val ambiguous = listOfNotNull(
            "wyjście Bluetooth".takeIf { "bluetooth" in available },
            "wyjście USB".takeIf { "usb" in available },
            "wyjście przewodowe".takeIf { "wired" in available },
            "inne wyjście audio".takeIf { "other" in available }
        )
        val names = headsets + ambiguous + listOfNotNull(
            "wyjście HDMI".takeIf { "hdmi" in available },
            "głośnik".takeIf { "speaker" in available },
            "słuchawkę telefonu".takeIf { "earpiece" in available }
        )
        check(names.isNotEmpty())
        val status = when {
            headsets.isNotEmpty() -> "Nie wiem, które wyjście teraz gra."
            ambiguous.isNotEmpty() -> "Nie wiem, czy to słuchawki ani które wyjście teraz gra."
            else -> "Nie wykryłam podłączonych słuchawek. Nie wiem, które wyjście teraz gra."
        }
        return "Telefon wykrywa " + names.joinToString(", ") + ". $status"
    }
}
