package pl.accessos

import android.app.Activity
import android.app.KeyguardManager
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.util.Log
import android.view.ViewConfiguration
import android.view.WindowManager.LayoutParams
import java.lang.ref.WeakReference

private const val NO_CONTEXT =
    VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT

// Only the protected session supplies these flags. Never decode a public intent as a gesture.
internal fun systemGesture96(flags: Int, sdk: Int): Boolean = when (flags and NO_CONTEXT.inv()) {
    VoiceInteractionSession.SHOW_SOURCE_ASSIST_GESTURE -> true
    VoiceInteractionSession.SHOW_SOURCE_PUSH_TO_TALK -> sdk >= 29
    else -> false
}

internal fun Context.unlocked(): Boolean {
    val keyguard = getSystemService(KeyguardManager::class.java) ?: return false
    return getSystemService(PowerManager::class.java)?.isInteractive == true &&
        !keyguard.isKeyguardLocked && !keyguard.isDeviceLocked
}

// All service/session transitions and the shortcut run on this process's main thread.
class SystemAssistant : VoiceInteractionService() {
    private var destroyed = false

    companion object {
        private var ready = WeakReference<SystemAssistant>(null)

        fun isSelected(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < 29) return false
            return runCatching {
                val roles = context.getSystemService(RoleManager::class.java)
                roles != null && roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
                    roles.isRoleHeld(RoleManager.ROLE_ASSISTANT) &&
                    isActiveService(context, ComponentName(context, SystemAssistant::class.java))
            }.getOrDefault(false)
        }

        // Only a deliberate action in settings should open Android's role chooser.
        fun requestRole(activity: Activity): Boolean {
            if (Build.VERSION.SDK_INT < 29 || !activity.unlocked()) return false
            return runCatching {
                val roles = activity.getSystemService(RoleManager::class.java)
                if (roles == null || !roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) return false
                activity.startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT), 904)
                true
            }.getOrDefault(false)
        }

        internal fun showUntrusted() {
            val service = ready.get() ?: return
            if (service.unlocked() && isSelected(service)) {
                // Never copy flags, extras, assist context or identity claims from a public intent.
                runCatching { service.showSession(Bundle(), VoiceInteractionSession.SHOW_SOURCE_APPLICATION) }
            }
        }
    }

    override fun onReady() {
        super.onReady()
        if (destroyed) return
        setDisabledShowContext(NO_CONTEXT)
        ready = WeakReference(this)
    }

    private fun release() {
        if (ready.get() !== this) return
        ready.clear()
        AssistantWindow.endActive()
    }

    override fun onShutdown() {
        release()
        super.onShutdown()
    }

    override fun onDestroy() {
        destroyed = true
        release()
        super.onDestroy()
    }
}

// Public intents are never forwarded. The private ticket belongs to the navigation owner.
private fun Context.privateShortcut(sessionFlags: Int? = null, open: (Intent) -> Unit): Boolean {
    val owner = NavService.current?.handoff91
    return when (Assistance95.route(Handoff91.blocked, owner != null)) {
        Shortcut95.LIVE -> false
        Shortcut95.HIDE -> true
        Shortcut95.PANEL -> {
            if (owner?.busy95==true) { owner.cancel(); return true }
            if (owner != null) Handoff91.return96(this, owner, sessionFlags) {
                open(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            true
        }
    }
}

// Public ACTION_ASSIST only opens the confirmation UI. It is not proof of a key press.
class AssistantShortcut : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent?.action in setOf(Intent.ACTION_ASSIST, Intent.ACTION_MAIN)) {
            if (privateShortcut { startActivity(it) }) return finish()
            if (SystemAssistant.isSelected(this)) SystemAssistant.showUntrusted()
            else android.widget.Toast.makeText(this, "Wybierz AccessOS jako domyślnego asystenta.", android.widget.Toast.LENGTH_LONG).show()
        }
        finish()
    }
}

// Required recognitionService metadata for legacy Android. This private component
// never acts as a general-purpose speech recognizer or opens a microphone.
class AssistantRecognition : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent, listener: Callback) = reject(listener)
    override fun onStopListening(listener: Callback) = reject(listener)
    override fun onCancel(listener: Callback) = Unit

    private fun reject(listener: Callback) {
        runCatching { listener.error(SpeechRecognizer.ERROR_CLIENT) }
    }
}

class AssistantSessions : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = AssistantWindow(this)
}

private class AssistantWindow(service: Context) : VoiceInteractionSession(service) {
    companion object {
        private var active = WeakReference<AssistantWindow>(null)
        private var closedAt = -1L

        fun endActive() { active.get()?.dismiss() }
    }

    private var coordinator: LiveCoordinator? = null
    private var destroyed = false
    private val lock = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF || intent.action == android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY) dismiss()
        }
    }

    override fun onCreate() {
        super.onCreate()
        setDisabledShowContext(NO_CONTEXT)
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY) }
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(lock, filter, Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(lock, filter)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        if (destroyed || coordinator != null) return
        if (!SystemAssistant.isSelected(context) || !context.unlocked()) return hide()
        if (context.privateShortcut(showFlags) { startAssistantActivity(it) }) return hide()
        if (closedAt >= 0 && SystemClock.uptimeMillis() - closedAt < ViewConfiguration.getDoubleTapTimeout()) {
            hide()
            return
        }
        // Strip context request bits only. Ambiguous, application and unknown sources require a tap.
        val trusted = systemGesture96(showFlags, Build.VERSION.SDK_INT)
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Log.i("AccessLive", "show flags=$showFlags trusted=$trusted")
        }
        val overlay = window?.window ?: return hide()
        overlay.clearFlags(LayoutParams.FLAG_DIM_BEHIND or LayoutParams.FLAG_NOT_TOUCH_MODAL)
        overlay.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        overlay.setLayout(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        if (Build.VERSION.SDK_INT >= 30) overlay.setDecorFitsSystemWindows(false)

        endActive()
        active = WeakReference(this)
        lateinit var owner: LiveCoordinator
        owner = LiveCoordinator(context) { if (coordinator === owner) dismiss() }
        coordinator = owner
        val content = owner.show(trusted)
        if (coordinator === owner) setContentView(content)
    }

    override fun onComputeInsets(outInsets: Insets) {
        outInsets.contentInsets.setEmpty()
        // The middle of the transparent window is STOP, just as in MilaFrontActivity.
        // Do not leave an interactive hole between the controls or during their transition.
        outInsets.touchableInsets = if (coordinator != null) Insets.TOUCHABLE_INSETS_FRAME
            else Insets.TOUCHABLE_INSETS_REGION
        outInsets.touchableRegion.setEmpty()
    }

    // Ignore even unsolicited payloads. The separate lab reader validates its own sources.
    override fun onHandleAssist(state: AssistState) = Unit
    override fun onHandleScreenshot(screenshot: Bitmap?) = Unit

    private fun release() {
        val owner = coordinator ?: return
        coordinator = null
        if (active.get() === this) active.clear()
        closedAt = SystemClock.uptimeMillis()
        try {
            owner.stop()
        } finally {
            owner.destroy()
        }
    }

    private fun dismiss() {
        if (destroyed || coordinator == null) return
        release()
        hide()
    }

    override fun onBackPressed() = dismiss()
    override fun onCloseSystemDialogs() = dismiss()
    override fun onLockscreenShown() = dismiss()

    override fun onHide() {
        release()
        super.onHide()
    }

    override fun onDestroy() {
        destroyed = true
        release()
        context.unregisterReceiver(lock)
        super.onDestroy()
    }
}
