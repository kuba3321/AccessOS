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
    private val localOnly = (context as? MilaFrontActivity)?.localOnly == true || VoicePrivacy96.local(context)
    private val main = Handler(Looper.getMainLooper())
    private val panel = LivePanel(context, dismiss, dismiss)
    private val audioSession = Handoff91.audio.permit()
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
    private var disclosedContact: Epoch90.Lease? = null
    private var disclosedNavigation=OwnerConsent106.Navigation.OFF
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
        if (!Handoff91.audio.valid(audioSession)) {
            panel.render("Mikrofon wyłączony", false)
            panel.post { if (!stopped) dismiss() }
            return panel
        }
        openedAt = SystemClock.elapsedRealtime()
        LiveSetup.closeWalk?.invoke()
        LiveSetup.interruptHome?.invoke()
        // The system can open its assistant before the foreground Activity pauses.
        LiveSetup.closeLive?.takeUnless { it === dismiss }?.invoke()
        LiveSetup.closeLive = dismiss
        panel.render("Uruchamiam", false)
        val memoryAccess=(context as? MilaFrontActivity)?.memoryAccess81
        if(localOnly && context is MilaFrontActivity && (memoryAccess!=null || context.visit82!=null || context.note83!=null)){
            panel.render("Wymaga połączenia",false)
            panel.post {
                if(!stopped)app.liveVoice.say("To zadanie wymaga połączenia z modelem. Tryb prywatny jest włączony. Mikrofon pozostał wyłączony.",1f,{}) { if(!stopped)dismiss() }
            }
            return panel
        }
        if(memoryAccess!=null && (!memoryAccess.valid() || !MilaVault.configured(context))){
            panel.post { if(!stopped) dismiss() }
            return panel
        }
        if (VoicePrivacy96.online(localOnly,MilaVault.configured(context))) {
            // A system gesture is not consent to transmit. Require a fresh tap after the entire notice.
            panel.render("Mikrofon wyłączony", false)
            panel.post {
                if (stopped) return@post
                val profile = runCatching { MilaVault.read(context) }.getOrNull()
                if (profile == null || memoryAccess!=null &&
                    (!profile.supports81 || !profile.orchestration71 || !profile.selectiveContext ||
                        memoryAccess.selection!=null && !profile.context93 || !memoryAccess.valid())) {
                    answer(false,"Nie mogę otworzyć połączenia. Ustaw je ponownie w AccessOS.")
                    return@post
                }
                if(profile.owner106 && !OwnerConsent106.current(context,profile))return@post dismiss()
                app.liveVoice.onRouteLost = dismiss
                val speech = if (profile.externalVoice) " ElevenLabs dostanie tekst wypowiedzi Mili." else ""
                val asr = if (profile.scribe) "ElevenLabs Scribe otrzyma głos i dźwięki tła. " else ""
                val visit=(context as? MilaFrontActivity)?.visit82
                if(visit!=null && (!visit.valid(context) || !profile.supports81 || !profile.orchestration71 || !profile.selectiveContext))return@post dismiss()
                val note=(context as? MilaFrontActivity)?.note83
                if(note!=null && (!note.current(context) || !profile.supports81 || !profile.orchestration71 || !profile.selectiveContext))return@post dismiss()
                val controls=if(!profile.owner106 && (visit!=null || note!=null) && Registry61.microphone(context))
                    " W trakcie zadania dalsze polecenia głosowe trafią do ElevenLabs Scribe i ${profile.processor.display}. " else ""
                if(profile.access96==Access96.OWNER && (note!=null || visit!=null || memoryAccess!=null))return@post dismiss()
                val navigation=OwnerConsent106.navigation(context,profile)
                val notice=controls+if(profile.owner106)OwnerConsent106.notice(profile.scribe,profile.externalVoice,navigation)
                else if(profile.access96==Access96.OWNER)
                    "Profil właściciela. OpenAI otrzyma przez serwer bieżące pytanie, nazwy dozwolonych aplikacji i elementy ich ekranów. Głos zostaje na telefonie. Nie otwieraj prywatnych danych. Dotknij Mów, żeby zacząć. Stop kończy rozmowę."
                else if(note!=null)
                    "${asr}Nowe polecenie odczytu i dozwolone ekrany otrzyma ${profile.processor.display}. Opis sprawy i postęp pozostaną na telefonie przez siedem dni. Nie dyktuj haseł. Dotknij Mów, żeby zacząć."
                else if(visit?.explore==true)
                    "${asr}Prośbę o otwarcie aplikacji ${visit.grant.label} otrzyma ${profile.processor.display}. Widok sprawdzę tylko na telefonie. Jeśli się zgadzasz, dotknij Mów. Stop kończy poznawanie."
                else if(visit!=null)
                    "${asr}Polecenie, dostępny ekran i wskazówki o ruchach dla aplikacji ${visit.grant.label} otrzyma ${profile.processor.display}. Wynik odczytam na telefonie. Jeśli się zgadzasz, dotknij Mów. Stop kończy zadanie."
                else if(memoryAccess?.selection!=null)
                    "${asr}Jedno pytanie i "+(if(memoryAccess.selection.style)"preferowane tempo" else "rodzaj wybranego wpisu")+
                        " otrzyma ${profile.processor.display}. Bez historii i treści pamięci. Nie podawaj sekretów. Jeśli się zgadzasz, dotknij Mów."
                else if(memoryAccess?.lookupOnly==true)
                    "${asr}Pytania, kontekst i możliwość wyszukania wpisu otrzyma przez serwer ${profile.processor.display}.$speech Wyniki pamięci odczytam na telefonie. Nie podawaj sekretów. Jeśli się zgadzasz, dotknij Mów. Stop kończy rozmowę."
                else if(memoryAccess!=null)
                    "${asr}Jedno polecenie o pamięci otrzyma przez serwer ${profile.processor.display}. Wpisy i wynik pozostaną na telefonie. Nie podawaj sekretów. Jeśli się zgadzasz, dotknij Mów. Stop kończy rozmowę."
                else if (Apps60.consented(context) && Registry61.grants(context).values.any { it.assisted95 })
                    "${asr}Pytania, kontekst, nazwy odczytów i dozwolonych aplikacji otrzyma przez serwer ${profile.processor.display}.$speech Nie dyktuj haseł ani kodów. Jeśli się zgadzasz, dotknij Mów. Stop kończy rozmowę."
                else "${asr}Pytania, kontekst i nazwy odczytów otrzyma przez serwer ${profile.processor.display}.$speech Jeśli się zgadzasz, dotknij Mów. Stop kończy rozmowę."
                val contact = if (!profile.owner106 && context is MilaFrontActivity && note==null && visit==null && memoryAccess==null &&
                    ContactVoice102.TOOL in IntegrationHub50.offered(context,profile)) ContactVoice102.lease() else null
                val contactNotice = if (contact==null) "" else ContactVoice102.disclosure(profile.processor)+" "
                fun navigationCurrent()=OwnerConsent106.current(context,profile) &&
                    navigation==OwnerConsent106.navigation(context,profile)
                fun afterNotice(ok:Boolean) {
                    if (!stopped) {
                        if (!ok || !contactStillApproved(contact,profile) ||
                            profile.owner106 && !navigationCurrent()) dismiss()
                        else {
                            disclosed = profile
                            disclosedContact = contact
                            disclosedNavigation=navigation
                            panel.discloseMic(profile.scribe,profile.processor)
                            panel.confirmStart { begin() }
                            buzz(0,40,100,160)
                        }
                    }
                }
                if(profile.owner106)sayInfo50(app.liveVoice,notice,{
                    if(!stopped && !navigationCurrent()){dismiss();false} else !stopped
                },::afterNotice)
                else app.liveVoice.say(contactNotice+notice,1f,{},::afterNotice)
            }
        } else if (!trustedGesture || localOnly) {
            panel.confirmStart { begin() }
            buzz(0, 40, 100, 160)
            panel.post {
                if (!stopped && !micActive && planner == null && !finished) {
                    app.liveVoice.onRouteLost = dismiss
                    val mode=if(localOnly)"Tryb prywatny. Mowa zostaje na telefonie. Tylko funkcje lokalne. " else ""
                    app.liveVoice.say(mode+"Mikrofon jest wyłączony. Dotknij Mów, żeby zacząć, albo Stop, żeby zamknąć.", 1f, {}) {}
                }
            }
        } else panel.post { if (!stopped) begin(true) }
        deadline.progress(SystemClock.uptimeMillis())
        watchProgress()
        return panel
    }


    private fun contactStillApproved(lease:Epoch90.Lease?, profile:MilaProfile) =
        lease==null || IntegrationHub50.contactCurrent103(lease) { ContactVoice102.offered(context,profile) }

    private fun stillApproved(approved: MilaProfile): Boolean {
        val front = context as? MilaFrontActivity
        if(approved.owner106)return front?.memoryAccess81==null && front?.visit82==null && front?.note83==null &&
            disclosedContact==null && context.checkSelfPermission(RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED &&
            OwnerConsent106.current(context,approved) &&
            disclosedNavigation==OwnerConsent106.navigation(context,approved)
        val current = runCatching { MilaVault.read(context) }.getOrNull() ?: return false
        return !current.owner106 && approved.identity90.current && current.origin == approved.origin && current.bearer == approved.bearer &&
            current.processor.wire == approved.processor.wire && current.selectiveContext == approved.selectiveContext &&
            current.orchestration71 == approved.orchestration71 && current.supports81 == approved.supports81 &&
            current.paths82 == approved.paths82 && current.context93 == approved.context93 && current.access96 == approved.access96 &&
            current.integrations100==approved.integrations100 && current.offers103==approved.offers103 &&
            contactStillApproved(disclosedContact,current) &&
            front?.visit82?.valid(context) != false && front?.note83?.current(context) != false &&
            front?.memoryAccess81?.valid() != false && current.scribe == approved.scribe && current.externalVoice == approved.externalVoice
    }

    private fun armAfterPrivate(listen: () -> Unit) {
        if (stopped) return
        panel.confirmStart {
            if (stopped) return@confirmStart
            val approved = disclosed ?: return@confirmStart dismiss()
            if (context !is MilaFrontActivity || !context.dailyUnlocked() || VoicePrivacy96.local(context) ||
                !context.getSystemService(PowerManager::class.java).isInteractive ||
                context.checkSelfPermission(RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
                !stillApproved(approved)) return@confirmStart dismiss()
            deadline.progress(SystemClock.uptimeMillis())
            listen()
        }
        buzz(0,40,100,160)
    }

    private fun begin(trusted: Boolean = false) {
        if (stopped) return
        if (!Handoff91.audio.valid(audioSession)) return dismiss()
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
        if (trusted && !localOnly && context !is MilaFrontActivity) {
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
            return answer(false, "Nie słucham. W ustawieniach Androida wybierz Aplikacje, AccessOS, Uprawnienia i Mikrofon. Po powrocie uruchom Milę ponownie.")
        if(VoicePrivacy96.local(context) && !localOnly)return dismiss()
        val approved = disclosed
        if (approved != null) {
            if (!stillApproved(approved)) return dismiss()
            if ((context as? MilaFrontActivity)?.memoryAccess81?.lookupOnly==false ||
                (context as? MilaFrontActivity)?.note83!=null || (context as? MilaFrontActivity)?.visit82!=null)
                return conversation(MilaProfile(approved.origin,approved.bearer,false,approved.scribe,
                    approved.processor,approved.selectiveContext,approved.orchestration71,approved.supports81,approved.paths82,approved.identityServer90,approved.identity90,approved.context93,approved.access96,approved.integrations100,approved.offers103))
            return conversation(approved)
        }
        if ((context as? MilaFrontActivity)?.memoryAccess81!=null || (context as? MilaFrontActivity)?.visit82!=null || (context as? MilaFrontActivity)?.note83!=null || !localOnly && MilaVault.configured(context)) return dismiss()
        if (localOnly || context is MilaFrontActivity) return conversation(null)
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
        val owner = try { MilaConversation(context,profile,{ status ->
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
        },dismiss,level = { if (!stopped) panel.level(it) }, contactDisclosure = disclosedContact,
            armAfterPrivate = ::armAfterPrivate) } catch (failure:RuntimeException) {
            // STOP, screen lock or revocation can race the Scribe constructor.
            if(profile?.owner106!=true)throw failure
            return dismiss()
        }
        panel.privatePause(owner::pauseDaily)
        live = owner
        owner.start { listen ->
            fun arm(ok: Boolean) {
                if (stopped || live !== owner) return
                opening = null
                if (ok && Handoff91.audio.valid(audioSession) &&
                    (profile?.owner106!=true || stillApproved(profile))) listen() else dismiss()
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
            Log.i("AccessLive","source=system")
            answer(true, text)
        }
    }

    private fun fixture(client: LivePlanner) {
        val surface = NavService.current ?: return answer(false, "Pracownia jest niedostępna. Sprawdź dostęp do nawigacji.")
        val nav = NavEngine(surface, client::decide, surface::launchFixture,
            { delay, task -> main.postDelayed({ if (!stopped) task() }, delay) },
            { title ->
                Log.i("AccessLive", "activity")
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
        disclosedContact = null
        disclosedNavigation=OwnerConsent106.Navigation.OFF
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
