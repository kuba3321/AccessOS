package pl.accessos

import android.Manifest.permission.RECORD_AUDIO
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Region
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.*
import android.provider.Settings
import android.util.Log
import android.view.View
import android.widget.Toast

internal object LiveSetup {
    private fun prefs(c: Context) = c.getSharedPreferences("assistant", Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean("live", false)
    fun enable(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("live", value).apply()
        if (!value) closeLive?.invoke()
    }
    fun requestRole(context: Context) {
        // Samsung may dismiss a RoleManager request without ever showing a chooser.
        // The system page also explains the side button and exposes Other apps on One UI.
        val opened = runCatching { context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }.isSuccess
        if (!opened && (context !is Activity || !SystemAssistant.requestRole(context))) {
            Toast.makeText(context, "Wybierz asystenta w domyślnych aplikacjach Androida.", Toast.LENGTH_LONG).show()
        }
    }
    fun permission(context: Context) {
        (context as? Activity)?.requestPermissions(arrayOf(RECORD_AUDIO), 41)
    }
    fun accessibility(context: Context) {
        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            .onFailure { Toast.makeText(context, "Brak ustawień dostępności.", Toast.LENGTH_LONG).show() }
    }

    var interruptHome: (() -> Unit)? = null
    var closeWalk: (() -> Unit)? = null
    var closeLive: (() -> Unit)? = null
}

// One service session owns one turn. MainActivity retains its own foreground-only lifetime.
internal class LiveCoordinator(private val context: Context, private val dismiss: () -> Unit) {
    private val app = context.applicationContext as AccessApp
    private val main = Handler(Looper.getMainLooper())
    private val panel = LivePanel(context, dismiss, dismiss)
    private var stopped = false
    private var completed = false
    private var finished = false
    private var engine: NavEngine? = null
    private var planner: LivePlanner? = null
    private var reading: NavSurface? = null
    private var source: NavSnapshot? = null
    private val turn = LocalTurn { done ->
        app.liveVoice.say("Już sprawdzam.", 1f, {
            if (!stopped) Log.i("AccessLive","waiting")
        }) { done() }
    }
    private var systemRead = false
    private var micActive = false
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(speechAttributes)
        .setOnAudioFocusChangeListener { change -> if (change < 0 && !stopped) dismiss() }.build()

    private fun buzz(vararg timings: Long) {
        runCatching { context.getSystemService(Vibrator::class.java)
            .vibrate(VibrationEffect.createWaveform(timings, -1)) }
    }

    fun show(trustedGesture: Boolean): View {
        LiveSetup.closeWalk?.invoke()
        LiveSetup.interruptHome?.invoke()
        LiveSetup.closeLive = dismiss
        panel.render("Uruchamiam", false)
        if (!trustedGesture) {
            panel.confirmStart { begin() }
            buzz(0, 40, 100, 160)
            panel.post {
                if (!stopped && !micActive && planner == null && !finished) {
                    app.liveVoice.onRouteLost = dismiss
                    app.liveVoice.say("Mikrofon jest wyłączony. Dotknij Mów, żeby zacząć, albo Stop, żeby zamknąć.", 1f, {}) {}
                }
            }
        } else panel.post { if (!stopped) begin(true) }
        main.postDelayed({ if (!stopped) dismiss() }, 120_000L)
        return panel
    }

    fun bounds(): Region = panel.bounds()

    private fun begin(trusted: Boolean = false) {
        if (stopped) return
        app.liveVoice.stop()
        if (!SystemAssistant.isSelected(context) ||
            context.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked ||
            !context.getSystemService(PowerManager::class.java).isInteractive ||
            audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            completed = true
            buzz(0, 280)
            dismiss()
            return
        }
        app.liveVoice.onRouteLost = dismiss
        if (trusted) {
            val inbox = try { gmailSurface(context) } catch (_: Exception) {
                return answer(false, "Próba Gmaila niedostępna. Sprawdź dostęp i tryb offline.")
            }
            if (inbox != null) {
                val key = LivePlanner.pairing(context) ?: return answer(false, "Brak połączenia z komputerem.")
                val input = runCatching { labInput(context) }.getOrNull()
                    ?: return answer(false, "Brak pytania testowego.")
                panel.render("Sprawdzam listę Gmail", false)
                buzz(0, 35, 55, 35)
                main.postDelayed({ if (!stopped) readInbox(inbox, key, input) }, 440L)
                return
            }
        }
        if (!LiveSetup.enabled(context)) return answer(false, "Włącz AccessOS Live w ustawieniach aplikacji.")
        if (context.checkSelfPermission(RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            return answer(false, "W ustawieniach AccessOS przyznaj dostęp do mikrofonu.")
        val key = LivePlanner.pairing(context)
        val transcript = runCatching { labInput(context) }.getOrNull()
        if (transcript != null) {
            Log.i("AccessLive", "input=lab")
            buzz(0, 35, 55, 35)
            // Like live audio, a QA transcript is consumed only once the system window has settled.
            main.postDelayed({ if (!stopped) navigate(key, transcript) }, 440)
            return
        }
        val sample = try { labAudio(context) } catch (_: Exception) {
            return answer(false, "Błędna próbka testowa.")
        }
        if (sample != null) Log.i("AccessLive", "input=pcm")
        panel.render(if (sample == null) "Włączam mikrofon" else "Próbka testowa", false)
        micActive = true
        app.liveMic.onLevel = { level -> main.post { if (!stopped && micActive) panel.level(level) } }
        app.liveMic.listenInput(sample, {
            if (!stopped) {
                Log.i("AccessLive", "listening")
                panel.render(if (sample == null && key == null) "Słucham lokalnie" else if (sample == null) "Słucham" else "Słucham próbki", false)
                buzz(0, 35, 55, 35)
            }
        }) { heard ->
            if (stopped) return@listenInput
            micActive = false
            app.liveMic.onLevel = null
            panel.level(0f)
            when (heard) {
                is Heard.Words -> navigate(key, heard.text)
                Heard.Unavailable -> answer(false, "Nie mam dostępu do mikrofonu.")
                else -> answer(false, "Nie usłyszałam polecenia. Spróbuj ponownie.")
            }
        }
    }

    private fun readInbox(inbox: NavSurface, key: String, goal: String) {
        val view = inbox.snapshot() ?: return answer(false, "Nie widzę dostępnych wiadomości na liście Gmail.")
        if (!NavPolicy.valid(view.frame) || view.frame.scroll || !view.frame.opened ||
            view.frame.nodes.any { it.clickable }) return answer(false, "Nie mogę odczytać tego widoku.")
        reading = inbox
        source = view
        val client = LivePlanner(key, goal)
        planner = client
        Log.i("AccessLive", "gmail=filtered")
        // This first on-device trial only asks about position. Even filtered
        // message previews stay on Android. Row names never enter model history.
        val positions = view.frame.copy(nodes = view.frame.nodes.mapIndexed { i, row ->
            row.copy(text = "Pozycja " + (i + 1) + " od góry")
        })
        client.decide(positions) { step ->
            if (stopped || finished) return@decide
            if (step == null || step.op != "done" || !NavPolicy.permits(view.frame, step) ||
                step.id != view.frame.nodes.first().id) {
                answer(false, "Nie znalazłam takiej wiadomości w widocznej części listy.")
            } else if (inbox.snapshot() != view) dismiss()
            else answer(true, view.frame.nodes.single { it.id == step.id }.text)
        }
        main.postDelayed({ if (!stopped && !finished) dismiss() }, 26_000L)
    }

    private fun navigate(key: String?, goal: String) {
        if (goal.trim().lowercase() in setOf("anuluj", "stop", "zatrzymaj")) return dismiss()
        Log.i("AccessLive","task")
        panel.render("Sprawdzam", false)
        turn.start()
        if (key == null) {
            val field = PhoneScope.offline(goal)
                ?: return answer(false, "Bez połączenia mogę sprawdzić podstawowe dane telefonu. Zapytaj na przykład o poziom baterii.")
            return systemAnswer(goal, field)
        }
        val client = LivePlanner(key, goal)
        planner = client
        client.route { field ->
            if (stopped || finished) return@route
            when (field) {
                null -> answer(false, "Utraciłam połączenie. Spróbuj ponownie.")
                "fixture" -> fixture(client)
                else -> systemAnswer(goal, field)
            }
        }
    }

    private fun systemAnswer(goal: String, field: String) {
        if (!PhoneScope.permits(goal, field))
            return answer(false, "Nie mogę tego potwierdzić. Zapytaj o jedną informację z telefonu.")
        turn.finish {
            if (stopped || finished) return@finish
            systemRead = true
            val text = runCatching { PhoneTools(context).spoken(field) }.getOrNull()
                ?: return@finish answer(false, "Odczyt telefonu jest niedostępny. Spróbuj ponownie.")
            Log.i("AccessLive","source=system field=$field")
            answer(true, text)
        }
    }

    private fun fixture(client: LivePlanner) {
        val surface = NavService.current ?: return answer(false, "Pracownia jest niedostępna. Sprawdź dostęp do nawigacji.")
        val nav = NavEngine(surface, client::decide, surface::launchFixture,
            { delay, task -> main.postDelayed({ if (!stopped) task() }, delay) },
            { title ->
                Log.i("AccessLive", "activity=$title")
                panel.render(title, true)
            }, ::answer)
        engine = nav
        nav.start()
    }

    private fun answer(ok: Boolean, text: String) {
        if (stopped || finished) return
        finished = true
        planner?.stop()
        panel.render(if (ok) "Odczytuję wynik" else "Nie udało się", false)
        Log.i("AccessLive", "result=$ok")
        if (!ok) buzz(0, 240, 65, 50)
        val surface = if (systemRead) null else reading ?: NavService.current
        val evidence = if (ok) source ?: engine?.evidence else null
        fun verify() {
            if (stopped) return
            if (surface == null || evidence == null || !surface.stillCurrent(evidence)) dismiss()
            else main.postDelayed(::verify, 160L)
        }
        if (ok && !systemRead) verify()
        if (stopped) return
        fun play() {
            if (stopped) return
            if (ok && surface?.snapshot() != evidence) return dismiss()
            app.liveVoice.say(text, 1f, {
                if (ok && surface?.snapshot() != evidence) dismiss()
                else Log.i("AccessLive", "speech")
            }) { played ->
                if (!stopped) {
                    completed = true
                    Log.i("AccessLive", "played=$played")
                    if (ok && played) buzz(0, 55) else if (!played) buzz(0, 260)
                    dismiss()
                }
            }
        }
        if (systemRead) play() else turn.finish(::play)
    }

    fun stop() {
        if (stopped) return
        stopped = true
        reading = null
        source = null
        turn.cancel()
        main.removeCallbacksAndMessages(null)
        engine?.stop()
        app.liveMic.onLevel = null
        app.liveMic.cancel()
        app.liveVoice.onRouteLost = null
        app.liveVoice.stop()
        planner?.stop()
        panel.close()
        audio.abandonAudioFocusRequest(focus)
        if (LiveSetup.closeLive === dismiss) LiveSetup.closeLive = null
        if (!completed) buzz(0, 110, 75, 110)
        Log.i("AccessLive", "closed")
    }

    fun destroy() = stop()
}
