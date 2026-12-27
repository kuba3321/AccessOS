package pl.accessos

import android.Manifest
import android.app.Instrumentation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.MediaStore
import android.view.accessibility.AccessibilityNodeInfo
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Use only on the dedicated offline, account-free 5578 overlay. */
internal class PdfScan102DeviceChecks(private val host: Instrumentation, private val voiceQuestion: Boolean = false) {
    private val zone = ZoneId.of("Europe/Warsaw")
    private val day = LocalDate.of(2030, 7, 14)
    private val fileName = "accessos-skan-${UUID.randomUUID()}.pdf"
    private val fixtureTitle = "Tytuł prywatnej fikcyjnej kolizji"

    fun run(report: Bundle) {
        val context = host.targetContext
        check(BuildConfig.DEBUG && Build.HARDWARE in setOf("ranchu", "goldfish") && context.dailyUnlocked())
        check(context.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_DENIED)
        check((context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) == voiceQuestion)
        check(ZoneId.systemDefault() == zone)
        val resolver = context.contentResolver
        val file = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }))
        val fileRemoved: Boolean
        try {
            checkNotNull(resolver.openOutputStream(file)).use { output ->
                val document = PdfDocument()
                try {
                    val page = document.startPage(PdfDocument.PageInfo.Builder(480, 640, 1).create())
                    val image = Bitmap.createBitmap(960, 1280, Bitmap.Config.ARGB_8888)
                    try {
                        image.eraseColor(Color.WHITE)
                        val canvas = Canvas(image)
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 46f }
                        canvas.drawText("Spotkanie 14 lipca 2030, 10:15-10:45.", 45f, 150f, paint)
                        canvas.drawText("Proszę przyjść kwadrans wcześniej.", 45f, 230f, paint)
                        canvas.drawText("Wejście do biblioteki od strony parku.", 45f, 310f, paint)
                        page.canvas.scale(0.5f, 0.5f)
                        page.canvas.drawBitmap(image, 0f, 0f, null)
                        document.finishPage(page)
                        document.writeTo(output)
                    } finally { image.recycle() }
                } finally { document.close() }
            }
            check(resolver.update(file, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null) == 1) {
                "MediaStore did not publish the synthetic download"
            }
            val name = "${context.packageName}.pdf-test.${UUID.randomUUID()}"
            val table = Calendars.CONTENT_URI.buildUpon()
                .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
                .appendQueryParameter(Calendars.ACCOUNT_NAME, name)
                .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
                .build()
            checkNotNull(resolver.query(Calendars.CONTENT_URI, arrayOf(Calendars._ID), null, null, null)).use {
                check(it.count == 0) { "Expected an empty provider" }
            }
            val calendar = checkNotNull(resolver.insert(table, ContentValues().apply {
                put(Calendars.ACCOUNT_NAME, name)
                put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
                put(Calendars.OWNER_ACCOUNT, name)
                put(Calendars.NAME, name)
                put(Calendars.CALENDAR_DISPLAY_NAME, "Fikcyjny kalendarz próby skanu")
                put(Calendars.CALENDAR_COLOR, Color.BLUE)
                put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
                put(Calendars.VISIBLE, 1)
                put(Calendars.SYNC_EVENTS, 1)
            }))
            val id = ContentUris.parseId(calendar)
            try {
                val busy = checkNotNull(resolver.insert(Events.CONTENT_URI, ContentValues().apply {
                    put(Events.CALENDAR_ID, id)
                    put(Events.TITLE, fixtureTitle)
                    put(Events.DTSTART, day.atTime(10, 30).atZone(zone).toInstant().toEpochMilli())
                    put(Events.DTEND, day.atTime(10, 35).atZone(zone).toInstant().toEpochMilli())
                    put(Events.EVENT_TIMEZONE, zone.id)
                    put(Events.AVAILABILITY, Events.AVAILABILITY_BUSY)
                }))
                val activity = host.startActivitySync(Intent(context, DailyActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as DailyActivity
                try { dailyJourney(report, activity) } finally { host.runOnMainSync { activity.finish() } }
                checkNotNull(resolver.query(Events.CONTENT_URI, arrayOf(Events._ID, Events.TITLE),
                    "${Events.CALENDAR_ID}=?", arrayOf(id.toString()), null)).use {
                    check(it.count == 1 && it.moveToFirst() && it.getLong(0) == ContentUris.parseId(busy) &&
                        it.getString(1) == fixtureTitle) { "Availability read changed the fixture" }
                }
            } finally {
                check(resolver.delete(ContentUris.withAppendedId(table, id), null, null) == 1) { "Synthetic calendar cleanup failed" }
            }
        } finally {
            fileRemoved = runCatching {
                resolver.delete(file, null, null) == 1 ||
                    resolver.query(file, arrayOf(MediaStore.Downloads._ID), null, null, null)?.use { it.count == 0 } == true
            }.getOrDefault(false)
            if (!fileRemoved) report.putString("pdfFixtureCleanup", "The disposable overlay must remove the synthetic download")
        }
        check(fileRemoved) { "Synthetic download cleanup failed" }
    }

    private fun dailyJourney(report: Bundle, activity: DailyActivity) {
        click("Przeczytaj stronę z lokalnego PDF")
        click("Wybierz PDF z telefonu", 90_000)
        waitFor("systemowy selektor") {
            host.uiAutomation.rootInActiveWindow?.packageName?.toString()?.endsWith(".documentsui") == true
        }
        selectPdf()
        waitFor("widok pustej warstwy tekstowej") { textContains("Brak bezpiecznej warstwy tekstu") }
        click("Rozpoznaj tekst ze skanu tej strony na telefonie")
        waitFor("rozpoznany tekst i rozpoczęta lektura") {
            textContains("Wejście do biblioteki") && textContains("Odczytuję lokalnie")
        }
        click("Pauza")
        waitFor("pauza") { textContains("Wstrzymano") }
        click("Wznów od przerwanego fragmentu")
        waitFor("koniec wznowionego odczytu", 120_000) { textContains("Koniec odczytu") }
        report.putString("pdfPickerOcrPlayback", "PASS real DocumentsUI, image-only PDF, local OCR and audio completion after pause/resume")
        if (voiceQuestion) questionFromAudio(report, activity)

        click("Sprawdź termin odczytany ze skanu")
        click("Zweryfikuj termin 14 lipca 2030, pozycja 1")
        val submit = "Odsłuchaj zweryfikowany termin i zakres"
        waitFor("odsłuch cytatu OCR", 100_000) { find(submit)?.isEnabled == true }
        setText("Data z oryginału, dzień.miesiąc.rok", "15.07.2030")
        setText("Godzina od, format 09:00", "10:15")
        setText("Godzina do, format 09:00", "10:45")
        click(submit)
        waitFor("odmowa po niezgodnej dacie") { textContains("Nie potwierdziłam zgodności") }
        check(find("Sprawdź tylko kolizję na telefonie") == null)
        click("Odsłuchaj cytat i zweryfikuj ponownie", 90_000)
        setText("Data z oryginału, dzień.miesiąc.rok", "14.07.2030")
        setText("Godzina od, format 09:00", "10:15")
        setText("Godzina do, format 09:00", "10:45")
        click(submit, 90_000)
        click("Sprawdź tylko kolizję na telefonie", 100_000)
        waitFor("kolizja w wybranym zakresie z dostawcy Androida") {
            textContains("Od 10:15 do 10:45") && textContains("Widzę kolizję")
        }
        check(!textContains(fixtureTitle))
        waitFor("koniec prywatnego odczytu kalendarza", 90_000) { textContains("Koniec odczytu") }
        click("Wróć do miejsca w dokumencie")
        waitFor("powrót do skanu") { textContains("Wejście do biblioteki") }
        click("Powtórz od początku")
        waitFor("odczyt aktywny przed STOP") { textContains("Odczytuję lokalnie") }
        click("Stop i powrót")
        waitFor("zamknięcie lektury po STOP") { find("Moje sprawy") == null }
        report.putString("pdfOcrCalendar", "PASS source readback, mismatched date blocked, confirmed read-only CalendarContract conflict, return and STOP")
    }

    private fun questionFromAudio(report: Bundle, activity: DailyActivity) {
        val ready = host.targetContext.filesDir.resolve("pdf-scan102-mic-ready")
        check(!ready.exists())
        click("Zadaj pytanie do fragmentu na telefonie")
        click("Podyktuj na telefonie, do ośmiu sekund")
        waitFor("gotowość lokalnego mikrofonu") { textContains("Słucham na telefonie") }
        check(ready.createNewFile())
        try {
            waitFor("lokalne rozpoznanie pytania do skanu", 45_000) {
                textContains("Twoje pytanie.") && find("Odsłuchaj cytaty ze słowem biblioteki") != null
            }
            click("Odsłuchaj cytaty ze słowem biblioteki")
            waitFor("cytat z polskiego OCR") {
                textContains("Trafienia.") && textContains("Strona 1 z 1") &&
                    textContains("Wejście do biblioteki od strony parku")
            }
            waitFor("zakończenie lub przerwanie lokalnego odsłuchu cytatu", 90_000) {
                textContains("Koniec odczytu") || textContains("Przerwałam odsłuch.")
            }
            if (textContains("Przerwałam odsłuch.")) {
                val playback = DailyActivity::class.java.getDeclaredField("playback").apply { isAccessible = true }
                var location = ""
                host.runOnMainSync { location = (playback.get(activity) as DailyPlayback101).location() }
                report.putString("pdfOcrQuoteInterruptedClip", location)
                error("Local citation playback was interrupted")
            }
            click("Wróć do miejsca w dokumencie")
            waitFor("powrót z cytatu do skanu") { find("Sprawdź termin odczytany ze skanu") != null }
            report.putString("pdfOcrVoiceQuestion", "PASS AudioRecord, local Vosk, matching OCR citation completed in AudioTrack and return")
        } finally { ready.delete() }
    }

    private fun selectPdf() {
        // On a fresh picker Downloads may be selected already. If not, use its local drawer.
        SystemClock.sleep(650)
        if (find(fileName) == null) {
            val drawer = nodes().firstOrNull {
                it.isClickable && it.resourceName().endsWith(":id/toolbar_navigation_button")
            } ?: nodes().firstOrNull {
                it.isClickable && it.contentDescription?.toString() in setOf("Show roots", "Pokaż źródła")
            }
            check(drawer?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) { "No local Downloads control" }
            clickOneOf(setOf("Downloads", "Pobrane"))
        }
        click(fileName)
    }

    private fun AccessibilityNodeInfo.resourceName() = viewIdResourceName.orEmpty()

    private fun nodes(): Sequence<AccessibilityNodeInfo> {
        fun tree(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
            yield(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let { yieldAll(tree(it)) }
        }
        return host.uiAutomation.rootInActiveWindow?.let(::tree) ?: emptySequence()
    }

    private fun find(label: String) = nodes().firstOrNull {
        it.text?.toString() == label || it.contentDescription?.toString() == label || it.hintText?.toString() == label
    }

    private fun textContains(text: String) = nodes().any { it.text?.toString()?.contains(text) == true }

    private fun click(label: String, timeout: Long = 15_000) = clickOneOf(setOf(label), timeout)

    private fun clickOneOf(labels: Set<String>, timeout: Long = 15_000) = waitFor(labels.joinToString("/"), timeout) {
        for (label in labels) {
            var node = find(label)
            while (node != null && !node.isClickable) node = node.parent
            if (node?.isEnabled == true && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return@waitFor true
        }
        false
    }

    private fun setText(label: String, value: String) = waitFor(label) {
        val node = find(label) ?: return@waitFor false
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        })
    }

    private fun waitFor(label: String, timeout: Long = 15_000, ready: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeout
        do {
            if (ready()) return
            SystemClock.sleep(150)
        } while (SystemClock.elapsedRealtime() < deadline)
        val visible = nodes().filter { it.packageName?.toString() == host.targetContext.packageName }
            .mapNotNull { it.text?.toString() ?: it.contentDescription?.toString() }.take(30)
        error("Timeout: $label. UI: ${visible.joinToString(" | ")}")
    }
}
