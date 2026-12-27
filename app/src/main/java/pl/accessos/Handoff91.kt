package pl.accessos

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/** Main-thread owner. The audio lock closes synchronously. Readiness is always
 * asynchronous and means that all old recorders and transports were released. */
internal object Handoff91 {
    class Ticket internal constructor()
    internal val audio = Privacy91()
    val blocked get() = audio.permit() == null

    fun ready(ticket: Ticket?) = audio.ready(ticket)
    fun end(ticket: Ticket?) { audio.end(ticket) }

    fun returnToPanel(activity: Activity): Boolean {
        val handoff = NavService.current?.handoff91 ?: return false
        return return96(activity, handoff, null) { activity.startActivity(it) }
    }

    fun return96(context: Context, handoff: Handoff91Navigation, sessionFlags: Int?, start: (Intent) -> Unit): Boolean {
        if (Build.VERSION.SDK_INT < 34 || !blocked || !context.unlocked() ||
            NavService.current?.handoff91 !== handoff || handoff.busy95) return false
        return runCatching {
            Assistance95.return96(handoff, handoff.closePanel, sessionFlags, Build.VERSION.SDK_INT) { pending ->
                handoff.closePanel = pending
                start(Intent(context, Handoff91Activity::class.java).setIdentifier(pending.id))
                // A background launch can be suppressed without an exception.
                Handler(Looper.getMainLooper()).postDelayed({
                    if (handoff.closePanel === pending) handoff.cancel()
                }, 3_000)
            }
            true
        }.getOrElse { handoff.cancel(); false }
    }

    // Both the preference switch and an authorization retire all UI work
    // only after the socket and recorder generation has been revoked.
    fun stopForPrivacy(app: AccessApp) {
        val stop = listOf<() -> Unit>(
            { NavService.current?.run60?.stop() }, { NavService.current?.run50?.stop() },
            { Mic61Service.cut() }, { LiveSetup.closeLive?.invoke() },
            { LiveSetup.closeWalk?.invoke() }, { LiveSetup.interruptHome?.invoke() },
            { app.liveMic.cancel() }, { app.microphone.cancel() },
            { app.liveVoice.stop() }, { app.voice.stop() }
        )
        for (close in stop) runCatching(close).onFailure { audio.fault() }
    }

    fun begin(context: Context, result: (Ticket?) -> Unit): Ticket? {
        check(Looper.myLooper() == Looper.getMainLooper())
        val main = Handler(Looper.getMainLooper())
        val ticket = audio.block()
        if (ticket == null) {
            main.post { result(null) }
            return null
        }
        val app = context.applicationContext as AccessApp
        stopForPrivacy(app)
        val deadline = SystemClock.elapsedRealtime() + 2_500
        fun checkRelease() {
            if (!audio.owns(ticket)) return
            if (SystemClock.elapsedRealtime() >= deadline || !app.unlocked()) {
                end(ticket)
                result(null)
            } else if (audio.confirm(ticket)) result(ticket)
            else main.postDelayed(::checkRelease, 25L)
        }
        main.post(::checkRelease)
        return ticket
    }
}
