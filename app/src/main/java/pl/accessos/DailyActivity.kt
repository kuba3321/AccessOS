package pl.accessos

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.*
import androidx.core.net.toUri
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.concurrent.thread

@SuppressLint("SetTextI18n")
class DailyActivity : Activity() {
    private val voice get() = (application as AccessApp).voice
    private lateinit var body: LinearLayout
    private lateinit var status: TextView
    private lateinit var scroll: ScrollView
    private var deviceLease=Identity90.lease()
    private val invalidated:()->Unit={ stop(); finish() }
    private var reading:Epoch90.Lease?=null
    private var epoch=0L
    private var account100:GoogleAccount100.Attempt?=null
    private var write:java.util.concurrent.atomic.AtomicBoolean?=null
    private var active=false
    private var processing=false
    private var pending:AuthorizationResult?=null
    private var playback=DailyPlayback101(emptyList())
    private val mailExpired:()->Unit={
        if(active && (processing || reading!=null))lostMail101()
    }
    private val accent=Ice.frost
    private var ticket91:Handoff91.Ticket?=null
    private var questionVoice101:ReadingDictation101?=null
    private var reply102:MailReply102?=null
    private var replyRead102:MailReply102.Readback?=null
    private var gmailDrafts102:GmailDraft102?=null
    private var questionTimeout101:Runnable?=null
    private fun canAsk101()=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
    private fun cancelQuestion101(){
        val run=questionVoice101 ?: return
        questionVoice101=null
        questionTimeout101?.let(status::removeCallbacks)
        questionTimeout101=null
        run.cancel()
        (application as AccessApp).microphone.cancel()
        status.accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private var external91=false
    private var provider95=false
    private var notice91:String?=null
    private var nextRequest91=9100
    private var request91=0
    private var attempt91:Permit90?=null
    private val now91 get()=android.os.SystemClock.elapsedRealtime()
    private fun loginValid()=deviceLease.current && dailyUnlocked() && Handoff91.ready(ticket91)
    private var linked103:Task50?=null
    private var contactGuard103:(()->Boolean)?=null
    private fun release91() {
        contactGuard103=null
        linked103?.stopResults()
        linked103=null
        cancelQuestion101()
        reply102?.discard()
        reply102=null
        replyRead102=null
        gmailDrafts102?.cancel()
        gmailDrafts102=null
        pageToken101=null
        pdf100?.cancel()
        pdf100=null
        document100=null
        picking100=false
        Handoff91.end(ticket91)
        ticket91=null
        account100?.cancel()
        account100=null
        pending=null
        attempt91=null
        external91=false
        provider95=false
        request91=0
    }
    private var picking100=false
    private var document100:Uri?=null
    private var pdf100:PdfRead100?=null
    @Volatile private var pageToken101:Any?=null
    private var returnToHub=false
    private fun column()=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
    private fun row(v:View,space:Int=9) {
        body.addView(v,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=ice(space) })
    }
    private fun label(s:String)=row(type(s,17,Ice.quiet).apply {
        gravity=Gravity.START
        setLineSpacing(ice(3).toFloat(),1f)
    },16)
    private fun button(s:String,strong:Boolean=false,run:()->Unit)=Button(this).apply{
        text=s
        isAllCaps=false
        textSize=18f
        setTextColor(if(strong) Ice.ink else Ice.white)
        typeface=Ice.medium
        minHeight=ice(57)
        setPadding(ice(12),ice(12),ice(12),ice(12))
        background=touch(if(strong) accent else Ice.surface,18)
        filterTouchesWhenObscured=true
        setOnClickListener {
            if(!active || !dailyUnlocked()) finish()
            else if(isShown && isEnabled) run()
        }
    }
    private fun option(s:String,strong:Boolean=false,run:()->Unit)=row(button(s,strong,run))
    private fun input(h:String,max:Int=160)=EditText(this).apply{
        hint=h
        setTextColor(Ice.white)
        setHintTextColor(Ice.quiet)
        setSingleLine()
        isSaveEnabled=false
        importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        imeOptions=android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        filters=arrayOf(android.text.InputFilter.LengthFilter(max))
        minHeight=ice(56)
        row(this)
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val root=column().apply { background=milaBackground() }
        root.setOnApplyWindowInsetsListener { v,i->
            val b=if(Build.VERSION.SDK_INT>=30)i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime()).bottom else i.systemWindowInsetBottom
            v.setPadding(ice(20)+i.systemWindowInsetLeft,ice(12)+i.systemWindowInsetTop,ice(20)+i.systemWindowInsetRight,ice(12)+b);i
        }
        val compact=resources.configuration.let { it.screenHeightDp<480 || it.fontScale>1.3f }
        val heading=type("Moje sprawy",if(compact)20 else 26,strong=true).apply{
            id=View.generateViewId()
            isAccessibilityHeading=true
        }
        root.addView(heading,-1,-2)
        status=type("Wybierz, co mam sprawdzić.",17,Ice.quiet).apply{
            setPadding(0,ice(if(compact)4 else 12),0,ice(if(compact)6 else 15))
            maxLines=if(compact)2 else 4
            isSaveEnabled=false
            accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        root.addView(status,-1,-2)
        body=column()
        scroll=ScrollView(this).apply{addView(body)}
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        root.addView(button("Stop i powrót") { stop();DailyAccess.clearReader();finish() }.apply {
            id=View.generateViewId()
            accessibilityTraversalBefore=heading.id
            setTextColor(Ice.ink);background=touch(Ice.warm,18)
        },-1,-2)
        setContentView(root)
        Identity90.attach(invalidated)
        DailyAccess.watch(mailExpired)
        returnToHub=savedInstanceState?.getBoolean("returnToHub")==true
        home()
    }
    override fun onDestroy() {
        release91()
        Identity90.detach(invalidated)
        DailyAccess.forget(mailExpired)
        super.onDestroy()
    }
    override fun onSaveInstanceState(outState:Bundle) {
        outState.putBoolean("returnToHub",returnToHub)
        super.onSaveInstanceState(outState)
    }
    override fun onResume() {
        super.onResume()
        if(!deviceLease.current || !dailyUnlocked() || MilaVault.recipient(this).wire!=displayedRecipient.wire)return finish()
        active=true
        voice.onRouteLost={ stop();finish() }
        if (provider95) {
            val current = loginValid()
            release91()
            return assistance95(if (current) "Powrót z ustawień. Nie sprawdzałam wyboru dostawcy."
                else "Przerwano ustawianie dostawcy.")
        }
        document100?.let { return showPage100(it,1) }
        if (pending!=null) return resumeGoogle()
        if (notice91!=null) {
            val text=notice91!!
            notice91=null
            return integrations(text)
        }
        if (external91) { release91(); return integrations("Wróciłeś z Google. Sprawdź dostęp. Mikrofon jest wyłączony.") }
        if(intent.hasExtra("proposal")) {
            val data=intent.getStringExtra("proposal").orEmpty()
            intent.removeExtra("proposal")
            runCatching { review(DailyTask.parse(data)) }.onFailure { message("Sprawdź tytuł, datę i godzinę.") }
        } else if(returnToHub) {
            returnToHub=false
            integrations()
        }
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray) {
        super.onRequestPermissionsResult(code,permissions,results)
        window.decorView.post {
            if(!active || !dailyUnlocked())return@post
            if(code==6101){
                if(ticket91!=null)return@post
                return@post message(if(canAsk101())"Mikrofon dostępny. Otwórz lekturę i wybierz pytanie. Nie słucham."
                    else "Brak zgody na mikrofon. Możesz wpisywać pytania.")
            }
            if(code==32)editor("reminder") else agenda()
            message(if(results.isNotEmpty() && results.all{it==PackageManager.PERMISSION_GRANTED})
                "Dostęp przyznany. Wybierz czynność." else "Brak zgody. Niczego nie zmieniłam.")
        }
    }
    override fun onWindowFocusChanged(hasFocus:Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if(!hasFocus && questionVoice101!=null){stop();finish()}
    }
    override fun onPause() {
        active=false
        voice.onRouteLost=null
        if (!external91) {
            release91()
            home()
        } else {
            voice.stop()
            body.removeAllViews()
        }
        DailyAccess.clearReader()
        super.onPause()
    }
    private fun stop() {
        cancel101?.cancel();cancel101=null;calendar101=null
        release91()
        ++epoch
        if(processing) DailyAccess.clearReader()
        processing=false
        write?.set(false);write=null
        voice.stop()
        playback=DailyPlayback101(emptyList());reading=null
    }
    private fun page(title:String) {
        stop()
        status.text=title
        scroll.visibility=View.VISIBLE
        body.removeAllViews()
        scroll.scrollTo(0,0)
    }
    private fun message(text:String) {
        if(body.childCount==0 || (body.getChildAt(0) as? TextView)?.text!=text)status.text=text
        if(active && dailyUnlocked())voice.say(text,1f,{}){}
    }
    private fun home(){
        page("Wybierz sprawę lub sprawdź integracje.")
        option("Co mnie ominęło?",true){ read("notice|all") }
        option("Integracje i sterowanie"){ integrations() }
        option("Powiadomienia i połączenia"){ notifications() }
        option("Plan dnia i wydarzenia"){ agenda() }
        option("Nowe przypomnienie"){ editor("reminder") }
        option("Gmail testowy"){ mailbox() }
        option("Kontakty i przygotowanie rozmowy"){ Contact101.open(this) }
        if(Build.VERSION.SDK_INT>=35)option("Przeczytaj stronę z lokalnego PDF"){ pick100() }
        option("Sprawy w rozmowie z Milą"){ voiceSettings() }
    }
    private fun readInfo(text:String, completed:()->Unit={}) {
        stop()
        val n=epoch
        sayInfo50(voice,text,{ active && epoch==n && dailyUnlocked() }) { ok->
            if(ok) completed() else status.text="Nie udało się dokończyć odsłuchu. Spróbuj ponownie."
        }
    }

    private fun openSettings(target:Intent,fallback:String) {
        stop()
        returnToHub=true
        try { startActivity(target) } catch (_:RuntimeException) {
            returnToHub=false
            integrations(fallback)
        }
    }

    private fun section(name:String,detail:String) {
        row(type(name,20,strong=true).apply {
            isAccessibilityHeading=true
            gravity=Gravity.START
            setPadding(0,ice(12),0,0)
        },6)
        label(detail)
    }

    private fun integrations(feedback:String?=null) {
        page("Centrum integracji")
        val state=IntegrationHub50.status(this)
        if(!state.unlocked) return finish()
        val daily=if(state.daily)"Sprawy w rozmowie włączone." else "Sprawy w rozmowie wyłączone."
        val summary=listOf(state.controlState,daily,state.noticeState,state.calendarState,state.mailState)
            .joinToString(" ")
        option("Bezpieczeństwo i aktywne sesje"){ sessions90() }
        option("Prywatny krok i powrót do Mili"){ assistance95() }
        val private96=VoicePrivacy96.local(this)
        option(if(private96)"Tryb prywatny Mili włączony. Zmień" else "Rozmawiaj tylko na telefonie, również ze skrótu"){
            page("Prywatność rozmowy")
            val info=if(private96)"Wyłączenie trybu prywatnego przywróci wybór rozmowy online. Przed włączeniem mikrofonu usłyszysz, kto otrzyma dane."
                else "W trybie prywatnym rozpoznawanie i głos Mili pozostaną na urządzeniu, również po uruchomieniu skrótem. Do wyłączenia trybu będą dostępne tylko lokalne funkcje rozmowy. Nie dyktuj haseł ani kodów."
            label(info)
            val ok=button(if(private96)"Wyłącz tryb prywatny" else "Włącz tryb prywatny",true){
                if(!hasWindowFocus() || !deviceLease.current || private96!=VoicePrivacy96.local(this))return@button finish()
                val saved=VoicePrivacy96.choose(this,!private96)
                integrations(if(!saved)"Nie potwierdziłam zmiany trybu." else if(!private96)"Rozmowa wyłącznie na telefonie." else "Możesz ponownie wybrać rozmowę online.")
            }
            row(ok)
            option("Wróć bez zmiany"){integrations()}
            ok.isEnabled=false
            readInfo(info){ok.isEnabled=true}
        }
        option("Przeczytaj stan integracji"){ integrations() }
        if(Apps60.supported)option("Sterowanie aplikacjami i obraz"){visionSettings()}
        section("Sterowanie Pracownią",state.controlState)
        option("Ustaw sterowanie w rozmowie",true){ controlSettings() }
        section("Moje sprawy",daily)
        option("Zmień zgodę na sprawy w rozmowie"){ voiceSettings(fromHub=true) }
        section("Powiadomienia",state.noticeState)
        label("Android udostępnia powiadomienia ze wszystkich aplikacji. Możesz cofnąć dostęp Mili w ustawieniach.")
        option("Zmień dostęp do powiadomień") {
            openSettings(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                "W ustawieniach Androida wybierz dostęp do powiadomień i znajdź Milę.")
        }
        section("Kalendarz",state.calendarState)
        option("Plan dnia i zgody kalendarza"){ agenda() }
        option("Zmień lub cofnij uprawnienia aplikacji") {
            openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",packageName,null)),
                "W ustawieniach Androida wybierz aplikację AccessOS, a potem Uprawnienia.")
        }
        section("Gmail testowy",state.mailState)
        option(if(state.gmail)"Otwórz pocztę" else "Sprawdź zasady i połącz Gmail"){ mailbox() }
        if(state.gmail) {
            option("Zmień konto testowe") { disconnectMail(); mailbox() }
            option("Odłącz Gmail w aplikacji"){ disconnectMail() }
        }
        label("Odłączenie kończy sesję w Mili. Aby cofnąć zgodę Google, wybierz AccessOS w połączeniach konta i usuń dostęp.")
        option("Zarządzaj dostępem na stronie konta Google") {
            disconnectMail()
            secureGoogle("Zakończyłam sesję w Mili. W Google możesz usunąć wszystkie zgody AccessOS na tym koncie. Sprawdź wybrane konto.") {
                external91=true
                startActivity(Intent(Intent.ACTION_VIEW,"https://myaccount.google.com/connections".toUri()))
            }
        }
        option("Wróć do spraw"){ home() }
        if(feedback==null) readInfo(summary) else message(feedback)
    }

    private fun assistance95(feedback: String? = null) {
        page("Prywatny krok i powrót do Mili")
        val pair = MilaVault.generation82(this)
        val wait = (Assistance95.waitMs(this) / 60_000L).toInt()
        val on = Consent96.enabled(this)
        val quick=Consent96.enabled(this,"shortcut96")
        val role=Access96.current(this)
        val compatible=role in setOf(Access96.READER,Access96.DEV)
        val remote = Consent96.read(this,compatible)
        val summary = "Czas na powrót do Mili to maksymalnie " + when (wait) {
            1 -> "minuta."
            5 -> "pięć minut."
            else -> "dwie minuty."
        } + " " + when {
            remote && quick -> "Szybki powrót i odczyt włączone."
            remote -> "Po powrocie możesz wybrać przypomnienie lub odczyt."
            on -> "Tylko lokalne przypomnienie celu."
            else -> "Zapamiętywanie celu wyłączone."
        } + if (compatible) "" else " Odczyt przez model wymaga nowego parowania ze zgodnym serwerem."
        val help = "Wybierz metodę obsługiwaną przez dostawcę, na przykład klucz dostępu lub autouzupełnianie. " +
            "Jeśli nie ma propozycji, użyj czytnika ekranu. Sprawdź, czy aplikacja oferuje inną metodę, na przykład logowanie przez Google. " +
            "Bez dostępu do konta wybierz odzyskiwanie u dostawcy. Nie dyktuj haseł ani kodów. " +
            "Wróć skrótem asystenta lub otwórz AccessOS. STOP lub Wstecz anuluje oczekiwanie."
        fun change(minutes: Int? = null, enabled: Boolean? = null, localOnly:Boolean = false, shortcut:Boolean=false) {
            if (!hasWindowFocus() || !deviceLease.current || displayedRecipient.wire != MilaVault.recipient(this).wire)
                return finish()
            val saved=if(enabled==null)Assistance95.save(this,pair,minutes)
                else Consent96.save(this,pair,enabled,localOnly,shortcut)
            if (!saved) {
                NavService.current?.handoff91?.cancel()
                return assistance95("Nie potwierdziłam zapisu. Sprawdź parowanie.")
            }
            if(enabled!=null)NavService.current?.handoff91?.cancel()
            assistance95()
        }
        if (feedback != null) label(feedback)
        label(summary)
        label(when(role) {
            Access96.READER -> "Profil właściciela. Tylko odczyt w osobno dozwolonych aplikacjach. Dostęp wyłączysz w ustawieniach aplikacji lub odłączając telefon."
            Access96.OWNER -> "Trwały profil właściciela. Zakres dostępu wybierasz dla każdej zgodnej aplikacji. Możesz cofnąć dostęp aplikacji lub odłączyć telefon."
            Access96.DEV -> "Czasowy profil deweloperski."
            Access96.NONE -> "Brak nowego zakresu odczytu. Wymaga zaproszenia właściciela i osobnego wyboru aplikacji."
        })
        option("Jak wykonać prywatny krok?"){ readInfo(help) }
        label(help)
        if (Build.VERSION.SDK_INT >= 34) option("Ustaw dostawcę haseł i kluczy w Androidzie"){ providerSettings95() }
        if (!pair.isNullOrBlank() && MilaVault.configured(this)) {
            section("Czas oczekiwania", "Wybierz maksymalny czas na prywatny krok.")
            for ((minutes, name) in listOf(1 to "Minuta", 2 to "Dwie minuty", 5 to "Pięć minut"))
                option(name + if (minutes == wait) ". Wybrano" else "", minutes == wait) { change(minutes) }
            if (on) option("Wyłącz zapamiętywanie celu i odczyt") { change(enabled = false) }
            if (!on || remote) option("Tylko lokalne przypomnienie celu") {
                page("Lokalne przypomnienie")
                val info="Pozwalam Mili zachować w pamięci roboczej do sześciu moich wypowiedzi wybranych do tej prośby oraz postęp zadania do końca oczekiwania. Po powrocie mogę poprosić o odczytanie go na głos. Przypomnienie nie wysyła ponownie polecenia ani danych z ekranu."
                label(info)
                val agree=button("Włącz tylko lokalne przypomnienie",true){ change(enabled=true,localOnly=true) }
                row(agree)
                fun explain(){agree.isEnabled=false;readInfo(info){agree.isEnabled=true}}
                option("Powtórz zasady"){explain()}
                option("Wróć bez zmiany"){assistance95()}
                explain()
            }
            if (compatible && (!remote || quick)) option("Odczyt po wyborze na ekranie") {
                page("Kontynuacja odczytu")
                val info = "Dla tego parowania pozwalam Mili zachować do sześciu moich wypowiedzi wybranych do tej prośby oraz postęp, tylko w pamięci roboczej na czas zadania. " +
                    "Gdy wybiorę Kontynuuj odczyt, Mila sprawdzi bieżący ekran dozwolonej aplikacji. " +
                    "Do usługi $processor przez Warszawę mogą trafić dwa zapytania z tymi wypowiedziami i nazwą aplikacji. " +
                    "Drugie ujawnia, które grupy słów z mojego polecenia występują na ekranie. " +
                    "Inne teksty ekranu pozostaną na telefonie. Do sześciu pól usłyszę lokalnie. STOP anuluje oczekiwanie."
                label(info)
                val agree = button("Zgadzam się na kontynuację odczytu", true) { change(enabled = true) }
                row(agree)
                fun explain() {
                    agree.isEnabled = false
                    readInfo(info) { agree.isEnabled = true }
                }
                option("Powtórz zasady"){ explain() }
                option("Wróć bez zmiany"){ assistance95() }
                explain()
            }
            if(compatible && !quick)option("Szybki powrót skrótem i odczyt"){
                page("Szybki powrót")
                val info="Wyłącznie w dozwolonej aplikacji testowej. Mila wyłączy mikrofon, sprawdzi układ i może ustawić kursor w pustym polu loginu. Konto i potwierdzenie należą do Ciebie. " +
                    "Gdy widok pozwala na odczyt, Mila podejmie go od razu. Po prywatnym kroku użyj ponownie systemowego skrótu asystenta. " +
                    "W pamięci roboczej do końca oczekiwania pozostanie postęp i do sześciu moich wypowiedzi wybranych do tej prośby. " +
                    "Zgadzam się na dwa zapytania do usługi $processor przez Warszawę z tymi wypowiedziami i nazwą aplikacji oraz grupami słów z pytania widocznymi na ekranie. " +
                    "Do sześciu pól usłyszę lokalnie. Nie używaj na prawdziwym koncie. STOP przerywa."
                label(info)
                val agree=button("Włącz szybki powrót i odczyt",true){change(enabled=true,shortcut=true)}
                row(agree)
                fun explain(){agree.isEnabled=false;readInfo(info){agree.isEnabled=true}}
                option("Powtórz zasady"){explain()}
                option("Wróć bez zmiany"){assistance95()}
                explain()
            }
        } else label("Czas i kontynuację odczytu możesz zmienić po sparowaniu telefonu.")
        option("Wróć do integracji"){ integrations() }
        readInfo(feedback ?: summary)
    }

    private fun providerSettings95() {
        page("Zatrzymuję mikrofon Mili")
        val n = epoch
        ticket91 = Handoff91.begin(this) { ticket ->
            if (n != epoch || !active) return@begin Handoff91.end(ticket)
            if (ticket == null || ticket !== ticket91 || !loginValid())
                return@begin assistance95("Nie potwierdziłam wyłączenia mikrofonu. Nie podawaj danych.")
            val info = "Mikrofon Mili wyłączony. W Androidzie sam wybierasz dostawcę haseł i kluczy. " +
                "Wstecz pozwoli wrócić. Mila nie otrzyma Twoich haseł ani informacji o wyborze."
            status.text = "Wybór dostawcy w Androidzie"
            label(info)
            val go = button("Otwórz ustawienia dostawcy", true) {
                if (n != epoch || external91 || !hasWindowFocus() || !loginValid()) return@button
                runCatching {
                    // Same package-scoped request as AndroidX CredentialManager on Android 14.
                    val target = Intent("android.settings.CREDENTIAL_PROVIDER", Uri.fromParts("package", packageName, null))
                    val handler = checkNotNull(packageManager.queryIntentActivities(target,
                        PackageManager.MATCH_SYSTEM_ONLY or PackageManager.MATCH_DEFAULT_ONLY)
                        .singleOrNull()?.activityInfo?.takeIf { it.exported })
                    provider95 = true
                    external91 = true
                    startActivity(target.setClassName(handler.packageName, handler.name))
                }.onFailure {
                    assistance95("Nie otworzyłam ustawień. W ustawieniach Androida wyszukaj hasła lub autouzupełnianie.")
                }
            }
            row(go)
            fun replay() {
                go.isEnabled = false
                sayInfo50(voice, info, { n == epoch && active && loginValid() }) { ok ->
                    if (ok) go.isEnabled = true
                    else status.text = "Nie udało się dokończyć odsłuchu. Wybierz Powtórz instrukcję."
                }
            }
            option("Powtórz instrukcję"){ replay() }
            option("Anuluj"){ assistance95() }
            replay()
        }
    }

    private fun sessions90(){
        page("Bezpieczeństwo i sesje")
        val profile=runCatching { MilaVault.read(this) }.getOrNull()
        val pairing=when {
            profile==null -> "Na telefonie nie znalazłam dostępnego połączenia."
            profile.identityServer90 -> "Zapisane połączenie. Przy parowaniu serwer obsługiwał odwołanie dostępu."
            else -> "Starsze parowanie. Nie potwierdzę zdalnego odłączenia."
        }
        val mail=if(DailyAccess.connected())"Gmail testowy. Sesja lokalna do piętnastu minut." else "Brak aktywnej sesji poczty."
        val speech=if(profile?.scribe==true)"Scribe po Twojej zgodzie na rozmowę." else "Rozpoznawanie na telefonie."
        val text="$pairing $speech $mail Zakończenie sesji zatrzyma pracę i odłączy pocztę w Mili. Zachowasz parowanie i pamięć. Zgodami Google zarządzasz osobno."
        label(text)
        option("Zakończ sesje teraz. Zostaw parowanie",true) {
            Identity90.detach(invalidated)
            Identity90.invalidate()
            deviceLease=Identity90.lease()
            Identity90.attach(invalidated)
            integrations("Zakończyłam aktywne sesje na telefonie. Parowanie i pamięć pozostały.")
        }
        option("Połączenie Mili i odłączenie telefonu"){
            startActivity(Intent(this,MilaSetupActivity::class.java))
        }
        option("Powtórz informacje"){readInfo(text)}
        option("Wróć do integracji"){integrations()}
        readInfo(text)
    }

    private val displayedRecipient by lazy { MilaVault.recipient(this) }
    private val processor get() = displayedRecipient.display

    private fun ownerPair106(profile:MilaProfile)=deviceLease.current && profile.identity90.current &&
        profile.owner106 && dailyUnlocked() && MilaVault.currentOwner106(this,profile) &&
        displayedRecipient.wire==profile.processor.wire && MilaVault.recipient(this).wire==displayedRecipient.wire

    private fun ownerApps106(profile:MilaProfile,feedback:String="",page169:Int=0) {
        page("Aplikacje właściciela")
        if(!ownerPair106(profile))return finish()
        val enabled=Apps60.consented(this)
        val online=OwnerConsent106.current(this,profile)
        val notice=when {
            !online -> "Dostęp do aplikacji jest nieaktywny. Nadal możesz usunąć zgody."
            enabled -> "Możesz ustawić głos podczas sterowania i zmienić, wstrzymać lub cofnąć dostęp do każdej aplikacji. "+
                "Przy długiej liście podaj w poleceniu nazwę aplikacji. W razie wątpliwości dopytam, którą wybrać. "+
                "Możesz wybrać szeroki dostęp z wyjątkami lub osobne zgody. Ręczny wybór grupy nie obejmuje obrazu ani mikrofonu."
            else -> "Możesz połączyć kilka odczytów w jednej prośbie. Po włączeniu wybierzesz szeroki dostęp lub osobne zgody. "+
                "W aplikacjach z internetem korzystaj tylko z publicznych stron bez konta i formularzy. "+
                "Pytanie, nazwy wybranych aplikacji i publiczne etykiety otrzyma przez serwer w Warszawie "+processor+
                ". Dane mogą być przetwarzane za granicą. Używaj tylko publicznych treści, bez danych prywatnych i logowania. "+
                "Wyszukiwanie bez pytania, wpisywanie po potwierdzeniu, odczyt obrazu i sterowanie przełącznikami lub suwakami wymagają osobnych zgód. "+
                "Każdą zmianę przełącznika lub suwaka potwierdzisz osobno. Mikrofon podczas sterowania wybierasz oddzielnie. "+
                "Samo włączenie nie udostępnia okien. W szerokim dostępie zgoda na obraz obejmie także sesje z dozwolonym głosem. STOP przerywa zadanie."
        }
        val text=listOf(feedback,notice).filter { it.isNotBlank() }.joinToString(" ")
        label(text)
        val toggle=button(if(enabled)"Wyłącz i usuń wszystkie zgody" else "Zgadzam się. Wybierz aplikacje",true) {
            if(!hasWindowFocus() || !ownerPair106(profile) || enabled!=Apps60.consented(this) ||
                !enabled && !OwnerConsent106.current(this,profile))return@button finish()
            Apps60.set(this,!enabled)
            ownerApps106(profile,if(enabled)"Wyłączyłam dostęp." else "")
        }
        toggle.isEnabled=enabled
        if(enabled || online)row(toggle)
        var pageNotice=""
        var expiredNotice=""
        val broad=if(enabled)runCatching { Broad172.preview(this,profile) }.getOrNull() else null
        val shared:Set<String> = if(broad?.enabled==true)broad.available.mapTo(mutableSetOf()) { it.pkg } else emptySet()
        val broadInfo=if(enabled)broadOptions172(profile,broad,online) else ""
        val audioInfo=if(enabled)ownerVoiceOptions106(profile,online) else ""
        if(enabled) {
            row(type("Aplikacje",20,strong=true).apply { isAccessibilityHeading=true },6)
            val grants=Registry61.ownerInventory158(this,profile)
            val catalog=Registry61.ownerCandidates157(this)
            val entries=catalog.filter(Owner106::eligible)
            val pair=MilaVault.generation82(this)
            val expired=entries.mapNotNull { entry ->
                val ns=Registry61.namespace82(this,entry) ?: return@mapNotNull null
                if(Owner106.expiredImage171(entry,ns,pair,Registry61.record106(this,entry))) entry to ns else null
            }.toMap()
            if(expired.isNotEmpty()) {
                expiredNotice="Wygasły wcześniejsze zgody obejmujące obraz. Liczba aplikacji wynosi ${expired.size}. "+
                    "Nie obejmuje ich szeroki dostęp. Możesz odnowić zgody osobno lub usunąć stare wpisy razem albo pojedynczo."
                label(expiredNotice)
                option("Przejrzyj i usuń wygasłe zgody na obraz") { expiredImages171(profile,expired) }
            }
            if(online && broad!=null) {
                val choices=groupCandidates155(catalog.filterNot { it.publicOnly157 },grants).filterNot { it.pkg in shared }
                if(choices.isNotEmpty())option("Wybierz grupę do odczytu lub przeglądania bez obrazu") {
                    ownerGroup155(profile,choices,minOf(8,choices.size))
                }
            }
            // The local review pages never decide the offer sent to the model.
            // Keep even ambiguous entries reachable for revocation.
            val byAlias=entries.associateBy { it.alias }
            val pages=if(byAlias.size!=entries.size)emptyList() else OwnerCatalog167.pages(byAlias)
            val groups=if(pages.isEmpty()) entries.chunked(20)
                else pages.map { aliases -> aliases.map { byAlias.getValue(it) } }
            val index=page169.coerceIn(0,maxOf(0,groups.lastIndex))
            if(groups.size>1) {
                pageNotice="Strona ${index+1} z ${groups.size}. Aplikacji na liście ${entries.size}."
                label(pageNotice)
                if(index>0)option("Poprzednia strona aplikacji") { ownerApps106(profile,page169=index-1) }
                if(index<groups.lastIndex)option("Następna strona aplikacji") { ownerApps106(profile,page169=index+1) }
            }
            for(entry in groups.getOrNull(index).orEmpty()) {
                if(broad!=null && entry.pkg in shared) {
                    option(entry.label+". Szeroki dostęp. Przejrzyj zakres i wyjątki") {
                        ownerBroad172(profile,broad,start=entry.pkg)
                    }
                    continue
                }
                val saved=grants.singleOrNull { it.pkg==entry.pkg && it.alias==entry.alias }?.let { Owner106.saved(this,it) }
                val name=when {
                    saved!=null -> Owner106.Choice(saved.grant.mode,saved.grant.autoTabs,saved.scopes).summary()
                    entry in expired -> "Wygasła zgoda na obraz"
                    Registry61.pausedOwner158(this,entry) || Registry61.parkedEntry101(this,entry) -> "Dostęp wstrzymany"
                    Registry61.hasEntry158(this,entry) -> "Dostęp nieaktywny"
                    broad==null -> "Nie potwierdziłam stanu szerokiego dostępu"
                    broad.enabled && broad.excluded.any { it.pkg==entry.pkg } -> "Wyjątek od szerokiego dostępu. Ustaw osobno"
                    else -> "Bez dostępu"
                }
                val network=if(entry.network)" Aplikacja z internetem." else ""
                option(entry.label+"."+network+" "+name) { ownerApp106(profile,entry) }
            }
            if(entries.isEmpty())label("Brak zgodnych aplikacji.")
            val missing=Registry61.missingOwner157(this,profile,entries.mapTo(mutableSetOf()) { it.pkg })
            if(missing.isNotEmpty()) {
                section("Nieaktywne zgody","Aplikacja zniknęła lub zmieniła uprawnienia. Możesz trwale cofnąć zgodę.")
                for((pkg,namespace) in missing.toSortedMap())option("Cofnij dostęp do pakietu $pkg",true) {
                    if(!hasWindowFocus() || !ownerPair106(profile))return@option finish()
                    val revoked=Registry61.forgetOwner157(this,profile,pkg,namespace)
                    ownerApps106(profile,if(revoked)"Cofnęłam dostęp." else "Stan zgody się zmienił. Sprawdź listę.")
                }
            }
        }
        option("Ustawienia dostępności"){LiveSetup.accessibility(this)}
        option("Wróć do integracji"){integrations()}
        readInfo(if(page169>0 && pageNotice.isNotEmpty())pageNotice else "$text $broadInfo $audioInfo $expiredNotice $pageNotice".trim()){
            if(!enabled && online)toggle.isEnabled=true
        }
    }

    private fun webScrollStatus175(on:Boolean)=if(on)"Przewijanie publicznych stron w aplikacjach włączone. "
        else "Przewijanie publicznych stron w aplikacjach wyłączone. "

    private fun searchStatus176(on:Boolean)=if(on)
        "Wyszukiwanie bez dodatkowego pytania włączone, także w aplikacjach sieciowych. "
        else "Wyszukiwanie w ramach szerokiego dostępu wyłączone. "

    private fun broadOptions172(profile:MilaProfile,shown:Broad172.Preview?,online:Boolean):String {
        val info=when {
            shown==null -> "Nie potwierdziłam stanu szerokiego dostępu. Możesz go cofnąć."
            !shown.enabled -> "Szeroki dostęp jest wyłączony. "+OwnerConsent106.IMAGE_OPTION168
            else -> "Szeroki dostęp jest zapisany. Aplikacji w zakresie ${shown.available.size}. Wyjątków ${shown.excluded.size}. "+
                (if(shown.future)"Obejmuje także przyszłe zgodne aplikacje. " else "Nie obejmuje przyszłych aplikacji. ")+
                (if(shown.gestures)"Gesty z samego obrazu wymagają każdorazowego potwierdzenia. "
                 else "Propozycje gestów z samego obrazu są wyłączone. ")+
                webScrollStatus175(shown.webScroll)+searchStatus176(shown.search)+OwnerConsent106.IMAGE_OPTION168
        }
        section("Szeroki dostęp",info)
        if(shown==null || shown.enabled)option("Cofnij cały szeroki dostęp. Zachowaj osobne zgody") {
            if(!hasWindowFocus() || !ownerPair106(profile))return@option finish()
            val ok=runCatching { Broad172.revoke(this,profile) }.getOrDefault(false)
            ownerApps106(profile,if(ok)"Cofnęłam szeroki dostęp." else "Nie potwierdziłam cofnięcia. Sprawdź dostęp.")
        }
        if(shown!=null && (online || shown.enabled))
            option(if(shown.enabled)"Zmień wyszukiwanie, przewijanie stron, gesty i wyjątki" else "Wybierz szeroki dostęp i wyjątki",true) {
                ownerBroad172(profile,shown)
            }
        return info
    }

    private fun ownerBroad172(profile:MilaProfile,shown:Broad172.Preview,start:String="") {
        fun current()=active && hasWindowFocus() && ownerPair106(profile) && Apps60.consented(this)
        if(!current())return finish()
        val online=OwnerConsent106.current(this,profile)
        if(!online && !shown.enabled)return ownerApps106(profile)
        // Keep this exact preview across pages. Only save can revalidate the installed identities.
        val entries=shown.excluded+shown.available
        val previous=shown.excluded.mapTo(mutableSetOf()) { it.pkg }
        val excluded=previous.toMutableSet()
        var choices=shown.options
        val pageSize=12
        val pages:List<List<Grant61>> = entries.chunked(pageSize).ifEmpty { listOf(emptyList()) }
        val scope="Mila może odczytywać publiczne ekrany i przeglądać dozwolone sekcje oraz karty. "+
            "Sama nawigacja nie pozwala zmieniać danych ani ustawień, wpisywać tekstu ani wysyłać formularzy. "+
            "Wyszukiwanie wymaga osobnego wyboru. Przy niepewnym celu Mila zatrzyma się. "+
            "Ręczne zgody pozostają osobno. STOP na pasku przerywa zadanie."
        val gestureNotice="Tylko w zgodnych aplikacjach bez uprawnienia do internetu, na publicznej planszy bez dostępnych przycisków i innych kontrolek, "+
            "Mila może zaproponować jeden gest w zadaniu na podstawie samego obrazu. "+
            "Możesz potwierdzić dotknięcie, przytrzymanie, przesunięcie palcem lub przeciągnięcie. "+
            "Mila może pomylić cel i uruchomić inną funkcję. Każdy taki gest wymaga osobnego potwierdzenia po odsłuchu. "+
            "Propozycje możesz wyłączyć tutaj bez cofania reszty dostępu. "
        val webNotice="W zgodnych aplikacjach sieciowych Mila może przewijać w górę i w dół osadzone publiczne strony bez formularzy. "+
            "Strona może wtedy pobrać dalszą treść. Zgoda na przewijanie nie pozwala otwierać linków, korzystać z przeglądarek ani kont. "+
            "Możesz tu wyłączyć przewijanie bez cofania reszty dostępu. "
        val searchNotice="Mila może bez dodatkowego pytania wpisać dosłowny, publiczny fragment Twojego polecenia "+
            "w puste pole wyszukiwania rozpoznane przez Androida w dozwolonej aplikacji. "+
            "Aplikacja może od razu wysłać zapytanie do zewnętrznej wyszukiwarki. Nie podawaj prywatnych danych. "+
            "Mila nie wyśle obrazu ekranu z polem wyszukiwania. Ta zgoda nie obejmuje formularzy ani logowania. "+
            "Wyszukiwanie możesz tu wyłączyć bez cofania reszty dostępu. "
        fun expands()=shown.expands(choices,excluded)
        fun summary()="Aplikacji w zakresie ${entries.size-excluded.size}. Wyjątków ${excluded.size}. "+
            (if(choices.future)"Wybrany zakres obejmie też przyszłe zgodne aplikacje bez pytania. " else "Nie obejmie przyszłych aplikacji. ")+
            webScrollStatus175(choices.webScroll)+searchStatus176(choices.search)+
            (if(choices.gestures)"Propozycje gestów z samego obrazu włączone. Każdy taki gest wymaga potwierdzenia."
             else "Propozycje gestów z samego obrazu wyłączone.")
        fun detail(g:Grant61)=g.label+". Pakiet "+g.pkg+". "+(if(g.network)"Z internetem. " else "")+when {
            g.pkg in Apps60.packages.values -> "Odczyt bez obrazu."
            g.publicOnly157 -> "Tylko odczyt z obrazem."
            Owner106.broadWebScroll175(g.copy(mode=Access61.NAV)) ->
                "Odczyt, obraz i przeglądanie. Przewijanie stron i wyszukiwanie zależą od Twojego wyboru."
            Owner106.broadSearch176(g.copy(mode=Access61.NAV)) ->
                "Odczyt, obraz i przeglądanie. Wyszukiwanie zależy od Twojego wyboru."
            else -> "Odczyt, obraz i przeglądanie."
        }
        fun save(reviewed:Broad172.Options,exceptions:Set<String>) {
            if(!current() || choices!=reviewed || excluded!=exceptions ||
                expands() && !OwnerConsent106.current(this,profile))return finish()
            val ok=runCatching { Broad172.save(this,profile,shown,reviewed,exceptions) }.getOrDefault(false)
            ownerApps106(profile,if(ok)"Zapisałam zmianę szerokiego dostępu."
                else "Nie potwierdziłam zapisu. Sprawdź aktualną listę i zgody.")
        }
        fun show(index:Int) {
            page("Szeroki dostęp i wyjątki")
            val part=pages[index]
            val intro="Strona ${index+1} z ${pages.size}. Zaznacz aplikacje, które chcesz wykluczyć. "+
                "Zmiany na wszystkich stronach zapiszesz razem. "+if(online)scope else "Teraz możesz tylko ograniczyć dostęp."
            label(intro)
            fun check(title:String,on:Boolean,enabled:Boolean):CheckBox=CheckBox(this).apply {
                text=title
                textSize=18f
                setTextColor(if(enabled)Ice.white else Ice.quiet)
                minHeight=ice(57)
                isSaveEnabled=false
                filterTouchesWhenObscured=true
                isChecked=on
                isEnabled=enabled
                row(this)
            }
            val next=check("Obejmij też przyszłe zgodne aplikacje bez pytania",choices.future,online || shown.future)
            val search=check("Pozwól wyszukiwać bez dodatkowego pytania. Aplikacja może wysłać zapytanie do zewnętrznej wyszukiwarki",
                choices.search,online || shown.search)
            val scrollPages=check("Pozwól przewijać publiczne strony bez formularzy w aplikacjach sieciowych",
                choices.webScroll,online || shown.webScroll)
            val propose=check("Pozwól proponować gest z samego obrazu w aplikacjach bez internetu. Każdy taki gest potwierdzę osobno",
                choices.gestures,online || shown.gestures)
            val proceed=button("Przejrzyj zakres i potwierdź",true) {
                if(!current())return@button finish()
                val reviewed=choices
                val exceptions=excluded.toSet()
                if(!expands())return@button save(reviewed,exceptions)
                if(!online || !OwnerConsent106.current(this,profile))return@button finish()
                page("Potwierdź szeroki dostęp")
                val notice=summary()+" "+scope+" "+(if(reviewed.search)searchNotice else "")+
                    (if(reviewed.webScroll)webNotice else "")+(if(reviewed.gestures)gestureNotice else "")+
                    OwnerConsent106.IMAGE_OPTION168+" "+
                    "Przez serwer w Warszawie OpenAI może otrzymać pytanie, nazwy aplikacji, etykiety i kolejne obrazy w każdym zadaniu. "+
                    "Dane mogą być przetwarzane za granicą. "+OwnerConsent106.FULL_WINDOW171+" "+
                    "Korzystaj tylko z publicznych danych testowych bez kont. Mikrofon podczas sterowania wymaga osobnej zgody. "+
                    "Jeśli jest włączony, głos i dźwięki tła otrzyma ElevenLabs Scribe. "+
                    "W Aplikacjach właściciela możesz wykluczyć aplikację lub cofnąć szeroki dostęp."
                label(notice)
                var ticket:Permit90?=null
                val action="Zgadzam się na szeroki dostęp i przesyłanie pełnych okien bez ponownego pytania"+
                    (if(reviewed.search)". Zgadzam się na wyszukiwanie także przez internet" else "")+
                    (if(reviewed.webScroll)". Zgadzam się na przewijanie publicznych stron w aplikacjach" else "")+
                    if(reviewed.gestures)". Zgadzam się na propozycje gestów z osobnym potwierdzeniem" else ""
                val agree=button(action,true) {
                    if(ticket?.consume(now91,"broad172")!=true)
                        ownerApps106(profile,"Zgoda wygasła. Sprawdź listę ponownie.")
                    else save(reviewed,exceptions)
                }
                fun explain() {
                    ticket=null
                    agree.isEnabled=false
                    readInfo(notice) {
                        if(!current() || !OwnerConsent106.current(this,profile))return@readInfo finish()
                        ticket=Permit90(deviceLease,now91,"broad172")
                        agree.isEnabled=true
                    }
                }
                row(agree)
                option("Powtórz zakres i warunki"){explain()}
                option("Wróć do listy i wyjątków"){show(index)}
                option("Anuluj bez zapisu"){ownerApps106(profile)}
                explain()
            }
            fun update() {
                status.text=summary()
                proceed.text=if(expands())"Przejrzyj zakres i potwierdź" else "Zapisz ograniczenia dostępu"
                proceed.isEnabled=if(shown.enabled)choices!=shown.options || excluded!=previous
                    else choices.future || excluded.size<entries.size
            }
            next.setOnCheckedChangeListener { _,on -> choices=choices.copy(future=on);update() }
            search.setOnCheckedChangeListener { _,on -> choices=choices.copy(search=on);update() }
            scrollPages.setOnCheckedChangeListener { _,on -> choices=choices.copy(webScroll=on);update() }
            propose.setOnCheckedChangeListener { _,on -> choices=choices.copy(gestures=on);update() }
            row(proceed)
            option("Wróć bez zapisu"){ownerApps106(profile)}
            if(part.isNotEmpty())option("Odczytaj aplikacje i wyjątki na tej stronie") {
                readInfo(summary()+" "+part.joinToString(" ") { (if(it.pkg in excluded)"Wyjątek. " else "W zakresie. ")+detail(it) })
            } else label("Brak zgodnych aplikacji poza osobnymi zgodami.")
            for(g in part) {
                check("Wyklucz. "+detail(g),g.pkg in excluded,online || g.pkg !in previous)
                    .setOnCheckedChangeListener { _,on ->
                        if(on)excluded.add(g.pkg) else excluded.remove(g.pkg)
                        update()
                    }
            }
            if(index>0)option("Poprzednia strona"){show(index-1)}
            if(index<pages.lastIndex)option("Następna strona"){show(index+1)}
            update()
            readInfo(summary()+" "+intro)
        }
        show(entries.indexOfFirst { it.pkg==start }.coerceAtLeast(0)/pageSize)
    }

    private fun expiredImages171(profile:MilaProfile,entries:Map<Grant61,String>) {
        if(!ownerPair106(profile) || !Apps60.consented(this))return finish()
        page("Wygasłe zgody na obraz")
        val notice="Usunąć wygasłe wpisy razem z powiązanymi zakresami dostępu? "+
            "Aktywne zgody pozostaną bez zmian. Liczba aplikacji wynosi ${entries.size}. "+
            entries.keys.joinToString(". ") { it.label+", pakiet "+it.pkg }+"."
        label(notice)
        option("Usuń wymienione wygasłe wpisy",true) {
            if(!hasWindowFocus() || !ownerPair106(profile))return@option finish()
            val removed=entries.count { (entry,ns) ->
                synchronized(Registry61) {
                    ownerPair106(profile) && Owner106.expiredImage171(entry,ns,MilaVault.generation82(this),
                        Registry61.record106(this,entry)) && Registry61.forgetOwner157(this,profile,entry.pkg,ns)
                }
            }
            ownerApps106(profile,if(removed==entries.size)"Usunęłam wygasłe zgody na obraz."
                else "Potwierdziłam usunięcie $removed z ${entries.size} wpisów. Sprawdź listę aplikacji.")
        }
        option("Wróć bez zmiany"){ownerApps106(profile)}
        readInfo(notice)
    }

    private val catalogConflict167="Nie mogę potwierdzić tej listy aplikacji. Sprawdź zapisane zgody."

    private fun groupCandidates155(catalog:List<Grant61>,grants:Collection<Grant61>):List<Grant61> {
        fun name(g:Grant61)=ScreenIndex105.labelKey(g.label).filter(Char::isLetterOrDigit)
        val names=catalog.groupingBy(::name).eachCount()
        val aliases=catalog.groupingBy { it.alias }.eachCount()
        val occupied=grants.map { it.alias }.toSet()+Registry61.parked101(this).keys
        return catalog.filter { g ->
            g.mode==Access61.READ && !g.autoTabs && !g.assisted95 && g.pkg !in Apps60.packages.values &&
                Owner106.eligible(g) && names[name(g)]==1 && aliases[g.alias]==1 && g.alias !in occupied &&
                Registry61.unassigned155(this,g)
        }
    }

    private fun ownerGroup155(profile:MilaProfile,choices:List<Grant61>,limit:Int,previous:List<Grant61> = emptyList()) {
        fun current()=active && hasWindowFocus() && ownerPair106(profile) && Apps60.consented(this) &&
            OwnerConsent106.current(this,profile)
        if(!current())return finish()
        page("Wybierz aplikacje")
        val selected=previous.toMutableSet()
        val activeTools=Registry61.ownerInventory158(this,profile).map { "app_"+it.alias }
        fun compatible(entries:Collection<Grant61>)=OwnerProtocol106.catalog167(activeTools+entries.map { "app_"+it.alias })
        if(choices.none { compatible(listOf(it)) })return ownerApps106(profile,catalogConflict167)
        val intro=(if(limit==1)"Zaznacz jedną aplikację." else "W tej grupie zaznacz od 1 do $limit aplikacji.")+
            (if(choices.size>limit)" Żeby skrócić odsłuch, kolejne aplikacje wybierzesz w następnej grupie." else "")+
            " Nad listą wybierz wspólny zakres. "+
            "Przed zapisem odczytam cały wybór i zapytam o zgodę."
        label(intro)
        fun confirm(navigation:Boolean) {
            if(!current())return finish()
            // Freeze the exact installed packages. A refresh can only veto this choice.
            val entries=choices.filter { it in selected }
            if(entries.size !in 1..limit)return
            if(!compatible(entries))return ownerApps106(profile,catalogConflict167)
            page("Potwierdź dostęp")
            val scope=if(navigation)"Odczyt i przeglądanie. Mila może przewijać, otwierać rozpoznane sekcje i wracać. "+
                "Zapyta przed wyborem wiersza lub filtra." else "Tylko odczyt publicznych etykiet na ekranie."
            val notice=buildString {
                append("Liczba wybranych aplikacji to ${entries.size}. ")
                entries.forEachIndexed { index,g ->
                    append("${index+1}. ${g.label}. Pakiet ${g.pkg}. ")
                    if(g.network)append("Ma dostęp do internetu. ")
                }
                append("Wspólny zakres. $scope ")
                append("Pytanie, nazwy aplikacji i publiczne etykiety otrzyma przez serwer w Warszawie $processor. ")
                append("Dane mogą być przetwarzane za granicą. Używaj tylko publicznych danych testowych, bez kont, logowania i formularzy. ")
                append("Ta zgoda nie obejmuje obrazów, mikrofonu, wpisywania tekstu, zmiany ustawień ani automatycznej zmiany kart. ")
                append("Dotyczy tylko tej listy, do cofnięcia. Dostęp zmienisz osobno przy każdej aplikacji. STOP przerywa zadanie.")
            }
            label(notice)
            var ticket:Permit90?=null
            val agree=button("Zgadzam się na ten zakres dla wybranych aplikacji",true) {
                if(!current())return@button finish()
                if(ticket?.consume(now91,"group155")!=true)
                    return@button ownerApps106(profile,"Zgoda wygasła. Wybierz aplikacje ponownie.")
                val saved=runCatching {
                    val fresh=groupCandidates155(Registry61.candidates(this),Registry61.ownerInventory158(this,profile))
                    fresh.containsAll(entries) && current() &&
                        Registry61.grantGroup155(this,profile,entries,navigation)
                }.getOrDefault(false)
                ownerApps106(profile,if(saved)"Zapisano dostęp dla wybranych aplikacji."
                    else "Nie potwierdziłam zapisu. Sprawdź listę aplikacji i ich dostęp.")
            }
            fun explain() {
                ticket=null
                agree.isEnabled=false
                readInfo(notice) {
                    if(!current())return@readInfo finish()
                    ticket=Permit90(deviceLease,now91,"group155")
                    agree.isEnabled=true
                }
            }
            row(agree)
            option("Powtórz listę i warunki"){explain()}
            option("Wróć do wyboru"){ownerGroup155(profile,choices,limit,entries)}
            option("Anuluj bez zapisywania"){ownerApps106(profile)}
            explain()
        }
        val read=button("Tylko odczyt"){confirm(false)}
        val browse=button("Odczyt i przeglądanie"){confirm(true)}
        row(read)
        row(browse)
        option("Anuluj i wróć do aplikacji"){ownerApps106(profile)}
        val boxes=choices.map { g ->
            CheckBox(this).apply {
                text=g.label+if(g.network)". Z internetem" else ""
                textSize=18f
                setTextColor(Ice.white)
                minHeight=ice(57)
                isSaveEnabled=false
                filterTouchesWhenObscured=true
                isChecked=g in selected
                row(this)
            }
        }
        fun update() {
            val valid=selected.isEmpty() || compatible(selected)
            status.text="W tej grupie wybrano ${selected.size} z $limit."+if(valid)"" else " Zmień wybór. "+catalogConflict167
            read.isEnabled=selected.isNotEmpty() && valid
            browse.isEnabled=read.isEnabled
            boxes.forEach { it.isEnabled=it.isChecked || valid && selected.size<limit }
            if(!valid)readInfo(status.text.toString())
        }
        boxes.forEachIndexed { index,box ->
            box.setOnCheckedChangeListener { _,checked ->
                if(checked)selected.add(choices[index]) else selected.remove(choices[index])
                update()
            }
        }
        update()
        readInfo(intro)
    }

    private fun ownerVoiceOptions106(profile:MilaProfile,online:Boolean):String {
        val mic=Registry61.ownerMicGranted(this,profile)
        val overlap=Registry61.ownerOverlapGranted(this,profile)
        val navigation=OwnerConsent106.navigation(this,profile)
        val info=when {
            !online -> "Głos niedostępny. Zapisane zgody możesz cofnąć."
            !profile.scribe -> "Aby używać mikrofonu podczas sterowania, najpierw włącz Scribe w ustawieniach połączenia."
            !canAsk101() -> "Brak dostępu do mikrofonu w Androidzie. W uprawnieniach aplikacji wybierz Mikrofon."+
                if(mic)" Przywrócenie dostępu może ponownie uaktywnić zapisaną zgodę." else ""
            navigation==OwnerConsent106.Navigation.OFF -> "Mikrofon podczas sterowania jest wyłączony."
            else -> (if(navigation==OwnerConsent106.Navigation.CORRECTIONS)"Poprawki w trakcie zapowiedzi włączone. "
                else "Poprawki w trakcie zapowiedzi wyłączone. ")+"Mikrofon podczas sterowania włączony. "+
                "Polecenia rozpozna ElevenLabs Scribe. STOP na pasku przerywa zadanie. "+OwnerConsent106.LOCAL_OPTION
        }+if(mic && navigation==OwnerConsent106.Navigation.OFF)" Zapisana zgoda na mikrofon jest nieaktywna." else ""
        section("Głos podczas sterowania",info)
        if(mic)option("Cofnij zgodę na mikrofon podczas sterowania i poprawki"){
            changeOwnerVoice106(profile,overlap=false,on=false)
        }
        if(overlap)option("Cofnij zgodę tylko na poprawki w trakcie zapowiedzi"){
            changeOwnerVoice106(profile,overlap=true,on=false)
        }
        if(online)when {
            !profile.scribe -> option("Otwórz ustawienia połączenia i Scribe"){
                openSettings(Intent(this,MilaSetupActivity::class.java),"Nie mogę otworzyć ustawień połączenia.")
            }
            !canAsk101() -> option("Otwórz uprawnienia aplikacji w Androidzie"){
                openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,"package:$packageName".toUri()),
                    "Nie mogę otworzyć ustawień. W Androidzie wybierz Aplikacje i uprawnienia Mili.")
            }
            !mic -> option("Włącz mikrofon podczas sterowania"){
                changeOwnerVoice106(profile,overlap=false,on=true)
            }
            navigation==OwnerConsent106.Navigation.COMMANDS && !overlap -> option("Włącz poprawki w trakcie zapowiedzi"){
                changeOwnerVoice106(profile,overlap=true,on=true)
            }
        }
        option("Powtórz informacje o głosie"){ownerApps106(profile)}
        return info
    }

    private fun changeOwnerVoice106(profile:MilaProfile,overlap:Boolean,on:Boolean) {
        fun current():Boolean {
            if(!active || !hasWindowFocus() || !ownerPair106(profile) || !Apps60.consented(this))return false
            val saved=if(overlap)Registry61.ownerOverlapGranted(this,profile) else Registry61.ownerMicGranted(this,profile)
            return saved!=on && (!on || profile.scribe && canAsk101() && OwnerConsent106.current(this,profile) &&
                (!overlap || Registry61.ownerMic(this,profile)))
        }
        fun save() {
            if(!current())return finish()
            val ok=if(overlap)Registry61.ownerOverlap(this,profile,on) else Registry61.ownerMic(this,profile,on)
            ownerApps106(profile,when {
                !ok -> "Nie potwierdziłam zmiany zgody. Sprawdź ustawienia głosu."
                !on && !overlap -> "Wyłączyłam mikrofon podczas sterowania i poprawki. Zapisane zgody na obraz możesz cofnąć przy aplikacji lub w szerokim dostępie."
                !on -> "Wyłączyłam poprawki w trakcie zapowiedzi."
                overlap -> "Włączyłam poprawki w trakcie zapowiedzi."
                else -> "Zgoda zapisana. Mikrofon może działać podczas sterowania. Teraz nie słucham."
            })
        }
        if(!current())return finish()
        if(!on)return save()
        page(if(overlap)"Poprawki w trakcie zapowiedzi" else "Mikrofon podczas sterowania")
        val text=OwnerConsent106.navigationConsent(overlap,processor)
        label(text)
        val ticket=Permit90(deviceLease,now91,"ownerVoice106")
        val agree=button(if(overlap)"Zgadzam się na rozpoznawanie i przesyłanie tekstu poprawek"
            else "Zgadzam się na mikrofon podczas sterowania",true) {
            if(!ticket.consume(now91,"ownerVoice106"))return@button ownerApps106(profile,"Zgoda wygasła. Wybierz ustawienie ponownie.")
            save()
        }
        agree.isEnabled=false
        row(agree)
        option("Wróć bez zmiany"){ownerApps106(profile)}
        readInfo(text){if(current())agree.isEnabled=true else finish()}
    }

    private fun ownerVoiceReady168(profile:MilaProfile)=canAsk101() &&
        Registry61.ownerMic(this,profile) && !Registry61.microphone(this)

    private fun ownerApp106(profile:MilaProfile,entry:Grant61,feedback:String="") {
        page(entry.label)
        if(!ownerPair106(profile) || !Apps60.consented(this))return finish()
        val grants=Registry61.ownerInventory158(this,profile)
        val registered=grants.singleOrNull { it.pkg==entry.pkg && it.alias==entry.alias }
        val saved=registered?.let { Owner106.saved(this,it) }
        val before=saved?.let { Owner106.Choice(it.grant.mode,it.grant.autoTabs,it.scopes) }
        val generation=Registry61.namespace82(this,entry)
        val compatible=Registry61.ownerRoom158(grants,entry)
        val parked=Registry61.parkedEntry101(this,entry)
        val microphone=Registry61.anyMic(this)
        val voiceReady=microphone && ownerVoiceReady168(profile)
        val qa=Owner106.gestureLab()
        val online=OwnerConsent106.current(this,profile)
        val choices=if(compatible && online && !parked)
            Owner106.choices(entry,before,qa,microphone,ownerMic168=voiceReady)
                .filter { Owner106.canStore157(it.scopes) } else emptyList()
        val intro=listOf(feedback,entry.label+". Pakiet "+entry.pkg+".",
            if(entry.network)"Aplikacja z internetem. Tylko publiczne strony, bez logowania i formularzy." else "",
            before?.let { "Teraz masz "+it.summary()+"." } ?:
                when {
                    parked -> "Wcześniejszy dostęp jest wstrzymany. Aby nadać nowy, najpierw cofnij poprzedni."
                    Registry61.pausedOwner158(this,entry) -> "Dostęp jest wstrzymany. Aby go przywrócić, wybierz zakres i potwierdź zgodę ponownie."
                    Registry61.hasEntry158(this,entry) -> "Wcześniejsza zgoda jest nieaktywna. Wybierz dostęp ponownie lub go cofnij."
                    else -> "Brak dostępu."
                },
            if(entry.publicOnly157)"Tylko odczyt publicznego obrazu. Dostęp ustanie, gdy aplikacja "+
                "uzyska uprawnienie do aparatu, mikrofonu lub lokalizacji." else "",
            when {
                !compatible -> catalogConflict167
                parked -> ""
                !online -> "Dostęp jest nieaktywny. Zgodę możesz cofnąć."
                entry.pkg in Apps60.packages.values -> ""
                before!=null && Owner106.Scope.SEARCH152 in before.scopes ->
                    if(choices.isEmpty())"Możesz cofnąć dostęp do aplikacji."
                    else "Możesz wyłączyć wyszukiwanie bez utraty odczytu i przewijania."
                before!=null && Owner106.Scope.HYBRID149 in before.scopes ->
                    OwnerConsent106.imageStatus168(before.scopes,microphone,voiceReady)
                entry.publicOnly157 -> "Możesz zezwolić na obraz bez prawa do nawigacji."
                entry.network -> "Zwykły odczyt i przeglądanie nie wysyłają obrazów. Obraz włączysz osobno."
                before==null -> "Wybierz potrzebny zakres dostępu. "+OwnerConsent106.LOCAL_OPTION
                before.autoTabs -> "Wyłącz automatyczną zmianę kart, żeby wybrać odczyt z obrazu."
                Owner106.Scope.IMAGE in before.scopes -> when {
                    microphone -> "Gesty są niedostępne przy włączonym mikrofonie. Wyłącz go w sekcji Głos podczas sterowania. "
                    Owner106.Scope.TITLED_GESTURE in before.scopes -> "Wyłączenie gestów wyłączy je także na planszach z nazwą aplikacji. "
                    Owner106.Scope.GESTURE in before.scopes -> "Gesty poniżej nazwy aplikacji możesz włączyć osobno. Wyłączenie obrazu wyłączy też gesty. "
                    else -> "Możesz osobno włączyć gest na obrazie bez dostępnych elementów. "
                }+"Aby włączyć pytanie głosowe przed odczytem napisu, wyłącz przesyłanie obrazu."
                Owner106.Scope.VOICE_LOCAL in before.scopes ->
                    "Po potwierdzeniu odczytu Mila wyłączy mikrofon do nowej rozmowy. Zadanie przerwiesz przyciskiem STOP na pasku."
                Owner106.Scope.LOCAL_READ in before.scopes ->
                    "Aby zakończyć sterowanie głosem przed odczytem napisu, włącz pytanie głosowe."
                else -> OwnerConsent106.LOCAL_OPTION
            },
            when {
                choices.isEmpty() || entry.network || entry.pkg in Apps60.packages.values ||
                    before!=null && Owner106.Scope.SEARCH152 in before.scopes -> ""
                choices.any { Owner106.Scope.SEARCH152 in it.scopes } ->
                    "Możesz włączyć wyszukiwanie bez każdorazowego pytania."
                before?.mode!=Access61.NAV -> "Aby włączyć wyszukiwanie, najpierw wybierz odczyt i przewijanie."
                else -> "Wyszukiwanie wymaga wyłączenia automatycznej zmiany kart i wszystkich dodatków poza przeglądaniem."
            },
            when {
                !compatible || parked || !online || entry.pkg in Apps60.packages.values ||
                    before?.scopes?.contains(Owner106.Scope.HYBRID149)==true -> ""
                choices.any { Owner106.Scope.HYBRID149 in it.scopes } ->
                    "OpenAI może otrzymać obraz całego okna bez zasłaniania fragmentów. Przed wysłaniem w zadaniu zapytam o zgodę."+
                        if(microphone)" Przy włączonym mikrofonie potrzebna jest jeszcze osobna zgoda na głos i obraz w tej aplikacji." else ""
                else -> "Aby włączyć obraz, najpierw wybierz sam odczyt bez dodatków."
            }
        ).filter { it.isNotBlank() }.joinToString(" ")
        label(intro)
        if(saved!=null && !parked)option("Wstrzymaj dostęp do "+entry.label+". Powrót wymaga nowej zgody.") {
            if(!hasWindowFocus() || !ownerPair106(profile))return@option finish()
            val ok=Registry61.pauseOwner158(this,profile,saved.grant,saved.namespace)
            ownerApps106(profile,if(ok)"Wstrzymałam dostęp. Przywrócenie wymaga ponownego potwierdzenia zakresu."
                else "Nie potwierdziłam wstrzymania. Sprawdź dostęp.")
        }
        if(Registry61.hasEntry158(this,entry))option("Cofnij dostęp do "+entry.label,true) {
            if(!hasWindowFocus() || !ownerPair106(profile))return@option finish()
            ownerApps106(profile,if(Owner106.change(this,profile,entry,null))"Cofnęłam dostęp." else
                "Nie potwierdziłam cofnięcia. Sprawdź dostęp.")
        }
        if(choices.isNotEmpty()) {
            for(next in choices) {
                option(next.action(before)) {
                    val addingVoice=Owner106.Scope.VOICE_IMAGE168 in next.scopes &&
                        before?.scopes?.contains(Owner106.Scope.VOICE_IMAGE168)!=true
                    fun voiceCurrent()=!addingVoice || ownerVoiceReady168(profile)
                    if(!ownerPair106(profile) || !Apps60.consented(this))return@option finish()
                    if(!voiceCurrent())return@option ownerApp106(profile,entry,"Sprawdź zgodę na mikrofon podczas sterowania.")
                    page("Potwierdź dostęp do aplikacji")
                    val notice=entry.label+". Pakiet "+entry.pkg+". "+next.notice(processor,Registry61.anyMic(this),entry.network)
                    label(notice)
                    var ticket:Permit90?=null
                    val yes=button("Zapisz ten zakres dla "+entry.label,true) {
                        if(!hasWindowFocus() || !ownerPair106(profile) ||
                            ticket?.consume(now91,"owner106")!=true)return@button finish()
                        val ok=synchronized(Registry61) {
                            generation==Registry61.namespace82(this,entry) && voiceCurrent() &&
                                Owner106.change(this,profile,entry,next.mode,next.autoTabs,next.scopes)
                        }
                        if(ok)ownerApp106(profile,entry,"Zapisałam zmianę.")
                        else ownerApps106(profile,"Nie potwierdziłam zmiany. Sprawdź aplikację i aktualny dostęp.")
                    }
                    yes.isEnabled=false
                    row(yes)
                    option("Wróć bez zmiany"){ownerApp106(profile,entry)}
                    fun review157() {
                        yes.isEnabled=false
                        ticket=null
                        readInfo(notice) {
                            if(!ownerPair106(profile) || generation!=Registry61.namespace82(this,entry) || !voiceCurrent())finish()
                            else {
                                ticket=Permit90(deviceLease,now91,"owner106")
                                yes.isEnabled=true
                            }
                        }
                    }
                    option("Powtórz zakres dostępu"){review157()}
                    review157()
                }
            }
        }
        option("Wróć do aplikacji"){ownerApps106(profile)}
        readInfo(intro)
    }

    private fun visionSettings(){
        page("Sterowanie aplikacjami i obraz")
        if(!dailyUnlocked())return finish()
        val profile=runCatching { MilaVault.read(this) }.getOrElse {
            return integrations("Nie potwierdziłam profilu. Sprawdź połączenie telefonu.")
        }
        if(profile?.owner106==true)return ownerApps106(profile)
        val owner=profile?.access96==Access96.OWNER
        val info=if(owner)"Profil właściciela. Tylko publiczne dane testowe. Nazwy wybranych aplikacji bez internetu i widoczne etykiety otrzyma przez Warszawę $processor. Bez obrazów, logowania i mikrofonu podczas nawigacji. Zgody możesz cofnąć osobno. Przerwiesz paskiem STOP."
            else "Tylko urządzenie testowe bez kont. Wybierasz aplikacje osobno. Ich nazwy, treść ekranu i za zgodą obraz całego okna otrzyma przez Warszawę $processor. Przetwarzanie możliwe też w innych krajach. Zgody działają do wyłączenia. Przerwiesz paskiem STOP."
        val enabled=Apps60.consented(this)
        label(if(enabled)"Wybierz zakres dla każdej aplikacji. Odłączając, przerwiesz aktywne zadanie." else info)
        val btn=button(if(enabled)"Wyłącz i usuń wszystkie zgody" else "Zgadzam się. Wybierz aplikacje",true){
            Apps60.set(this,!enabled)
            visionSettings()
        }
        btn.isEnabled=enabled
        row(btn)
        if(enabled){
            if(!owner){
                val voiceOn=Registry61.microphone(this)
                option(if(voiceOn)"Wyłącz mikrofon podczas zadania" else "Mikrofon podczas zadania · wyłączony"){
                    if(voiceOn){Registry61.voice(this,false);visionSettings()}
                    else {
                        page("Głos podczas sterowania")
                        val notice="Podczas rozpoczętego zadania mikrofon pozostanie aktywny w innych aplikacjach. Głos otrzyma ElevenLabs Scribe przez serwer w Warszawie. Polecenia odczyta $processor. Po zakończeniu zadania lub STOP mikrofon się wyłączy. Podczas zapowiedzi możesz przerwać głosem. Po dwóch wibracjach podaj dyspozycję ponownie. ${OwnerConsent106.LOCAL_READING} Gdy mikrofon jest włączony, nie korzystam z obrazu. Używaj tylko mowy testowej."
                        label(notice)
                        val agree=button("Zgadzam się na mikrofon w zadaniu",true){Registry61.voice(this,true);visionSettings()}
                        agree.isEnabled=false
                        row(agree)
                        option("Wróć bez zmiany"){visionSettings()}
                        readInfo(notice){agree.isEnabled=true}
                    }
                }
                if(voiceOn){
                    val on=Registry61.overlap(this)
                    option(if(on)"Wyłącz korekty podczas zapowiedzi" else "Korekty podczas zapowiedzi · wyłączone"){
                        if(on){Registry61.overlap(this,false);visionSettings()}
                        else{
                            page("Korekty podczas zapowiedzi")
                            val notice="Podczas zadania możesz przerwać zapowiedź i od razu podać zmianę. Telefon spróbuje rozpoznać ją lokalnie. Tekst poprawki może otrzymać przez serwer w Warszawie $processor. Głos z tej próby nie trafi do Scribe. Po poprawce osobno poproś o wznowienie. W razie echa powtórz po wibracjach. Zwykłe polecenia nadal rozpoznaje Scribe. Używaj tylko mowy testowej."
                            label(notice)
                            val agree=button("Zgadzam się na rozpoznawanie i przesyłanie tekstu",true){Registry61.overlap(this,true);visionSettings()}
                            agree.isEnabled=false
                            row(agree)
                            option("Wróć bez zmiany"){visionSettings()}
                            readInfo(notice){agree.isEnabled=true}
                        }
                    }
                }
            }
            val grants=Registry61.grants(this)
            val choices=Registry61.candidates(this).filter{!owner || Owner105.eligible(it)}
            val parked=Registry61.parked101(this)
            option("Katalog aplikacji. Aktywne: ${grants.size}. Wstrzymane: ${parked.size}."){catalog101()}
            if(!owner)option("Pomoc w logowaniu do wybranej aplikacji"){ assistedApps95() }
            choices.forEach { entry ->
                val current=grants[entry.alias]
                val mode=if(current?.assisted95==true)"tylko pomoc przy logowaniu" else when(current?.mode){
                    Access61.READ->"odczyt"
                    Access61.NAV->"nawigacja"
                    Access61.VISUAL->visualGrantLabel(current)
                    null->if(profile?.access96==Access96.DEV && entry.alias !in parked && Registry61.hasEntry158(this,entry) &&
                        Registry61.record106(this,entry)==null)"nieaktywny wpis do usunięcia" else "bez dostępu"
                }
                val tabs=if(current?.autoTabs==true)" · automatyczne karty" else ""
                option(entry.label+" · "+mode+tabs){grantPage(entry,current)}
            }
            if(choices.isEmpty())label("Brak zgodnych aplikacji testowych.")
        }
        option("Ustawienia dostępności"){LiveSetup.accessibility(this)}
        option("Wróć do integracji"){integrations()}
        readInfo(if(enabled && owner)"Wybierz aplikację. Możesz cofnąć zgody." else if(enabled)"Wybierz aplikację lub mikrofon podczas zadania. Możesz wycofać wszystkie zgody." else info){btn.isEnabled=true}
    }

    private fun catalog101(feedback:String=""){
        page("Katalog aplikacji")
        if(!dailyUnlocked() || !Apps60.consented(this))return finish()
        val active=Registry61.grants(this)
        val parked=Registry61.parked101(this)
        val msg=feedback+" W rozmowie możesz korzystać z ośmiu aplikacji jednocześnie. Wstrzymane pozostają tylko na telefonie. Wstrzymanie kończy bieżącą nawigację. Aktywne: ${active.size}. Wstrzymane: ${parked.size}."
        label(msg)
        val pair=MilaVault.generation82(this)
        for(g in (active.values+parked.values).sortedBy { it.label }){
            val resume=parked[g.alias]==g
            val what=when {g.assisted95->"tylko pomoc przy logowaniu"
                g.mode==Access61.VISUAL->visualGrantLabel(g)
                g.mode==Access61.NAV->"nawigacja"
                else->"odczyt"}+if(g.autoTabs)" i automatyczne karty" else ""
            val name=g.label+", "+what
            option((if(resume)"Włącz " else "Wstrzymaj ")+name){
                if(!resume){
                    catalog101(if(Registry61.move101(this,g,false))"Wstrzymałam dostęp." else "Sprawdź aktualność dostępu.")
                }else if(!Registry61.room101(active.values,g))catalog101("Najpierw wstrzymaj inną aplikację.")
                else{
                    page("Włączenie aplikacji")
                    val notice="Przywrócić dostęp do $name? "+g.pkg+". Odbiorcą danych będzie $processor. Używaj tylko danych testowych."
                    label(notice)
                    val yes=button("Włącz zapisany zakres",true){
                        if(pair==null || pair!=MilaVault.generation82(this))finish()
                        else catalog101(if(Registry61.move101(this,g,true))"Włączyłam dostęp." else "Nie mogę przywrócić tego dostępu.")
                    }
                    yes.isEnabled=false
                    row(yes)
                    option("Wróć bez zmiany"){catalog101()}
                    readInfo(notice){yes.isEnabled=true}
                }
            }
            option("Usuń dostęp do "+name){
                if(pair==null || pair!=MilaVault.generation82(this)) finish()
                else catalog101(if(Registry61.change(this,g,null))"Usunęłam dostęp." else "Sprawdź dostęp.")
            }
        }
        option("Wróć do sterowania"){visionSettings()}
        readInfo(msg)
    }

    private fun assistedApps95() {
        page("Pomoc przy logowaniu")
        if(!dailyUnlocked() || !Apps60.consented(this))return finish()
        val grants=Registry61.grants(this)
        val candidates=Registry61.candidates(this,assisted95=true)
        val msg="Wybierz zaufaną aplikację testową. Ta zgoda zastępuje zwykłe sterowanie tą aplikacją. Wybierz ją ponownie, żeby cofnąć dostęp."
        label(msg)
        candidates.forEach { g ->
            val linked=grants[g.alias]==g
            option(g.label+if(linked)" · cofnij pomoc" else " · bez pomocy"){
                if(linked) {
                    Registry61.change(this,g,null)
                    assistedApps95()
                }else {
                    page("Prywatne otwarcie")
                    val text="Tylko do izolowanych prób. "+g.label+". Pakiet "+g.pkg+". " +
                        "Polecenie i nazwę aplikacji otrzyma przez Warszawę $processor. Mila wyłączy mikrofon przed otwarciem aplikacji. " +
                        "Sprawdzi układ bez treści pól. Na prośbę lub po włączeniu szybkiego powrotu może ustawić kursor w pustym polu loginu. Konto wybierasz samodzielnie. " +
                        "Oddzielna zgoda na zachowanie celu pozwala wznowić pojedynczy odczyt. " +
                        "Nie uruchamiaj na prywatnym koncie. Ta zgoda zastąpi wcześniejszy dostęp do tej aplikacji."
                    label(text)
                    val pair=MilaVault.generation82(this)
                    val ok=button("Zezwól wyłącznie na pomoc",true){
                        if(pair==null || pair!=MilaVault.generation82(this) || !dailyUnlocked() ||
                            !Registry61.change(this,g,Access61.NAV)) integrations("Nie włączyłam pomocy. Sprawdź aktualność aplikacji.")
                        else if(g.alias in Registry61.parked101(this))catalog101("Zapisałam pomoc jako wstrzymaną.") else assistedApps95()
                    }
                    ok.isEnabled=false
                    row(ok)
                    option("Wróć bez zmiany"){assistedApps95()}
                    readInfo(text){ok.isEnabled=true}
                }
            }
        }
        option("Wróć do sterowania"){visionSettings()}
        readInfo(if(candidates.isEmpty())"Brak zgodnych aplikacji testowych." else msg)
    }

    private fun visualGrantLabel(grant:Grant61) = when {
        grant.autoTabs -> "nawigacja, obraz wyłączony"
        !displayedRecipient.openai101 || !ImageGate104.supports(Access96.DEV,grant) ->
            "nawigacja, obraz niedostępny"
        Registry61.anyMic(this) -> "nawigacja, obraz wstrzymany przez mikrofon"
        else -> "nawigacja i obraz całego okna po potwierdzeniu"
    }

    private fun grantPage(entry:Grant61,current:Grant61?){
        page(entry.label)
        val external=entry.pkg !in Apps60.packages.values
        val accessProfile=Access96.current(this)
        val owner=accessProfile==Access96.OWNER
        val pair=MilaVault.generation82(this)
        val generation=Registry61.namespace82(this,entry)
        val inactive=accessProfile==Access96.DEV && current==null && Registry61.hasEntry158(this,entry) &&
            Registry61.record106(this,entry)==null && entry.alias !in Registry61.parked101(this)
        val visual=entry.copy(mode=Access61.VISUAL,autoTabs=false)
        val supportsImage=accessProfile==Access96.DEV && displayedRecipient.openai101 && ImageGate104.supports(accessProfile,visual)
        val micBlocksImage=supportsImage && Registry61.anyMic(this)
        val info=if(owner)"Tylko publiczne dane testowe. Nazwę i widoczne etykiety otrzyma $processor. Nawigacja pozwoli przewijać listy. Osobno możesz zezwolić na zmianę sprawdzonych kart. Bez obrazu i wpisywania danych."
            else (if(inactive)"Poprzedni wpis jest nieaktywny. Możesz go usunąć albo wybrać nowy zakres. " else "")+
            "Tylko fikcyjne dane, bez logowania. Nazwę aplikacji i teksty z jej okna otrzyma $processor. " +
            "Nawigacja pozwala przewijać i naciskać, a za potwierdzeniem zmieniać suwak. " +
            (when {
                entry.network -> "Aplikacja może łączyć się z internetem. Mila nie prześle obrazu ani nie wpisze tekstu. "
                !supportsImage -> "Obraz tej aplikacji jest niedostępny w tym profilu. "
                micBlocksImage -> "Aby użyć obrazu, wróć i wyłącz mikrofon podczas zadania. "
                else -> "Możesz zezwolić na obraz zamiast automatycznej zmiany kart. "+
                    "Przed przesłaniem zdjęcia okna do usługi $processor zapytam osobno. "+
                    OwnerConsent106.FULL_WINDOW171+" "
            }) +
            (if(external)"Automatyczne karty pozwalają zmieniać rozpoznane zakładki bez pytania. Włączaj je tylko w zaufanej aplikacji." else "")
        label(info)
        label(entry.pkg)
        fun select(mode:Access61?,autoTabs:Boolean=false){
            if(!dailyUnlocked() || pair==null || pair!=MilaVault.generation82(this) ||
                mode==Access61.VISUAL && (!supportsImage || autoTabs || Registry61.anyMic(this) ||
                    Access96.current(this)!=Access96.DEV || MilaVault.recipient(this).wire!=displayedRecipient.wire) ||
                owner && mode!=null && !Owner105.eligible(entry.copy(mode=mode,autoTabs=autoTabs)) ||
                !Registry61.change(this,entry,mode,autoTabs)) integrations("Nie włączyłam dostępu. Sprawdź aktualność aplikacji.")
            else if(entry.alias in Registry61.parked101(this)) catalog101("Zapisałam dostęp jako wstrzymany.")
            else visionSettings()
        }
        if(current!=null)option("Cofnij dostęp",true){select(null)}
        else if(inactive)option("Usuń nieaktywny wpis",true) {
            if(!hasWindowFocus() || Access96.current(this)!=Access96.DEV)return@option finish()
            val removed=synchronized(Registry61) {
                dailyUnlocked() && pair!=null && pair==MilaVault.generation82(this) &&
                    generation==Registry61.namespace82(this,entry) && Registry61.record106(this,entry)==null &&
                    entry.alias !in Registry61.grants(this) && entry.alias !in Registry61.parked101(this) &&
                    Registry61.change(this,entry,null)
            }
            if(removed)visionSettings() else integrations("Nie potwierdziłam usunięcia. Sprawdź aktualność wpisu.")
        }
        val choices=mutableListOf<Button>()
        fun access(name:String,mode:Access61,automatic:Boolean=false){
            val choice=button(name){select(mode,automatic)}
            choice.isEnabled=false
            choices.add(choice)
            row(choice)
        }
        access("Tylko odczyt",Access61.READ)
        access("Odczyt i nawigacja",Access61.NAV)
        if(external)access("Nawigacja z automatyczną zmianą kart",Access61.NAV,true)
        if(supportsImage && !micBlocksImage)access("Nawigacja i obraz całego okna",Access61.VISUAL)
        option("Wróć bez zmiany"){visionSettings()}
        readInfo(entry.label+". Identyfikator "+entry.pkg+". "+info){ choices.forEach{it.isEnabled=true} }
    }

    private fun controlSettings() {
        page("Sterowanie w rozmowie")
        val state=IntegrationHub50.status(this)
        if(!state.unlocked) return finish()
        val info="Mila może odczytywać etykiety, przewijać i naciskać przyciski tylko w testowej Pracowni. "+
            "Twoje polecenie i etykiety z Pracowni otrzyma przez serwer Mili $processor. "+
            "Przetwarzanie może odbywać się także w innych krajach. Mila nie robi zrzutów ekranu. "+
            "Używaj tylko fikcyjnych danych. Aby przerwać, dotknij paska ze STOP u dołu ekranu."
        val service=if(state.navigation)"Usługa dostępności Mili jest połączona."
            else "Usługa dostępności Mili nie jest połączona."
        val fixture=if(state.signed)"Podpis Pracowni potwierdzony."
            else "Brakuje Pracowni z pasującym podpisem."
        val details=if(state.supportsControl) "$service $fixture Zgodę w rozmowie i usługę dostępności włączasz osobno."
            else "Potrzebujesz pilota lub wersji testowej Mobile QA na Androidzie 13 lub nowszym."
        label(state.controlState)
        if(state.control) option("Wyłącz sterowanie w rozmowie",true) {
            IntegrationHub50.setOptedIn(this,false)
            integrations("Wyłączyłam sterowanie. Dostępność możesz wyłączyć w ustawieniach Androida.")
        }
        label(info)
        val accept=if(!state.control && state.supportsControl) {
            button("Zgadzam się na sterowanie w rozmowie",true) {
                IntegrationHub50.setOptedIn(this,true)
                integrations(IntegrationHub50.status(this).controlState)
            }.also { it.isEnabled=false; row(it) }
        } else null
        fun explain() {
            accept?.apply { isEnabled=false; alpha=.6f }
            val last=if(accept!=null)"Po odsłuchaniu możesz wyrazić zgodę albo wrócić." else ""
            readInfo("${state.controlState} $info $details $last") {
                accept?.apply { isEnabled=true; alpha=1f }
                if(accept!=null) status.text="Możesz teraz wyrazić zgodę lub wrócić."
            }
        }
        option("Powtórz informację o sterowaniu"){ explain() }
        section("Dostępność w Androidzie",details)
        if(state.supportsControl || state.control) {
            label("Usługę Mili możesz włączyć lub wyłączyć w ustawieniach Androida.")
            option("Otwórz ustawienia dostępności"){
                openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                    "W ustawieniach Androida wybierz Dostępność i znajdź usługę Mili.")
            }
        }
        option("Wróć do integracji"){ integrations() }
        explain()
    }

    private fun voiceSettings(fromHub:Boolean=false){
        page("Rozmowa online")
        val enabled=DailyAccess.allowsVoice(this)
        val mail="Gmail wymaga osobnego dostępu w tej sesji. Tylko po jego włączeniu wyszukiwana fraza może trafić do Google."
        val contact=if(displayedRecipient.openai101) " Odczyt kontaktów w rozmowie ma osobną zgodę w Kontaktach. " +
            ContactVoice102.disclosure(displayedRecipient) else ""
        val text="Pytanie, kontekst i nazwy dostępnych funkcji otrzyma $processor. Przy Scribe głos trafia do ElevenLabs. $mail$contact Odczyty telefonu i treść wiadomości czytam lokalnie na głos po odblokowaniu. Uważaj na osoby w pobliżu. Filtr treści powiadomień jest niedoskonały. Sterowanie Pracownią wymaga osobnej zgody."
        label(text)
        val choice=button(if(enabled)"Wyłącz sprawy w rozmowie" else "Włącz sprawy w rozmowie",true){
            DailyAccess.setVoice(this,!enabled)
            val result=if(enabled)"Wyłączyłam sprawy w rozmowie." else "Możesz teraz zapytać Milę o swoje sprawy."
            if(fromHub) integrations(result) else { home();message(result) }
        }
        choice.isEnabled=enabled
        row(choice)
        option("Powtórz informację"){readInfo(text){choice.isEnabled=true}}
        option("Powrót"){if(fromHub) integrations() else home()}
        readInfo(text){choice.isEnabled=true}
    }
    private fun notifications(){
        page("Aktywne powiadomienia")
        label("Android udostępnia powiadomienia ze wszystkich aplikacji. Mila nie zapisuje ich. Filtr krótkich publicznych tekstów może przeoczyć prywatne informacje.")
        option("Dostęp do powiadomień") {
            runCatching{ startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                .onFailure{message("Otwórz dostęp do powiadomień w ustawieniach Androida.")}
        }
        option("Ważne powiadomienia"){read("notice|important")}
        option("Nieodebrane połączenia"){read("notice|calls")}
        option("Przeczytaj publiczne treści"){read("notice|read")}
        fun timed(label:String,window:NoticeWindow101) {
            option(label) {
                page(label)
                option("Ważne powiadomienia"){read(DailyTask.parse("notice|important"),window)}
                option("Nieodebrane połączenia"){read(DailyTask.parse("notice|calls"),window)}
                option("Przeczytaj publiczne treści"){read(DailyTask.parse("notice|read"),window)}
                option("Inny okres"){notifications()}
            }
        }
        timed("Ostatnia godzina",NoticeWindow101.LAST_HOUR)
        timed("Od północy",NoticeWindow101.TODAY)
        timed("Ostatnie 24 godziny",NoticeWindow101.LAST_DAY)
        option("Powrót"){home()}
    }
    private fun agenda(){
        page("Kalendarz telefonu")
        option("Sprawdź zakres i dostępność"){
            page("Zakres kalendarza")
            DailyAgenda101.show(this, body, {active && deviceLease.current && dailyUnlocked()},
                {read(DailyTask.agenda101(it))}, {message(it)})
            option("Wróć do kalendarza"){agenda()}
        }
        if(checkSelfPermission(Manifest.permission.READ_CALENDAR)!=PackageManager.PERMISSION_GRANTED)
            option("Zezwól na odczyt kalendarza"){requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR),31)}
        option("Plan na dziś",true){read("agenda|today")}
        option("Plan na jutro"){read("agenda|tomorrow")}
        option("Wybierz dzień"){
            val d=java.time.LocalDate.now()
            android.app.DatePickerDialog(this,{_,y,m,day->if(active)read("agenda|"+java.time.LocalDate.of(y,m+1,day))},d.year,d.monthValue-1,d.dayOfMonth).show()
        }
        option("Nowe wydarzenie"){editor("event")}
        if(checkSelfPermission(Manifest.permission.WRITE_CALENDAR)!=PackageManager.PERMISSION_GRANTED) {
            label("Zapis jest opcjonalny. Android daje dostęp do zmiany kalendarzy. Mila dopisuje tylko potwierdzone wydarzenia do własnego lokalnego kalendarza.")
            option("Zezwól na zapis lokalny"){requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR,Manifest.permission.WRITE_CALENDAR),33)}
        }
        option("Powrót"){home()}
    }
    private fun editor(kind:String){
        page(if(kind=="event")"Wydarzenie" else "Przypomnienie na tym telefonie")
        if(kind=="reminder" && Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            option("Włącz powiadomienia Mili"){requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),32)}
        val title=input("Tytuł",90)
        val minutes=input("Za ile minut?",5).apply { inputType=android.text.InputType.TYPE_CLASS_NUMBER }
        option("Sprawdź przed potwierdzeniem",true){
            runCatching{ review(DailyTask.parse(kind+"|in:"+minutes.text+"|"+title.text.trim())) }
                .onFailure{message("Podaj tytuł i liczbę minut od jednego do dziesięciu tysięcy osiemdziesięciu.")}
        }
        option("Anuluj"){home()}
    }
    private fun review(t:DailyTask) {
        require(t.proposal)
        val at=t.at(LocalDateTime.now())
        val zone=java.time.ZoneId.systemDefault()
        require(day48Start(t.value,at,zone)>System.currentTimeMillis())
        val reminder=t.kind=="reminder"
        val date=at.format(DateTimeFormatter.ofPattern("d MMMM uuuu, HH:mm",Locale.forLanguageTag("pl")))
        val explain=if(reminder)"Powiadomienie może się opóźnić i zniknie po restarcie." else "Czas trwania to godzina. Zapis lokalny jest widoczny dla aplikacji z dostępem do kalendarza. Edytor zewnętrzny otrzyma tytuł i termin."
        val text=(if(reminder)"Przypomnienie. " else "Wydarzenie. ")+t.value+". "+date+". "+explain
        page("Potwierdzenie")
        label(text)
        if(reminder && Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            option("Włącz powiadomienia Mili"){requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),32)}
        option("Anuluj"){home();message("Anulowałam.")}
        val current=epoch
        val start=android.os.SystemClock.elapsedRealtime()
        val approvals=mutableListOf<Pair<Button,Readback100<String>>>()
        fun confirm(caption:String, action:()->Unit){
            val revision=listOf(caption,text,zone.id,at.toString()).joinToString("\u0000")
            val gate=Readback100(revision,start)
            val button=button(caption,true){
                val valid=active && deviceLease.current && hasWindowFocus() && dailyUnlocked() &&
                    current==epoch && zone==java.time.ZoneId.systemDefault() && at.isAfter(LocalDateTime.now())
                if(!valid || !gate.consume(revision,now91)){
                    home();message("Potwierdzenie wygasło. Spróbuj ponownie.")
                } else action()
            }.apply { isEnabled=false }
            row(button)
            approvals.add(button to gate)
        }
        if(!reminder && checkSelfPermission(Manifest.permission.WRITE_CALENDAR)==PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED) {
            confirm("Potwierdzam zapis w kalendarzu Mili") {
                page("Zapisuję i sprawdzam")
                val w=java.util.concurrent.atomic.AtomicBoolean(true)
                write=w
                thread(isDaemon=true){
                    val outcome=DailyCalendar.save(applicationContext,t.value,at,zone,w)
                    runOnUiThread {
                        if(active && w.getAndSet(false) && dailyUnlocked()) {home();message(outcome)}
                    }
                }
            }
        }
        confirm(if(reminder)"Potwierdzam przypomnienie" else "Otwórz edytor kalendarza"){
                home()
                if(reminder)message(Day48.reminder(this,t.value,at))
                else runCatching{startActivity(Day48.event(this,t.value,at))}
                    .onFailure{message("Nie udało się otworzyć kalendarza. Niczego nie zapisałam.")}
        }
        val notice=text+" Dostępne czynności. "+approvals.joinToString(". "){it.first.text.toString()}
        sayInfo50(voice,notice,{ active && deviceLease.current && current==epoch && dailyUnlocked() }) { ok ->
            approvals.forEach { (b,gate) -> b.isEnabled=gate.played(ok) }
            if(!ok)status.text="Nie dokończyłam odsłuchu. Wróć i sprawdź treść ponownie."
        }
    }
    private fun disconnectMail() {
        stop()
        Identity90.stopWork()
        DailyAccess.disconnect()
        integrations("Odłączyłam Gmail w aplikacji. Zgodę Google możesz cofnąć na swoim koncie.")
    }

    private fun lostMail101() {
        page("Brak dostępu do Gmaila")
        val reason="Sesja poczty wygasła albo odmówiono dostępu. Sprawdź połączenie. Nie wznowię odczytu automatycznie."
        option("Sprawdź zasady i połącz ponownie",true) { mailbox() }
        option("Wróć do spraw"){ home() }
        label(reason)
        readInfo(reason)
    }

    private fun mailNavigation101(mail:Mail48) {
        if(mail.canContinue)option("Czytaj dalej",true){read("mail|next|0|")}
        if(mail.canListMore)option("Dalsze wyniki Gmaila"){read("mail|more|0|")}
    }

    private fun mailbox(){
        page("Gmail • tylko testy")
        if(!DailyAccess.connected()){
            val profile=runCatching { MilaVault.read(this) }.getOrNull()
            val issue=when {
                !DailyAccess.google100.configured(this) -> "Gmail jest wyłączony w tym wydaniu. Brakuje zatwierdzonego połączenia testowego Google. Nie pobrałam poczty."
                profile?.integrations100!=true || profile.access96!=Access96.READER ->
                    "Brak zgodnego połączenia Mili z dostępem do odczytu. Nie pobrałam poczty."
                else -> null
            }
            if(issue!=null) {
                label(issue)
                option("Powtórz stan Gmaila"){readInfo(issue)}
                option("Wróć do integracji"){integrations()}
                return readInfo(issue)
            }
            val info="Użyj tylko zatwierdzonego konta testowego. Google potwierdzi adres i identyfikator konta. Uprawnienie pozwala odczytać pocztę i ustawienia. W pilocie zapiszę tylko odcisk identyfikatora testera. "+
                "Mila ogranicza odczyt do tematów ze słowem AccessOS. Google otrzymuje frazę wyszukiwania. "+
                "Możesz pobrać do dwudziestu wyników, po pięć na raz. Wątek czytam od początku, po jednej wiadomości. "+
                "Niewysłane szkice AccessOS pobieram z treścią po wybraniu osobnej listy. Odczyt jest lokalny. "+
                "Pytanie do OpenAI o fikcyjną treść wymaga osobnego odsłuchu i potwierdzenia. "+
                "Długie listy dzielę na części. Podaję nazwy i typy dostępnych załączników. Nie otwieram plików. "+
                "Treść listu może wprowadzać w błąd. Nie podawaj kodów. Czytam lokalnie i nie zapisuję poczty. "+
                "Sesja trwa do piętnastu minut. Nie ma wysyłania. Rozmowa o poczcie wymaga osobnej zgody."
            label(info)
            val allow=button("Połącz testowy Gmail przez Google",true){authorize()}.apply { isEnabled=false }
            row(allow)
            fun explain(){ allow.isEnabled=false;readInfo(info){allow.isEnabled=true} }
            option("Powtórz zasady korzystania z Gmaila"){explain()}
            option("Zasady Google w przeglądarce"){
                openSettings(Intent(Intent.ACTION_VIEW,"https://developers.google.com/terms/api-services-user-data-policy".toUri()),
                    "Nie udało się otworzyć zasad Google. Wróć i spróbuj ponownie.")
            }
            explain()
        } else {
            if(DailyAccess.bound100()) {
                if(DailyAccess.voice100())option("Wyłącz pocztę w rozmowie"){DailyAccess.voice100(false);mailbox()}
                else if(DailyAccess.allowsVoice(this))option("Włącz pocztę w rozmowie na czas tej sesji"){mailConsent100()}
                else option("Ustaw sprawy w rozmowie"){voiceSettings(true)}
            }
            if(mail101Ready())option("Czytaj moje niewysłane szkice AccessOS"){startDrafts102()}
            DailyAccess.mailbox()?.let(::mailNavigation101)
            label("Wyszukuję wątki. Ostatni list w wątku może nie zawierać frazy. Wpisz słowa lub adres bez operatorów. Puste pole oznacza odebrane.")
            val query=input("Słowa lub adres e-mail")
            option("Wyszukaj wiadomości",true){
                val request=mailRequest50("search","0",query.text.toString())
                if(request!=null) read(request) else message("Wpisz słowa lub adres bez operatorów.")
            }
            label("Podaj numer z pobranych wyników. Zero albo puste pole oznacza wybraną wiadomość lub jedyny potwierdzony wynik. Przed odczytem wątku wyszukaj lub otwórz wiadomość.")
            val index=input("Numer na liście od 0 do 20",2).apply{inputType=android.text.InputType.TYPE_CLASS_NUMBER}
            val phrase=input("Szukany fragment lub mój tekst")
            for((name,caption) in listOf("read" to "Przeczytaj wiadomość","thread" to "Przeczytaj wątek",
                "find" to "Znajdź fragment","draft" to "Odczytaj mój tekst")) {
                option(caption) {
                    if(!DailyAccess.connected())return@option lostMail101()
                    val request=mailRequest50(name,index.text.toString(),phrase.text.toString(),mail101Ready())
                    when {
                        request!=null -> read(request)
                        name=="draft" && phrase.text.isBlank() -> message("Najpierw wpisz własny tekst.")
                        name=="find" && phrase.text.isBlank() -> message("Wpisz fragment, który mam znaleźć.")
                        else -> message("Sprawdź numer od zera do dwudziestu i wpisany tekst.")
                    }
                }
            }
            option("Odłącz Gmail w aplikacji"){disconnectMail()}
        }
        option("Centrum integracji"){integrations()}
        option("Powrót"){home()}
    }
    private fun startDrafts102() {
        page("Zatrzymuję mikrofon Mili")
        val n=epoch
        val session=DailyAccess.lease()
        ticket91=Handoff91.begin(this) { key ->
            if(n!=epoch || !active)return@begin Handoff91.end(key)
            if(key==null || ticket91!==key || !loginValid())return@begin integrations("Nie potwierdziłam zatrzymania mikrofonu.")
            if(!session.current || !mail101Ready())return@begin lostMail101()
            val account=DailyAccess.google100.lease() ?: return@begin lostMail101()
            reading=session
            gmailDrafts102=GmailDraft102(account,{
                session.current && mail101Ready() && Handoff91.ready(key) && deviceLease.current &&
                    Policy93.read(true,dailyUnlocked())==Risk93.R1 && DailyAccess.currentReader100(this) &&
                    session.current && Handoff91.ready(key) && dailyUnlocked()
            },approve=ApprovalPort100::ask)
            showDrafts102()
        }
    }

    private fun showDrafts102(index:Int=0,more:Boolean=false,subject:String?=null,feedback:String="") {
        val source=gmailDrafts102 ?: return lostMail101()
        val session=reading ?: return lostMail101()
        val n=++epoch
        fun live()=active && n==epoch && loginValid() && session.current && mail101Ready() && source===gmailDrafts102
        if(!live())return lostMail101()
        voice.interruptClip()
        body.removeAllViews()
        processing=true
        status.text="Sprawdzam dostęp do szkiców Gmail"
        thread(isDaemon=true){
            val answer=runCatching {
                ApprovalPort100.during(this,voice,::live,{home()}){
                    check(live())
                    source.read(index,more,subject)
                }
            }
            runOnUiThread{
                if(epoch!=n || !active)return@runOnUiThread
                processing=false
                if(!live())return@runOnUiThread lostMail101()
                val view=answer.getOrNull()
                if(view==null){
                    val notice=(answer.exceptionOrNull() as? Mail48Failure)?.hint
                        ?: "Nie udało się odczytać szkiców. Wróć do poczty i sprawdź połączenie."
                    source.cancel()
                    option("Wróć do poczty"){mailbox()}
                    label(notice)
                    return@runOnUiThread message(notice)
                }
                if(!view.current())return@runOnUiThread lostMail101()
                scroll.scrollTo(0,0)
                val help=if(view.fragment==null && view.canFilter) {
                    val how=if(canAsk101())"Wpisz słowo z tematu lub wybierz Podyktuj i powiedz je po wibracji. "+
                        "Rozpoznam mowę na telefonie."
                    else "Wpisz słowo z tematu. Dyktowanie wymaga dostępu do mikrofonu."
                    " $how Sprawdzę całą listę. Przy jednym dopasowaniu przeczytam szkic."
                }else ""
                val text=feedback+view.text+help
                playback=DailyPlayback101(privateChunks(text))
                playbackControls100()
                if(view.fragment==null){
                    if(view.canFilter){
                        fun permitted()=view.current() && source===gmailDrafts102 && reading===session &&
                            session.current && mail101Ready()
                        if(canAsk101())option("Podyktuj słowo z tematu na telefonie i odczytaj jedyny pasujący szkic",true){
                            if(questionVoice101!=null || !hasWindowFocus())return@option
                            if(!permitted() || !loginValid())return@option lostMail101()
                            ++epoch
                            voice.interruptClip()
                            body.removeAllViews()
                            status.text="Przygotowuję dyktowanie"
                            dictateLocal104("Przerwij dyktowanie i odrzuć słowa",::permitted,::lostMail101){value,heard ->
                                if(!value.isNullOrBlank()) showDrafts102(subject=value)
                                else showDrafts102(feedback=when(heard){
                                    null -> "Przerwano dyktowanie. "
                                    Heard.Unavailable -> "Nie mogę uruchomić mikrofonu. "
                                    else -> "Nie usłyszałam wyraźnie słowa. "
                                })
                            }
                        }
                        // Keep one extra character so an overlong input cannot
                        // silently become a valid, shorter match.
                        val query=input("Słowo lub fraza z tematu",161)
                        option("Czytaj jedyny pasujący szkic"){
                            if(!permitted())return@option lostMail101()
                            showDrafts102(subject=query.text.toString())
                        }
                        if(subject!=null)option("Pokaż wszystkie tematy szkiców"){showDrafts102()}
                    }
                    for(i in view.positions)option("Czytaj szkic z pozycji $i"){showDrafts102(i)}
                    if(view.more)option("Dalsze niewysłane szkice AccessOS"){showDrafts102(more=true)}
                }else{
                    ReadingPanel101(view.fragment,session).attach()
                    option("Wróć do listy szkiców"){showDrafts102()}
                }
                option("Wróć do poczty"){mailbox()}
                label(text)
                play(epoch)
            }
        }
    }

    private fun dictateLocal104(cancelLabel:String, permitted:()->Boolean, expired:()->Unit,
        complete:(String?,Heard?)->Unit) {
        val key=ticket91 ?: return expired()
        val n=epoch
        val mic=(application as AccessApp).microphone
        val capture=ReadingDictation101(Handoff91.audio,key) {
            epoch==n && key===ticket91 && active && !isFinishing && deviceLease.current && dailyUnlocked() &&
                permitted() && canAsk101() && hasWindowFocus()
        }
        questionVoice101=capture
        status.accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_NONE
        fun current()=questionVoice101===capture && epoch==n
        fun unavailable() {
            if(!current())return
            home()
            DailyAccess.clearReader()
            status.text="Przerwano dyktowanie. Otwórz lekturę ponownie."
        }
        fun end(heard:Heard?) {
            if(!current())return
            if(!Handoff91.ready(key))return unavailable()
            val value=if(heard!=null)capture.finish(heard) else null
            cancelQuestion101()
            if(value!=null && milaStop(value)){stop();DailyAccess.clearReader();finish();return}
            if(!active || !loginValid() || !permitted())return expired()
            complete(value,heard)
        }
        option(cancelLabel){
            if(!current())return@option
            capture.cancel()
            mic.cancel()
            status.text="Zatrzymuję mikrofon"
            mic.afterDecoder(android.os.Handler(mainLooper)){end(null)}
        }
        if(!capture.listening())return end(null)
        // STOP, loss of focus and expiry invalidate the ticket before any
        // delayed decoder result can be read back. No automatic re-listen.
        questionTimeout101=Runnable { unavailable() }.also { status.postDelayed(it,18_000) }
        runCatching {
            mic.listenLocal(key,{
                if(current() && capture.listening()) {
                    status.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    status.text="Słucham na telefonie"
                }
            }){heard -> end(heard)}
        }.onFailure { end(Heard.Unavailable) }
    }

    private fun secureGoogle(reason:String, open:()->Unit) {
        page("Zatrzymuję mikrofon Mili")
        val n=epoch
        ticket91=Handoff91.begin(this) { ticket ->
            if(n!=epoch || !active) return@begin Handoff91.end(ticket)
            if(ticket==null || ticket!==ticket91 || !loginValid())return@begin failed()
            val text="$reason Mikrofon Mili jest wyłączony. Nie dyktuj hasła ani kodu. W oknie Google możesz wybrać Wstecz."
            status.text="Teraz Ty obsługujesz Google"
            label(text)
            val go=button("Przejdź do Google",true){
                if(n!=epoch || !loginValid() || external91 || attempt91!=null)return@button failed()
                runCatching(open).onFailure { failed() }
            }
            row(go)
            fun replay(){
                go.isEnabled=false
                sayInfo50(voice,text,{n==epoch && active && loginValid()}){ ok ->
                    if(n==epoch && active && ok && loginValid())go.isEnabled=true
                }
            }
            option("Powtórz instrukcję"){replay()}
            option("Anuluj"){integrations("Anulowano.")}
            replay()
        }
    }

    private fun mailConsent100(){
        page("Poczta w rozmowie")
        val stamp=DailyAccess.lease()
        val info="Tylko w tej sesji pytanie i nazwa narzędzia trafią do $processor. Gdy włączono Scribe, ElevenLabs otrzyma mowę. "+
            "Google dostanie frazę wyszukiwania. Treść listów pozostaje na telefonie. Podczas lektury mikrofon Mili będzie wyłączony. "+
            "W tej sesji poczty propozycje zapisu są wyłączone. Aby znów je włączyć, odłącz pocztę w rozmowie."
        label(info)
        val confirm=button("Zgadzam się na wyszukiwanie i odsłuch w tej sesji",true) {
            if(stamp.current && DailyAccess.allowsVoice(this) && hasWindowFocus())DailyAccess.voice100(true)
            mailbox()
        }.apply { isEnabled=false }
        row(confirm)
        option("Anuluj"){mailbox()}
        readInfo(info){if(stamp.current)confirm.isEnabled=true}
    }

    private fun authorize() = secureGoogle("Wybierz wyłącznie testowe konto do odczytu Gmaila.") {
        val n=epoch
        if(nextRequest91>=65534)return@secureGoogle failed()
        DailyAccess.disconnect()
        val app=applicationContext
        val profile=MilaVault.read(app) ?: return@secureGoogle failed()
        val identity=profile.identity90
        val negotiated=profile.integrations100 && profile.access96==Access96.READER
        val attempt=DailyAccess.google100.begin(app,true) { negotiated && identity.current } ?: return@secureGoogle failed()
        account100=attempt
        request91=++nextRequest91
        attempt91=Permit90(deviceLease,now91,"gmail/$request91")
        val session=DailyAccess.lease()
        body.removeAllViews()
        status.text="Sprawdzam dostęp Mili do odczytu"
        thread(isDaemon=true){
            val valid=DailyAccess.ready100(app,session)
            runOnUiThread {
                if(!active || epoch!=n || account100!==attempt)return@runOnUiThread
                if(!valid || !session.current || !loginValid())
                    return@runOnUiThread integrations("Nie potwierdziłam dostępu Mili do odczytu. Nie otworzyłam Google.")
                runCatching { beginGoogle100(n,attempt.request()) }.onFailure { failed() }
            }
        }
    }

    private fun beginGoogle100(n:Long, req:com.google.android.gms.auth.api.identity.AuthorizationRequest){
        Identity.getAuthorizationClient(this).authorize(req)
            .addOnSuccessListener(this){ result->
                if(n!=epoch || !active)return@addOnSuccessListener
                if(!loginValid())return@addOnSuccessListener failed()
                if(result.hasResolution())runCatching {
                    external91=true
                    startIntentSenderForResult(checkNotNull(result.pendingIntent).intentSender,request91,null,0,0,0)
                }.onFailure{failed()}
                else receive(result)
            }.addOnFailureListener(this){if(n==epoch)failed()}
    }
    private fun failed(reason:String="Sprawdź konto testowe i usługi Google Play."){
        release91()
        val text="Nie połączyłam Gmaila. $reason"
        if(active)integrations(text) else notice91=text
    }
    @Deprecated("Android result callback")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode!=request91 || request91==0 || !external91)return
        external91=false
        if(picking100){
            picking100=false
            val uri=data?.data
            if(!loginValid() || resultCode!=RESULT_OK || uri==null || data.clipData!=null ||
                !Document100.valid(this,uri)){
                release91()
                val reason="Nie wybrano lokalnego PDF z pamięci telefonu. Nie odczytałam dokumentu."
                if(active)integrations(reason) else notice91=reason
                return
            }
            document100=uri
            if(active)showPage100(uri,1)
            return
        }
        if(!loginValid() || resultCode!=RESULT_OK || data==null)return failed()
        runCatching { receive(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data)) }
            .onFailure{failed()}
    }
    private fun receive(result:AuthorizationResult){
        if(!loginValid() || result.hasResolution() || account100==null || pending!=null)return failed()
        pending=result
        val attempt=attempt91
        body.postDelayed({ if(attempt!=null && attempt===attempt91 && pending!=null)failed() },120000)
        if(active)resumeGoogle()
    }
    private fun resumeGoogle(){
        if(!loginValid())return failed()
        body.removeAllViews()
        status.text="Powrót z Google"
        option("Sprawdź konto i dokończ łączenie",true) {
            val value=pending
            val attempt=account100
            if(value==null || attempt==null || !hasWindowFocus() || !loginValid() ||
                attempt91?.consume(now91,"gmail/$request91")!=true)return@option failed()
            pending=null
            voice.stop()
            body.removeAllViews()
            val n=++epoch
            status.text="Sprawdzam konto testowe"
            val session=DailyAccess.lease()
            thread(isDaemon=true){
                val lease=runCatching {
                    if(!DailyAccess.ready100(applicationContext,session))null else attempt.bind(value)
                }.getOrNull()
                runOnUiThread{
                    if(!active || epoch!=n || account100!==attempt) {
                        attempt.cancel()
                        return@runOnUiThread
                    }
                    if(!session.current || !loginValid() || lease==null || !lease.valid() || !DailyAccess.attach100(lease))return@runOnUiThread failed(attempt.issue)
                    account100=null
                    release91()
                    mailbox()
                    message("Testowy Gmail połączony. Możesz wyszukać pocztę.")
                }
            }
        }
        option("Anuluj"){integrations("Nie połączyłam Gmaila.")}
        message("Wróciłeś z Google. Wybierz sprawdzenie konta albo anuluj. Mikrofon jest nadal wyłączony.")
    }
    private fun pick100(){
        page("Lokalny dokument")
        val n=epoch
        ticket91=Handoff91.begin(this) { key ->
            if(n!=epoch || !active)return@begin Handoff91.end(key)
            if(key==null || ticket91!==key || !loginValid())return@begin integrations("Nie potwierdziłam zatrzymania mikrofonu.")
            val info="Mikrofon jest wyłączony. Wybierz na telefonie jeden testowy PDF do 32 megabajtów i 500 stron. "+
                "Przeczytam pierwszą stronę lokalnie. Przy skanie możesz wybrać rozpoznawanie tekstu na telefonie. "+
                "Rozpoznawanie może mylić liczby i nazwy. Nie podawaj kodów."
            label(info)
            val go=button("Wybierz PDF z telefonu",true) {
                if(!loginValid() || n!=epoch || external91 || !hasWindowFocus() || nextRequest91>=65534)return@button
                request91=++nextRequest91
                picking100=true
                external91=true
                runCatching { startActivityForResult(Document100.picker(),request91) }.onFailure {
                    integrations("Nie udało się otworzyć wyboru pliku.")
                }
            }.apply { isEnabled=false }
            row(go)
            option("Wróć bez wybierania"){home()}
            fun explain(){
                go.isEnabled=false
                sayInfo50(voice,info,{n==epoch && active && loginValid()}) { ok ->
                    go.isEnabled=ok
                    if(!ok)status.text="Przerwano instrukcję. Wybierz Powtórz zasady."
                }
            }
            option("Powtórz zasady"){explain()}
            explain()
        }
    }

    private fun showPage100(uri:Uri,number:Int,scan:Boolean=false){
        if(!active || !loginValid() || uri!=document100 || number !in 1..500 || !Document100.valid(this,uri))
            return integrations("Dostęp do dokumentu wygasł.")
        val n=++epoch
        val token=Any()
        pageToken101=token
        voice.interruptClip()
        pdf100?.cancel()
        playback=DailyPlayback101(emptyList())
        body.removeAllViews()
        status.text=if(scan)"Rozpoznaję tekst na telefonie" else "Otwieram stronę na telefonie"
        val reader=pdf100 ?: PdfRead100(this)
        pdf100=reader
        reader.read(uri,number,scan) { raw,count ->
            if(!active || epoch!=n || reader!==pdf100 || !loginValid() || document100!=uri)return@read
            if(!Document100.valid(this,uri))return@read integrations("Dostęp do dokumentu wygasł.")
            val text=if(scan && raw.isNullOrBlank())
                "Strona $number. Nie udało się wiarygodnie rozpoznać tekstu skanu. Nie odczytam niepewnego wyniku."
            else if(raw==null || number !in 1..count)
                "Nie mogę otworzyć strony $number. Plik mógł się zmienić, być chroniony albo przekroczyć limit. Wybierz dokument ponownie."
            else if(raw.isBlank())
                "Strona $number z $count. Brak bezpiecznej warstwy tekstu. Strona może być pusta albo przekraczać limit 12 tysięcy znaków. Jeśli to skan, wybierz Rozpoznaj tekst."
            else if(scan)
                LocalResult100(Origin100.DOCUMENT,"Strona $number z $count. Tekst rozpoznany ze skanu na telefonie. "+
                    "Mogą wystąpić błędy. Sprawdź liczby i daty w oryginale. $raw"){ n==epoch && loginValid() }.forLocalReading()
            else LocalResult100(Origin100.DOCUMENT,"Strona $number z $count. $raw"){ n==epoch && loginValid() }.forLocalReading()
            playback=DailyPlayback101(privateChunks(text))
            playbackControls100()
            if(raw!=null && number in 1..count) {
                val part=MailFragment101.page(number,count,raw,scan) {
                    pageToken101===token && Document100.valid(this,uri)
                }
                ReadingPanel101(part,null).attach()
            }
            if(scan)option("Wróć do warstwy tekstowej strony"){showPage100(uri,number)}
            else if(count>0)option("Rozpoznaj tekst ze skanu tej strony na telefonie"){showPage100(uri,number,true)}
            if(number>1 && number<=count)option("Poprzednia strona"){showPage100(uri,number-1)}
            if(number<count)option("Następna strona"){showPage100(uri,number+1)}
            if(count>1) {
                val target=input("Numer strony od 1 do $count",3).apply { inputType=android.text.InputType.TYPE_CLASS_NUMBER }
                option("Przejdź do strony"){
                    val page=target.text.toString().toIntOrNull()
                    if(page==null || page !in 1..count) {
                        epoch++
                        voice.interruptClip()
                        message("Podaj numer strony od 1 do $count. Możesz wznowić odczyt.")
                    } else showPage100(uri,page)
                }
            }
            if(count==0)option("Wybierz PDF ponownie"){pick100()}
            option("Zamknij plik"){home()}
            label(text)
            scroll.scrollTo(0,0)
            play(n)
        }
    }

    private fun playbackControls100(reopenDraft:(()->Unit)?=null){
        // A retry only returns to the editor. It cannot authorize speech, apply
        // a move twice or retry a model call with a new revision of the draft.
        val draft=if(reopenDraft==null)null else reply102
        fun replay(move:()->Unit={}) = withReader102(draft,reopenDraft) {
            move()
            play(epoch)
        }
        option("Pauza"){epoch++;voice.interruptClip();status.text="Wstrzymano"}
        option("Wznów od przerwanego fragmentu"){replay()}
        option("Cofnij o jeden fragment"){replay{ playback.move(-1) }}
        option("Pomiń fragment"){replay{ playback.move(1) }}
        option("Powtórz od początku"){replay{ playback.restart() }}
    }

    // Only the currently visible, unlocked panel may present a cached mail result.
    // PDF pages are local. Cancel in-flight work first and discard late callbacks.
    private fun withReader102(draft:MailReply102?=null,reopenDraft:(()->Unit)?=null,present:()->Unit) {
        val n=++epoch
        voice.interruptClip()
        val lease=reading
        val ticket=ticket91
        fun current()=n==epoch && active && reading===lease && ticket91===ticket && loginValid()
        fun resume(ok:Boolean) {
            if(n!=epoch || !active)return
            if(!ok || !current() || lease!=null && (!lease.current || !mail101Ready())) {
                if(lease!=null)lostMail101() else home()
                return
            }
            present()
        }
        if(lease==null)return resume(current())
        if(!current())return lostMail101()
        cancel101?.cancel()
        cancel101=null
        // Keep the separate STOP button available, and remove cached controls
        // and source content from focus and display for the whole remote check.
        scroll.visibility=View.INVISIBLE
        status.text="Sprawdzam dostęp do poczty"
        thread(name="Mila-Reader",isDaemon=true) {
            var check=ReaderCheck102.DENY
            val ok=Wire100.replay(lease,{ deviceLease.current && Handoff91.ready(ticket) }) {
                check=DailyAccess.checkPlayback102(this,lease,retainDraft=draft!=null)
                check==ReaderCheck102.READY
            }
            runOnUiThread {
                if(n!=epoch || !active)return@runOnUiThread
                if(!current())return@runOnUiThread lostMail101()
                scroll.visibility=View.VISIBLE
                if(check==ReaderCheck102.RETRY && draft!=null &&
                    lease.current && mail101Ready() && draft.text()!=null){
                    // Neither the draft nor its source is shown until a new explicit check.
                    // Retry only displaying the editor, never a request to the model.
                    scroll.removeView(body)
                    body=column()
                    scroll.addView(body)
                    reply102=draft
                    option("Sprawdź dostęp i wróć do szkicu",true){
                        if(reply102===draft && current())withReader102(draft,present=reopenDraft?:present)
                    }
                    option("Porzuć szkic i zakończ"){stop();finish()}
                    message("Brak połączenia. Ukryłam szkic. Wróć po odzyskaniu sieci. Wyjście lub koniec sesji usunie tekst.")
                }else resume(ok)
            }
        }
    }

    private fun mail101Ready()=DailyAccess.bound100() && DailyAccess.connected()

    private fun read(raw:String){
        if(raw.startsWith("mail|") && !DailyAccess.connected())return lostMail101()
        val task=runCatching { DailyTask.parse(raw,mail101Ready()) }.getOrNull() ?: return message("Sprawdź numer lub frazę.")
        read(task)
    }
    private var calendar101:java.time.ZoneId?=null
    private var cancel101:android.os.CancellationSignal?=null
    private fun read(task:DailyTask,window:NoticeWindow101?=null){
        page("Zatrzymuję mikrofon Mili")
        val n=epoch
        ticket91=Handoff91.begin(this) { key ->
            if(n!=epoch || !active)return@begin Handoff91.end(key)
            if(key==null || ticket91!==key || !loginValid())return@begin integrations("Nie potwierdziłam zatrzymania mikrofonu. Odczyt przerwany.")
            readProtected(task,n,window)
        }
    }
    private fun readProtected(task:DailyTask,n:Long,window:NoticeWindow101?) {
        val mail=if(task.kind=="mail") DailyAccess.mailbox() else null
        if(task.kind=="mail" && mail==null)return lostMail101()
        val source=if(mail!=null)DailyAccess.lease() else null
        val zone=java.time.ZoneId.systemDefault()
        val cancelled=android.os.CancellationSignal()
        cancel101=cancelled
        if(task.kind=="agenda_range")calendar101=zone
        processing=mail!=null
        status.text="Sprawdzam"
        thread(isDaemon=true){
            val (result,fragment)=runCatching {
                ApprovalPort100.during(this,voice,{
                    epoch==n && active && loginValid() && source?.current!=false
                },{ home() }) {
                    fun answer()=readDaily(this,task,mail,cancelled,zone,window).forLocalReading()
                    if(mail!=null && task.mode in setOf("read","thread","next"))mail.withFragment(::answer)
                    else answer() to null
                }
            }.getOrDefault("Nie udało się odczytać danych." to null)
            runOnUiThread{
                if(epoch!=n || !active || !dailyUnlocked())return@runOnUiThread
                processing=false
                if(source!=null && (!source.current || !DailyAccess.connected()))return@runOnUiThread lostMail101()
                if(!loginValid())return@runOnUiThread integrations("Nie potwierdziłam prywatnego odsłuchu.")
                // Keep the same confirmed audio ticket across rendering and pause.
                status.text="Odczyt na telefonie"
                body.removeAllViews()
                scroll.scrollTo(0,0)
                reading=source
                playback=DailyPlayback101(privateChunks(result))
                playbackControls100()
                if(mail!=null) {
                    mailNavigation101(mail)
                    if(fragment!=null && source!=null && mail101Ready() && fragment.current())
                        ReadingPanel101(fragment,source).attach()
                    if(task.mode=="search" || task.mode=="more")for(i in mail.pageIndices()) {
                        option("Czytaj ostatnią wiadomość z pozycji $i"){read("mail|read|$i|")}
                        option("Czytaj wątek z pozycji $i"){read("mail|thread|$i|")}
                    }
                }
                option("Wróć do spraw"){home()}
                if(mail!=null)option("Wróć do poczty"){mailbox()}
                label(result)
                play(epoch)
            }
        }
    }
    /** A local detour from the currently displayed part. Keep the same audio
     * ticket and paused position. Neither an utterance nor a link can open it. */
    private inner class ReadingPanel101(private val part:MailFragment101,private val lease:Epoch90.Lease?) {
        private val original=body
        private val position=playback
        private val where=if(part.gmailDraft)"w szkicu" else if(part.page==null)"w wiadomości" else "w dokumencie"
        private val backLabel="Wróć do miejsca $where"
        private val host103=this@DailyActivity
        private val sourceTask=Task50(if(part.page==null)"Gmail" else "PDF",targets(false).toList()).also {
            linked103?.stopResults()
            linked103=it
        }
        private fun targets(remote:Boolean):Set<String> {
            val user=if(remote)runCatching{MilaVault.read(host103)}.getOrNull() else null
            return IntegrationHub50.targets103(host103,user,remote)
        }
        private fun alive103()=linked103===sourceTask && valid()
        private val selection177=ReadingSelection177(sourceTask,part,::alive103)
        private var excerpt by selection177::excerpt
        private fun link103()=selection177.link(now91)
        private fun available103(remote:Boolean)=targets(remote).intersect(sourceTask.offered.toSet())
        private fun follow103(tool:String,anchor:String,remote:Boolean) {
            withReader102 {
                val ref=link103()?.fromQuote(tool,anchor,now91)
                if(ref==null || tool !in available103(remote))return@withReader102 result(
                    "Nie potwierdziłam jednoznacznego cytatu lub dostępu. Sprawdź bieżący fragment.",showDates=false)
                when(tool){
                    "agenda" -> checkSlot103(ref,java.time.ZoneId.systemDefault())
                    ContactVoice102.TOOL -> checkName103(ref,remote)
                }
            }
        }
        private fun checkSlot103(ref:Ref103,zone:java.time.ZoneId) {
            val values=sourceTask.results
            fun slot()=values.peek(ref,Interval103,"agenda",now91)
            val request=slot()?.request(zone)
                ?: return result("Nie potwierdziłam daty i godzin. Wybierz termin ponownie.")
            confirm(MailCalendar101(request,zone,now91,{slot()!=null}),zone)
        }
        private fun checkName103(ref:Ref103,remote:Boolean) {
            val tool=ContactVoice102.TOOL
            fun access()=sourceTask.contactSession102?.current==true && tool in available103(remote) &&
                sourceTask.results.peek(ref,Person103,tool,now91)!=null
            val name=sourceTask.results.peek(ref,Person103,tool,now91) ?: return expired()
            if(!show(column(),"Wyszukiwanie osoby na telefonie"))return
            val n=epoch
            val notice="Cytat $where. $name. Koniec cytatu. Czy sprawdzić tę nazwę w kontaktach? Odczytam wynik tylko na telefonie. Nie zadzwonię."
            val gate=Readback100(ref,now91)
            val agree=button("Sprawdź w kontaktach na telefonie",true){
                if(n!=epoch || !hasWindowFocus() || !access() || !gate.consume(ref,now91))return@button expired()
                withReader102 {
                    if(!access() || !show(column(),"Szukam osoby"))return@withReader102 expired()
                    val expected=epoch
                    val signal=android.os.CancellationSignal()
                    cancel101=signal
                    option("Przerwij i wróć do lektury"){back()}
                    fun live()=expected==epoch && !signal.isCanceled && access()
                    thread(isDaemon=true){
                        val answer=runCatching {
                            check(live())
                            Contact101.lookup(host103,name,signal,::live).forLocalReading()
                        }.getOrNull()
                        runOnUiThread {
                            if(!active || epoch!=expected || signal.isCanceled)return@runOnUiThread
                            if(!access() || answer==null)return@runOnUiThread expired()
                            val spoken=sourceTask.results.derive(ref,Spoken103,answer,tool,now91)
                                ?: return@runOnUiThread expired()
                            withReader102 {
                                val text=sourceTask.results.peek(spoken,Spoken103,tool,now91)
                                if(text==null || !access())return@withReader102 expired()
                                resultCurrent102("Kontakty na telefonie. "+text,null,false){contactGuard103=::access}
                            }
                        }
                    }
                }
            }.apply { isEnabled=false }
            row(agree)
            option(backLabel){back()}
            label(notice)
            sayInfo50(voice,notice,{epoch==n && access()}) { ok->
                agree.isEnabled=gate.played(ok && epoch==n && access())
            }
        }

        private fun permitted()=part.current() && if(part.page==null)lease?.current==true && mail101Ready() else lease==null
        private fun valid()=active && loginValid() && reading===lease && permitted()
        private fun expired() {
            if(part.page==null)lostMail101() else integrations("Dostęp do dokumentu wygasł. Wybierz plik ponownie.")
        }

        private fun show(panel:LinearLayout,title:String):Boolean {
            if(!valid()){expired();return false}
            epoch++
            voice.interruptClip()
            pdf100?.cancel()
            cancel101?.cancel();cancel101=null;calendar101=null
            contactGuard103=null
            scroll.removeView(body)
            body=panel
            scroll.addView(body)
            scroll.scrollTo(0,0)
            status.text=title
            return true
        }

        private fun back() {
            if(lease!=null)cancel101?.cancel()
            withReader102 { backCurrent102() }
        }

        private fun backCurrent102() {
            if(!show(original,"Powrót do lektury"))return
            excerpt=part
            playback=position
            play(epoch)
        }

        private fun result(text:String,zone:java.time.ZoneId?=null,showDates:Boolean=true,actions:()->Unit={}) {
            withReader102 { resultCurrent102(text,zone,showDates,actions) }
        }

        private fun resultCurrent102(text:String,zone:java.time.ZoneId?,showDates:Boolean,actions:()->Unit) {
            if(!show(column(),"Odczyt lokalny"))return
            calendar101=zone
            playback=DailyPlayback101(privateChunks(text))
            playbackControls100()
            option(backLabel,true){back()}
            actions()
            if(showDates && excerpt.hasText)dateOption(excerpt)
            label(text)
            play(epoch)
        }

        fun attach() {
            if(part.page!=null && !part.scan)option("Zapytaj o cały PDF. Poszukaj fragmentów lokalnie"){documentQuestion103()}
            if(part.hasText)option("Zadaj pytanie do fragmentu na telefonie"){question()}
            if(lease!=null && !part.gmailDraft && part.page==null && part.hasText)option("Napisz odpowiedź tylko na telefonie"){
                val draft=MailReply102.start(part,lease) ?: return@option expired()
                editReply(draft)
            }
            if(lease!=null && analysisAvailable())option(if(part.gmailDraft)"Zapytaj OpenAI o fikcyjny szkic"
                else "Analiza fikcyjnego fragmentu z OpenAI"){analysis()}
            option("Przypomnij źródło i miejsce lektury"){result(part.location+" "+position.location())}
            if(part.hasText)dateOption(part)
            if(!part.hasText && part.count<=1)return
            val phrase=input("Dokładna fraza do znalezienia na telefonie")
            if(!part.scan && part.hasText && ContactVoice102.TOOL in available103(false)){
                fun lookupPerson(value:String){
                    val match=part.passage103()?.let { text ->
                        val i=text.indexOf(value,ignoreCase=true)
                        if(i<0)null else text.substring(i,i+value.length)
                    }
                    if(match.isNullOrBlank())return result("Nie znalazłam takiej nazwy w tym fragmencie.",showDates=false)
                    follow103(ContactVoice102.TOOL,match,false)
                }
                option("Sprawdź osobę z tego fragmentu w kontaktach"){lookupPerson(phrase.text.toString().trim())}
                if(canAsk101())option("Podyktuj lokalnie nazwę osoby z fragmentu"){dictate{it?.let(::lookupPerson)}}
            }
            if(part.hasText)option("Znajdź frazę w odczytywanym fragmencie i podaj źródło"){
                lookup(phrase.text.toString())
            }
            if(part.count>1) {
                label("Szukaj od strony, od 1 do "+part.count)
                val first=input("Szukaj od strony, od 1 do "+part.count,3).apply {
                    inputType=android.text.InputType.TYPE_CLASS_NUMBER
                    setText("1")
                }
                option("Szukaj w PDF po pięć stron, bez rozpoznawania skanów") {
                    val start=first.text.toString().toIntOrNull()
                    val query=phrase.text.toString()
                    if(start==null || start !in 1..part.count || !MailFragment101.validPhrase(query))
                        return@option result("Wpisz frazę i numer strony od 1 do "+part.count+".")
                    search(query,start)
                }
            }
        }

        private fun question(value:String="",feedback:String="") {
            if(!show(column(),"Pytanie do lektury"))return
            val n=epoch
            val canRecord=canAsk101()
            val help=feedback+if(canRecord)
                "Wybierz Podyktuj i po wibracji powiedz krótkie pytanie lub frazę. Rozpoznam mowę na telefonie. "+
                "Wybierzesz słowo, a ja przeczytam cytaty z tego fragmentu. Nie interpretuję znaczenia tekstu."
            else "Możesz wpisać pytanie i wybrać słowo do odczytania w kontekście. "+
                "Dyktowanie na telefonie wymaga dostępu do mikrofonu. Przejście do uprawnień zamknie lekturę."
            if(canRecord)option("Podyktuj na telefonie, do ośmiu sekund",true){dictate()}
            else option("Zamknij lekturę i poproś o dostęp do mikrofonu"){
                if(!valid() || !hasWindowFocus())return@option
                home()
                DailyAccess.clearReader()
                runCatching { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),6101) }
                    .onFailure { message("Nie mogę poprosić o dostęp do mikrofonu. Możesz wpisać pytanie.") }
            }
            val text=input("Pytanie lub dokładna fraza").apply { setText(value) }
            option("Odczytaj pytanie i wskaż pasujące słowa"){reviewQuestion(text.text.toString())}
            option(backLabel){back()}
            label(help)
            sayInfo50(voice,help,{n==epoch && valid()}) { ok ->
                if(!ok)status.text="Przerwano instrukcję. Możesz wpisać pytanie lub wrócić do lektury."
            }
        }

        private fun dictate(reply:((String?)->Unit)?=null) {
            if(questionVoice101!=null || !hasWindowFocus())return
            if(!canAsk101()){
                if(reply!=null)return reply(null)
                return question(feedback="Dostęp do mikrofonu wygasł. ")
            }
            if(!show(column(),"Przygotowuję dyktowanie"))return
            val label=if(reply!=null && !part.gmailDraft)"Przerwij dyktowanie i odrzuć fragment"
                else "Przerwij dyktowanie i odrzuć pytanie"
            dictateLocal104(label,{reading===lease && permitted()},::expired){value,heard->
                if(reply!=null)reply(value)
                else if(value.isNullOrBlank())question(feedback=when(heard){
                    null -> "Przerwano dyktowanie. "
                    Heard.Unavailable -> "Nie mogę uruchomić mikrofonu. "
                    else -> "Nie usłyszałam wyraźnego pytania. "
                })
                else reviewQuestion(value)
            }
        }

        private fun reviewQuestion(text:String){
            if(!valid())return expired()
            val ask=excerpt.question(text) ?: return question(feedback="Nie przyjęłam pytania. Użyj krótkiej frazy bez danych poufnych. ")
            val words=ask.words()
            val notice="Twoje pytanie. $text. Koniec pytania. "+
                if(words.isEmpty())"Nie widzę takich samych słów w tym fragmencie. Spróbuj innego sformułowania."
                else words.joinToString(", ","W tekście występują słowa ", ". Wybierz słowo, żeby odsłuchać cytat.")
            result(notice,showDates=false){
                if(analysisAvailable()) {
                    option("Przejrzyj pytanie do OpenAI o ten fikcyjny fragment"){reviewAnalysis("question",text)}
                    if(!part.gmailDraft)option("Użyj tych słów jako wskazówki do szkicu z OpenAI"){reviewAnalysis("draft",text)}
                }
                for(word in words)option("Odsłuchaj cytaty ze słowem $word"){lookup(word,question=text)}
                option("Szukaj całej wypowiedzi jako dokładnej frazy"){lookup(text)}
                option("Popraw lub podyktuj ponownie"){question(text)}
                if(excerpt.count>1)option("Szukaj dokładnej frazy w PDF od strony 1"){search(text,1)}
            }
        }

        private fun lookup(query:String,first:Int=0,question:String?=null){
            if(!valid())return expired()
            val answer=excerpt.lookup(query,first,question!=null) ?: return expired()
            result(answer){
                if(question!=null)option("Wróć do pytania i wybierz inne słowo"){reviewQuestion(question)}
                val hits=excerpt.hits(query,first,question!=null)
                for((index,hit) in hits.take(3).withIndex()){
                    option("Odczytaj szerszy kontekst trafienia "+(first+index+1)){
                        val text=hit.context() ?: return@option expired()
                        result(text){option("Wróć do trafień"){lookup(query,first,question)}}
                    }
                }
                if(hits.size>3)option("Następne trafienia"){lookup(query,first+3,question)}
                if(first>=3)option("Poprzednie trafienia"){lookup(query,first-3,question)}
                if(question!=null && excerpt.count>1)
                    option("Szukaj frazy $query w PDF od strony 1"){search(query,1)}
            }
        }

        private fun documentQuestion103(){
            if(!show(column(),"Pytanie o dokument"))return
            val n=epoch
            val info="Najpierw wyszukam na telefonie podobne słowa w warstwie tekstowej PDF. Jeśli zechcesz, po odsłuchu możesz udostępnić jeden fikcyjny fragment i pytanie do analizy w OpenAI."
            val field=input("Pytanie o dokument",500)
            option("Znajdź w dokumencie",true){find103(field.text.toString())}
            if(canAsk101())option("Podyktuj lokalnie pytanie o dokument"){
                dictate{if(it.isNullOrBlank())documentQuestion103() else find103(it)}
            }
            option(backLabel){back()}
            label(info)
            sayInfo50(voice,info,{epoch==n && valid()}){}
        }
        private fun find103(question:String){
            if(question.isBlank() || question.length>500 || milaStop(question))return back()
            if(!show(column(),"Szukam na telefonie"))return
            val reader=pdf100 ?: return expired()
            val uri=document100 ?: return expired()
            val n=epoch
            val index=PassageIndex103(question,part.count)
            option("Przerwij i wróć do lektury"){back()}
            fun next(page:Int){
                if(epoch!=n || !active)return
                if(!alive103() || reader!==pdf100 || uri!=document100)return expired()
                if(page>part.count){
                    val picks=index.picks()
                    val missing=if(index.missing==0)"" else " Nie odczytałam stron w liczbie "+index.missing+". Wynik może być niepełny."
                    if(picks.isEmpty())result("Nie widzę pasujących słów w warstwie tekstowej PDF.$missing",showDates=false){
                        option("Zmień pytanie"){documentQuestion103()}
                    } else select103(question,picks,0,missing)
                    return
                }
                status.text="Przeszukuję stronę $page z "+part.count
                reader.read(uri,page){raw,count ->
                    if(n!=epoch || !active)return@read
                    if(!alive103() || count!=part.count && count!=0)return@read expired()
                    index.add(page,raw)
                    status.post { next(page+1) }
                }
            }
            next(1)
        }
        private fun select103(question:String,picks:List<PassagePick103>,at:Int,missing:String){
            if(!show(column(),"Sprawdzam źródło"))return
            val pick=picks.getOrNull(at) ?: return expired()
            val reader=pdf100 ?: return expired()
            val uri=document100 ?: return expired()
            val n=epoch
            reader.read(uri,pick.page){raw,count ->
                if(n!=epoch || !active)return@read
                if(!alive103() || count!=part.count || pdf100!==reader || document100!=uri)return@read expired()
                excerpt=pick.bind103(count,raw,part.current) ?: return@read expired()
                val next=if(at<picks.lastIndex)" Możesz przejść do następnego fragmentu." else ""
                val intro=if(picks.size==1)"Pasujący fragment." else "Fragment "+(at+1)+" z "+picks.size+"."
                val slot=excerpt.onlySlot103()?.takeIf { "agenda" in available103(false) }
                val offer=if(slot!=null)" Mogę sprawdzić ten przedział w kalendarzu." else ""
                // Alternatives remain reachable but never play as part of this answer.
                result("$intro To dopasowanie słów.$missing "+excerpt.location+" Cytat. "+pick.text+
                    " Koniec cytatu.$offer$next",showDates=slot==null){
                    if(slot!=null)option("Sprawdź przedział z cytatu w kalendarzu",true){
                        follow103("agenda",slot.literal,false)
                    }
                    if(at<picks.lastIndex)option("Następny pasujący fragment"){select103(question,picks,at+1,missing)}
                    if(at>0)option("Poprzedni pasujący fragment"){select103(question,picks,at-1,missing)}
                    if(analysisAvailable())option("Przejrzyj pytanie i fikcyjny fragment PDF przed OpenAI"){
                        reviewAnalysis("question",question)
                    }
                    option("Zmień pytanie o PDF"){documentQuestion103()}
                }
            }
        }

        private fun search(query:String,start:Int) {
            if(!show(column(),"Szukam w dokumencie"))return
            val reader=pdf100 ?: return expired()
            val uri=document100 ?: return expired()
            val n=epoch
            option("Przerwij i wróć do miejsca $where"){back()}
            fun current():Boolean {
                if(epoch!=n || !active)return false
                if(valid())return true
                expired()
                return false
            }
            PdfSearch101.search(query,start,part.count,::current,{page,reply ->
                status.text="Szukam na stronie $page z "+part.count
                reader.read(uri,page,done=reply)
            }) finished@{ batch ->
                if(batch.failed)return@finished integrations(batch.speech(start,part.count))
                result(batch.speech(start,part.count),showDates=false){
                    batch.next?.let { next ->
                        option("Szukaj dalej od strony $next"){search(query,next)}
                    }
                    for(match in batch.matches)option("Otwórz trafienia ze strony "+match.page){
                        openMatch(query,match.page)
                    }
                }
            }
        }

        private fun openMatch(query:String,number:Int) {
            if(!show(column(),"Sprawdzam stronę $number"))return
            val reader=pdf100 ?: return expired()
            val uri=document100 ?: return expired()
            val n=epoch
            option("Przerwij i wróć do miejsca $where"){back()}
            reader.read(uri,number){raw,count ->
                if(n!=epoch || !active)return@read
                if(!valid() || count!=part.count || raw.isNullOrBlank())return@read expired()
                excerpt=MailFragment101.page(number,count,raw,false,part.current)
                lookup(query)
            }
        }

        private fun dateOption(source:MailFragment101) {
            val caption=if(source.scan)"Sprawdź termin odczytany ze skanu"
                else "Wybierz datę "+source.dateSource+" i sprawdź dostępność"
            option(caption){dates()}
        }

        private fun dates(first:Int=0) {
            withReader102 { datesCurrent102(first) }
        }

        private fun datesCurrent102(first:Int){
            if(!show(column(),"Daty z odczytywanego fragmentu"))return
            val zoneAtDisplay=java.time.ZoneId.systemDefault()
            val candidates=if(excerpt.scan)excerpt.scanDates(first) else excerpt.dates(first)
            val choices=candidates.mapIndexed { index,candidate ->
                if(!excerpt.scan && index<8 && candidate.interval!=null && candidate.request(zoneAtDisplay)==null)
                    MailDate101(candidate.day,candidate.quote,null)
                else candidate
            }
            val intro=if(choices.isEmpty()) "Nie znalazłam pełnej daty z rokiem w tej części. Możesz samodzielnie wybrać dzień w kalendarzu."
                else if(excerpt.scan)"To daty rozpoznane ze skanu. Mogą zawierać błędy. Wybierz termin do odsłuchania i sprawdzenia u źródła."
                else (if(choices.size>8)"Po tej grupie są dalsze daty. " else "")+
                    "Wybierz datę do sprawdzenia. Nie wiem, co oznacza ani czy jest aktualna. Możesz odsłuchać cytat."
            label(intro)
            for((i,choice) in choices.take(8).withIndex()){
                val name=choice.day.format(MailFragment101.dateFormat)
                if(excerpt.scan){
                    option("Zweryfikuj termin $name, pozycja "+(first+i+1)){reviewScanDate(i,first)}
                    continue
                }
                option("Odsłuchaj źródło daty "+(first+i+1)+", "+name){
                    result(choice.quote,showDates=false){option("Wróć do listy dat"){dates(first)}}
                }
                choice.interval?.let { slot ->
                    option("Sprawdź kolizję, data "+(first+i+1)+", "+name+", od "+slot.from+" do "+slot.to){
                        if(!valid())return@option expired()
                        val zone=java.time.ZoneId.systemDefault()
                        if(zone!=zoneAtDisplay)return@option dates(first)
                        if(!Day48.agendaSourceCurrent(this@DailyActivity,zone))return@option hours(i,choice,first)
                        val ref=link103()?.date(choice,now91)
                            ?: return@option message("Nie potwierdziłam godzin lub dostępu. Wybierz źródło ponownie.")
                        checkSlot103(ref,zone)
                    }
                }
                option("Wybierz własne godziny, "+name+", data "+(first+i+1)){hours(i,choice,first)}
            }
            if(choices.size>8)option("Następne daty"){dates(first+8)}
            if(first>=8)option("Poprzednie daty"){dates(first-8)}
            if(choices.isEmpty())option("Otwórz kalendarz bez przekazywania danych"){agenda()}
            option(backLabel){back()}
            val n=epoch
            val spoken=choices.take(8).mapIndexed { i,date ->
                (first+i+1).toString()+". "+date.day.format(MailFragment101.dateFormat)+"."+
                    (date.interval?.takeUnless { excerpt.scan }?.let {
                        " W tekście od "+it.from+" do "+it.to+". Możesz sprawdzić kolizję."
                    } ?: "")
            }.joinToString(" ")
            sayInfo50(voice,"$intro $spoken",{epoch==n && valid()}) { ok->
                if(!ok && epoch==n)status.text="Przerwano instrukcję. Możesz wrócić do lektury."
            }
        }

        private fun reviewScanDate(index:Int,first:Int) {
            if(!show(column(),"Weryfikacja terminu ze skanu"))return
            val host=this@DailyActivity
            val zone=java.time.ZoneId.systemDefault()
            if(!Day48.agendaSourceCurrent(host,zone)) {
                option("Przejdź do uprawnień kalendarza bez przekazywania danych"){agenda()}
                option(backLabel){back()}
                return message("Brak dostępu do kalendarza. Możesz go nadać w Planie dnia i ponownie otworzyć dokument.")
            }
            val review=excerpt.reviewScanDate(index,zone,now91,first) ?: return expired()
            val n=epoch
            fun allowed()=n==epoch && valid() && Day48.agendaSourceCurrent(host,zone)
            label(review.notice)
            val date=input("Data z oryginału, dzień.miesiąc.rok",10)
            val from=input("Godzina od, format 09:00",5)
            val to=input("Godzina do, format 09:00",5)
            val submit=button("Odsłuchaj zweryfikowany termin i zakres",true){
                val plan=review.verify(date.text.toString(),from.text.toString(),to.text.toString(),
                    java.time.ZoneId.systemDefault(),now91,allowed() && hasWindowFocus())
                if(plan==null) {
                    result("Nie potwierdziłam zgodności terminu ze skanu, godzin lub dostępu. Sprawdź wartości w źródle.",showDates=false){
                        option("Odsłuchaj cytat i zweryfikuj ponownie"){reviewScanDate(index,first)}
                        option("Otwórz kalendarz bez przekazywania danych"){agenda()}
                    }
                } else confirm(plan,zone)
            }.apply { isEnabled=false }
            row(submit)
            option("Odsłuchaj cytat od początku"){reviewScanDate(index,first)}
            option("Wybierz inną datę ze skanu"){dates(first)}
            option(backLabel){back()}
            sayInfo50(voice,review.notice,::allowed) { ok ->
                submit.isEnabled=review.played(ok && allowed())
                if(!submit.isEnabled && n==epoch)status.text="Przerwano odsłuch. Możesz powtórzyć cytat albo wrócić do lektury."
            }
        }

        private fun hours(index:Int,choice:MailDate101,first:Int) {
            withReader102 { hoursCurrent102(index,choice,first) }
        }

        private fun hoursCurrent102(index:Int,choice:MailDate101,first:Int){
            if(!show(column(),"Wolne godziny na telefonie"))return
            val zone=java.time.ZoneId.systemDefault()
            if(!Day48.agendaSourceCurrent(this@DailyActivity,zone)) {
                option("Przejdź do uprawnień kalendarza bez przekazywania danych"){agenda()}
                option(backLabel){back()}
                return message("Brak dostępu do kalendarza. Możesz go nadać w Planie dnia i ponownie otworzyć źródło.")
            }
            val info=choice.day.format(MailFragment101.dateFormat)+
                ". Wybierz godziny w strefie telefonu. Proponuję od 09:00 do 18:00. Godziny nie pochodzą z tekstu."
            label(info)
            fun clock(name:String,value:String):EditText {
                label(name)
                return input(name,5).apply { setText(value) }
            }
            val from=clock("Od godziny, format 09:00","09:00")
            val to=clock("Do godziny, format 18:00","18:00")
            option("Odsłuchaj datę i godziny przed sprawdzeniem",true){
                if(!valid())return@option expired()
                val plan=excerpt.prepare(index,from.text.toString(),to.text.toString(),zone,now91,first)
                    ?: return@option message("Sprawdź obie godziny i ich kolejność. Wybierz jednoznaczne godziny w tym dniu.")
                confirm(plan,zone)
            }
            option("Wybierz inną datę"){dates(first)}
            option(backLabel){back()}
            message(info)
        }

        private fun analysisAvailable()=displayedRecipient.openai101 && !VoicePrivacy96.local(host103) &&
            (if(lease!=null)part.page==null && part.hasText else
                excerpt.page!=null && !excerpt.scan && runCatching { MilaVault.read(host103)?.let {
                    it.identity90.current && it.integrations100 && it.offers103
                }==true }.getOrDefault(false))

        private fun analysis() {
            if(!analysisAvailable() || !valid())return expired()
            val draft=part.gmailDraft
            if(!show(column(),if(draft)"Pytanie o fikcyjny szkic" else "Fikcyjna wiadomość testowa"))return
            val info=(if(draft)"Możesz zapytać o treść szkicu. Temat i pola adresowe zostaną na telefonie. "+
                "Po odpowiedzi możesz sprawdzić cytat i wybrać datę ze szkicu. "
                else "Możesz poprosić o streszczenie, odpowiedź na pytanie lub szkic. Analiza dotyczy tylko tej części listu. ")+
                "Przed przekazaniem do OpenAI odsłuchasz wszystkie dane i zdecydujesz. "+
                "Nie używaj prawdziwych danych. Żadna odpowiedź nie trafi do Gmaila."
            if(!draft)option("Przejrzyj fragment do streszczenia",true){reviewAnalysis("summary","")}
            if(canAsk101()){
                if(draft)option("Podyktuj na telefonie pytanie o treść szkicu"){
                    dictate { value -> if(value.isNullOrBlank())analysis() else reviewAnalysis("question",value) }
                } else option("Podyktuj na telefonie pytanie lub wskazówkę do szkicu"){dictate()}
            }
            val text=input(if(draft)"Pytanie o treść szkicu" else "Pytanie lub wskazówka do szkicu",500)
            option("Przejrzyj pytanie o treść") { reviewAnalysis("question",text.text.toString()) }
            if(!draft)option("Przejrzyj prośbę o szkic odpowiedzi, wskazówka opcjonalna") {
                reviewAnalysis("draft",text.text.toString())
            }
            option(backLabel){back()}
            label(info)
            val n=epoch
            sayInfo50(voice,info,{epoch==n && valid()}) { ok->
                if(!ok)status.text="Przerwano instrukcję. Możesz wrócić do lektury."
            }
        }

        private fun reviewAnalysis(mode:String,text:String) {
            withReader102 { reviewAnalysisCurrent102(mode,text) }
        }

        private fun reviewAnalysisCurrent102(mode:String,text:String) {
            if(!analysisAvailable() || !valid())return expired()
            val instruction=if(mode=="draft" && text.isBlank())
                "Napisz samą odpowiedź w pierwszej osobie bezpośrednio do nadawcy, bez streszczania, podpisu i składania zobowiązań."
                else text
            val plan=(if(lease==null)excerpt.reviewDocument103(instruction,available103(true))
                else part.review102(mode,instruction,available103(true))) ?: return result(
                "Nie mogę przekazać tego fragmentu lub polecenia. Sprawdź pytanie i dane poufne. Możesz czytać na telefonie.",
                showDates=false)
            if(!show(column(),"Jedna analiza w OpenAI"))return
            val n=epoch
            fun allowed()=n==epoch && valid() && hasWindowFocus() && analysisAvailable()
            val agree=button("Potwierdzam fikcyjne dane. Przekaż raz do OpenAI",true) {
                if(!allowed())return@button expired()
                runAnalysis(plan)
            }.apply { isEnabled=false }
            row(agree)
            option("Anuluj i wróć do miejsca $where"){back()}
            option("Powtórz cały odsłuch przed decyzją"){reviewAnalysis(mode,text)}
            option("Zmień polecenie"){if(lease==null)documentQuestion103() else analysis()}
            label(plan.notice)
            sayInfo50(voice,plan.notice,{n==epoch && valid()}) { ok->
                agree.isEnabled=plan.played(ok && allowed(),now91)
                if(!agree.isEnabled)status.text="Przerwano odsłuch. Powtórz całość albo anuluj."
            }
        }

        private fun runAnalysis(plan:MailReading102) {
            val session=lease ?: Identity90.lease()
            val key=ticket91 ?: return expired()
            if(!show(column(),"Sprawdzam dostęp i czekam na odpowiedź"))return
            val n=epoch
            val signal=android.os.CancellationSignal()
            cancel101=signal
            option("Przerwij analizę i wróć do miejsca $where"){back()}
            val host=this@DailyActivity
            val device=deviceLease
            val start=now91
            fun live()=!signal.isCanceled && device.current && Handoff91.ready(key) && permitted() &&
                host.dailyUnlocked() && !VoicePrivacy96.local(host) && now91-start in 0L until 60_000L
            thread(isDaemon=true){
                val answer=runCatching {
                    check(live())
                    val profile=checkNotNull(MilaVault.read(host))
                    check(profile.processor.wire==displayedRecipient.wire && plan.stillOffered103(available103(true)))
                    val client=MilaClient(profile)
                    signal.setOnCancelListener { client.stop() }
                    try { client.reading102(plan,session,key,now91,true,::live) }
                    finally { signal.setOnCancelListener(null) }
                }
                runOnUiThread{
                    if(epoch!=n || signal.isCanceled || !active)return@runOnUiThread
                    if(!valid() || !hasWindowFocus())return@runOnUiThread expired()
                    val failure=answer.exceptionOrNull()
                    if(failure is ReaderFailure102 || failure is MilaHttpFailure && failure.code in setOf(401,403,412)) {
                        if(lease!=null && session.current)DailyAccess.disconnect()
                        return@runOnUiThread expired()
                    }
                    val text=answer.getOrNull()?.takeIf{live()} ?: return@runOnUiThread result(
                        "Nie mam potwierdzonej odpowiedzi. Nie ponowię żądania. Możesz wrócić do lektury.",showDates=false)
                    val suggestion=plan.proposal103?.takeIf{it.first in available103(true)}
                    val label103=suggestion?.let { readingLabels103[it.first] }
                    result(text+(label103?.let{" Propozycja do wyboru. $it."} ?: "")) {
                        if(suggestion!=null && label103!=null)option(label103,true){
                            follow103(suggestion.first,suggestion.second,true)
                        }
                        if(lease!=null)plan.takeReply(part,session)?.let { draft ->
                            option("Popraw ten szkic na telefonie"){editReply(draft,"Propozycja z OpenAI. Sprawdź treść. ")}
                        }
                        if(lease!=null)option("Kolejna analiza tego fragmentu z osobną zgodą"){analysis()}
                        else option("Wróć do pytania o PDF"){documentQuestion103()}
                    }
                }
            }
        }

        private fun editReply(draft:MailReply102,feedback:String="") {
            withReader102(draft) { editReplyCurrent102(draft,feedback) }
        }

        private fun editReplyCurrent102(draft:MailReply102,feedback:String) {
            if(!show(column(),"Szkic odpowiedzi na telefonie"))return
            val text=draft.text() ?: return expired()
            val n=epoch
            val revision=draft.version
            val opening=reply102!==draft
            reply102=draft
            replyRead102=null
            playback=DailyPlayback101(emptyList())
            val help=feedback+part.location+" Tylko na telefonie. Nie wyślę odpowiedzi. "+
                "Po wyjściu lub zatrzymaniu usunę szkic. "+
                if(canAsk101())"Możesz dyktować po wibracji, do ośmiu sekund na fragment."
                else "Możesz wpisać tekst. Dyktowanie wymaga dostępu do mikrofonu."
            fun reopen() {
                if(reply102!==draft || draft.version!=revision)return expired()
                editReplyCurrent102(draft,"Dostęp przywrócony. Szkic bez zmian. ")
            }
            if(text.isNotBlank())option("Odsłuchaj cały szkic",true){ withReader102(draft,::reopen) {
                val read=draft.readback() ?: return@withReader102 expired()
                if(!show(column(),"Odsłuch szkicu na telefonie"))return@withReader102
                replyRead102=read
                playback=DailyPlayback101(privateChunks(read.text))
                playbackControls100(::reopen)
                option("Wróć do poprawiania szkicu",true){editReply(draft)}
                label(read.text)
                play(epoch)
            } }
            fun record(replace:Boolean)=dictate { phrase ->
                if(draft.text()==null)return@dictate expired()
                val info=when {
                    phrase.isNullOrBlank() -> "Nie dodałam fragmentu. "
                    draft.dictate(revision,phrase,replace) -> "Zmieniono szkic. Możesz go odsłuchać lub cofnąć zmianę. "
                    else -> "Szkic bez zmian. Unikaj poufnych danych. Limit to $CONTACT_BODY_LIMIT101 znaków. "
                }
                editReply(draft,info)
            }
            if(canAsk101()){
                option("Podyktuj kolejny fragment na telefonie"){record(false)}
                if(draft.canReplace())option("Podyktuj ponownie ostatni fragment"){record(true)}
            }
            option("Wpisz lub popraw tekst"){typeReply(draft)}
            if(draft.canUndo())option("Cofnij ostatnią zmianę"){
                if(!draft.undo())return@option expired()
                editReply(draft,"Cofnęłam ostatnią zmianę. ")
            }
            option("Porzuć szkic i wróć do miejsca w wiadomości"){
                draft.discard()
                reply102=null
                back()
            }
            label(help)
            label(text.ifBlank { "Szkic jest pusty." })
            val spoken=if(opening)help else feedback.ifBlank { "Powrót do szkicu odpowiedzi." }
            sayInfo50(voice,spoken,{n==epoch && valid() && draft.text()!=null}){}
        }

        private fun typeReply(draft:MailReply102) {
            if(!show(column(),"Wpisz odpowiedź do $CONTACT_BODY_LIMIT101 znaków"))return
            val before=draft.text() ?: return expired()
            val revision=draft.version
            val n=epoch
            val note="Poprzedni tekst pozostaje poza polem. Klawiatura telefonu ma dostęp do tego, co teraz wpiszesz. "+
                "Możesz wrócić i podyktować tekst lokalnie."
            label(note)
            val field=MailReplyField102(this@DailyActivity)
            row(field)
            fun applyEdit(append:Boolean) {
                if(!valid() || draft.text()==null)return expired()
                if(!draft.typed(revision,field.text.toString(),append))return message(
                    "Nie zmieniłam szkicu. Sprawdź długość i usuń nietypowe znaki lub poufne dane.")
                field.text?.clear()
                editReply(draft,"Zmieniono szkic. Możesz go odsłuchać. ")
            }
            if(before.isNotBlank())option("Dopisz do szkicu",true){applyEdit(true)}
            option(if(before.isBlank())"Utwórz szkic" else "Zastąp cały szkic nowym tekstem"){applyEdit(false)}
            option("Wróć do szkicu bez zmian"){editReply(draft)}
            sayInfo50(voice,note,{n==epoch && valid()}){}
        }

        private fun confirm(plan:MailCalendar101,zone:java.time.ZoneId) {
            withReader102 { confirmCurrent102(plan,zone) }
        }

        private fun confirmCurrent102(plan:MailCalendar101,zone:java.time.ZoneId){
            if(!show(column(),"Potwierdzenie odczytu kalendarza"))return
            val n=epoch
            fun allowed()=n==epoch && valid() && Day48.agendaSourceCurrent(this@DailyActivity,zone)
            if(!allowed())return result("Nie potwierdziłam dostępu lub strefy czasu. Wybierz datę ponownie.")
            label(plan.notice)
            val agree=button(if(plan.conflict)"Sprawdź tylko kolizję na telefonie" else "Sprawdź tylko wolne godziny na telefonie",true){
                val request=plan.consume(java.time.ZoneId.systemDefault(),now91,allowed() && hasWindowFocus())
                    ?: return@button result("Nie potwierdziłam dostępu lub upłynął czas. Wybierz datę ponownie.")
                if(!show(column(),"Sprawdzam dostępność"))return@button
                val expected=epoch
                val signal=android.os.CancellationSignal()
                cancel101=signal
                option("Przerwij i wróć do miejsca $where"){back()}
                val host=this@DailyActivity
                thread(isDaemon=true){
                    val answer=runCatching {
                        check(!signal.isCanceled && permitted())
                        readDaily(host,DailyTask.agenda101(request),null,signal,zone).forLocalReading()
                    }.getOrDefault("Nie udało się sprawdzić dostępności. Wybierz datę ponownie.")
                    runOnUiThread{
                        if(epoch!=expected || signal.isCanceled || !active)return@runOnUiThread
                        if(!valid())return@runOnUiThread expired()
                        if(!Day48.agendaSourceCurrent(host,zone))return@runOnUiThread result(
                            "Dostęp do kalendarza lub strefa czasu uległy zmianie. Wybierz datę ponownie.")
                        result(answer,zone)
                    }
                }
            }.apply { isEnabled=false }
            row(agree)
            option("Wybierz datę i godziny ponownie"){dates()}
            option("Anuluj i wróć do miejsca $where"){back()}
            sayInfo50(voice,plan.notice,{n==epoch && valid()}) { ok ->
                agree.isEnabled=plan.played(ok && allowed())
                if(!agree.isEnabled)status.text="Przerwano odsłuch. Wybierz datę i godziny ponownie."
            }
        }
    }

    private fun play(n:Long){
        playback.play(voice,{
            if(!active || n!=epoch || !loginValid())false
            else if(document100?.let { !Document100.valid(this,it) }==true) {
                integrations("Dostęp do dokumentu wygasł. Wybierz plik ponownie.")
                false
            }
            else if(contactGuard103?.invoke()==false){
                home()
                message("Utraciłam dostęp do kontaktów lub źródła.")
                false
            }
            else if(calendar101?.let { !Day48.agendaSourceCurrent(this,it) }==true) {
                home()
                message("Dostęp do kalendarza lub strefa czasu uległy zmianie. Sprawdź termin ponownie.")
                false
            }
            else if(replyRead102?.current()==false || reading?.let { !it.current || !DailyAccess.connected() }==true) {
                lostMail101()
                false
            } else true
        }){status.text=it}
    }
}
