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
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.CalendarContract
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

    internal fun summary(mode: String): String {
        val ranking = currentRanking
        val labels = mutableMapOf<String, String?>()
        val notices = checkNotNull(activeNotifications).sortedByDescending { it.postTime }.mapNotNull { item ->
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
                n.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ) else null
            Day48Notice(item.packageName, label ?: "Inna aplikacja", high, missed, text)
        }
        return day48Summary(notices, mode)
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

    fun notifications(context: Context, mode: String, onRead: () -> Unit = {}): String {
        val unavailable = "Nie mam połączenia z powiadomieniami. Sprawdź dostęp w ustawieniach i spróbuj ponownie."
        return try {
            if (!unlocked(context)) return LOCKED
            if (!canListen(context)) return "W ustawieniach Androida zezwól Mili na dostęp do powiadomień."
            if (mode == "calls" && Build.VERSION.SDK_INT < 31) {
                return "Ta wersja Androida nie oznacza osobno powiadomień o nieodebranych połączeniach."
            }
            val listener = Day48Listener.current.get() ?: return unavailable
            val result = listener.summary(mode)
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
        val denied = "Nie ustawiłam przypomnienia. Włącz powiadomienia Mili i spróbuj ponownie."
        return try {
            if (!unlocked(context)) return LOCKED
            val start = day48ReminderStart(title, at, ZoneId.systemDefault(), System.currentTimeMillis())
            val manager = checkNotNull(context.getSystemService(NotificationManager::class.java))
            if (!manager.areNotificationsEnabled()) return denied
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Przypomnienia", NotificationManager.IMPORTANCE_HIGH))
            if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return denied
            val intent = Intent(context, Day48Reminder::class.java)
                .setAction(UUID.randomUUID().toString()).putExtra("title", title)
            val operation = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
            checkNotNull(context.getSystemService(AlarmManager::class.java))
                .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, start, operation)
            "Ustawiłam lokalne przypomnienie. Może się opóźnić. Zniknie po ponownym uruchomieniu telefonu."
        } catch (_: IllegalArgumentException) {
            "Nie ustawiłam przypomnienia. Podaj krótki tytuł i jednoznaczną godzinę w przyszłości."
        } catch (_: RuntimeException) {
            "Nie udało się ustawić przypomnienia. Sprawdź powiadomienia Mili."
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
