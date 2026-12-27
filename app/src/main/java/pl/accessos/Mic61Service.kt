package pl.accessos

import android.annotation.TargetApi
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import java.lang.ref.WeakReference

/**
 * One user-initiated, non-restartable microphone lease. The foreground Activity must
 * still be visible on promotion. An Intent alone never authorizes audio or navigation.
 */
@TargetApi(34)
internal class Mic61Service : Service() {
    private var client: Voice61? = null

    companion object {
        private const val CHANNEL = "operations61"
        private const val ID = 6101
        private const val STOP = "pl.accessos.MIC61_STOP"
        private var session = WeakReference<Voice61>(null)

        // QA inputs share immediate revocation but never request a foreground
        // microphone, acquire RECORD_AUDIO or launch this service.
        fun claim(owner: Voice61) {
            check(!Handoff91.blocked && session.get() == null && owner.canPromote())
            session = WeakReference(owner)
        }

        fun request(host: MilaFrontActivity, owner: Voice61) {
            check(!owner.syntheticInput)
            claim(owner)
            checkNotNull(host.startForegroundService(Intent(host, Mic61Service::class.java)
                .setIdentifier(owner.token)))
        }

        fun cut() { session.get()?.halt() }

        fun release(owner: Voice61) {
            if (session.get() === owner) session.clear()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val owner = session.get()
        if (intent == null || owner == null || owner.syntheticInput || intent.identifier != owner.token) {
            if (client == null) stopSelfResult(startId)
            return START_NOT_STICKY
        }
        if (intent.action == STOP) {
            owner.halt()
            if (client == null) stopSelfResult(startId)
            return START_NOT_STICKY
        }
        if (client != null) return START_NOT_STICKY
        try {
            check(owner.canPromote())
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(
                CHANNEL, "Sterowanie głosem", NotificationManager.IMPORTANCE_LOW))
            val halt = PendingIntent.getService(this, ID,
                Intent(this, Mic61Service::class.java).setIdentifier(owner.token).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE)
            val notice = Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.access)
                .setContentTitle("Mila • Sterowanie głosem")
                .setContentText("Dotknij, aby zatrzymać sterowanie głosem.")
                .setContentIntent(halt)
                .addAction(Notification.Action.Builder(null, "Stop", halt).build())
                .setVisibility(Notification.VISIBILITY_SECRET)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .setOngoing(true)
                .build()
            startForeground(ID, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            client = owner
            owner.promoted(this)
        } catch (_: RuntimeException) {
            owner.unavailable()
            stopSelfResult(startId)
        }
        return START_NOT_STICKY
    }

    fun retire(owner: Voice61) {
        if (client !== owner) return
        client = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        val owner = client
        client = null
        owner?.halt()
        super.onDestroy()
    }
}
