package pl.accessos

import android.Manifest
import android.app.Instrumentation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

/** Run by name on an unlocked, offline debug AVD with an empty visible calendar set. */
internal object Agenda101ProviderChecks {
    private val date = LocalDate.of(2030, 7, 14)

    fun run(host: Instrumentation, report: Bundle, granted: Boolean, wire:String?=null, document:Boolean=false) {
        val context = host.targetContext
        val zone = ZoneId.systemDefault()
        check(BuildConfig.DEBUG && Build.HARDWARE in setOf("ranchu", "goldfish") && context.dailyUnlocked())
        check(context.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_DENIED)
        val readAllowed = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        check(readAllowed == granted) { "Unexpected READ_CALENDAR permission state for this run" }
        fun request(mode: String, day: LocalDate = date, start: String? = null, end: String? = null) =
            Agenda101Request.parse(mode, day.toString(), day.toString(), start, end)
        if (!granted) {
            var disclosed = false
            val result = Day48.agendaRange(context, request("list"), zone = zone) { disclosed = true }
            check(!disclosed && result.contains("Sprawdź dostęp"))
            report.putString("calendar101Provider", "PASS permission denied")
            return
        }

        check(context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED)
        val resolver = context.contentResolver
        checkNotNull(resolver.query(Calendars.CONTENT_URI, arrayOf(Calendars._ID),
            "${Calendars.VISIBLE}=?", arrayOf("1"), null)).use {
            check(!it.moveToFirst()) { "Use an isolated AVD with no visible calendar" }
        }
        val key = "${context.packageName}.calendar-test.${UUID.randomUUID()}"
        val table = Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME, key)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
        val calendar = checkNotNull(resolver.insert(table, ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, key)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.OWNER_ACCOUNT, key)
            put(Calendars.NAME, key)
            put(Calendars.CALENDAR_DISPLAY_NAME, "Fikcyjny kalendarz próby")
            put(Calendars.CALENDAR_COLOR, 0xff225588.toInt())
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
        }))
        val calendarId = ContentUris.parseId(calendar)
        val deleteUri = table.buildUpon().appendPath(calendarId.toString()).build()
        try {
            fun millis(hour: Int, minute: Int = 0) = date.atTime(LocalTime.of(hour, minute))
                .atZone(zone).toInstant().toEpochMilli()
            insert(context, calendarId, "Spacer", millis(10), millis(11), zone, Events.AVAILABILITY_BUSY)
            insert(context, calendarId, "Rower", millis(11, 15), millis(11, 45), zone, Events.AVAILABILITY_FREE)
            val nextDay = date.plusDays(1)
            val allDayStart = nextDay.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val allDayEnd = nextDay.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            insert(context, calendarId, "Wyprawa", allDayStart, allDayEnd,
                ZoneOffset.UTC, Events.AVAILABILITY_BUSY, allDay = true)

            if (document) {
                documentConflict(host, zone)
                report.putString("pdfConflict101","PASS PDF, clock pair, spoken review, simulated consent, private calendar conflict")
                return
            }
            fun read(query: Agenda101Request): String {
                var delivered = false
                val result = Day48.agendaRange(context, query, zone = zone) { delivered = true }
                check(delivered && !result.contains("niepełny")) { "Calendar provider did not return a complete slice" }
                return result
            }
            // Optional in-memory transfer of the unmodified synthetic server
            // response. No bearer, account content or network access on the AVD.
            if (wire != null) {
                check(wire.length in 1..2048)
                val bytes=java.util.Base64.getUrlDecoder().decode(wire)
                val session=MilaSession(online=true,extended101=true)
                val id=session.begin("Test odczytu przedziału w kalendarzu")
                MilaWire.stream(bytes.inputStream()) { session.event(id,it,listOf("local")) }
                val frame=checkNotNull(session.command(id))
                check(frame.type=="agenda_range")
                val query=Agenda101Request.decode(org.json.JSONObject(frame.value))
                check(query.mode=="conflict" && query.startDate==date && query.endDate==date &&
                    query.startTime==LocalTime.of(10,15) && query.endTime==LocalTime.of(10,45))
                val gate=checkNotNull(Handoff91.audio.block())
                try {
                    check(Handoff91.audio.confirm(gate))
                    val output=readDaily(context,DailyTask.agenda101(query),null,agendaZone=zone).forLocalReading()
                    check(output.contains("Widzę kolizję") && !output.contains("Spacer"))
                    report.putString("wire101","PASS raw stream, active session, requested time, local conflict, no title")
                } finally { check(Handoff91.audio.end(gate)) }
            }
            val listing = read(request("list"))
            check(listing.contains("Spacer") && listing.contains("Rower") && !listing.contains("Wyprawa"))
            val windows = read(request("free", start = "09:00", end = "12:00"))
            check(windows.contains("09:00 do 10:00") && windows.contains("11:00 do 12:00"))
            check(!windows.contains("Spacer") && !windows.contains("Rower"))
            val conflict = read(request("conflict", start = "10:15", end = "10:45"))
            check(conflict.contains("Widzę kolizję") && !conflict.contains("Spacer"))
            check(read(request("conflict", start = "11:15", end = "11:45")).contains("Nie widzę kolizji"))
            val wholeDay = read(request("list", nextDay))
            check(wholeDay.contains("Cały dzień") && wholeDay.contains("Wyprawa") && !wholeDay.contains("Rower"))
            check(read(request("free", nextDay)).contains("Nie widzę wolnych okien"))

            val cancelled = CancellationSignal().apply { cancel() }
            var late = false
            val interrupted = Day48.agendaRange(context, request("list"), cancelled, zone) { late = true }
            check(!late && interrupted.contains("przerwany"))
        } finally {
            // The local sync-adapter deletion cascades to exactly this fixture calendar's events.
            check(resolver.delete(deleteUri, null, null) == 1) { "Synthetic calendar cleanup failed" }
        }
        report.putString("calendar101Provider", "PASS list, free, conflict, all-day, pre-cancelled read and cleanup")
    }

    private fun documentConflict(host: Instrumentation, zone:ZoneId) {
        val ctx=host.targetContext
        val resolver=ctx.contentResolver
        val voice=(ctx.applicationContext as AccessApp).voice
        val reader=PdfRead100(ctx)
        val gate=checkNotNull(Handoff91.audio.block())
        try {
            check(Handoff91.audio.confirm(gate))
            val uri=checkNotNull(resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME,"accessos-conflict.pdf")
                put(android.provider.MediaStore.Downloads.MIME_TYPE,"application/pdf")
                put(android.provider.MediaStore.Downloads.IS_PENDING,1)
            }))
            try {
                val pdf=android.graphics.pdf.PdfDocument()
                try {
                    val page=pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(800,600,1).create())
                    page.canvas.drawText("Wizyta 14.07.2030, 10:15-10:45.",40f,120f,android.graphics.Paint().apply {textSize=22f})
                    pdf.finishPage(page)
                    checkNotNull(resolver.openOutputStream(uri)).use {pdf.writeTo(it)}
                } finally { pdf.close() }
                val ready=java.util.concurrent.CountDownLatch(1)
                var source:MailFragment101?=null
                host.runOnMainSync {
                    reader.read(uri,1) { text,count ->
                        if(text!=null && count==1)source=MailFragment101.page(1,1,text,false) { Handoff91.audio.ready(gate) }
                        ready.countDown()
                    }
                }
                check(ready.await(20,java.util.concurrent.TimeUnit.SECONDS)) { "PDF timeout" }
                val plan=checkNotNull(source?.conflict(0,zone,android.os.SystemClock.elapsedRealtime())) { "literal time pair" }
                fun play(words:String){
                    val played=java.util.concurrent.CountDownLatch(1)
                    host.runOnMainSync {
                        sayInfo50(voice,words,{Handoff91.audio.ready(gate)}) {ok-> if(ok)played.countDown() }
                    }
                    check(played.await(55,java.util.concurrent.TimeUnit.SECONDS)) { "local playback" }
                }
                play(plan.notice)
                check(plan.played(true))
                // Explicit simulated user choice. Never act on the passage itself.
                val query=checkNotNull(plan.consume(ZoneId.systemDefault(),android.os.SystemClock.elapsedRealtime(),true))
                check(query.startDate==date && query.startTime==LocalTime.of(10,15) && query.endTime==LocalTime.of(10,45))
                val output=readDaily(ctx,DailyTask.agenda101(query),null,agendaZone=zone).forLocalReading()
                check(output.startsWith("Odczyt kalendarza.") && output.contains("Widzę kolizję w odczytanych danych.") && !output.contains("Spacer"))
                play(output)
                check(plan.consume(zone,android.os.SystemClock.elapsedRealtime(),true)==null)
            } finally {
                host.runOnMainSync { reader.cancel(); voice.stop() }
                check(resolver.delete(uri,null,null)==1)
            }
        }finally{check(Handoff91.audio.end(gate))}
    }

    private fun insert(
        context: Context,
        calendarId: Long,
        title: String,
        start: Long,
        end: Long,
        zone: ZoneId,
        available: Int,
        allDay: Boolean = false
    ) {
        checkNotNull(context.contentResolver.insert(Events.CONTENT_URI, ContentValues().apply {
            put(Events.CALENDAR_ID, calendarId)
            put(Events.TITLE, title)
            put(Events.DTSTART, start)
            put(Events.DTEND, end)
            put(Events.EVENT_TIMEZONE, if (allDay) "UTC" else zone.id)
            put(Events.ALL_DAY, if (allDay) 1 else 0)
            put(Events.STATUS, Events.STATUS_CONFIRMED)
            put(Events.AVAILABILITY, available)
        }))
    }
}
