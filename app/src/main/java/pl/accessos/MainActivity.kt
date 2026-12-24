package pl.accessos

import android.Manifest.permission.RECORD_AUDIO
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.media.*
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.WindowManager

class PracticeActivity : MainActivity()

open class MainActivity : Activity() {
    private lateinit var session: Session
    private lateinit var home: HomeView
    private val app get() = application as AccessApp
    private val handler = Handler(Looper.getMainLooper())
    private val routeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) interrupt()
        }
    }
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(speechAttributes)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener { change ->
                if (change < 0) interrupt()
            }.build()
    }
    private val tone by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 55) }.getOrNull() }
    private var emergency: MediaPlayer? = null
    private var first = true
    private var requestingPermission = false
    private var pendingPermission = false
    private var foreground = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        val bridge = Bridge.paired(this)
        home = HomeView(this, ::press, { text ->
            if (foreground && emergency == null && !requestingPermission &&
                !session.screen.active && requestAudio()) session.command(text)
        }, bridge?.source, {
            if (foreground && !session.screen.active && emergency == null && !requestingPermission) {
                session.stop(true)
                if (requestAudio()) session.welcome()
            }
        }, { action ->
            if (foreground && !session.screen.active && emergency == null && !requestingPermission && requestAudio()) {
                session.preference(action)
            }
        }) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        session = Session(app.microphone, app.voice, { state ->
            home.style((bridge as? LiveDialogue)?.style)
            home.render(state)
            if (state.active) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else {
                app.voice.endTurn()
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                audio.abandonAudioFocusRequest(focus)
            }
        }, ::feedback, deadline = Deadline { delay, expire ->
            val task = Runnable(expire)
            handler.postDelayed(task, delay)
            return@Deadline { handler.removeCallbacks(task) }
        }, dialogue = bridge)
        if (home.mobile) app.liveMic.prepareModel()
        setContentView(home)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) { if (session.screen.active) interrupt() else if (!home.back()) finish() }
        }
        home.style((bridge as? LiveDialogue)?.style)
        home.render(session.screen)
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        home.refreshSetup()
        app.voice.onRouteLost = ::interrupt
        LiveSetup.interruptHome = ::interrupt
        registerReceiver(routeReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        if (pendingPermission) {
            pendingPermission = false
            announcePermission()
        } else if (LiveSetup.closeLive == null && (first || session.needsCloudNotice && !requestingPermission)) {
            first = false
            if (requestAudio()) {
                if (home.mobile) session.welcomeMobile() else session.welcome()
            }
        }
    }

    // Framework dispatcher is registered above for API 33+. No AndroidX in this APK.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Suppress("DEPRECATION")
    @Deprecated("Compatibility with Android 9–12")
    override fun onBackPressed() {
        if (session.screen.active) interrupt() else if (!home.back()) super.onBackPressed()
    }

    private fun requestAudio(): Boolean {
        LiveSetup.closeLive?.invoke()
        stopEmergency()
        if (audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return true
        session.focusUnavailable()
        return false
    }

    private fun press() {
        if (!foreground || requestingPermission) return
        if (emergency != null) {
            stopEmergency()
            session.stop()
        } else if (session.screen.active) {
            session.stop()
        } else if (session.needsCloudNotice) {
            if (requestAudio()) session.welcome()
        } else if (checkSelfPermission(RECORD_AUDIO) != PERMISSION_GRANTED) {
            feedback(Signal.PRESS)
            requestingPermission = true
            requestPermissions(arrayOf(RECORD_AUDIO), 1)
        } else if (home.mobile) {
            LiveSetup.closeLive?.invoke()
            startActivity(Intent(this,MilaFrontActivity::class.java))
        } else if (requestAudio()) session.start()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code == 41) { home.refreshSetup(); return }
        if (code != 1 || !requestingPermission) return
        requestingPermission = false
        if (!foreground) pendingPermission = true
        else announcePermission()
    }

    // Permission may arrive late. Only a fresh press can start a new capture.
    private fun announcePermission() {
        if (session.screen.active || !requestAudio()) return
        if (checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED) session.permissionGranted()
        else session.denied()
    }

    private fun feedback(event: Signal) {
        val vibrator = getSystemService(Vibrator::class.java)
        fun buzz(ms: Long) = vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        when (event) {
            Signal.PRESS -> { buzz(35); tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 55) }
            Signal.READY -> {
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 40, 60, 40), -1))
                tone?.startTone(ToneGenerator.TONE_PROP_ACK, 160)
            }
            Signal.STOP -> { tone?.stopTone(); buzz(95) }
            Signal.PROCESS -> buzz(22)
            Signal.DONE -> buzz(15)
            Signal.FAULT -> {
                buzz(260)
                tone?.startTone(ToneGenerator.TONE_PROP_NACK, 200)
                if (foreground && requestAudio()) playEmergency()
            }
        }
    }

    private fun playEmergency() {
        val player = runCatching { MediaPlayer.create(this, R.raw.no_voice) }.getOrNull()
        if (player == null) {
            audio.abandonAudioFocusRequest(focus)
            return
        }
        emergency = player
        home.render(session.screen.copy(phase = Phase.SPEAKING))
        runCatching {
            player.setOnCompletionListener { if (emergency === it) stopEmergency() }
            player.setOnErrorListener { failed, _, _ ->
                if (emergency === failed) stopEmergency()
                true
            }
            player.start()
        }.onFailure { stopEmergency() }
    }

    private fun stopEmergency() {
        val player = emergency ?: return
        emergency = null
        player.release()
        audio.abandonAudioFocusRequest(focus)
        home.render(session.screen)
    }

    private fun interrupt() {
        home.clearDraft()
        session.stop(true)
        stopEmergency()
        tone?.stopTone()
    }

    override fun onPause() {
        LiveSetup.interruptHome = null
        foreground = false
        app.voice.onRouteLost = null
        unregisterReceiver(routeReceiver)
        interrupt()
        super.onPause()
    }

    override fun onDestroy() {
        tone?.release()
        super.onDestroy()
    }
}
