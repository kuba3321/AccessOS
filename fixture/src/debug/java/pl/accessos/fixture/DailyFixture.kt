package pl.accessos.fixture

import android.app.*
import android.content.ContentValues
import android.os.Bundle
import android.os.Build
import android.provider.CalendarContract.*
import android.provider.CalendarContract
import java.time.*

/** Only launch with adb on a disposable account-free emulator. No caller-supplied data. */
class DailyFixture: Activity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        if (!Build.FINGERPRINT.contains("generic") && !Build.MODEL.contains("sdk",true)) { finish();return }
        val nm=getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("day","Próba",NotificationManager.IMPORTANCE_HIGH))
        for((i,body) in listOf("Paczka czeka w punkcie","Nieodebrane połączenie","Kod 987654").withIndex()){
            nm.notify(100+i,Notification.Builder(this,"day").setSmallIcon(android.R.drawable.ic_dialog_info)
                .setVisibility(Notification.VISIBILITY_PUBLIC).setContentTitle("Test")
                .setContentText(body).setCategory(if(i==1)Notification.CATEGORY_MISSED_CALL else Notification.CATEGORY_STATUS).build())
        }
        val name="AccessOS-QA"
        val table=Calendars.CONTENT_URI.buildUpon().appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER,"true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME,name).appendQueryParameter(Calendars.ACCOUNT_TYPE,ACCOUNT_TYPE_LOCAL).build()
        val r=contentResolver
        r.delete(table,"name=? AND account_type=?",arrayOf(name,ACCOUNT_TYPE_LOCAL))
        val id=r.insert(table,ContentValues().apply{
            put(Calendars.ACCOUNT_NAME,name);put(Calendars.ACCOUNT_TYPE,ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME,name);put(Calendars.CALENDAR_DISPLAY_NAME,name)
            put(Calendars.CALENDAR_ACCESS_LEVEL,Calendars.CAL_ACCESS_OWNER);put(Calendars.OWNER_ACCOUNT,name)
            put(Calendars.VISIBLE,1);put(Calendars.SYNC_EVENTS,1);put(Calendars.CALENDAR_COLOR,0xff557788.toInt())
        })!!.lastPathSegment!!.toLong()
        val zone=ZoneId.systemDefault()
        for((i,title) in listOf("Spotkanie w bibliotece","Tytuł ukryty","Odbiór paczki").withIndex()){
            val ms=LocalDate.now().plusDays(if(i==2)1 else 0).atTime(10+i,30).atZone(zone).toInstant().toEpochMilli()
            r.insert(Events.CONTENT_URI,ContentValues().apply {
                put(Events.CALENDAR_ID,id);put(Events.TITLE,title);put(Events.DTSTART,ms);put(Events.DTEND,ms+1800000)
                put(Events.EVENT_TIMEZONE,zone.id)
                put(Events.ACCESS_LEVEL,if(i==1) Events.ACCESS_PRIVATE else Events.ACCESS_PUBLIC)
            })
        }
        finish()
    }
}
