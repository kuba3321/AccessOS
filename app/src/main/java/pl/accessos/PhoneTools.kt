package pl.accessos

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import org.json.JSONObject
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// Reads only the requested system value. No caller-supplied path, property or identifier.
internal class PhoneTools(context: Context) {
    private val app = context.applicationContext

    fun read(name: String): JSONObject {
        val read = when (name) {
            "battery" -> ::battery
            "storage" -> ::storage
            "clock" -> ::clock
            "device" -> ::device
            else -> throw IllegalArgumentException("Unknown tool")
        }
        return try {
            read()
        } catch (_: Exception) {
            // System exceptions may contain a local path or other implementation details.
            throw IllegalStateException("Tool unavailable")
        }
    }

    fun spoken(field: String): String = when (field) {
        "model" -> "Model telefonu to " + PhoneSpeech.model(read("device").getString("model")) + "."
        "android" -> "Masz Androida " + read("device").getString("android_release") + "."
        "battery" -> "Bateria ma " + read("battery").getInt("percent") + " procent."
        "charging" -> if (read("battery").getBoolean("charging")) "Telefon się ładuje." else "Telefon się nie ładuje."
        "time" -> "Jest " + read("clock").getString("time") + "."
        "date" -> PhoneSpeech.date(java.time.LocalDate.parse(read("clock").getString("date"))) + "."
        "storage" -> {
            val mb = read("storage").getLong("available_bytes") / 1_000_000
            if (mb == 0L) "Dla aplikacji zostało mniej niż jeden megabajt."
            else "Dla aplikacji zostało około $mb megabajtów."
        }
        else -> error("Unsupported field")
    }

    private fun battery(): JSONObject {
        val manager = checkNotNull(app.getSystemService(BatteryManager::class.java))
        val percent = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        check(percent in 0..100)
        return JSONObject().put("percent", percent).put("charging", manager.isCharging)
    }

    private fun storage(): JSONObject {
        // Available to apps on the data filesystem, excluding reserved blocks.
        val fs = StatFs(Environment.getDataDirectory().path)
        val total = fs.totalBytes
        val available = fs.availableBytes
        // The receiving JSON parser represents numbers as IEEE-754 doubles.
        check(total in 1L until (1L shl 53) && available in 0L..total)
        return JSONObject().put("available_bytes", available).put("total_bytes", total)
    }

    private fun clock(): JSONObject {
        val now = ZonedDateTime.now()
        check(now.year in 1..9999 && now.zone.id.matches(Regex("[a-zA-Z0-9_+:/-]{1,80}")))
        return JSONObject()
            .put("date", now.toLocalDate().toString())
            .put("time", now.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)))
            .put("zone", now.zone.id)
    }

    private fun device(): JSONObject {
        fun label(raw: String): String {
            val value = raw.trim()
            check(value.isNotEmpty() && !value.equals(Build.UNKNOWN, ignoreCase = true))
            check(value.none { it.isISOControl() })
            return value
        }
        val model = label(Build.MODEL)
        val release = label(Build.VERSION.RELEASE)
        check(model.length <= 128 && release.matches(Regex("[a-zA-Z0-9._+-]{1,32}")))
        return JSONObject().put("model", model).put("android_release", release)
    }
}
