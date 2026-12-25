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
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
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
    private var epoch=0L
    private var auth:okhttp3.Call?=null
    private var write:java.util.concurrent.atomic.AtomicBoolean?=null
    private var active=false
    private var processing=false
    private var pending:String?=null
    private var chunks=emptyList<String>()
    private var next=0
    private val scope="https://www.googleapis.com/auth/gmail.readonly"
    private val accent=Ice.frost
    private var oauth=false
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
        root.addView(button("Stop i powrót") { stop();finish() }.apply {
            id=View.generateViewId()
            accessibilityTraversalBefore=heading.id
            setTextColor(Ice.ink);background=touch(Ice.warm,18)
        },-1,-2)
        setContentView(root)
        oauth=savedInstanceState?.getBoolean("oauth")==true
        returnToHub=savedInstanceState?.getBoolean("returnToHub")==true
        home()
    }
    override fun onSaveInstanceState(outState:Bundle) {
        outState.putBoolean("oauth",oauth)
        outState.putBoolean("returnToHub",returnToHub)
        super.onSaveInstanceState(outState)
    }
    override fun onResume() {
        super.onResume()
        if(!dailyUnlocked() || MilaVault.recipient(this).wire!=displayedRecipient.wire)return finish()
        active=true
        voice.onRouteLost={ stop();finish() }
        val value=if(oauth)null else pending
        pending=null
        if(value!=null)authorizeResult(value)
        else if(intent.hasExtra("proposal")) {
            val data=intent.getStringExtra("proposal").orEmpty()
            intent.removeExtra("proposal")
            runCatching { review(DailyTask.parse(data)) }.onFailure { message("Sprawdź tytuł, datę i godzinę.") }
        } else if(returnToHub && !oauth) {
            returnToHub=false
            integrations()
        }
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray) {
        super.onRequestPermissionsResult(code,permissions,results)
        window.decorView.post {
            if(!active || !dailyUnlocked())return@post
            if(code==32)editor("reminder") else agenda()
            message(if(results.isNotEmpty() && results.all{it==PackageManager.PERMISSION_GRANTED})
                "Dostęp przyznany. Wybierz czynność." else "Brak zgody. Niczego nie zmieniłam.")
        }
    }
    override fun onPause() {
        active=false
        voice.onRouteLost=null
        stop()
        DailyAccess.clearReader()
        home()
        super.onPause()
    }
    private fun stop() {
        ++epoch
        if(processing) DailyAccess.clearReader()
        processing=false
        write?.set(false);write=null
        auth?.cancel();auth=null
        voice.stop()
        chunks=emptyList();next=0
    }
    private fun page(title:String) {
        stop()
        status.text=title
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
        if(state.gmail) option("Odłącz Gmail w aplikacji"){ disconnectMail() }
        label("Odłączenie kończy sesję w Mili. Aby cofnąć zgodę Google, wybierz AccessOS w połączeniach konta i usuń dostęp.")
        option("Zarządzaj dostępem na stronie konta Google") {
            openSettings(Intent(Intent.ACTION_VIEW,"https://myaccount.google.com/connections".toUri()),
                "Na koncie Google otwórz połączenia z aplikacjami i usuń dostęp AccessOS.")
        }
        option("Wróć do spraw"){ home() }
        if(feedback==null) readInfo(summary) else message(feedback)
    }

    private val displayedRecipient by lazy { MilaVault.recipient(this) }
    private val processor get() = displayedRecipient.display

    private fun visionSettings(){
        page("Sterowanie aplikacjami i obraz")
        if(!dailyUnlocked())return finish()
        val info="Tylko urządzenie testowe bez kont. Wybierasz aplikacje osobno. Ich nazwy, treść ekranu i za zgodą obraz okna otrzyma przez Warszawę $processor. Przetwarzanie możliwe też w innych krajach. Zgody działają do wyłączenia. Przerwiesz paskiem STOP."
        val enabled=Apps60.consented(this)
        label(if(enabled)"Wybierz zakres dla każdej aplikacji. Odłączając, przerwiesz aktywne zadanie." else info)
        val btn=button(if(enabled)"Wyłącz i usuń wszystkie zgody" else "Zgadzam się. Wybierz aplikacje",true){
            Apps60.set(this,!enabled)
            visionSettings()
        }
        btn.isEnabled=enabled
        row(btn)
        if(enabled){
            val voiceOn=Registry61.microphone(this)
            option(if(voiceOn)"Wyłącz mikrofon podczas zadania" else "Mikrofon podczas zadania · wyłączony"){
                if(voiceOn){Registry61.voice(this,false);visionSettings()}
                else {
                    page("Głos podczas sterowania")
                    val notice="Podczas rozpoczętego zadania mikrofon pozostanie aktywny w innych aplikacjach. Głos otrzyma ElevenLabs Scribe przez serwer w Warszawie. Polecenia odczyta $processor. Po zakończeniu zadania lub STOP mikrofon się wyłączy. Podczas zapowiedzi możesz przerwać głosem. Po dwóch wibracjach podaj dyspozycję ponownie. Używaj tylko mowy testowej."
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
            val grants=Registry61.grants(this)
            val choices=Registry61.candidates(this)
            choices.forEach { entry ->
                val current=grants[entry.alias]
                val mode=when(current?.mode){
                    Access61.READ->"odczyt"
                    Access61.NAV->"nawigacja"
                    Access61.VISUAL->"nawigacja i obraz"
                    null->"bez dostępu"
                }
                val tabs=if(current?.autoTabs==true)" · automatyczne karty" else ""
                option(entry.label+" · "+mode+tabs){grantPage(entry,current)}
            }
            if(choices.isEmpty())label("Brak zgodnych aplikacji testowych.")
        }
        option("Ustawienia dostępności"){LiveSetup.accessibility(this)}
        option("Wróć do integracji"){integrations()}
        readInfo(if(enabled)"Wybierz aplikację lub mikrofon podczas zadania. Możesz wycofać wszystkie zgody." else info){btn.isEnabled=true}
    }

    private fun grantPage(entry:Grant61,current:Grant61?){
        page(entry.label)
        val external=entry.pkg !in Apps60.packages.values
        val info="Tylko fikcyjne dane, bez logowania. Nazwę aplikacji i teksty z jej okna otrzyma $processor. " +
            "Nawigacja pozwala przewijać i naciskać, a za potwierdzeniem zmieniać suwak. " +
            (if(entry.network)"Aplikacja może łączyć się z internetem. Mila nie prześle obrazu ani nie wpisze tekstu. "
                else "Dostęp do obrazu pozwala przesłać zdjęcie okna tej usłudze. Maskowanie nie rozpozna każdej poufnej treści. ") +
            (if(external)"Automatyczne karty pozwalają zmieniać rozpoznane zakładki bez pytania. Włączaj je tylko w zaufanej aplikacji." else "")
        label(info)
        label(entry.pkg)
        fun select(mode:Access61?,autoTabs:Boolean=false){
            if(Registry61.change(this,entry,mode,autoTabs))visionSettings()
            else integrations("Nie włączyłam dostępu. Sprawdź aplikację i limit ośmiu zgód.")
        }
        if(current!=null)option("Cofnij dostęp",true){select(null)}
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
        if(!entry.network){
            access("Nawigacja i obraz okna",Access61.VISUAL)
            if(external)access("Nawigacja, automatyczne karty i obraz",Access61.VISUAL,true)
        }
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
        val mail=if(IntegrationHub50.status(this).gmailVoicePeriod)
            "Do końca stycznia 2027 roku wyszukiwana fraza z rozmowy może trafić do Gmaila."
            else "Gmail jest dostępny tylko z panelu."
        val text="Pytanie, kontekst i nazwy dostępnych funkcji otrzyma $processor. Przy Scribe głos trafia do ElevenLabs. $mail Odczyty telefonu i treść wiadomości czytam lokalnie na głos po odblokowaniu. Uważaj na osoby w pobliżu. Filtr treści powiadomień jest niedoskonały. Sterowanie Pracownią wymaga osobnej zgody."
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
        option("Powrót"){home()}
    }
    private fun agenda(){
        page("Kalendarz telefonu")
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
        if(!reminder && checkSelfPermission(Manifest.permission.WRITE_CALENDAR)==PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED) {
            option("Potwierdzam zapis w kalendarzu Mili",true) {
                if(current!=epoch || android.os.SystemClock.elapsedRealtime()-start !in 600L..120000L){
                    home();message("Potwierdzenie wygasło.");return@option
                }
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
        option(if(reminder)"Potwierdzam przypomnienie" else "Otwórz edytor kalendarza",true){
            if(current!=epoch || android.os.SystemClock.elapsedRealtime()-start !in 600L..120000L ||
                zone!=java.time.ZoneId.systemDefault() || !at.isAfter(LocalDateTime.now())) {
                home();message("Potwierdzenie wygasło. Spróbuj ponownie.")
            } else {
                home()
                if(reminder)message(Day48.reminder(this,t.value,at))
                else runCatching{startActivity(Day48.event(this,t.value,at))}
                    .onFailure{message("Nie udało się otworzyć kalendarza. Niczego nie zapisałam.")}
            }
        }
        message(text)
    }
    private fun disconnectMail() {
        stop()
        DailyAccess.disconnect()
        integrations("Odłączyłam Gmail w aplikacji. Zgodę Google możesz cofnąć na swoim koncie.")
    }

    private fun mailbox(){
        page("Gmail • tylko testy")
        if(!DailyAccess.connected()){
            val info="Użyj tylko testowej skrzynki. Uprawnienie Google gmail.readonly pozwala odczytać całą pocztę i ustawienia Gmaila. "+
                "Mila sprawdza adres konta i sama ogranicza odczyt do tematów ze słowem AccessOS. "+
                "Pokazuje do pięciu wyników i czyta do pięciu wiadomości w wątku. Google otrzymuje wpisaną frazę wyszukiwania. "+
                "Mila czyta treść lokalnie, nie zapisuje wiadomości i nie wysyła odpowiedzi. Sesja w aplikacji trwa do piętnastu minut. "+
                "Dane z Gmaila wykorzystujemy zgodnie z zasadami Google dotyczącymi danych użytkownika, w tym ograniczeniem celu użycia, czyli Limited Use."
            label(info)
            option("Połącz testowy Gmail",true){authorize()}
            option("Powtórz zasady korzystania z Gmaila"){readInfo(info)}
            option("Zasady Google w przeglądarce"){
                openSettings(Intent(Intent.ACTION_VIEW,"https://developers.google.com/terms/api-services-user-data-policy".toUri()),
                    "Nie udało się otworzyć zasad Google. Wróć i spróbuj ponownie.")
            }
            readInfo(info)
        } else {
            label("Wpisz słowa lub adres bez operatorów wyszukiwania. Puste pole oznacza odebrane.")
            val query=input("Słowa lub adres e-mail")
            option("Wyszukaj wiadomości",true){
                val request=mailRequest50("search","0",query.text.toString())
                if(request!=null) read(request) else message("Wpisz słowa lub adres bez operatorów.")
            }
            label("Podaj numer od 1 do 5. Zero albo puste pole wybiera poprzednią wiadomość lub pierwszy wynik. Przed odczytem wątku wyszukaj lub otwórz wiadomość.")
            val index=input("Numer na liście od 0 do 5",1).apply{inputType=android.text.InputType.TYPE_CLASS_NUMBER}
            val phrase=input("Szukany fragment lub mój tekst")
            for((name,caption) in listOf("read" to "Przeczytaj wiadomość","thread" to "Przeczytaj wątek",
                "find" to "Znajdź fragment","draft" to "Odczytaj mój tekst")) {
                option(caption) {
                    val request=mailRequest50(name,index.text.toString(),phrase.text.toString())
                    when {
                        request!=null -> read(request)
                        name=="draft" && phrase.text.isBlank() -> message("Najpierw wpisz własny tekst.")
                        name=="find" && phrase.text.isBlank() -> message("Wpisz fragment, który mam znaleźć.")
                        else -> message("Sprawdź numer od zera do pięciu i wpisany tekst.")
                    }
                }
            }
            option("Odłącz Gmail w aplikacji"){disconnectMail()}
        }
        option("Centrum integracji"){integrations()}
        option("Powrót"){home()}
    }
    private fun authorize() {
        stop()
        oauth=true
        val n=epoch
        val req=AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(scope))).build()
        Identity.getAuthorizationClient(this).authorize(req)
            .addOnSuccessListener(this){ result->
                if(n!=epoch || !active)return@addOnSuccessListener
                if(result.hasResolution())runCatching {
                    startIntentSenderForResult(checkNotNull(result.pendingIntent).intentSender,48,null,0,0,0)
                }.onFailure{failed()}
                else receive(result)
            }.addOnFailureListener(this){if(n==epoch)failed()}
    }
    private fun failed(){
        oauth=false;pending=null
        if(active)message("Nie połączyłam Gmaila. Sprawdź konto testowe i usługi Google Play.")
    }
    @Deprecated("Android result callback")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==48 && oauth){
            if(resultCode!=RESULT_OK || data==null) {failed();status.text="Nie udzielono dostępu do Gmaila.";return}
            runCatching { receive(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data)) }
                .onFailure{failed()}
        }
    }
    private fun receive(result:AuthorizationResult){
        oauth=false
        val token=result.accessToken
        if(token.isNullOrBlank() || scope !in result.grantedScopes)return failed()
        if(active)authorizeResult(token) else pending=token
    }
    private fun authorizeResult(token:String){
        stop()
        val n=epoch
        val call=DailyAccess.profile(token)
        auth=call
        status.text="Sprawdzam konto testowe"
        thread(isDaemon=true){
            val ok=runCatching{call.execute().use { r->
                r.isSuccessful && DailyAccess.verifyProfile(r.peekBody(2048).string())
            }}.getOrDefault(false)
            runOnUiThread{
                if(!active || epoch!=n || !dailyUnlocked())return@runOnUiThread
                auth=null
                if(ok){DailyAccess.connect(token);mailbox();message("Testowy Gmail połączony. Możesz wyszukać pocztę.")}
                else {DailyAccess.disconnect();message("Nie potwierdziłam konta testowego. Poczta nie została pobrana.")}
            }
        }
    }
    private fun read(raw:String){
        val task=runCatching { DailyTask.parse(raw) }.getOrNull() ?: return message("Sprawdź numer lub frazę.")
        stop()
        val n=epoch
        val mail=if(task.kind=="mail") DailyAccess.mailbox() else null
        processing=mail!=null
        status.text="Sprawdzam"
        thread(isDaemon=true){
            val result=runCatching{readDaily(this,task,mail)}.getOrDefault("Nie udało się odczytać danych.")
            runOnUiThread{
                if(epoch!=n || !active || !dailyUnlocked())return@runOnUiThread
                processing=false
                page("Odczyt na telefonie")
                chunks=privateChunks(result)
                // Keep controls above long messages.

                option("Pauza"){epoch++;voice.stop();status.text="Wstrzymano"}
                option("Wznów od przerwanego zdania"){epoch++;voice.stop();play(epoch)}
                option("Powtórz od początku"){epoch++;voice.stop();next=0;play(epoch)}
                option("Wróć do spraw"){home()}
                if(mail!=null)option("Wróć do poczty"){mailbox()}
                label(result)
                play(epoch)
            }
        }
    }
    private fun play(n:Long){
        if(!active || n!=epoch || !dailyUnlocked())return
        if(next>=chunks.size){status.text="Koniec odczytu";return}
        status.text="Odczytuję lokalnie"
        voice.say(chunks[next],1f,{}){ok->
            if(active && n==epoch && ok){next++;play(n)}
        }
    }
}