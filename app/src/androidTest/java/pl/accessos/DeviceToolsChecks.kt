package pl.accessos

import android.Manifest
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DeviceToolsChecks {
    companion object {
        lateinit var target: Context
    }

    private val tools = DeviceTools(target)
    private val radio = setOf("on", "off", "enabling", "disabling")

    private fun JSONObject.only(vararg names: String) {
        assertEquals(names.toSet(), keys().asSequence().toSet())
    }

    private fun JSONObject.flags(vararg names: String) {
        names.forEach { assertTrue(get(it) is Boolean) }
    }

    private fun JSONObject.unavailable(reason: String) {
        only("unavailable")
        assertEquals(reason, get("unavailable"))
    }

    @Test fun dispatchHasAnExactArgumentFreeAllowlist() {
        assertEquals(setOf("battery", "clock", "storage", "device"), toolLabels.keys)
        assertEquals(setOf("power", "network", "wifi", "bluetooth", "volume", "outputs", "memory",
            "system", "apps", "permissions", "screen"), deviceLabels.keys)
        for (name in listOf("", "Power", " wifi", "apps ", "apps(com.android.chrome)", "com.android.chrome",
            "network.ssid", "outputs\nvolume", "volume.set", "storage_fit", "battery(1)")) {
            val error = assertThrows(IllegalArgumentException::class.java) { tools.read(name) }
            assertEquals("Unknown tool", error.message)
            assertNull(error.cause)
        }
        tools.read("battery").only("percent", "charging")
        tools.read("clock").only("date", "time", "zone")
        tools.read("storage").only("available_bytes", "total_bytes")
        tools.read("device").only("model", "android_release")
    }

    @Test fun appRequestsOnlyThePilotPermissionsAndNormalStateReads() {
        val info = target.packageManager.getPackageInfo(target.packageName, PackageManager.GET_PERMISSIONS)
        // This checks declarations only. Contacts and calendar still require separate runtime grants.
        val allowed = mutableSetOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.VIBRATE,
            Manifest.permission.USE_BIOMETRIC, Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR, Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.ACCESS_NETWORK_STATE, Manifest.permission.ACCESS_WIFI_STATE)
        if (Build.VERSION.SDK_INT <= 30) allowed.add(Manifest.permission.BLUETOOTH)
        assertEquals(allowed, info.requestedPermissions.orEmpty().toSet())
    }

    @Test fun onlyOurOwnPermissionFlagsAreExposedWithoutRequests() {
        val result = tools.read("permissions")
        result.only("microphone", "network_state", "wifi_state", "camera", "contacts", "location")
        assertEquals(target.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
            result.get("microphone"))
        for (key in listOf("network_state", "wifi_state")) assertEquals(true, result.get(key))
        for (key in listOf("camera", "contacts", "location")) assertEquals(false, result.get(key))
    }

    @Test fun powerReturnsOnlySourceAndPowerFlags() {
        val result = tools.read("power")
        result.only("supply", "power_save", "interactive", "idle")
        assertTrue(result.get("supply") in setOf("battery", "ac", "usb", "wireless", "dock", "other"))
        result.flags("power_save", "interactive", "idle")
        val power = checkNotNull(target.getSystemService(PowerManager::class.java))
        assertEquals(power.isPowerSaveMode, result.get("power_save"))
    }

    @Test fun missingPowerSourceIsNeverAssumedToMeanOnBattery() {
        val status = Intent(Intent.ACTION_BATTERY_CHANGED)
        val context = object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this
            override fun registerReceiver(receiver: BroadcastReceiver?, filter: IntentFilter): Intent {
                assertNull(receiver)
                assertTrue(filter.hasAction(Intent.ACTION_BATTERY_CHANGED))
                return status
            }
        }
        val local = DeviceTools(context)
        val diagnostics = PhoneDiagnostics(context)
        local.read("power").unavailable("unknown")
        assertTrue(diagnostics.spoken("supply").contains("Nie udało"))
        status.putExtra(BatteryManager.EXTRA_PLUGGED, BatteryManager.BATTERY_PLUGGED_USB)
        assertEquals("usb", local.read("power").get("supply"))
        assertTrue(diagnostics.spoken("supply").contains("Nie wiem"))
        status.putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_CHARGING)
        assertTrue(diagnostics.spoken("supply").contains("Bateria się ładuje"))
        status.putExtra(BatteryManager.EXTRA_PLUGGED, 0)
        assertEquals("battery", local.read("power").get("supply"))
        assertTrue(diagnostics.spoken("supply").contains("zmienił"))
        status.putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_DISCHARGING)
        assertTrue(diagnostics.spoken("supply").contains("z baterii"))
    }

    @Test fun localSpeechReadsOnlyTheRequestedStateAndNeverExposesServiceErrors() {
        val context = object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this
            override fun checkSelfPermission(permission: String): Int {
                check(permission in setOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_NETWORK_STATE,
                    Manifest.permission.ACCESS_WIFI_STATE))
                return PackageManager.PERMISSION_DENIED
            }
            override fun getSystemService(name: String): Any = throw AssertionError("Unexpected system read")
        }
        val talk = PhoneDiagnostics(context)
        for (field in listOf("wifi", "network", "internet"))
            assertTrue(talk.spoken(field).contains("uprawnień"))
        assertTrue(talk.spoken("microphone").contains("Nie mam zgody"))
        assertThrows(IllegalArgumentException::class.java) { talk.spoken("apps") }
    }

    @Test fun diagnosticValuesMatchTheExistingAndroidReadings() {
        val supply = tools.read("power")
        assertEquals(supply.getString("supply"), tools.powerSupply().source)
        assertEquals(supply.getBoolean("power_save"), tools.powerSaving())
        val network = tools.read("network")
        val current = tools.activeNetwork()
        assertEquals(network.getString("transport"), current.transport)
        assertEquals(network.getBoolean("validated"), current.validated)
        assertEquals(network.getBoolean("airplane"), tools.airplaneMode())
        val volume = tools.read("volume")
        val ring = tools.ringVolume()
        val media = tools.mediaVolume()
        assertEquals(volume.getInt("ring"), ring.level.value)
        assertEquals(volume.getInt("ring_max"), ring.level.maximum)
        assertEquals(volume.getString("ringer"), ring.mode)
        assertEquals(volume.getString("dnd"), ring.filter)
        assertEquals(volume.getInt("media"), media.value)
        assertEquals(volume.getInt("media_max"), media.maximum)
        assertEquals(volume.getBoolean("media_muted"), media.muted)
        assertEquals(tools.read("permissions").getBoolean("microphone"), tools.microphoneGranted())
        assertEquals(!MilaVault.configured(target), tools.connectionMode() == ConnectionMode.LOCAL)
        val talk = PhoneDiagnostics(target)
        for (field in listOf("supply", "saver", "wifi", "network", "internet", "airplane",
            "ring", "media", "bluetooth", "outputs", "microphone", "connection")) {
            val spoken = talk.spoken(field)
            assertTrue(field, spoken.length in 10..450 && spoken.endsWith('.'))
            assertFalse(field, spoken.contains("://") || spoken.contains(target.packageName))
        }
    }

    @Test fun defaultNetworkAndWifiSwitchAreSeparateWithoutAddressesOrIdentifiers() {
        val network = tools.read("network")
        network.only("transport", "validated", "airplane", "metered")
        network.flags("validated", "airplane", "metered")
        val airplane = Settings.Global.getInt(target.contentResolver, Settings.Global.AIRPLANE_MODE_ON)
        assertEquals(airplane == 1, network.get("airplane"))
        assertTrue(network.get("transport") in setOf("none", "vpn", "wifi", "ethernet", "cellular", "other"))
        if (network.get("transport") == "none") {
            assertEquals(false, network.get("validated"))
            assertEquals(false, network.get("metered"))
        }
        val wifi = tools.read("wifi")
        if (target.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI)) {
            wifi.only("state")
            assertTrue(wifi.get("state") in radio)
        } else wifi.unavailable("unsupported")
    }

    @Test fun outputsAndBluetoothExposeOnlyTypesAndAdapterState() {
        val outputs = tools.read("outputs")
        val names = arrayOf("speaker", "earpiece", "wired", "bluetooth", "usb", "hdmi", "other", "fixed_volume")
        outputs.only(*names)
        outputs.flags(*names)
        val audio = checkNotNull(target.getSystemService(AudioManager::class.java))
        assertEquals(audio.isVolumeFixed, outputs.get("fixed_volume"))
        val bt = tools.read("bluetooth")
        bt.only("access", "state", "audio_output")
        bt.flags("access", "audio_output")
        val state = bt.get("state") as String
        assertTrue(state in radio || state in setOf("unknown", "unsupported", "denied"))
        if (state != "unknown") assertEquals(state in radio, bt.get("access"))
        assertEquals(outputs.get("bluetooth"), bt.get("audio_output"))
    }

    @Test fun volumeUsesSeparateChannelScalesAndMuteFlags() {
        val result = tools.read("volume")
        result.only("media", "media_max", "ring", "ring_max", "alarm", "alarm_max", "ringer",
            "media_muted", "mic_muted", "dnd")
        val audio = checkNotNull(target.getSystemService(AudioManager::class.java))
        for ((key, stream) in listOf("media" to AudioManager.STREAM_MUSIC,
            "ring" to AudioManager.STREAM_RING, "alarm" to AudioManager.STREAM_ALARM)) {
            val max = result.get(key + "_max") as Int
            assertEquals(audio.getStreamMaxVolume(stream), max)
            assertTrue(max in 0..10000 && result.get(key) as Int in 0..max)
        }
        result.flags("media_muted", "mic_muted")
        assertTrue(result.get("ringer") in setOf("silent", "vibrate", "normal"))
        assertTrue(result.get("dnd") in setOf("all", "priority", "none", "alarms", "unknown"))
    }

    @Test fun ramAndFeaturesAreDeviceWideAndContainNoBuildIdentifiers() {
        val memory = tools.read("memory")
        memory.only("available_bytes", "total_bytes", "low")
        val total = memory.get("total_bytes") as Long
        val available = memory.get("available_bytes") as Long
        assertTrue(total in 1L until (1L shl 53) && available in 0L..total)
        memory.flags("low")
        val activity = checkNotNull(target.getSystemService(ActivityManager::class.java))
        val info = ActivityManager.MemoryInfo()
        activity.getMemoryInfo(info)
        assertEquals(info.totalMem, total)
        val system = tools.read("system")
        system.only("sdk", "low_ram", "has_camera", "has_flash", "has_nfc", "has_microphone")
        assertEquals(Build.VERSION.SDK_INT, system.get("sdk"))
        assertEquals(activity.isLowRamDevice, system.get("low_ram"))
        system.flags("has_camera", "has_flash", "has_nfc", "has_microphone")
    }

    @Test fun visibilityReturnsOnlyFiveFlagsAndNeverReturnsCachedMutableObjects() {
        val names = arrayOf("gmail_visible", "maps_visible", "chrome_visible", "youtube_visible", "play_store_visible")
        val apps = tools.read("apps")
        apps.only(*names)
        apps.flags(*names)
        apps.put("extra", "synthetic")
        tools.read("apps").only(*names)
    }

    @Test fun permissionDenialStopsBeforeNetworkOrWifiAccess() {
        val context = object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this
            override fun checkSelfPermission(permission: String) = PackageManager.PERMISSION_DENIED
            override fun getSystemService(name: String): Any = throw AssertionError("Unexpected system read")
        }
        val local = DeviceTools(context)
        local.read("network").unavailable("denied")
        local.read("wifi").unavailable("denied")
    }

    @Test fun serviceFailuresDoNotLeakMessagesOrLeavePartialData() {
        val context = object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this
            override fun getSystemService(name: String): Any? = when (name) {
                Context.BATTERY_SERVICE, Context.NOTIFICATION_SERVICE -> throw SecurityException("synthetic private detail")
                Context.ACTIVITY_SERVICE -> null
                Context.CONNECTIVITY_SERVICE -> throw IllegalStateException("synthetic private detail")
                else -> super.getSystemService(name)
            }
        }
        val local = DeviceTools(context)
        local.read("volume").unavailable("denied")
        val talk = PhoneDiagnostics(context)
        assertTrue(talk.spoken("ring").contains("uprawnień"))
        assertTrue(talk.spoken("media").contains("multimed", ignoreCase = true))
        assertTrue(talk.spoken("internet").contains("Nie udało"))
        local.read("memory").unavailable("unsupported")
        local.read("network").unavailable("unknown")
        // PhoneTools has already removed the cause of the exception.
        local.read("battery").unavailable("unknown")
        local.read("clock").only("date", "time", "zone")
    }
}
