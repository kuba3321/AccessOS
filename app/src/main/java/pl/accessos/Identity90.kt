package pl.accessos

import android.content.*
import java.util.concurrent.atomic.AtomicLong
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal class Epoch90 {
    private val version = AtomicLong()
    inner class Lease internal constructor(private val at:Long) {
        val current get() = at == version.get()
    }
    fun now() = Lease(version.get())
    fun advance() { version.incrementAndGet() }
}

// A mismatch burns the challenge too. Never serialize a pending authorization.
internal class Permit90(private val lease:Epoch90.Lease, private val issued:Long, private val operation:String) {
    private var used = false
    @Synchronized fun consume(now:Long, requested:String):Boolean {
        if (used) return false
        used = true
        return lease.current && requested==operation && now>=issued && now-issued<120_000L
    }
}

internal object Identity90 {
    private val authority = Epoch90()
    fun lease() = authority.now()
    private val listeners = mutableSetOf<()->Unit>()
    fun attach(cancel:()->Unit) { listeners.add(cancel) }
    fun detach(cancel:()->Unit) { listeners.remove(cancel) }

    @Volatile private var app90:Context?=null
    fun unauthorized(profile:MilaProfile) {
        val app = app90 ?: return
        android.os.Handler(app.mainLooper).post {
            // A delayed 401 for a replaced credential cannot affect a new pairing.
            if (runCatching { MilaVault.read(app)?.bearer }.getOrNull()==profile.bearer) {
                invalidate()
                runCatching { MilaVault.clear(app) }
                if(app is AccessApp && app.dailyUnlocked() && !Handoff91.blocked)
                    app.liveVoice.say("Połączenie wygasło. W ustawieniach ponownie połącz Milę.",1f,{}){}
            }
        }
    }

    fun install(app:Context) {
        app90=app
        app.registerReceiver(object:BroadcastReceiver() {
            override fun onReceive(c:Context, event:Intent) { invalidate() }
        },IntentFilter(Intent.ACTION_SCREEN_OFF))
    }
    // Main thread. Invalidate before closing anything that may dispatch callbacks.
    fun invalidate() {
        authority.advance()
        Memory80.invalidateSession()
        DailyAccess.disconnect()
        listeners.toList().forEach { runCatching(it) }
        stopWork()
    }
    fun stopWork() {
        runCatching { NavService.current?.run50?.stop() }
        runCatching { NavService.current?.run60?.stop() }
        runCatching { NavService.current?.handoff91?.cancel() }
        runCatching { LiveSetup.closeLive?.invoke() }
        runCatching { LiveSetup.closeWalk?.invoke() }
        runCatching { LiveSetup.interruptHome?.invoke() }
    }

    // Revocation is the ONLY use allowed after the local session is closed.
    fun disconnect(profile:MilaProfile):Boolean {
        if (!profile.identityServer90 || !MilaEndpoint.provisionable || profile.origin!=BuildConfig.MILA_ORIGIN) return false
        return runCatching {
            val conn = URL(profile.origin+"/v1/disconnect").openConnection() as HttpsURLConnection
            try {
                conn.connectTimeout=5000
                conn.readTimeout=5000
                conn.instanceFollowRedirects=false
                conn.useCaches=false
                conn.requestMethod="POST"
                conn.setRequestProperty("Authorization","Bearer "+profile.bearer)
                conn.setFixedLengthStreamingMode(0)
                conn.doOutput=true
                conn.outputStream.close()
                conn.responseCode==204
            } finally { conn.disconnect() }
        }.getOrDefault(false)
    }
}
