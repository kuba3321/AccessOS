package pl.accessos

import android.Manifest.permission.RECORD_AUDIO
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.media.*
import android.net.Uri
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.WindowManager

class MainActivity : Activity() {
    private lateinit var session: Session
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(speechAttributes)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener { change ->
                if (change < 0) {
                    session.stop(true)
                    stopEmergency()
                }
            }.build()
    }
    private val tone by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 55) }.getOrNull() }
    private var emergency: MediaPlayer? = null
    private var first = true
    private var pendingPermission = false
    private var foreground = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        val app = application as AccessApp
        val home = HomeView(this, ::press, { text ->
            if (!session.screen.active && requestAudio()) session.command(text)
        }) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        session = Session(app.microphone, app.voice, { state ->
            home.render(state)
            if (state.active) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                audio.abandonAudioFocusRequest(focus)
            }
        }, ::feedback)
        setContentView(home)
        home.render(session.screen)
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        if (pendingPermission) {
            pendingPermission = false
            if (requestAudio()) {
                if (checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED) session.start()
                else session.denied()
            }
        } else if (first) {
            first = false
            if (requestAudio()) session.welcome()
        }
    }

    private fun requestAudio(): Boolean {
        stopEmergency()
        if (audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return true
        session.focusUnavailable()
        return false
    }

    private fun press() {
        if (emergency != null) {
            stopEmergency()
            session.stop()
        } else if (session.screen.active) {
            session.stop()
        } else if (checkSelfPermission(RECORD_AUDIO) != PERMISSION_GRANTED) {
            feedback(Signal.PRESS)
            requestPermissions(arrayOf(RECORD_AUDIO), 1)
        } else if (requestAudio()) session.start()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != 1) return
        if (!foreground) pendingPermission = true
        else if (requestAudio()) {
            if (results.firstOrNull() == PERMISSION_GRANTED) session.start() else session.denied()
        }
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
                if (requestAudio()) {
                    emergency = MediaPlayer.create(this, R.raw.no_voice)?.apply {
                        setOnCompletionListener { stopEmergency() }
                        start()
                    }
                }
            }
        }
    }

    private fun stopEmergency() {
        emergency?.release()
        if (emergency != null) audio.abandonAudioFocusRequest(focus)
        emergency = null
    }

    override fun onPause() {
        foreground = false
        session.stop(true)
        stopEmergency()
        tone?.stopTone()
        super.onPause()
    }

    override fun onDestroy() {
        tone?.release()
        super.onDestroy()
    }
}
