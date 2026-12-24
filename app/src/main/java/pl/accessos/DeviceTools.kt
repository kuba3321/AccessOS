package pl.accessos

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import org.json.JSONObject

internal val deviceLabels = mapOf(
    "screen" to "panel testowy",
    "power" to "zasilanie", "network" to "sieć", "wifi" to "Wi-Fi", "bluetooth" to "Bluetooth",
    "volume" to "głośność", "outputs" to "wyjścia dźwięku", "memory" to "pamięć RAM",
    "system" to "funkcje systemu", "apps" to "widoczność aplikacji", "permissions" to "uprawnienia AccessOS"
)

// Only the two device modes use this registry. No user-supplied arguments, paths or package names.
internal class DeviceTools(context: Context) : DiagnosticSource {
    private val app = context.applicationContext
    private val phone = PhoneTools(context)

    fun read(name: String): JSONObject {
        require(name in deviceLabels || name in toolLabels) { "Unknown tool" }
        return try {
            when (name) {
                "screen" -> ScreenLab.read()
                "power" -> power()
                "network" -> network()
                "wifi" -> wifi()
                "bluetooth" -> bluetooth()
                "volume" -> volume()
                "outputs" -> outputs()
                "memory" -> memory()
                "system" -> system()
                "apps" -> apps()
                "permissions" -> permissions()
                else -> phone.read(name)
            }
        } catch (_: SecurityException) {
            unavailable("denied")
        } catch (_: UnsupportedOperationException) {
            unavailable("unsupported")
        } catch (_: Exception) {
            // Includes sanitized PhoneTools errors. Never return exception messages.
            unavailable("unknown")
        }
    }

    private fun unavailable(reason: String) = JSONObject().put("unavailable", reason)

    private inline fun <reified T : Any> service(): T =
        app.getSystemService(T::class.java) ?: throw UnsupportedOperationException()

    private fun checkPermission(permission: String) {
        if (app.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) throw SecurityException()
    }

    override fun powerSupply(): PowerSupply {
        // A null receiver reads the latest protected system broadcast without subscribing.
        val status = checkNotNull(app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        check(status.action == Intent.ACTION_BATTERY_CHANGED)
        val plugged = status.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        check(plugged >= 0)
        val supply = when (plugged) {
            0 -> "battery"
            BatteryManager.BATTERY_PLUGGED_AC -> "ac"
            BatteryManager.BATTERY_PLUGGED_USB -> "usb"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
            else -> if (Build.VERSION.SDK_INT >= 33 && plugged == BatteryManager.BATTERY_PLUGGED_DOCK) "dock" else "other"
        }
        val charge = when (status.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "charging"
            BatteryManager.BATTERY_STATUS_FULL -> "full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING, BatteryManager.BATTERY_STATUS_DISCHARGING -> "idle"
            else -> "unknown"
        }
        return PowerSupply(supply, charge)
    }

    override fun powerSaving(): Boolean = service<PowerManager>().isPowerSaveMode

    private fun power(): JSONObject {
        val supply = powerSupply()
        val power = service<PowerManager>()
        return JSONObject().put("supply", supply.source).put("power_save", power.isPowerSaveMode)
            .put("interactive", power.isInteractive).put("idle", power.isDeviceIdleMode)
    }

    override fun airplaneMode(): Boolean {
        val airplane = Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON)
        check(airplane == 0 || airplane == 1)
        return airplane == 1
    }

    override fun activeNetwork(): NetworkState {
        checkPermission(Manifest.permission.ACCESS_NETWORK_STATE)
        val manager = service<ConnectivityManager>()
        val active = manager.activeNetwork
        val caps = active?.let { manager.getNetworkCapabilities(it) }
        // A VPN can advertise its underlying transport as well. A vanished network is an
        // inconclusive read. With no default network the two capability flags are false.
        if (active != manager.activeNetwork) throw DiagnosticChanged()
        check(active == null || caps != null)
        val transport = when {
            caps == null -> "none"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }
        return NetworkState(transport,
            validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            internet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
            portal = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true,
            suspended = caps != null && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED),
            metered = caps != null && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
    }

    private fun network(): JSONObject {
        val active = activeNetwork()
        return JSONObject().put("transport", active.transport).put("airplane", airplaneMode())
            .put("validated", active.validated).put("metered", active.metered)
    }

    override fun wifiState(): String {
        checkPermission(Manifest.permission.ACCESS_WIFI_STATE)
        if (!app.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI)) throw UnsupportedOperationException()
        return when (service<WifiManager>().wifiState) {
            WifiManager.WIFI_STATE_ENABLED -> "on"
            WifiManager.WIFI_STATE_DISABLED -> "off"
            WifiManager.WIFI_STATE_ENABLING -> "enabling"
            WifiManager.WIFI_STATE_DISABLING -> "disabling"
            else -> error("Unknown Wi-Fi state")
        }
    }

    private fun wifi() = JSONObject().put("state", wifiState())

    override fun adapterState(): String {
        if (!app.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)) return "unsupported"
        if (Build.VERSION.SDK_INT <= 30) checkPermission(Manifest.permission.BLUETOOTH)
        val adapter = service<BluetoothManager>().adapter ?: return "unsupported"
        return when (adapter.state) {
            BluetoothAdapter.STATE_ON -> "on"
            BluetoothAdapter.STATE_OFF -> "off"
            BluetoothAdapter.STATE_TURNING_ON -> "enabling"
            BluetoothAdapter.STATE_TURNING_OFF -> "disabling"
            else -> "unknown"
        }
    }

    private fun bluetooth(): JSONObject {
        val output = "bluetooth" in outputKinds(service<AudioManager>())
        // Access refers only to the local adapter state. No pairing, scan or connection query.
        val state = try {
            adapterState()
        } catch (_: SecurityException) {
            "denied"
        } catch (_: UnsupportedOperationException) {
            "unsupported"
        }
        return JSONObject().put("access", state != "denied" && state != "unsupported")
            .put("state", state).put("audio_output", output)
    }

    private fun mode(audio: AudioManager) = when (audio.ringerMode) {
        AudioManager.RINGER_MODE_NORMAL -> "normal"
        AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
        AudioManager.RINGER_MODE_SILENT -> "silent"
        else -> error("Unknown ringer mode")
    }

    private fun filter() = when (service<NotificationManager>().currentInterruptionFilter) {
        NotificationManager.INTERRUPTION_FILTER_ALL -> "all"
        NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "priority"
        NotificationManager.INTERRUPTION_FILTER_NONE -> "none"
        NotificationManager.INTERRUPTION_FILTER_ALARMS -> "alarms"
        else -> "unknown"
    }

    private fun channelScale(audio: AudioManager, stream: Int): Pair<Int, Int> {
        val max = audio.getStreamMaxVolume(stream)
        val value = audio.getStreamVolume(stream)
        check(max in 0..10000 && value in 0..max)
        return value to max
    }

    private fun level(audio: AudioManager, stream: Int): VolumeLevel {
        val (value, max) = channelScale(audio, stream)
        return VolumeLevel(value, max, audio.isStreamMute(stream))
    }

    override fun ringVolume(): Ringer {
        val audio = service<AudioManager>()
        val initial = mode(audio)
        val ring = Ringer(level(audio, AudioManager.STREAM_RING), initial, filter())
        if (initial != mode(audio)) throw DiagnosticChanged()
        return ring
    }

    override fun mediaVolume(): VolumeLevel = level(service<AudioManager>(), AudioManager.STREAM_MUSIC)

    private fun volume(): JSONObject {
        val audio = service<AudioManager>()
        val result = JSONObject()
        fun channel(key: String, stream: Int) {
            val (value, max) = channelScale(audio, stream)
            result.put(key, value).put(key + "_max", max)
        }
        channel("media", AudioManager.STREAM_MUSIC)
        channel("ring", AudioManager.STREAM_RING)
        channel("alarm", AudioManager.STREAM_ALARM)
        return result.put("ringer", mode(audio)).put("media_muted", audio.isStreamMute(AudioManager.STREAM_MUSIC))
            .put("mic_muted", audio.isMicrophoneMute).put("dnd", filter())
    }

    // Available output types only. Do not infer the route of any particular audio track.
    override fun audioOutputs(): Set<String> = outputKinds(service<AudioManager>(), distinguishHeadsets = true)

    private fun outputKinds(audio: AudioManager, distinguishHeadsets: Boolean = false) =
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { device -> when (device.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> "speaker"
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "earpiece"
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES ->
                if (distinguishHeadsets) "wired_headset" else "wired"
            AudioDeviceInfo.TYPE_USB_HEADSET -> if (distinguishHeadsets) "usb_headset" else "usb"
            AudioDeviceInfo.TYPE_BLE_HEADSET -> if (distinguishHeadsets) "ble_headset" else "bluetooth"
            AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL, AudioDeviceInfo.TYPE_AUX_LINE -> "wired"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_BLE_BROADCAST -> "bluetooth"
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "usb"
            AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC, AudioDeviceInfo.TYPE_HDMI_EARC -> "hdmi"
            else -> "other"
        } }.toSet()

    private fun outputs(): JSONObject {
        val audio = service<AudioManager>()
        val kinds = outputKinds(audio)
        return JSONObject().apply {
            for (key in listOf("speaker", "earpiece", "wired", "bluetooth", "usb", "hdmi", "other")) {
                put(key, key in kinds)
            }
            put("fixed_volume", audio.isVolumeFixed)
        }
    }

    private fun memory(): JSONObject {
        val info = ActivityManager.MemoryInfo()
        service<ActivityManager>().getMemoryInfo(info)
        check(info.totalMem in 1L until (1L shl 53) && info.availMem in 0L..info.totalMem)
        return JSONObject().put("available_bytes", info.availMem).put("total_bytes", info.totalMem)
            .put("low", info.lowMemory)
    }

    private fun system(): JSONObject {
        val sdk = Build.VERSION.SDK_INT
        check(sdk in 28..1000)
        val pm = app.packageManager
        return JSONObject().put("sdk", sdk).put("low_ram", service<ActivityManager>().isLowRamDevice)
            .put("has_camera", pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY))
            .put("has_flash", pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH))
            .put("has_nfc", pm.hasSystemFeature(PackageManager.FEATURE_NFC))
            .put("has_microphone", pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE))
    }

    override fun microphoneGranted(): Boolean =
        app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override fun connectionMode() = when {
        !MilaVault.configured(app) -> ConnectionMode.LOCAL
        MilaEndpoint.provisionable -> ConnectionMode.CONFIGURED
        else -> ConnectionMode.BLOCKED
    }

    private fun permissions(): JSONObject {
        // Only this process. No permission prompts or access to the data behind these grants.
        fun has(name: String) = app.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
        return JSONObject().put("microphone", microphoneGranted())
            .put("network_state", has(Manifest.permission.ACCESS_NETWORK_STATE))
            .put("wifi_state", has(Manifest.permission.ACCESS_WIFI_STATE))
            .put("camera", has(Manifest.permission.CAMERA))
            .put("contacts", has(Manifest.permission.READ_CONTACTS))
            .put("location", has(Manifest.permission.ACCESS_COARSE_LOCATION) || has(Manifest.permission.ACCESS_FINE_LOCATION))
    }

    private fun apps(): JSONObject {
        // A negative means the app was not visible to this process in this profile.
        val pm = app.packageManager
        fun visible(name: String) = try {
            pm.getApplicationInfo(name, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
        return JSONObject().put("gmail_visible", visible("com.google.android.gm"))
            .put("maps_visible", visible("com.google.android.apps.maps"))
            .put("chrome_visible", visible("com.android.chrome"))
            .put("youtube_visible", visible("com.google.android.youtube"))
            .put("play_store_visible", visible("com.android.vending"))
    }
}
