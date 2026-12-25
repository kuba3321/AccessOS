package pl.accessos

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.*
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
        setOnClickListener { if(active && dailyUnlocked()) run() else finish() }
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
        root.addView(type("Moje sprawy",26,strong=true).apply{isAccessibilityHeading=true},-1,-2)
        status=type("Wybierz, co mam sprawdzić.",17,Ice.quiet).apply{
            setPadding(0,ice(12),0,ice(15))
            maxLines=4
            isSaveEnabled=false
            accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        root.addView(status,-1,-2)
        body=column()
        scroll=ScrollView(this).apply{addView(body)}
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        root.addView(button("Stop i powrót") { stop();finish() }.apply {
            setTextColor(Ice.ink);background=touch(Ice.warm,18)
        },-1,-2)
        setContentView(root)
        oauth=savedInstanceState?.getBoolean("oauth")==true
        home()
    }
    override fun onSaveInstanceState(outState:Bundle) {
        outState.putBoolean("oauth",oauth)
        super.onSaveInstanceState(outState)
    }
    override fun onResume() {
        super.onResume()
        if(!dailyUnlocked())return finish()
        active=true
        voice.onRouteLost={ stop();finish() }
        val value=if(oauth)null else pending
        pending=null
        if(value!=null)authorizeResult(value)
        else if(intent.hasExtra("proposal")) {
            val data=intent.getStringExtra("proposal").orEmpty()
            intent.removeExtra("proposal")
            runCatching { review(DailyTask.parse(data)) }.onFailure { message("Sprawdź tytuł, datę i godzinę.") }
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
        page("Odczyty zostają na telefonie.")
        option("Co mnie ominęło?",true){ read("notice|all") }
        option("Powiadomienia i połączenia"){ notifications() }
        option("Plan dnia i wydarzenia"){ agenda() }
        option("Nowe przypomnienie"){ editor("reminder") }
        option("Gmail testowy"){ mailbox() }
        option("Sprawy w rozmowie z Milą"){ voiceSettings() }
    }
    private fun voiceSettings(){
        page("Rozmowa online")
        val enabled=DailyAccess.allowsVoice(this)
        val text="Pytanie i historia trafiają do Qwena. Przy Scribe głos trafia do ElevenLabs. Wyszukiwana fraza z rozmowy może trafić do Gmaila. Odczyty telefonu i treść wiadomości czytam lokalnie na głos po odblokowaniu. Uważaj na osoby w pobliżu. Filtr treści powiadomień jest niedoskonały."
        label(text)
        option(if(enabled)"Wyłącz sprawy w rozmowie" else "Włącz sprawy w rozmowie",true){
            DailyAccess.setVoice(this,!enabled)
            home();message(if(enabled)"Wyłączyłam dostęp w rozmowie." else "Możesz teraz zapytać Milę o swoje sprawy.")
        }
        option("Powrót"){home()}
        message(text)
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
    private fun mailbox(){
        page("Gmail • tylko testy")
        if(!DailyAccess.connected()){
            val info="Użyj tylko testowej skrzynki. Google udzieli dostępu tylko do odczytu. Mila sprawdzi konto i wyszuka wiadomości z AccessOS w temacie. Nie zapisuje wiadomości ani nie wysyła odpowiedzi. Połączenie w aplikacji trwa do piętnastu minut."
            label(info)
            option("Połącz testowy Gmail",true){authorize()}
            message(info)
        } else {
            val query=input("Szukaj w Gmailu")
            option("Wyszukaj wiadomości",true){read("mail|search|0|"+query.text.trim())}
            val index=input("Numer na liście od 1 do 5",1).apply{inputType=android.text.InputType.TYPE_CLASS_NUMBER}
            val phrase=input("Fraza lub treść szkicu")
            for((name,caption) in listOf("read" to "Przeczytaj","summary" to "Skróć","deadline" to "Znajdź termin",
                "compare" to "Porównaj","find" to "Znajdź fragment","draft" to "Odczytaj propozycję odpowiedzi")) {
                option(caption) {
                    val q=if(name in setOf("draft","find")) phrase.text.toString().trim() else ""
                    read("mail|"+name+"|"+index.text.toString().ifEmpty{"0"}+"|"+q)
                }
            }
            option("Odłącz Gmail w aplikacji"){DailyAccess.disconnect();home();message("Odłączyłam Gmail. Zgodę Google możesz cofnąć na swoim koncie.")}
        }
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
