package pl.accessos

import android.Manifest
import android.app.AlarmManager
import android.app.Instrumentation
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** Offline AOSP. The test owns a single cancellable alarm, sent to the production receiver. */
internal object Reminder101AlarmChecks {
    private const val CHANNEL = "day48_reminders"
    private const val NOTIFICATION_ID = 48
    private const val DELAY = 8_000L
    private const val LIMIT = 90_000L

    fun run(host: Instrumentation, report: Bundle, granted: Boolean) {
        val context = host.targetContext
        check(BuildConfig.DEBUG && Build.HARDWARE in setOf("ranchu","goldfish") &&
            Build.VERSION.SDK_INT >= 33 && context.dailyUnlocked())
        check(context.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_DENIED)
        val permission = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        check(permission == granted) { "Unexpected POST_NOTIFICATIONS grant for this run" }
        val manager = checkNotNull(context.getSystemService(NotificationManager::class.java))
        val alarms = checkNotNull(context.getSystemService(AlarmManager::class.java))
        val existing = manager.getNotificationChannel(CHANNEL)
        check(!granted || manager.areNotificationsEnabled() && existing?.importance != NotificationManager.IMPORTANCE_NONE)
        val id = UUID.randomUUID().toString()
        val title = "Fikcyjne przypomnienie Mili $id"
        val intent = Intent(context,Day48Reminder::class.java).setAction(id).putExtra("title",title)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
        val operation = checkNotNull(PendingIntent.getBroadcast(context,0,intent,flags))
        fun pending() = PendingIntent.getBroadcast(context,0,intent,flags or PendingIntent.FLAG_NO_CREATE) != null
        fun active() = manager.activeNotifications.singleOrNull { it.packageName == context.packageName && it.tag == id }
        try {
            if (!granted) {
                val slot = CalendarSlot101(title,Instant.now().plusSeconds(120),null,ZoneId.systemDefault(),null)
                val attempt = CalendarWrite101()
                val refusal = Day48.reminder(context,slot,attempt) { true }
                check(refusal.startsWith("Nie ustawiłam") && attempt.pending && !Day48.reminderReady(context)) {
                    "The production scheduler accepted a reminder without notification permission"
                }
                check(manager.activeNotifications.none { it.notification.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString() == title })
            }
            if (existing == null) manager.createNotificationChannel(
                NotificationChannel(CHANNEL,"Przypomnienia",NotificationManager.IMPORTANCE_HIGH))
            check(pending() && active() == null)
            val began = SystemClock.elapsedRealtime()
            val trigger = System.currentTimeMillis() + DELAY
            // Same inexact system scheduler and receiver as the production path.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,trigger,operation)
            check(await(began + LIMIT) { !pending() && (!granted || active() != null) }) {
                "The isolated AVD did not deliver the one-shot alarm within the observation window"
            }
            if (granted) {
                val delivery = checkNotNull(active())
                val notice = delivery.notification
                check(delivery.id == NOTIFICATION_ID && delivery.postTime >= trigger &&
                    notice.channelId == CHANNEL && notice.category == Notification.CATEGORY_REMINDER &&
                    notice.visibility == Notification.VISIBILITY_SECRET &&
                    notice.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == "Przypomnienie Mili" &&
                    notice.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() == title)
            } else {
                host.waitForIdleSync()
                check(active() == null) { "The production receiver posted despite missing notification permission" }
            }
            report.putLong("reminder101ElapsedMs",SystemClock.elapsedRealtime()-began)
        } finally {
            try {
                alarms.cancel(operation)
                operation.cancel()
                host.waitForIdleSync()
            } finally {
                manager.cancel(id,NOTIFICATION_ID)
                if (existing == null) manager.deleteNotificationChannel(CHANNEL)
            }
            check(await(SystemClock.elapsedRealtime()+3_000) { !pending() && active() == null }) {
                "The synthetic alarm or notification remained after cleanup"
            }
        }
        report.putString("reminder101Alarm",
            if (granted) "PASS delivered by AlarmManager, active Android notification and cleanup"
            else "PASS scheduler refusal, consumed alarm without notification and cleanup")
    }

    private fun await(deadline: Long, condition: () -> Boolean): Boolean {
        do {
            if (condition()) return true
            SystemClock.sleep(150)
        } while (SystemClock.elapsedRealtime() < deadline)
        return false
    }
}
