package pl.accessos

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean

// No account calendar may be selected. Never retry a write with an unknown outcome.
internal object DailyCalendar {
    @Synchronized fun save(c:Context,title:String,at:LocalDateTime,zone:ZoneId,pending:AtomicBoolean):String {
        var tried=false
        return try{
            val r=c.contentResolver
            val key=c.packageName+".local"
            val type=CalendarContract.ACCOUNT_TYPE_LOCAL
            val ms=day48Start(title,at,zone)
            fun allowed()=pending.get() && zone==ZoneId.systemDefault() && ms>System.currentTimeMillis() &&
                c.dailyUnlocked() && arrayOf(Manifest.permission.READ_CALENDAR,Manifest.permission.WRITE_CALENDAR)
                    .all{c.checkSelfPermission(it)==PackageManager.PERMISSION_GRANTED}
            check(allowed())
            fun lookup()=checkNotNull(r.query(Calendars.CONTENT_URI,arrayOf(Calendars._ID),
                "account_name=? AND account_type=? AND name=? AND ownerAccount=?",
                arrayOf(key,type,key,key),null)).use{
                require(it.count<=1)
                if(it.moveToFirst())it.getLong(0) else null
            }
            val id=lookup() ?: run{
                check(allowed())
                val table=Calendars.CONTENT_URI.buildUpon()
                    .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER,"true")
                    .appendQueryParameter(Calendars.ACCOUNT_NAME,key)
                    .appendQueryParameter(Calendars.ACCOUNT_TYPE,type).build()
                val created=checkNotNull(r.insert(table,ContentValues().apply{
                    put(Calendars.ACCOUNT_NAME,key);put(Calendars.ACCOUNT_TYPE,type)
                    put(Calendars.OWNER_ACCOUNT,key);put(Calendars.NAME,key)
                    put(Calendars.CALENDAR_DISPLAY_NAME,"Mila • na telefonie")
                    put(Calendars.VISIBLE,1);put(Calendars.SYNC_EVENTS,1)
                    put(Calendars.CALENDAR_COLOR,Ice.iris)
                    put(Calendars.CALENDAR_ACCESS_LEVEL,Calendars.CAL_ACCESS_OWNER)
                }))
                ContentUris.parseId(created).also { check(it==lookup()) }
            }
            val values=ContentValues().apply {
                put(Events.CALENDAR_ID,id);put(Events.TITLE,title)
                put(Events.DTSTART,ms);put(Events.DTEND,ms+3600000L)
                put(Events.EVENT_TIMEZONE,zone.id)
            }
            check(allowed())
            tried=true
            val uri=checkNotNull(r.insert(Events.CONTENT_URI,values))
            checkNotNull(r.query(uri,arrayOf(Events.CALENDAR_ID,Events.TITLE,Events.DTSTART,Events.DTEND),null,null,null)).use {
                check(it.moveToFirst() && it.getLong(0)==id && it.getString(1)==title &&
                    it.getLong(2)==ms && it.getLong(3)==ms+3600000L)
            }
            "Sprawdziłam zapis. Wydarzenie jest w lokalnym kalendarzu Mili."
        } catch (_:Exception){
            if(tried)"Nie mogę sprawdzić zapisu. Sprawdź plan dnia przed ponowną próbą."
            else "Nie zapisałam wydarzenia. Sprawdź dostęp do kalendarza i termin."
        }
    }
}
