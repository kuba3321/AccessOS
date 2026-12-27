package pl.accessos

import android.Manifest
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.CancellationSignal
import android.os.OperationCanceledException
import android.os.Process
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Instances
import android.service.notification.NotificationListenerService
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

// No notification cache. Disconnect invalidates even a read in flight.
class Day48Listener : NotificationListenerService() {
    internal companion object {
        val current = AtomicReference<Day48Listener?>()
    }

    override fun onListenerConnected() {
        current.set(this)
    }

    override fun onListenerDisconnected() {
        current.compareAndSet(this, null)
    }

    override fun onDestroy() {
        current.compareAndSet(this, null)
        super.onDestroy()
    }

    internal fun summary(mode: String, range: NoticeRange101? = null): String {
        val ranking = currentRanking
        val labels = mutableMapOf<String, String?>()
        val notices = checkNotNull(activeNotifications).sortedByDescending { it.postTime }.mapNotNull { item ->
            if (range?.includes(item.postTime) == false) return@mapNotNull null
            val n = item.notification
            if (item.user != Process.myUserHandle() || item.packageName == packageName ||
                n.visibility == Notification.VISIBILITY_SECRET ||
                n.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0
            ) return@mapNotNull null
            val missed = Build.VERSION.SDK_INT >= 31 && n.category == Notification.CATEGORY_MISSED_CALL
            if (mode == "calls" && !missed) return@mapNotNull null
            val rank = Ranking()
            val high = ranking?.getRanking(item.key, rank) == true &&
                rank.importance >= NotificationManager.IMPORTANCE_HIGH
            val label = labels.getOrPut(item.packageName) {
                try {
                    val info = packageManager.getApplicationInfo(item.packageName, 0)
                    packageManager.getApplicationLabel(info).toString()
                } catch (_: PackageManager.NameNotFoundException) {
                    null
                }
            }
            // Reading is opt-in per request. Never read a caller, sender, expanded text or action.
            val text = if (mode == "read" && label != null && !missed &&
                n.visibility == Notification.VISIBILITY_PUBLIC &&
                n.category !in setOf(Notification.CATEGORY_CALL, Notification.CATEGORY_MESSAGE, Notification.CATEGORY_EMAIL)
            ) day48Public(
                n.visibility == Notification.VISIBILITY_PUBLIC,
                n.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
                n.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                allowNumbers = true
            ) else null
            Day48Notice(item.packageName, label ?: "Inna aplikacja", high, missed, text, item.postTime)
        }
        return day48Summary(notices, mode, range)
    }
}

private const val CHANNEL = "day48_reminders"
private const val LOCKED = "Najpierw odblokuj telefon i spróbuj ponownie."

internal object Day48 {
    private fun unlocked(context: Context) =
        context.getSystemService(KeyguardManager::class.java)?.let { !it.isDeviceLocked && !it.isKeyguardLocked } == true

    private fun canListen(context: Context) =
        context.getSystemService(NotificationManager::class.java)?.isNotificationListenerAccessGranted(
            ComponentName(context, Day48Listener::class.java)
        ) == true

    fun notifications(context: Context, mode: String, onRead: () -> Unit = {}): String =
        notificationsInRange(context, mode, null, onRead)

    fun notifications(context: Context, mode: String, window: NoticeWindow101, onRead: () -> Unit = {}): String =
        notificationsInRange(context, mode, window.range(System.currentTimeMillis(), ZoneId.systemDefault()), onRead)

    private fun notificationsInRange(context: Context, mode: String, range: NoticeRange101?, onRead: () -> Unit): String {
        val unavailable = "Nie mam połączenia z powiadomieniami. Sprawdź dostęp w ustawieniach i spróbuj ponownie."
        return try {
            if (!unlocked(context)) return LOCKED
            if (!canListen(context)) return "W ustawieniach Androida zezwól Mili na dostęp do powiadomień."
            if (mode == "calls" && Build.VERSION.SDK_INT < 31) {
                return "Ta wersja Androida nie oznacza osobno powiadomień o nieodebranych połączeniach."
            }
            val listener = Day48Listener.current.get() ?: return unavailable
            val result = listener.summary(mode, range)
            if (!unlocked(context)) LOCKED
            else if (!canListen(context) || Day48Listener.current.get() !== listener) unavailable
            else result.also { onRead() }
        } catch (_: RuntimeException) {
            unavailable
        }
    }

    fun agenda(context: Context, date: LocalDate, onRead: () -> Unit = {}): String {
        val unavailable = "Nie udało się odczytać kalendarza. Sprawdź uprawnienie i spróbuj ponownie."
        return try {
            if (!unlocked(context)) return LOCKED
            if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                return "Zezwól Mili na odczyt kalendarza i zapytaj ponownie."
            }
            require(date.year in 1..9999)
            val day = Day48Window(date, ZoneId.systemDefault())
            val columns = arrayOf(Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.STATUS,
                Instances.SELF_ATTENDEE_STATUS, Instances.ACCESS_LEVEL, Instances.TITLE)
            val lines = mutableListOf<String>()
            Instances.query(context.contentResolver, columns, day.queryStart, day.queryEnd)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val begin = cursor.getLong(0)
                    val allDay = cursor.getInt(2) == 1
                    if (!day.includes(begin, cursor.getLong(1), allDay) ||
                        cursor.getInt(3) == Instances.STATUS_CANCELED ||
                        cursor.getInt(4) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED
                    ) continue
                    val access = cursor.getInt(5)
                    val hidden = access == Instances.ACCESS_CONFIDENTIAL || access == Instances.ACCESS_PRIVATE
                    lines += day.line(begin, allDay, if (hidden) null else cursor.getString(6), hidden)
                    if (lines.size > 5) break
                }
            } ?: return unavailable
            if (!unlocked(context)) return LOCKED
            if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                return unavailable
            }
            (PhoneSpeech.date(date) + ". " + when {
                lines.isEmpty() -> "Nie widzę wydarzeń w dostępnych kalendarzach."
                lines.size > 5 -> lines.take(5).joinToString(" ") + " Są też kolejne wydarzenia."
                else -> lines.joinToString(" ")
            }).also { onRead() }
        } catch (_: RuntimeException) {
            unavailable
        }
    }

    fun agendaSourceCurrent(context: Context, zone: ZoneId): Boolean =
        unlocked(context) && zone == ZoneId.systemDefault() &&
            context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun agendaAvailability(context: Context, slot: CalendarSlot101, signal: CancellationSignal? = null): Agenda101Availability? {
        var observed: Agenda101Availability? = null
        agendaRange(context,slot.check(),signal,slot.zone,onAvailability = { observed = it })
        return observed
    }

    fun agendaRange(
        context: Context,
        request: Agenda101Request,
        signal: CancellationSignal? = null,
        zone: ZoneId = ZoneId.systemDefault(),
        onAvailability: ((Agenda101Availability) -> Unit)? = null,
        onRead: () -> Unit = {}
    ): String {
        val unavailable = "Nie udało się potwierdzić odczytu kalendarza. Sprawdź dostęp i spróbuj ponownie."
        return try {
            if (!unlocked(context)) return LOCKED
            if (!agendaSourceCurrent(context, zone)) return unavailable
            val window = try {
                request.window(zone)
            } catch (_: IllegalArgumentException) {
                return "Godzina w tej strefie jest niejednoznaczna lub nie występuje. Wybierz inny termin."
            }
            val calendars = visibleCalendars(context, signal)
            if (calendars.isEmpty()) {
                signal?.throwIfCanceled()
                if (!agendaSourceCurrent(context, zone)) return unavailable
                onAvailability?.invoke(Agenda101Availability(0, complete = false, visible = false))
                return "Telefon nie udostępnia widocznych kalendarzy. Sprawdź wybór w aplikacji kalendarza."
            }
            val builder = Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, window.queryStart)
            ContentUris.appendId(builder, window.queryEnd)
            val selection = "${Instances.VISIBLE}=?"
            val baseColumns = arrayOf(Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.STATUS,
                Instances.SELF_ATTENDEE_STATUS, Instances.AVAILABILITY, Instances.CALENDAR_ID, Instances.ACCESS_LEVEL)
            val columns = if (request.mode == "list") baseColumns + Instances.TITLE else baseColumns
            val events = mutableListOf<Agenda101Item>()
            var complete = calendars.values.none { it < Calendars.CAL_ACCESS_FREEBUSY }
            context.contentResolver.query(builder.build(), columns, selection, arrayOf("1"),
                "${Instances.BEGIN} ASC", signal)?.use { cursor ->
                var inspected = 0
                while (cursor.moveToNext()) {
                    signal?.throwIfCanceled()
                    if (++inspected > 512) {
                        complete = false
                        break
                    }
                    val calendar = calendars[cursor.getLong(6)]
                    if (calendar == null || calendar < Calendars.CAL_ACCESS_FREEBUSY ||
                        cursor.isNull(0) || cursor.isNull(1) || cursor.isNull(2)) {
                        complete = false
                        continue
                    }
                    if (cursor.getInt(3) == Instances.STATUS_CANCELED ||
                        cursor.getInt(4) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue
                    val access = cursor.getInt(7)
                    val title = if (request.mode == "list" && calendar >= Calendars.CAL_ACCESS_READ &&
                        access != Instances.ACCESS_CONFIDENTIAL && access != Instances.ACCESS_PRIVATE)
                        cursor.getString(8) else null
                    val event = try {
                        window.item(cursor.getLong(0), cursor.getLong(1), cursor.getInt(2) != 0,
                            cursor.getInt(5) != Instances.AVAILABILITY_FREE, title)
                    } catch (_: IllegalArgumentException) {
                        complete = false
                        continue
                    }
                    if (event != null) events += event
                }
            } ?: return unavailable
            signal?.throwIfCanceled()
            if (!agendaSourceCurrent(context, zone) || calendars != visibleCalendars(context, signal)) return unavailable
            val result = window.explain(events, complete)
            signal?.throwIfCanceled()
            if (!agendaSourceCurrent(context, zone)) return unavailable
            if (request.mode == "conflict") onAvailability?.invoke(window.availability(events, complete))
            result.also { onRead() }
        } catch (_: OperationCanceledException) {
            "Odczyt kalendarza przerwany."
        } catch (_: RuntimeException) {
            unavailable
        }
    }

    private fun visibleCalendars(context: Context, signal: CancellationSignal?): Map<Long, Int> =
        checkNotNull(context.contentResolver.query(Calendars.CONTENT_URI,
            arrayOf(Calendars._ID, Calendars.CALENDAR_ACCESS_LEVEL), "${Calendars.VISIBLE}=?",
            arrayOf("1"), null, signal)).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) {
                    signal?.throwIfCanceled()
                    check(size < 128 && !cursor.isNull(0) && !cursor.isNull(1))
                    check(put(cursor.getLong(0), cursor.getInt(1)) == null)
                }
            }
        }

    // Only the external calendar editor may save an event.
    fun event(context: Context, title: String, at: LocalDateTime): Intent {
        require(unlocked(context))
        val begin = day48Start(title, at, ZoneId.systemDefault())
        return Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + 3_600_000L)
    }

    // The caller must receive explicit confirmation before scheduling.
    fun reminder(context: Context, title: String, at: LocalDateTime): String {
        return try {
            val zone = ZoneId.systemDefault()
            val start = java.time.Instant.ofEpochMilli(day48ReminderStart(title, at, zone, System.currentTimeMillis()))
            reminder(context, CalendarSlot101(title, start, null, zone, null), CalendarWrite101()) { true }
        } catch (_: IllegalArgumentException) {
            "Nie ustawiłam przypomnienia. Podaj krótki tytuł i jednoznaczną godzinę w przyszłości."
        }
    }

    fun reminderReady(context: Context): Boolean {
        if (!unlocked(context) || Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun reminder(context: Context, slot: CalendarSlot101, attempt: CalendarWrite101, current: () -> Boolean): String {
        val denied = "Nie ustawiłam przypomnienia. Sprawdź termin i powiadomienia Mili."
        fun allowed() = current() && slot.end == null && slot.zone == ZoneId.systemDefault() &&
            slot.start.toEpochMilli() > System.currentTimeMillis() && reminderReady(context)
        var issued = false
        var pending: PendingIntent? = null
        return try {
            if (!allowed()) return denied
            val manager = checkNotNull(context.getSystemService(NotificationManager::class.java))
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Przypomnienia", NotificationManager.IMPORTANCE_HIGH))
            val alarm = checkNotNull(context.getSystemService(AlarmManager::class.java))
            val intent = Intent(context, Day48Reminder::class.java)
                .setAction(UUID.randomUUID().toString()).putExtra("title", slot.title)
            pending = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
            if (!attempt.dispatch(::allowed)) {
                pending.cancel()
                return denied
            }
            issued = true
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, slot.start.toEpochMilli(), pending)
            "Android przyjął lokalne przypomnienie. Powiadomienie może się opóźnić i zniknie po ponownym uruchomieniu telefonu."
        } catch (_: RuntimeException) {
            if (!issued) pending?.cancel()
            if (issued) "Nie mogę potwierdzić ustawienia przypomnienia. Sprawdź stan przed ponowną próbą." else denied
        }
    }
}

class Day48Reminder : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: return
        val id = intent.action ?: return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            if (!manager.areNotificationsEnabled()) return
            val notice = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.access)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_SECRET)
                .setContentTitle("Przypomnienie Mili")
                .setContentText(title)
                .build()
            manager.notify(id, 48, notice)
        } catch (_: SecurityException) {
            // Notification permission may have been revoked during delivery.
        }
    }
}
