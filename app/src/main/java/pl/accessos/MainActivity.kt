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

    // Returning from MilaFrontActivity is not a request to show the private panel.
    private var explicitReturn95 = false
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        explicitReturn95 = intent.action == Intent.ACTION_MAIN && Handoff91.blocked
        // This exported action can only show the idle landing page. It never
        // proves a gesture, returns from private login or enables the microphone.
        if (intent.action == SHOW_HOME60 && !Handoff91.blocked && !session.screen.active) home.showStart()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action == SHOW_HOME60) first = false
        explicitReturn95 = savedInstanceState == null && intent.action == Intent.ACTION_MAIN && Handoff91.blocked
        if (savedInstanceState != null) {
            requestingPermission = savedInstanceState.getBoolean("requestingPermission")
            pendingPermission = savedInstanceState.getBoolean("pendingPermission")
            first = false
        }
        volumeControlStream = AudioManager.STREAM_MUSIC
        val bridge = Bridge.paired(this)
        home = HomeView(this, { press() }, { text ->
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
        }, onLocal = { press(localOnly = true) }, onMicrophone = ::requestMicrophone, onDiagnostic = ::describePhone,
            onReadGuide = ::readGuide) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        home.localNext = savedInstanceState?.getBoolean("localNext") == true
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
        setContentView(home)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) { if (session.screen.active) interrupt() else if (!home.back()) finish() }
        }
        home.style((bridge as? LiveDialogue)?.style)
        home.render(session.screen)
        if (home.mobile && unlocked()) {
            // Warm offline models without creating AudioRecord or starting playback.
            app.liveMic.prepareModel()
            app.liveVoice.prepareGreeting()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("requestingPermission", requestingPermission)
        outState.putBoolean("pendingPermission", pendingPermission)
        outState.putBoolean("localNext", home.localNext)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        if (home.mobile) home.guardStart()
        home.refreshSetup()
        app.voice.onRouteLost = ::interrupt
        LiveSetup.interruptHome = ::interrupt
        registerReceiver(routeReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        val requested = explicitReturn95
        explicitReturn95 = false
        if (Handoff91.blocked) {
            if (requested) Handoff91.returnToPanel(this)
            return
        }
        if (pendingPermission) {
            pendingPermission = false
            announcePermission()
        } else if (LiveSetup.closeLive == null && !requestingPermission && unlocked() &&
            (first || session.needsCloudNotice)) {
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

    private fun press(localOnly: Boolean = false) {
        if (!foreground || requestingPermission) return
        if (emergency != null) {
            stopEmergency()
            session.stop()
        } else if (session.screen.active) {
            session.stop()
        } else if (!unlocked()) {
            return
        } else if (session.needsCloudNotice) {
            if (requestAudio()) session.welcome()
        } else if (checkSelfPermission(RECORD_AUDIO) != PERMISSION_GRANTED) {
            // A denial or a visit to Android settings must not change an explicit offline choice.
            if (localOnly) home.localNext = true
            requestMicrophone()
        } else if (home.mobile) {
            LiveSetup.closeLive?.invoke()
            home.guardStart()
            startActivity(Intent(this, MilaFrontActivity::class.java).putExtra("localOnly", localOnly || home.localNext))
            home.localNext = false
        } else if (requestAudio()) session.start()
    }

    private fun readGuide() {
        if (!foreground || session.screen.active || requestingPermission || !unlocked() || !requestAudio()) return
        session.diagnostic(getString(R.string.mila_guide)) { deliver -> deliver(MILA_GUIDE_SUMMARY) }
    }

    private fun describePhone(field: String) {
        val title = diagnosticNames[field] ?: return
        if (!foreground || session.screen.active || requestingPermission || !unlocked() || !requestAudio()) return
        session.diagnostic(title) { deliver ->
            kotlin.concurrent.thread(name = "Mila-menu", isDaemon = true) {
                val result = runCatching { PhoneDiagnostics(applicationContext).spoken(field) }
                    .getOrNull()?.takeIf { it.isNotBlank() } ?: "Odczyt jest niedostępny. Spróbuj ponownie."
                handler.post { deliver(result) }
            }
        }
    }

    private fun requestMicrophone() {
        if (!foreground || requestingPermission || session.screen.active || emergency != null || !unlocked()) return
        feedback(Signal.PRESS)
        requestingPermission = true
        requestPermissions(arrayOf(RECORD_AUDIO), 41)
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != 41 || !requestingPermission) return
        requestingPermission = false
        if (!foreground) pendingPermission = true
        else announcePermission()
    }

    // Permission may arrive late. Only a fresh press can start a new capture.
    private fun announcePermission() {
        home.refreshSetup()
        if (session.screen.active || LiveSetup.closeLive != null || !unlocked() || !requestAudio()) return
        if (checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED) session.permissionGranted(home.localNext || VoicePrivacy96.local(this))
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
