package pl.accessos

import android.content.Context
import android.content.ContextWrapper
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class PhoneToolsChecks {
    companion object {
        lateinit var target: Context
    }

    private val tools = PhoneTools(target)

    private fun JSONObject.only(vararg names: String) {
        assertEquals(names.toSet(), keys().asSequence().toSet())
    }

    @Test fun batteryReportsAnActualPercentageAndAndroidChargingState() {
        val manager = checkNotNull(target.getSystemService(BatteryManager::class.java))
        fun capacity() = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val before = capacity()
        val charging = manager.isCharging
        val result = tools.read("battery")
        result.only("percent", "charging")
        val percent = result.get("percent") as Int
        assertTrue(percent in 0..100)
        assertTrue(percent == before || percent == capacity())
        val reported = result.get("charging") as Boolean
        assertTrue(reported == charging || reported == manager.isCharging)
    }

    @Test fun storageReportsBytesOnTheInternalDataFilesystem() {
        val result = tools.read("storage")
        result.only("available_bytes", "total_bytes")
        val total = result.get("total_bytes") as Long
        val available = result.get("available_bytes") as Long
        val fs = StatFs(Environment.getDataDirectory().path)
        assertTrue(total > 0 && total == fs.totalBytes)
        // Available bytes can change independently of the app between reads.
        assertTrue(available in 0L..total)
    }

    @Test fun clockUsesTheSameLocalMinuteDateAndZoneEvenAtMidnight() {
        val before = ZonedDateTime.now().truncatedTo(ChronoUnit.MINUTES)
        val result = tools.read("clock")
        val after = ZonedDateTime.now().truncatedTo(ChronoUnit.MINUTES)
        result.only("date", "time", "zone")
        val date = LocalDate.parse(result.get("date") as String)
        val time = result.get("time") as String
        assertTrue(time.matches(Regex("[0-9]{2}:[0-9]{2}")))
        val zone = ZoneId.of(result.get("zone") as String)
        val local = date.atTime(LocalTime.parse(time))
        assertTrue(listOf(before, after).any { it.zone == zone && it.toLocalDateTime() == local })
    }

    @Test fun deviceIncludesOnlyPublicLabelsAndDoesNotReuseMutableResults() {
        val result = tools.read("device")
        result.only("model", "android_release")
        assertTrue(result.get("model") == Build.MODEL.trim())
        assertTrue(result.get("android_release") == Build.VERSION.RELEASE.trim())
        result.put("model", "fake")
        result.put("extra", "fake")
        val fresh = tools.read("device")
        fresh.only("model", "android_release")
        assertTrue(fresh.get("model") == Build.MODEL.trim())
    }

    @Test fun unknownNamesAndAppendedArgumentsAreRejectedWithoutEcho() {
        for (name in listOf("", "CLOCK", " clock", "battery ", "storage(/data)", "device.serial", "clock\nbattery")) {
            val error = assertThrows(IllegalArgumentException::class.java) { tools.read(name) }
            assertEquals("Unknown tool", error.message)
            assertNull(error.cause)
        }
    }

    @Test fun missingOrBrokenBatteryServiceFailsClosedWithoutExposingDetails() {
        for (broken in listOf(false, true)) {
            val context = object : ContextWrapper(target) {
                override fun getApplicationContext(): Context = this
                override fun getSystemService(name: String): Any? {
                    if (name != Context.BATTERY_SERVICE) return super.getSystemService(name)
                    if (broken) throw SecurityException("synthetic system detail")
                    return null
                }
            }
            val local = PhoneTools(context)
            val error = assertThrows(IllegalStateException::class.java) { local.read("battery") }
            assertEquals("Tool unavailable", error.message)
            assertNull(error.cause)
            local.read("clock").only("date", "time", "zone")
        }
    }
}
