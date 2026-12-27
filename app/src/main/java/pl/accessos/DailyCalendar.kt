package pl.accessos

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean

internal sealed class CalendarReceipt101(val speech: String) {
    class Verified(val eventId: Long) : CalendarReceipt101("Sprawdziłam zapis. Wydarzenie jest w lokalnym kalendarzu Mili.")
    data object Refused : CalendarReceipt101("Nie zapisałam wydarzenia. Sprawdź dostęp do kalendarza i termin.")
    data object Unknown : CalendarReceipt101("Nie mogę sprawdzić zapisu. Sprawdź plan dnia przed ponowną próbą.")
}

// Pin the Calendar Provider account to Mila's local calendar. Never retry an uncertain write.
internal object DailyCalendar {
    fun writable(context: Context) =
        context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    @Synchronized fun save(c: Context, title: String, at: LocalDateTime, zone: ZoneId, pending: AtomicBoolean): String {
        val start = runCatching { Instant.ofEpochMilli(day48Start(title, at, zone)) }.getOrNull()
            ?: return CalendarReceipt101.Refused.speech
        val slot = CalendarSlot101(title, start, start.plusSeconds(3600), zone, 60)
        return saveEvent(c, slot, { pending.get() }, { it() }).speech
    }

    @Synchronized fun save(c: Context, slot: CalendarSlot101, attempt: CalendarWrite101,
                           current: () -> Boolean): CalendarReceipt101 =
        saveEvent(c, slot, { attempt.pending && current() }, attempt::dispatch)

    private fun saveEvent(c: Context, slot: CalendarSlot101, current: () -> Boolean,
                          dispatch: (() -> Boolean) -> Boolean): CalendarReceipt101 {
        var tried = false
        return try {
            val r = c.contentResolver
            val key = c.packageName + ".local"
            val type = CalendarContract.ACCOUNT_TYPE_LOCAL
            val finish = checkNotNull(slot.end).toEpochMilli()
            val start = slot.start.toEpochMilli()
            check(finish > start)
            fun allowed() = current() && Day48.agendaSourceCurrent(c, slot.zone) &&
                writable(c) && start > System.currentTimeMillis()
            if (!allowed()) return CalendarReceipt101.Refused
            fun lookup() = checkNotNull(r.query(Calendars.CONTENT_URI,
                arrayOf(Calendars._ID, Calendars.CALENDAR_ACCESS_LEVEL),
                "${Calendars.ACCOUNT_NAME}=? AND ${Calendars.ACCOUNT_TYPE}=? AND ${Calendars.NAME}=? AND ${Calendars.OWNER_ACCOUNT}=?",
                arrayOf(key,type,key,key),null)).use {
                if (!it.moveToFirst()) null else {
                    check(it.getInt(1) == Calendars.CAL_ACCESS_OWNER)
                    it.getLong(0).also { _ -> check(!it.moveToNext()) }
                }
            }
            val id = lookup()
            val values = ContentValues().apply {
                put(Events.TITLE, slot.title)
                put(Events.DTSTART, start)
                put(Events.DTEND, finish)
                put(Events.EVENT_TIMEZONE, slot.zone.id)
                put(Events.AVAILABILITY, Events.AVAILABILITY_BUSY)
                put(Events.ALL_DAY, 0)
            }
            val eventId = if (id == null) {
                val table = Calendars.CONTENT_URI.buildUpon()
                    .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER,"true")
                    .appendQueryParameter(Calendars.ACCOUNT_NAME,key)
                    .appendQueryParameter(Calendars.ACCOUNT_TYPE,type).build()
                val calendar = ContentProviderOperation.newInsert(table).withValues(ContentValues().apply {
                    put(Calendars.ACCOUNT_NAME,key)
                    put(Calendars.ACCOUNT_TYPE,type)
                    put(Calendars.OWNER_ACCOUNT,key)
                    put(Calendars.NAME,key)
                    put(Calendars.CALENDAR_DISPLAY_NAME,"Mila • na telefonie")
                    put(Calendars.VISIBLE,1)
                    put(Calendars.SYNC_EVENTS,1)
                    put(Calendars.CALENDAR_TIME_ZONE,slot.zone.id)
                    put(Calendars.CALENDAR_COLOR,Ice.iris)
                    put(Calendars.CALENDAR_ACCESS_LEVEL,Calendars.CAL_ACCESS_OWNER)
                }).build()
                val event = ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(values)
                    .withValueBackReference(Events.CALENDAR_ID,0).build()
                if (!dispatch(::allowed)) return CalendarReceipt101.Refused
                tried = true
                val result = r.applyBatch(CalendarContract.AUTHORITY, arrayListOf(calendar,event))
                check(result.size == 2 && ContentUris.parseId(checkNotNull(result[0].uri)) == lookup())
                ContentUris.parseId(checkNotNull(result[1].uri))
            } else {
                values.put(Events.CALENDAR_ID,id)
                if (!dispatch(::allowed)) return CalendarReceipt101.Refused
                tried = true
                ContentUris.parseId(checkNotNull(r.insert(Events.CONTENT_URI, values)))
            }
            val owned = checkNotNull(lookup())
            check(id == null || id == owned)
            val columns = arrayOf(Events.CALENDAR_ID,Events.TITLE,Events.DTSTART,Events.DTEND,
                Events.EVENT_TIMEZONE,Events.AVAILABILITY,Events.ALL_DAY)
            checkNotNull(r.query(ContentUris.withAppendedId(Events.CONTENT_URI,eventId), columns,null,null,null)).use {
                check(it.moveToFirst() && it.getLong(0) == owned && it.getString(1) == slot.title &&
                    it.getLong(2) == start && it.getLong(3) == finish && it.getString(4) == slot.zone.id &&
                    it.getInt(5) == Events.AVAILABILITY_BUSY && it.getInt(6) == 0 && !it.moveToNext())
            }
            CalendarReceipt101.Verified(eventId)
        } catch (_: Exception) {
            if (tried) CalendarReceipt101.Unknown else CalendarReceipt101.Refused
        }
    }
}
