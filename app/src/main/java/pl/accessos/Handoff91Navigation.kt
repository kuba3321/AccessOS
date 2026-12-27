package pl.accessos

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.VibratorManager
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** No gesture or previous approval survives. A pre-authorized, read-only
 * continuation requires a fresh observation and the dedicated server contract. */
internal class Handoff91Navigation(
    private val service: NavService, private val grant: Grant61,
    private val profile: Epoch90.Lease, taskDeadline: Long, private var capsule: Capsule96? = null
) : SecureIdentity63, Panel95 {
    private val main = Handler(Looper.getMainLooper())
    private fun now() = SystemClock.elapsedRealtime()
    private val issued = now()
    private val until = minOf(taskDeadline, issued + if (grant.assisted95)
        Login95.duration(Assistance95.waitMs(service)) else 120_000L)
    private val task96 = java.util.UUID.randomUUID().toString()
    private var consumed = false
    private var generation96 = 0
    private var fallback96 = false
    private fun binding():Binding96? {
        if(!valid())return null
        return Binding96(grant,owner?:return null,namespace?:return null,task96,profile)
    }
    private val voice get() = (service.application as AccessApp).liveVoice
    private var ticket: Handoff91.Ticket? = null
    private var checking = false
    private var focused = false
    private var compatible = false
    @Volatile private var closed = false
    private var namespace: String? = null
    private var owner: String? = null
    private val invalidate: () -> Unit = ::cancel
    private var panel: ControlPanel50? = null
    private var read: Read95? = null
    var closePanel: (() -> Unit)? = null
    val busy95 get() = checking
    override val ready95 get() = !checking && valid()
    override fun canFocus95() = ready95 && grant.assisted95 && !focused
    override fun needsClarification96() = capsule?.missing==true
    override fun canRemind95() = ready95 && !consumed && !needsClarification96() &&
        capsule?.reminder != null && Consent96.enabled(service)
    override fun canContinue95() = grant.assisted95 && canRemind95() && Consent96.read(service,compatible)

    override fun trustedReturn96(): Boolean {
        if(!ready95 || fallback96 || closePanel!=null || !Consent96.enabled(service,"shortcut96"))return false
        if(!grant.assisted95){
            if(needsClarification96())finishWith(checkNotNull(capsule?.clarification))
            else return false
        } else gate(true)
        return true
    }

    private fun gate(returning:Boolean) {
        checking=true
        val attempt=++generation96
        val limit=minOf(until,now()+1800L)
        voice.stop()
        fun inspectNow(){
            if(!valid() || generation96!=attempt)return cancel()
            if(closePanel!=null){ checking=false; return explain() }
            val result=Hands60(service,permitted={false},verifyOnly=::valid){service.revision60}.gate96(grant.pkg)
            if(!valid())return cancel()
            if(result==Gate96.UNKNOWN && now()<limit) {
                main.postDelayed(::inspectNow,150)
                return
            }
            checking=false
            val quick=Consent96.enabled(service,"shortcut96")
            if(result==Gate96.CLEAR && quick && canContinue95())return continue95()
            pulse()
            if(result==Gate96.LOGIN && quick && canFocus95()){
                checking=true
                voice.say("Mikrofon wyłączony. Nie dyktuj danych. Przygotuję pole loginu.",1f,{}) { ok ->
                    if(!closed && generation96==attempt){
                        checking=false
                        if(ok && ready95 && closePanel==null && Consent96.enabled(service,"shortcut96") &&
                            canFocus95())focus95() else cancel()
                    }
                }
                return
            }
            if(returning && result!=Gate96.CLEAR)fallback96=true
            val message=when {
                result==Gate96.LOGIN -> "Wybierz zapisane konto lub klucz dostępu i potwierdź w systemie. Potem wróć skrótem Mili."
                result==Gate96.UNKNOWN -> "Nie potwierdziłam bezpiecznego widoku. Dokończ prywatny krok w aplikacji. Wróć skrótem Mili."
                needsClarification96() -> return finishWith(checkNotNull(capsule?.clarification))
                returning && quick && canRemind95() -> return reminder95()
                canContinue95() -> "Wróć skrótem Mili, by wybrać odczyt."
                canRemind95() -> "Wróć skrótem Mili, jeśli chcesz przypomnieć sobie zadanie."
                else -> return finishWith("Otworzyłam aplikację. Odczyt nie został włączony. Mikrofon jest wyłączony.")
            }
            voice.say("Mikrofon Mili wyłączony. Nie dyktuj haseł ani kodów. $message",1f,{}) {}
        }
        main.postDelayed(::inspectNow,220)
    }

    override fun handoff(scope: IdentityScope63): IdentityResult63 {
        if (closed || ticket != null || scope != grant.identityScope91() ||
            service.handoff91 != null || NavService.current !== service) return IdentityResult63.CANCELLED
        ticket = Handoff91.begin(service) { ready ->
            if (closed || service.handoff91 !== this) return@begin
            if (ready == null) {
                cancel()
                if (service.unlocked()) voice.say("Zadanie przerwane. Nie potwierdziłam wyłączenia mikrofonu. Nie podawaj danych.", 1f, {}) {}
                return@begin
            }
            if (!valid()) return@begin cancel()
            voice.onRouteLost = invalidate
            compatible = capsule?.missing==false && Consent96.read(service,true) && compatibleProfile() != null
            if (closePanel != null) return@begin explain()
            if (grant.assisted95 && !openApp()) return@begin finishWith("Nie otworzyłam aplikacji. Spróbuj otworzyć ją samodzielnie.")
            if (!valid()) return@begin cancel()
            if(grant.assisted95)return@begin gate(false)
            pulse()
            val help = "Ten krok wykonaj samodzielnie. Potem wróć skrótem Mili."
            voice.say("Mikrofon Mili wyłączony. Nie dyktuj haseł ani kodów. $help", 1f, {}) {}
        } ?: return IdentityResult63.CANCELLED
        service.handoff91 = this
        Identity90.attach(invalidate)
        main.postDelayed({
            val announce = !closed && service.handoff91 === this && service.unlocked() && profile.current
            cancel()
            if (announce) voice.say("Upłynął czas oczekiwania. Mikrofon pozostał wyłączony.", 1f, {}) {}
        }, (until - now()).coerceAtLeast(0))
        try {
            owner = MilaVault.generation82(service)
            namespace = Registry61.namespace82(service, grant)
        } catch (_: RuntimeException) {
            cancel()
            return IdentityResult63.CANCELLED
        }
        return IdentityResult63.USER_REQUIRED
    }

    private fun compatibleProfile() = runCatching { MilaVault.read(service)?.takeIf {
        it.identityServer90 && it.processor.readerReceiver && it.identity90.current && it.access96.permits(grant)
    } }.getOrNull()

    private fun openApp() = runCatching {
        val intent = Apps60.launch(service.packageManager,grant.pkg) ?: return false
        if (intent.component?.packageName != grant.pkg || !valid()) return false
        service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    private fun pulse() {
        runCatching { service.getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0,40,65,40), -1)) }
    }

    private fun allowed() = runCatching {
        !closed && now() in issued until until && profile.current && Handoff91.ready(ticket) &&
            service.unlocked() && Apps60.consented(service) && Registry61.current(service,grant) &&
            (!grant.assisted95 || (!owner.isNullOrBlank() && !namespace.isNullOrBlank())) &&
            owner == MilaVault.generation82(service) && namespace == Registry61.namespace82(service,grant)
    }.getOrDefault(false)

    private fun valid() = service.handoff91 === this && NavService.current === service &&
        service.run50 == null && service.run60 == null && allowed()

    fun explain() {
        if (ready95) voice.say(Assistance95.instruction(this),1f,{}) {}
    }

    override fun reminder95() {
        if (!canRemind95()) return cancel()
        val saved=capsule ?:return cancel()
        val state=if(saved.completed.isNotEmpty() || saved.uncertain.isNotEmpty())
            "Potwierdzone etapy: ${saved.completed.size}. Niepewne: ${saved.uncertain.size}. Nie powtarzam czynności. " else ""
        val message=state+"Twoje polecenie. "+saved.reminder
        if(grant.assisted95)sayInfo50(voice,message,{canRemind95()}) {} else finishWith(message)
    }

    override fun focus95() {
        if (!canFocus95()) return cancel()
        focused = true
        inspect(Return95.FOCUS)
    }

    override fun continue95() {
        if (!canContinue95()) return cancel()
        inspect(Return95.READ)
    }

    fun recheck() = inspect(Return95.CHECK)

    private fun inspect(choice: Return95) {
        if (!ready95) return cancel()
        checking = true
        closePanel = null
        voice.stop()
        val limit = now() + 2_000
        fun probe() {
            if (!valid()) return cancel()
            val status = Hands60(service, permitted = { false }, verifyOnly = ::valid) {
                service.revision60
            }.probe95(grant.pkg, choice == Return95.FOCUS)
            if (!valid()) return cancel()
            if (status == Window95.WAIT && now() < limit) {
                main.postDelayed(::probe,120)
                return
            }
            if (choice == Return95.READ && status == Window95.PUBLIC) return startRead()
            val message = when(status) {
                Window95.FOCUSED -> "Kursor ustawiony. Wybierz konto i potwierdź w systemie. Gdy nie ma propozycji, użyj czytnika ekranu lub odzyskiwania konta u dostawcy. Nie dyktuj danych."
                Window95.PUBLIC -> "Rozpoznaję okno aplikacji. Nie potwierdza to zalogowania."
                else -> "Nie mogę bezpiecznie pomóc na tym ekranie. Skorzystaj z czytnika ekranu i metod logowania aplikacji. Nie dyktuj danych."
            }
            if (!grant.assisted95) return finishWith(capsule?.clarification ?: message)
            checking = false
            voice.say("$message Wróć skrótem Mili.",1f,{}) {}
        }
        main.postDelayed(::probe,250)
    }

    private fun startRead() {
        if(consumed || needsClarification96() || !valid() || !Consent96.read(service,compatible))return cancel()
        val request=capsule?.goals?.takeIf{it.isNotEmpty()}?.joinToString("\n") ?:return cancel()
        consumed=true
        capsule?.forget()
        capsule=null
        val strip = ControlPanel50(service,::cancel)
        panel = strip
        if (!strip.show()) return cancel()
        val limit = now() + 1_500
        fun waitForStop() {
            if (!valid()) return cancel()
            if (strip.ready) return select(request,strip)
            if (now() >= limit) return cancel()
            main.postDelayed(::waitForStop,60)
        }
        main.post(::waitForStop)
    }

    private fun select(request: String, strip: ControlPanel50) {
        val active = compatibleProfile() ?: return cancel()
        val deadline = minOf(until,now()+45_000)
        fun authorized() = allowed() && now() < deadline && Consent96.read(service,compatible)
        fun observe(): View60? {
            fun guard() = valid() && strip.ready && Consent96.read(service,compatible)
            if (!guard()) return null
            return Hands60(service,permitted = { false }, verifyOnly = ::guard) { service.revision60 }
                .observe(grant.pkg)?.takeIf { Privacy91.windowAllowed(grant.pkg,it) && !it.dialog && guard() }
        }
        val original = observe() ?: return finishWith("Nie potwierdziłam bezpiecznego widoku. Odczyt zakończony.")
        val evidence=Evidence96(binding()?:return cancel(),original)
        // HttpURLConnection runs off-main. Do not rely on the last monitor tick
        // or touch the accessibility overlay on the worker. Fail closed on timeout.
        val client = Read95(active) {
            val check = FutureTask { !closed && strip.ready && observe() == original && authorized() }
            try {
                !closed && main.post(check) && check.get(1500,TimeUnit.MILLISECONDS)
            } catch (_: Exception) {
                false
            } finally {
                check.cancel(false)
            }
        }
        read = client
        fun monitor() {
            if (closed) return
            if (read != null && now() >= deadline || observe() != original) return cancel()
            main.postDelayed(::monitor,400)
        }
        main.postDelayed(::monitor,400)
        thread(name="AccessOS-read95") {
            val ids = client.results96(request,grant,original,::authorized)
            main.post {
                if (closed || read !== client) return@post
                read = null
                client.stop()
                if (!authorized()) return@post cancel()
                val fresh=observe()
                val current=binding() ?:return@post cancel()
                if(fresh!=original)return@post cancel()
                if(ids.isNullOrEmpty() || evidence.level(current,fresh,ids.toSet())!=Level96.V2 ||
                    ids.any { !Read95.eligible96(request,grant,fresh,it) })
                    return@post finishWith("Nie potwierdziłam wyniku. Doprecyzuj, których informacji szukasz, bez haseł i kodów.")
                val labels=ids.map { id -> fresh.items.single{it.id==id}.text }
                if(!Values96.safeTogether(labels))return@post cancel()
                finishWith("Widzę na ekranie. "+labels.joinToString(". "))
            }
        }
    }

    private fun finishWith(message: String) {
        checking = true
        if (!valid()) return cancel()
        sayInfo50(voice,message,::valid) { cancel() }
    }

    fun cancel() {
        if (closed) return
        closed = true
        main.removeCallbacksAndMessages(null)
        Identity90.detach(invalidate)
        capsule?.forget()
        capsule=null
        read?.stop()
        read = null
        panel?.close()
        panel = null
        if (service.handoff91 === this) {
            service.handoff91 = null
            voice.onRouteLost = null
            voice.stop()
        }
        Handoff91.end(ticket)
        ticket = null
        closePanel?.invoke()
        closePanel = null
    }
}
