package pl.accessos

import android.Manifest
import android.app.Instrumentation
import android.content.ContentUris
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

internal object CalendarProposal101Checks {
    fun run(host: Instrumentation, report: Bundle, granted: Boolean, wire: String?) {
        val context = host.targetContext
        val zone = ZoneId.systemDefault()
        check(BuildConfig.DEBUG && Build.HARDWARE in setOf("ranchu", "goldfish") && context.dailyUnlocked())
        check(context.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_DENIED)
        val read = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        val writable = DailyCalendar.writable(context)
        check(granted == (read && writable))
        val command = """{"kind":"event","when":"2030-07-14T10:15","title":"Fikcyjny spacer Mili","durationMinutes":45}"""
        val fixture = """{"type":"calendar_proposal","request":${org.json.JSONObject.quote(command)}}""" + "\n{\"type\":\"done\"}\n"
        val bytes = wire?.let { java.util.Base64.getUrlDecoder().decode(it) } ?: fixture.toByteArray()
        check(bytes.size <= 2048)
        val session = MilaSession(online = true, extended101 = true)
        val turn = session.begin("Przygotuj fikcyjny spacer w kalendarzu.")
        MilaWire.stream(bytes.inputStream()) { session.event(turn,it,listOf("local")) }
        val frame = checkNotNull(session.command(turn))
        check(frame.type == "calendar_proposal")
        val slot = CalendarDraft101.decode(org.json.JSONObject(frame.value)).resolve(Instant.now(),zone)
        check(slot.title == "Fikcyjny spacer Mili" && slot.duration == 45 && slot.start.atZone(zone).toLocalDateTime() ==
            java.time.LocalDateTime.parse("2030-07-14T10:15"))
        if (!granted) {
            check(DailyCalendar.save(context,slot,CalendarWrite101()) { true } == CalendarReceipt101.Refused)
            report.putString("calendarProposal101", "PASS permission gate")
            return
        }

        val resolver = context.contentResolver
        val owned = "${context.packageName}.local"
        fun calendarId(key: String) = checkNotNull(resolver.query(Calendars.CONTENT_URI,arrayOf(Calendars._ID),
            "${Calendars.ACCOUNT_NAME}=? AND ${Calendars.ACCOUNT_TYPE}=? AND ${Calendars.NAME}=? AND ${Calendars.OWNER_ACCOUNT}=?",
            arrayOf(key,CalendarContract.ACCOUNT_TYPE_LOCAL,key,key),null)).use {
            if (!it.moveToFirst()) null else it.getLong(0).also { _ -> check(!it.moveToNext()) }
        }
        check(calendarId(owned) == null)
        checkNotNull(resolver.query(Calendars.CONTENT_URI,arrayOf(Calendars._ID),
            "${Calendars.VISIBLE}=?",arrayOf("1"),null)).use { check(!it.moveToFirst()) }
        fun calendarTable(key: String) = Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER,"true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME,key)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE,CalendarContract.ACCOUNT_TYPE_LOCAL).build()
        val fixtureKey = "${context.packageName}.calendar-test.${UUID.randomUUID()}"
        val fixtureTable = calendarTable(fixtureKey)
        val fixtureId = ContentUris.parseId(checkNotNull(resolver.insert(fixtureTable, ContentValues().apply {
            put(Calendars.ACCOUNT_NAME,fixtureKey)
            put(Calendars.ACCOUNT_TYPE,CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME,fixtureKey)
            put(Calendars.OWNER_ACCOUNT,fixtureKey)
            put(Calendars.CALENDAR_DISPLAY_NAME,"Fikcyjny kalendarz próby")
            put(Calendars.CALENDAR_COLOR,0xff225588.toInt())
            put(Calendars.CALENDAR_ACCESS_LEVEL,Calendars.CAL_ACCESS_OWNER)
            put(Calendars.VISIBLE,1)
            put(Calendars.SYNC_EVENTS,1)
        })))
        val ticket = AtomicReference<Handoff91.Ticket?>(null)
        try {
            val existing = checkNotNull(resolver.insert(Events.CONTENT_URI,ContentValues().apply {
                put(Events.CALENDAR_ID,fixtureId)
                put(Events.TITLE,"Fikcyjna zajętość")
                put(Events.DTSTART,slot.start.toEpochMilli())
                put(Events.DTEND,checkNotNull(slot.end).toEpochMilli())
                put(Events.EVENT_TIMEZONE,zone.id)
                put(Events.AVAILABILITY,Events.AVAILABILITY_BUSY)
            }))
            val busy = checkNotNull(Day48.agendaAvailability(context,slot))
            check(busy.conflicts == 1 && busy.complete)
            check(!slot.speech(busy).contains("Fikcyjna zajętość"))
            val attemptedEarly = CalendarConfirmation101(CalendarReview101(slot,busy),SystemClock.elapsedRealtime())
            check(attemptedEarly.confirm(CalendarReview101(slot,busy),SystemClock.elapsedRealtime()) == null)
            check(calendarId(owned) == null)
            val stopped = CalendarWrite101().apply { cancel() }
            check(DailyCalendar.save(context,slot,stopped) { true } == CalendarReceipt101.Refused)
            check(calendarId(owned) == null)

            val declined = CalendarConfirmation101(CalendarReview101(slot,busy),SystemClock.elapsedRealtime())
            check(!declined.played(false) && declined.confirm(CalendarReview101(slot,busy),SystemClock.elapsedRealtime()) == null)
            check(resolver.delete(existing,null,null) == 1)
            val free = checkNotNull(Day48.agendaAvailability(context,slot))
            check(free.conflicts == 0 && free.complete)
            val review = CalendarReview101(slot,free)
            val gate = CalendarConfirmation101(review,SystemClock.elapsedRealtime())
            val heard = AtomicBoolean()
            val completed = CountDownLatch(1)
            host.runOnMainSync {
                val app = context.applicationContext as AccessApp
                ticket.set(Handoff91.begin(context) { opened ->
                    if (opened == null || !Handoff91.ready(opened)) return@begin completed.countDown()
                    playCalendarReview101(app.voice,review,{ Handoff91.ready(opened) && context.dailyUnlocked() }) { ok ->
                        heard.set(gate.played(ok))
                        completed.countDown()
                    }
                })
            }
            check(completed.await(40,TimeUnit.SECONDS) && heard.get()) { "Local readback did not finish" }
            val attempt = checkNotNull(gate.confirm(review,SystemClock.elapsedRealtime()))
            check(Day48.agendaAvailability(context,slot) == free)
            val saved = DailyCalendar.save(context,slot,attempt) { Handoff91.ready(ticket.get()) }
            check(saved is CalendarReceipt101.Verified) { saved.speech }
            val target = checkNotNull(calendarId(owned))
            check(target != fixtureId)
            checkNotNull(resolver.query(ContentUris.withAppendedId(Events.CONTENT_URI,saved.eventId),
                arrayOf(Events.CALENDAR_ID,Events.TITLE,Events.DTSTART,Events.DTEND),null,null,null)).use {
                check(it.moveToFirst() && it.getLong(0) == target && it.getString(1) == slot.title &&
                    it.getLong(2) == slot.start.toEpochMilli() && it.getLong(3) == slot.end?.toEpochMilli() &&
                    !it.moveToNext())
            }
            check(gate.confirm(review,SystemClock.elapsedRealtime()) == null)
            check(DailyCalendar.save(context,slot,attempt) { true } == CalendarReceipt101.Refused)
        } finally {
            host.runOnMainSync {
                Handoff91.end(ticket.getAndSet(null))
                (context.applicationContext as AccessApp).voice.stop()
            }
            try {
                calendarId(owned)?.let { check(resolver.delete(ContentUris.withAppendedId(calendarTable(owned),it),null,null) == 1) }
            } finally {
                check(resolver.delete(ContentUris.withAppendedId(fixtureTable,fixtureId),null,null) == 1)
            }
        }
        report.putString("calendarProposal101","PASS typed proposal, local playback, separate consent, verified event and cleanup")
    }
}
