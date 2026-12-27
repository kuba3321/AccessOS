package pl.accessos

import android.Manifest
import android.app.Instrumentation
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.os.UserHandle
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Disposable AOSP user 0 only. Shell supplies an external count, never text.
 * The app deliberately skips itself in Day48Listener.summary. Fetch only our
 * own public item by key to exercise the content filter and local playback. */
internal object Notice101Checks {
    private const val COMPONENT="pl.accessos/.Day48Listener"
    private const val SHELL="com.android.shell"
    private const val ID=101
    private const val BODY="Autobus za 5 minut"

    private fun await(what:String,condition:()->Boolean) {
        val deadline=SystemClock.elapsedRealtime()+10_000
        do {
            if(condition())return
            SystemClock.sleep(120)
        } while(SystemClock.elapsedRealtime()<deadline)
        error("Notice101 timeout, $what")
    }

    fun run(host:Instrumentation,report:Bundle) {
        val c=host.targetContext
        check(BuildConfig.DEBUG && BuildConfig.BUILD_TYPE=="debug" && c.packageName=="pl.accessos" &&
            Build.VERSION.SDK_INT==36 && Build.HARDWARE in setOf("goldfish","ranchu") &&
            Process.myUserHandle()==UserHandle.getUserHandleForUid(0) && c.dailyUnlocked())
        check(c.checkSelfPermission(Manifest.permission.INTERNET)==PackageManager.PERMISSION_DENIED)
        check(c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
        val manager=checkNotNull(c.getSystemService(NotificationManager::class.java))
        val component=ComponentName(c,Day48Listener::class.java)
        fun connected()=manager.isNotificationListenerAccessGranted(component)
        check(manager.areNotificationsEnabled() && !connected() && Day48Listener.current.get()==null) {
            "Require POST_NOTIFICATIONS and no pre-existing listener grant"
        }
        val tag="accessos101-"+UUID.randomUUID()
        val zone=ZoneId.systemDefault()
        val hour=NoticeWindow101.LAST_HOUR
        val automation=host.uiAutomation
        fun shell(command:String) {
            // Fixed commands only. Do not retain shell output or put it in a report.
            ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { input ->
                val buffer=ByteArray(512)
                while(input.read(buffer)>0) Unit
            }
        }
        fun count():String {
            var verified=false
            val summary=Day48.notifications(c,"all",hour){ verified=true }
            check(verified && summary.contains("ostatniej godziny") && !summary.contains(BODY))
            return summary
        }
        fun listener()=checkNotNull(Day48Listener.current.get())
        // Inspect only package, user and our random tag to select a key.
        fun external()=listener().activeNotifications.singleOrNull {
            it.user==Process.myUserHandle() && it.packageName==SHELL && it.tag==tag
        }
        fun own()=manager.activeNotifications.singleOrNull {
            it.packageName==c.packageName && it.id==ID && it.tag==tag
        }
        val keyReady=CountDownLatch(1)
        var key:Handoff91.Ticket?=null
        val voice=(c.applicationContext as AccessApp).voice
        var attempted=false
        var created=false
        try {
            host.runOnMainSync {
                key=Handoff91.begin(c){ if(it!=null)keyReady.countDown() }
            }
            check(keyReady.await(4,TimeUnit.SECONDS) && Handoff91.ready(key))
            shell("cmd notification allow_listener $COMPONENT 0")
            await("listener binding"){connected() && Day48Listener.current.get()!=null}
            val baseline=count()
            check(external()==null && own()==null && manager.getNotificationChannel(tag)==null)
            attempted=true
            shell("cmd notification post -t Proba $tag Proba")
            await("external post"){external()!=null}
            val posted=checkNotNull(external())
            val before=hour.range(posted.postTime-1,zone)
            val recent=hour.range(posted.postTime,zone)
            check(!before.includes(posted.postTime) && recent.includes(posted.postTime))
            check(count()!=baseline && listener().summary("all",recent)!=listener().summary("all",before)) {
                "External notification did not enter the production count"
            }
            listener().cancelNotification(posted.key)
            await("external cancellation"){external()==null}
            check(count()==baseline) { "Unexpected change in isolated notification count" }
            report.putString("notice101External","PASS Android post, filtered count and cancellation")

            manager.createNotificationChannel(NotificationChannel(tag,"Próba lektury",NotificationManager.IMPORTANCE_LOW))
            created=true
            manager.notify(tag,ID,Notification.Builder(c,tag)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_STATUS)
                .setContentTitle("Komunikat")
                .setContentText(BODY)
                .setWhen(System.currentTimeMillis()-86_400_000L)
                .build())
            await("public post"){own()!=null}
            val ownKey=checkNotNull(own()).key
            await("listener received owned post"){listener().getActiveNotifications(arrayOf(ownKey))?.size==1}
            val item=listener().getActiveNotifications(arrayOf(ownKey)).single()
            check(item.user==Process.myUserHandle() && item.packageName==c.packageName &&
                item.tag==tag && item.id==ID && item.key==ownKey && count()==baseline)
            val n=item.notification
            check(n.channelId==tag && n.category==Notification.CATEGORY_STATUS)
            val text=day48Public(n.visibility==Notification.VISIBILITY_PUBLIC,
                n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
                n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),allowNumbers=true)
            check(text==BODY)
            val label=c.applicationInfo.loadLabel(c.packageManager).toString()
            val entry=Day48Notice(item.packageName,label,false,false,text,item.postTime)
            val now=hour.range(System.currentTimeMillis(),zone)
            val later=hour.range(item.postTime+3_600_001L,zone)
            val spoken=day48Summary(listOf(entry),"read",now)
            check(now.includes(item.postTime) && !now.includes(n.`when`) &&
                spoken.contains(BODY) && spoken.contains("ostatniej godziny") &&
                !day48Summary(listOf(entry),"read",later).contains(BODY))
            val played=CountDownLatch(1)
            host.runOnMainSync {
                sayInfo50(voice,spoken,{ Handoff91.ready(key) && c.dailyUnlocked() && connected() }) {
                    if(it)played.countDown()
                }
            }
            check(played.await(45,TimeUnit.SECONDS)) { "Synthetic public notification playback failed" }
            report.putString("notice101Public","PASS owned post by exact key, time filter and local playback")
        } finally {
            try {
                host.runOnMainSync { voice.stop();Handoff91.end(key) }
                if(created) {
                    manager.cancel(tag,ID)
                    manager.deleteNotificationChannel(tag)
                    await("owned cleanup"){own()==null && manager.getNotificationChannel(tag)==null}
                }
            } finally {
                try {
                    if(attempted && Day48Listener.current.get()!=null) {
                        external()?.let { listener().cancelNotification(it.key) }
                        await("external cleanup"){external()==null}
                    }
                } finally {
                    if(connected())shell("cmd notification disallow_listener $COMPONENT 0")
                    await("listener revocation"){!connected() && Day48Listener.current.get()==null}
                }
            }
        }
        var leaked=false
        Day48.notifications(c,"all",hour){leaked=true}
        check(!leaked)
        report.putString("notice101Cleanup","PASS revoked access, denied subsequent count")
    }
}
