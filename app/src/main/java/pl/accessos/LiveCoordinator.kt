package pl.accessos

import android.Manifest.permission.RECORD_AUDIO
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
    fun accessibility(context: Context) {
        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            .onFailure { Toast.makeText(context, "Brak ustawień dostępności.", Toast.LENGTH_LONG).show() }
    }

    var interruptHome: (() -> Unit)? = null
    var closeWalk: (() -> Unit)? = null
    var closeLive: (() -> Unit)? = null
}

// One service session owns one conversation. MainActivity retains its own foreground-only lifetime.
internal class LiveCoordinator(private val context: Context, private val dismiss: () -> Unit) {
    private val app = context.applicationContext as AccessApp
    private val localOnly = (context as? MilaFrontActivity)?.localOnly == true
    private val main = Handler(Looper.getMainLooper())
    private val panel = LivePanel(context, dismiss, dismiss)
    private var stopped = false
    private var live: MilaConversation? = null
    private var openedAt = 0L
    // Activity renews the stall deadline. Silence and incoming volume samples never do.
    private val deadline = LiveDeadline()
    private fun watchProgress() {
        if (stopped) return
        val remaining = deadline.remaining(SystemClock.uptimeMillis())
        if (remaining > 0) main.postDelayed(::watchProgress, remaining)
        else {
            val owner = live ?: return dismiss()
            opening?.stop()
            opening = null
            owner.expire()
        }
    }
    private var disclosed: MilaProfile? = null
    private var opening: MilaVoiceStream? = null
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
        openedAt = SystemClock.elapsedRealtime()
        LiveSetup.closeWalk?.invoke()
        LiveSetup.interruptHome?.invoke()
        // The system can open its assistant before the foreground Activity pauses.
        LiveSetup.closeLive?.takeUnless { it === dismiss }?.invoke()
        LiveSetup.closeLive = dismiss
        panel.render("Uruchamiam", false)
        if (!localOnly && MilaVault.configured(context)) {
            // A system gesture is not consent to transmit. Require a fresh tap after the entire notice.
            panel.render("Mikrofon wyłączony", false)
            panel.post {
                if (stopped) return@post
                val profile = runCatching { MilaVault.read(context) }.getOrNull()
                if (profile == null) {
                    answer(false,"Nie mogę otworzyć połączenia. Ustaw je ponownie w AccessOS.")
                    return@post
                }
                app.liveVoice.onRouteLost = dismiss
                val speech = if (profile.externalVoice) " ElevenLabs dostanie tekst wypowiedzi Mili." else ""
                val asr = if (profile.scribe) "ElevenLabs Scribe otrzyma głos i dźwięki tła. " else ""
                app.liveVoice.say("${asr}Pytania, kontekst i nazwy odczytów otrzyma przez serwer ${profile.processor.display}.$speech Jeśli się zgadzasz, dotknij Mów. Stop kończy rozmowę.",1f,{}) { ok ->
                    if (!stopped) {
                        if (!ok) dismiss()
                        else {
                            disclosed = profile
                            panel.discloseMic(profile.scribe,profile.processor)
                            panel.confirmStart { begin() }
                            buzz(0,40,100,160)
                        }
                    }
                }
            }
        } else if (!trustedGesture) {
            panel.confirmStart { begin() }
            buzz(0, 40, 100, 160)
            panel.post {
                if (!stopped && !micActive && planner == null && !finished) {
                    app.liveVoice.onRouteLost = dismiss
                    app.liveVoice.say("Mikrofon jest wyłączony. Dotknij Mów, żeby zacząć, albo Stop, żeby zamknąć.", 1f, {}) {}
                }
            }
        } else panel.post { if (!stopped) begin(true) }
        deadline.progress(SystemClock.uptimeMillis())
        watchProgress()
        return panel
    }


    private fun begin(trusted: Boolean = false) {
        if (stopped) return
        // A fresh user gesture is progress even while the recognizer is starting.
        deadline.progress(SystemClock.uptimeMillis())
        app.liveVoice.interruptClip()
        if ((context !is MilaFrontActivity && !SystemAssistant.isSelected(context)) ||
            context.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked ||
            !context.getSystemService(PowerManager::class.java).isInteractive ||
            audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            completed = true
            buzz(0, 280)
            dismiss()
            return
        }
        app.liveVoice.onRouteLost = dismiss
        if (trusted && context !is MilaFrontActivity) {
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
        if (context !is MilaFrontActivity && !LiveSetup.enabled(context)) return answer(false, "Włącz AccessOS Live w ustawieniach aplikacji.")
        if (context.checkSelfPermission(RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            return answer(false, "W ustawieniach AccessOS przyznaj dostęp do mikrofonu.")
        val approved = disclosed
        if (approved != null) {
            val current = runCatching { MilaVault.read(context) }.getOrNull()
            if (current == null || current.origin != approved.origin || current.bearer != approved.bearer ||
                current.processor.wire != approved.processor.wire || current.selectiveContext != approved.selectiveContext ||
                current.scribe != approved.scribe || current.externalVoice != approved.externalVoice) return dismiss()
            return conversation(approved)
        }
        if (!localOnly && MilaVault.configured(context)) return dismiss()
        if (context is MilaFrontActivity) return conversation(null)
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
        if (sample == null && key == null) return conversation(null)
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

    private fun conversation(profile: MilaProfile?) {
        micActive = true
        if (profile?.scribe != true) app.liveMic.prepareModel()
        panel.render("Uruchamiam rozmowę", false)
        app.liveMic.onLevel = { if (!stopped) panel.level(it) }
        val owner = MilaConversation(context,profile,{ status ->
            if (!stopped) {
                deadline.progress(SystemClock.uptimeMillis())
                panel.render(status,false)
                if (status == "Słucham" || status == "Słucham lokalnie") {
                    if (openedAt != 0L) {
                        // Only elapsed duration. Never log the prompt or audio.
                        Log.i("AccessLive","ready_ms=" + (SystemClock.elapsedRealtime()-openedAt))
                        openedAt = 0L
                    }
                    buzz(0,35,55,35)
                }
                if (status == "Rozmowa przerwana") buzz(0,240,65,50)
            }
        },dismiss,level = { if (!stopped) panel.level(it) })
        panel.privatePause(owner::pauseDaily)
        live = owner
        owner.start { listen ->
            fun arm(ok: Boolean) {
                if (stopped || live !== owner) return
                opening = null
                if (ok) listen() else dismiss()
            }
            // A single short local cue precedes the microphone. The double vibration still
            // belongs to the first real samples, including after a cold model start.
            val selected = if (profile?.externalVoice == true) MilaVoices.selected(context) else "local"
            val bytes = MilaVoices.clip(context,selected,"listen")
            if (bytes == null) {
                app.liveVoice.say("Słucham.",1f,{},::arm)
            } else {
                val stream = MilaVoiceStream(context,{},::arm,app.liveVoice.currentRoute)
                opening = stream
                kotlin.concurrent.thread(isDaemon = true) {
                    stream.write(bytes)
                    stream.finish()
                }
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
        if (milaStop(goal)) return dismiss()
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
        opening?.stop()
        opening = null
        live?.close()
        live = null
        disclosed = null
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
