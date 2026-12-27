package pl.accessos

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.AudioFocusRequest
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Private editor. No saved drafts, automatic listening or continuation after leaving. */
class MemoryActivity80 : Activity() {
    private val approval=NativeApproval93(this)
    private val identity90=Identity90.lease()
    private val voice by lazy { (application as AccessApp).liveVoice }
    private val ear by lazy { MilaListen(this) }
    private val timer = Handler(Looper.getMainLooper())
    private val dictation = Any()
    private lateinit var panel: ScrollView
    private lateinit var heading: TextView
    private var active = false
    private var pageId = 0L
    private var audioId = 0L
    private var expiresAt = 0L
    // Session-local bookmarks are references only and die on every revision.
    private val recent = ArrayDeque<String>()
    private var seenRevision:String?=null
    private fun mark(entry:Entry80) {
        recent.remove(entry.id)
        recent.addFirst(entry.id)
        if(recent.size>2)recent.removeLast()
    }
    private val closePanel:()->Unit = ::close
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(speechAttributes)
            .setOnAudioFocusChangeListener { if(it<0 && active) close() }.build()
    }
    private val interrupt = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = close()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null || !dailyUnlocked()) return finish()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        volumeControlStream = AudioManager.STREAM_MUSIC
        title = "Pamięć Mili"
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = milaBackground()
            isSaveFromParentEnabled = false
            setOnApplyWindowInsetsListener { _, insets ->
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT >= 30) {
                    val safe = insets.getInsets(WindowInsets.Type.systemBars() or
                        WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                    setPadding(safe.left, safe.top, safe.right, safe.bottom)
                } else setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                insets
            }
        }
        heading = type(title.toString(), 21, strong = true).apply {
            id = View.generateViewId()
            isAccessibilityHeading = true
            gravity = Gravity.START
        }
        val stop = VoiceAction(this, true, true).apply {
            contentDescription = "STOP. Przerwij i zamknij pamięć"
            accessibilityTraversalBefore = heading.id
            setOnClickListener { close() }
        }
        root.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ice(6), ice(8), ice(12), ice(8))
            addView(iconAction(Glyph.BACK, "Wróć do ustawień") { close() })
            addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
            addView(stop)
        }, -1, -2)
        panel = ScrollView(this).apply { isSaveFromParentEnabled = false }
        root.addView(panel, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing || !identity90.current || !dailyUnlocked()) return finish()
        LiveSetup.closeWalk?.invoke()
        LiveSetup.interruptHome?.invoke()
        LiveSetup.closeLive?.invoke()
        LiveSetup.closeLive = closePanel
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(interrupt, filter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(interrupt, filter)
        active = true
        voice.onRouteLost = ::close
        reload()
    }

    override fun onPause() {
        close()
        super.onPause()
    }

    private fun stopAudio() {
        audioId++
        timer.removeCallbacksAndMessages(dictation)
        ear.stop()
        voice.stop()
    }

    private fun close() {
        approval.cancel()
        if (active) {
            active = false
            recent.clear()
            seenRevision=null
            pageId++
            timer.removeCallbacksAndMessages(null)
            if (LiveSetup.closeLive===closePanel) LiveSetup.closeLive=null
            audio.abandonAudioFocusRequest(focus)
            unregisterReceiver(interrupt)
            voice.onRouteLost = null
            stopAudio()
            panel.removeAllViews()
        }
        if (!isFinishing) finish()
    }

    private fun current(id: Long): Boolean {
        if (!active || isFinishing || pageId != id) return false
        if (!identity90.current || !dailyUnlocked() || getSystemService(PowerManager::class.java)?.isInteractive != true ||
            expiresAt != 0L && System.currentTimeMillis() >= expiresAt) {
            close()
            return false
        }
        return true
    }

    private fun page(title: String): MemoryForm80 {
        val id = ++pageId
        stopAudio()
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(panel.windowToken, 0)
        panel.removeAllViews()
        heading.text = title
        panel.scrollTo(0, 0)
        return MemoryForm80(this) {
            current(id).also { if (it) stopAudio() }
        }.also { panel.addView(it, -1, -2) }
    }

    private fun reload() {
        val proposed = intent.getStringExtra("review81")
        val lookup = intent.getStringExtra("lookup81")
        intent.removeExtra("review81")
        intent.removeExtra("lookup81")
        page("Pamięć Mili").label("Sprawdzam pamięć na telefonie.")
        val id = pageId
        Memory80.load(this) { result ->
            if (!current(id)) return@load
            val state = result.getOrNull() ?: return@load unavailable()
            when {
                proposed == null && lookup == null -> home(state)
                !state.personal -> home(state, "Pamięć osobista jest wyłączona.")
                proposed != null && lookup != null -> home(state, "Wybierz jedną czynność w pamięci Mili.")
                else -> {
                    if (!watchExpiry(state)) return@load
                    if (proposed != null) {
                        val change = runCatching { Proposals81.take(proposed, state) }.getOrNull()
                        if (change == null) home(state, "Propozycja wygasła. Niczego nie zmieniłam.")
                        else reviewEntry(state, change)
                    } else if (lookup != null) {
                        val request=Proposals81.lookup(lookup,state)
                        results(state, modelRequest=true) { request?.results(state,System.currentTimeMillis()) }
                    }
                }
            }
        }
    }

    private fun unavailable() {
        with(page("Pamięć Mili")) {
            label("Nie udało się otworzyć pamięci. Spróbuj ponownie. Wyczyszczenie usunie wszystkie wpisy z telefonu.")
            action("Spróbuj ponownie", primary = true, run = ::reload)
            action("Wyczyść pamięć", danger = true) { wipe(null) }
        }
    }

    private fun watchExpiry(state: Snapshot80): Boolean {
        if(seenRevision!=state.revision || !state.personal) recent.clear()
        seenRevision=state.revision
        val now = System.currentTimeMillis()
        expiresAt = (state.entries.map { it.expiresAt }+Cases83.read(state.cases,now).map{it.expires})
            .filter { it > 0L }.minOrNull() ?: 0L
        timer.removeCallbacksAndMessages(null)
        if (!current(pageId)) return false
        if (expiresAt > 0L) timer.postDelayed(::close, expiresAt - now)
        return true
    }

    private fun home(state: Snapshot80, notice: String = "") {
        if (!watchExpiry(state)) return
        val ui = page("Pamięć Mili")
        val entries = state.entries
        val personal = if (state.personal) "Pamięć osobista włączona. Aktywne wpisy: ${entries.size}."
            else "Pamięć osobista wyłączona. Zapis i odczyt są wstrzymane."
        val learning = if (state.learning) "Uczenie aplikacji włączone. Liczba wybranych zakresów ${state.paths.size}."
            else "Uczenie aplikacji wyłączone."
        with(ui) {
            if (notice.isNotBlank()) label(notice).accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            label(personal, true)
            label("Wpisy zostają na telefonie. Mila nie zapisuje rozmów.")
            action("Odsłuchaj stan pamięci") { speak("$personal $learning", state.rate, state) }
            if (state.personal) {
                action("Szukaj w pamięci", primary = true) { search(state) }
                recent.forEach { id ->
                    state.entries.singleOrNull { it.id==id }?.let { entry ->
                        action("Wróć do wpisu. ${entry.name}") { list(state,listOf(entry),true) }
                    }
                }
                action("Dodaj wpis") {
                    val form = page("Rodzaj wpisu")
                    kinds81.forEach { (kind, label) ->
                        form.action(label) { edit(state, Entry80(name = "", kind = kind)) }
                    }
                    form.action("Anuluj", run = ::reload)
                }
                action("Przejrzyj wpisy. Liczba wpisów ${entries.size}") { list(state, entries) }
                action("Tempo odczytu. ${rateName(state.rate)}") { rate(state) }
                action("Sprawy i postęp odczytów"){cases83(state)}
                MemoryLaunch81.offer(this@MemoryActivity80, ui, state, ::close)
            }
            action(if (state.personal) "Wyłącz pamięć osobistą" else "Włącz pamięć osobistą", !state.personal) {
                val info = if (state.personal) "Wstrzymam zapis i odczyt. Wpisy i wybrane tempo pozostaną na telefonie."
                    else "Włączę zapis zatwierdzonych wpisów na tym telefonie oraz odczyt wpisów i tempa."
                review(state, Edit80.Personal(!state.personal), info)
            }
            label("Jedna rozmowa", true)
            label("Mila pominie trwałą pamięć. Nadal obowiązują ustawienia połączenia i rozpoznawania mowy.")
            action("Rozmowa bez pamięci") {
                startActivity(Intent(this@MemoryActivity80, MilaFrontActivity::class.java).putExtra("noMemory80", true))
                close()
            }
            label("Uczenie aplikacji", true)
            label("$learning Osobno wybierasz aplikacje. Zapisuję układ kontrolek i sprawdzone przejścia, bez zdjęć ani treści ekranów.")
            if(state.learning) action("Poznawanie aplikacji") { learning82(state) }
            action(if (state.learning) "Wstrzymaj naukę" else "Włącz uczenie aplikacji") {
                val info = if (state.learning) "Zatrzymam naukę i używanie doświadczeń. Zachowam zapisane drogi i wybór aplikacji."
                    else "Włączę lokalne uczenie tylko podczas Twoich zadań w osobno wybranych aplikacjach. Wznowię użycie zachowanych zgód."
                review(state, Edit80.Learning(!state.learning), info)
            }
            label("Usuwanie danych", true)
            action("Usuń wszystkie zapisane sprawy",danger=true) {
                review(state,Edit80.ClearCases,"Usunę wszystkie opisy spraw i zapamiętany postęp. Inne wpisy pozostaną.")
            }
            action("Usuń naukę i zgody aplikacji",danger=true) {
                review(state,Edit80.ClearPaths,"Usunę lokalną wiedzę o aplikacjach i zgodę na naukę dla każdej z nich. Uprawnieniami do sterowania zarządzasz osobno.")
            }
            action("Wyczyść całą pamięć Mili", danger = true) { wipe(state) }
        }
        if (notice.isNotEmpty()) speak(notice, state.rate)
    }

    private fun learning82(s:Snapshot80) {
        if(!watchExpiry(s) || !s.learning)return
        val ui=page("Poznawanie aplikacji")
        val profile=runCatching{MilaVault.read(this)}.getOrNull()
        val grants=if(profile==null || !Apps60.consented(this))emptyList() else
            Registry61.grants(this).values.filter{ PublicLearning94.eligible(it) }.sortedBy{it.label}
        val notice="W aplikacjach bez sieci uczę się podczas zadań. W aplikacjach z internetem tylko na Twoje polecenie w pilocie bez kont. Zmiana podpisu, wersji lub dostępu odcina wcześniejszy zapis."
        ui.label(notice)
        ui.action("Odsłuchaj zasady"){ speak(notice,s.rate,s) }
        if(grants.isEmpty())ui.label("Po sparowaniu testowym wybierz dostęp do nawigacji w integracjach.")
        ui.label("Potwierdzone etapy procedur na telefonie: "+Routine83.count(s.routines,System.currentTimeMillis()))
        val present=mutableSetOf<String>()
        grants.forEach { g->
            val key=runCatching{
                MilaVault.prepare82(this)
                Registry61.prepare82(this,g)
                key82(this,g)
            }.getOrNull()?:return@forEach
            present+=key
            val bytes=s.paths[key]
            if(bytes==null){
                ui.action((if(g.network)"Nauka bez konta w aplikacji z internetem. " else "Pozwól na naukę. ")+g.label){
                    if(key82(this,g)!=key)return@action reload()
                    review(s,Edit80.Allow(key,true),"Włączę naukę w aplikacji "+g.label+
                        (if(g.network)". Wyłącznie dla publicznych widoków bez logowania. Aplikacja może połączyć się z siecią. Każde poznawanie uruchamiasz osobno." else "")+
                        ". Doświadczenia zostają na telefonie. Nie zapisuję treści, haseł ani obrazów. Możesz w każdej chwili usunąć naukę.")
                }
            }else{
                val count=Paths82.count(bytes)
                val report=g.label+". Zapamiętane przejścia i próby: "+count+". Wskazówki wymagają potwierdzenia w różnych zadaniach."
                ui.label(report,true)
                ui.action("Odsłuchaj stan. "+g.label){ speak(report,s.rate,s) }
                if(profile?.supports81==true && profile.selectiveContext && profile.orchestration71) {
                    if(g.autoTabs || g.pkg in Apps60.packages.values)
                        ui.action("Poznaj karty. "+g.label){ visit82(s,g,key,explore=true) }
                    if(profile.access96==Access96.DEV && PublicLearning94.extendedTabs(g))
                        ui.action("Poznaj więcej kart, do jedenastu przejść. "+g.label){
                            visit82(s,g,key,explore=true,extended=true)
                        }
                    if(profile.access96==Access96.DEV && PublicLearning94.extendedTabs(g))
                        ui.action("Poznaj karty i listy. "+g.label){
                            visit82(s,g,key,explore=true,extended=true,discover105=true)
                        }
                    ui.action("Sprawdź przewijanie listy. "+g.label){ visit82(s,g,key,explore=true,listOnly=true) }
                    if(!g.network && count>0 && profile.paths82)ui.action("Rozmowa z podpowiedziami. "+g.label){ visit82(s,g,key) }
                }
                if(!g.network && profile?.paths82!=true)ui.label("Podpowiedzi wymagają parowania z serwerem obsługującym drogi. Nauka działa lokalnie.")
                ui.action("Cofnij naukę i usuń drogi. "+g.label,danger=true) {
                    review(s,Edit80.Allow(key,false),"Usunę wiedzę o aplikacji "+g.label+" i wszystkie wspólne procedury. Nie zmienię dostępu do sterowania.")
                }
            }
        }
        (s.paths.keys-present).forEachIndexed{i,key->
            ui.action("Usuń nieaktualny zakres numer "+(i+1),danger=true){
                review(s,Edit80.Allow(key,false),"Dawna wersja, dostęp lub profil. Usunę ten zakres i wspólne procedury.")
            }
        }
        ui.action("Wróć do pamięci",run=::reload)
    }

    private fun visit82(s:Snapshot80,g:Grant61,key:String,explore:Boolean=false,listOnly:Boolean=false,extended:Boolean=false,discover105:Boolean=false){
        val visit=Visit82(g,key,Memory80.epoch,s.revision,explore,listOnly,extended,discover105)
        if(!visit.valid(this) || key !in s.paths)return reload()
        val ui=page(g.label)
        val msg=if(discover105)
            "Poproś o otwarcie aplikacji "+g.label+". Podczas tej wizyty wykonam do jedenastu przejść. "+
            "Sprawdzę dozwolone karty i przewinę każdą listę raz w dół. Spróbuję wrócić na pierwszą kartę, a na liście bez kart do poprzedniego widoku. "+
            "Pozycja listy może się zmienić. Przeczytam wynik na telefonie. Nie zapisuję treści ani zdjęć. Stop natychmiast kończy poznawanie."
        else if(listOnly || g.network)
            "Poproś o otwarcie aplikacji "+g.label+". "+
            (if(listOnly)"Spróbuję raz przewinąć bezpieczną listę w dół. " else "Sprawdzę do czterech przejść między kartami. ")+
            (if(g.network)"Tylko w środowisku testowym bez kont. Aplikacja może pobrać dane z sieci. " else "")+
            "Na telefonie sprawdzę wynik. Zapamiętuję tylko układ i potwierdzone ruchy. Zostawię ostatni ekran. STOP kończy próbę."
        else if(extended)
            "Poproś o otwarcie aplikacji "+g.label+". Tylko podczas tej wizyty sprawdzę do jedenastu przejść między widocznymi kartami. "+
            "Mogę skończyć wcześniej, jeśli zabraknie czasu lub nie potwierdzę zmiany. "+
            "Sprawdzam ekran na telefonie. Nie zapisuję treści ani obrazów. Zostawię ostatnią kartę. Stop przerywa poznawanie."
        else if(explore)
            "Poproś o otwarcie aplikacji "+g.label+". Sprawdzę do czterech przejść między jej bezpiecznymi kartami i przeczytam ich nazwy. "+
            "Po otwarciu analizuję ekran na telefonie. Nie wypełniam pól. Stop przerywa poznawanie."
        else "Tylko w tym zadaniu model może otrzymać informację, który z dostępnych ruchów wcześniej pomagał albo zawodził. "+
            "Nie wyślę zapisanych tras ani danych pamięci osobistej. Nadal obowiązuje zgoda na bieżący ekran."
        ui.label(msg)
        val accept=ui.action("Zgadzam się na jedno zadanie",primary=true){
            if(!visit.valid(this))return@action reload()
            startActivity(Visit82.route(this,visit))
            close()
        }
        fun read(){
            accept.isEnabled=false
            speak(msg,s.rate,s){accept.isEnabled=visit.valid(this)}
        }
        ui.action("Odsłuchaj ponownie",run=::read)
        ui.action("Anuluj",run=::reload)
        read()
    }

    private fun cases83(state:Snapshot80){
        if(!watchExpiry(state) || !state.personal)return
        val now=System.currentTimeMillis()
        val entries=Cases83.read(state.cases,now)
        val ui=page("Sprawy i postęp")
        val profile=runCatching{MilaVault.read(this)}.getOrNull()
        if(profile!=null)runCatching { MilaVault.prepare82(this) }
        val origin=MilaVault.generation82(this)
        val paired=profile?.supports81==true && profile.selectiveContext && profile.orchestration71 && origin!=null
        val keys=if(!paired || !Apps60.consented(this))emptyMap() else
            Registry61.grants(this).values.mapNotNull { g-> scope83(this,g)?.let{it to g.label} }.toMap()
        val info="Opis zadania i stan jego odczytów pozostają na telefonie przez siedem dni od rozpoczęcia. "+
            "Po powrocie możesz odsłuchać postęp. Nowa prośba wymaga ponownego sprawdzenia. Liczba spraw: "+entries.size+"."
        ui.label(info)
        ui.action("Odsłuchaj zasady i liczbę spraw"){speak(info,state.rate,state)}
        if(paired && entries.size<Cases83.LIMIT)ui.action("Zacznij odczyt z zapisem postępu",true){newCase83(state,null)}
        if(!paired)ui.label("Do nowej sprawy potrzebne jest parowanie deweloperskie i dostęp do aplikacji.")
        if(entries.size>=Cases83.LIMIT)ui.label("Masz już ${Cases83.LIMIT} spraw. Przed kolejnym zapisem usuń wybraną sprawę.")
        entries.asReversed().forEachIndexed{i,item->
            val present=item.scopes.all{it in keys}
            val label="Sprawa "+(i+1)+", "+memoryDate80(item.created)+". "+if(present)item.title else "Niedostępny zakres"
            ui.label(label,true)
            if(present){
                val status=item.scopes.mapIndexed{n,k->
                    val done=item.completed and (1 shl n)!=0
                    "Etap "+(n+1)+", "+keys.getValue(k)+if(done)" odczytano." else " brak potwierdzenia."
                }.joinToString(" ")
                val history=label+". "+status+" To wcześniejsze odczyty. Aktualny stan wymaga sprawdzenia. Opis wygaśnie "+memoryDate80(item.expires)+"."
                ui.label(history)
                ui.action("Przypomnij postęp. "+label){speak(history,state.rate,state)}
                if(item.uncertain && entries.size<Cases83.LIMIT)ui.action("Nowy odczyt pozostałej części. "+label){newCase83(state,item)}
            }else ui.label("Sprawdź połączenie, wersję aplikacji i jej uprawnienia. Dawne zgody nie pozwalają na wznowienie.")
            ui.action("Usuń sprawę. "+label,danger=true) {
                val data=Cases83.remove(state.cases,item.id,System.currentTimeMillis())
                review(state,Edit80.Cases(data),"Usunę opis i postęp sprawy. "+label+".")
            }
        }
        ui.action("Wróć do pamięci",run=::reload)
    }
    private fun newCase83(s:Snapshot80,previous:Case83?){
        val ui=page("Nowa sprawa")
        ui.label("Podaj krótką nazwę tylko do odsłuchu na telefonie. Nie podawaj haseł ani danych osobistych.")
        val title=ui.field("Nazwa sprawy","",64,::dictate)
        val epoch=Memory80.epoch
        val owner=MilaVault.generation82(this)?:return reload()
        ui.action("Sprawdź nazwę i zakres",true){
            val name=title.text.toString().trim()
            if(!Cases83.validTitle(name)) {
                title.error="Użyj krótkiej nazwy bez kodów i sekretów."
                speak("Zmień nazwę. Pomiń kody, sekrety i dane osobiste.",1f)
                return@action
            }
            val limits=previous?.let{case->case.scopes.filterIndexed { i,_ -> case.completed and (1 shl i)==0 }.toSet()}
            val note=Note83(name,s.revision,epoch,owner,limits)
            if(note.tools(this).isEmpty())return@action home(s,"Potrzebuję usługi sterowania i dostępu do aplikacji bez internetu.")
            val review=page("Sprawdź sprawę")
            val msg="Zapiszę nazwę "+name+" i postęp odczytów na siedem dni, gdy rozpoznam zadanie w aplikacji. "+
                (if(previous==null)"" else "Podaj tylko pozostały cel. Zachowam poprzednią sprawę osobno. ")+
                "To nowa prośba i osobny koszt. Podaj ją po otwarciu rozmowy. Nie wyślę zapisanej nazwy ani wcześniejszych wyników."
            review.label(msg)
            val accept=review.action("Zatwierdzam nazwę i nową prośbę",true){
                if(!note.current(this) || note.tools(this).isEmpty())reload()
                else { startActivity(Note83.route(this,note)); close() }
            }
            fun listen(){
                accept.isEnabled=false
                speak(msg,s.rate,s){accept.isEnabled=note.current(this)}
            }
            review.action("Odsłuchaj ponownie",run=::listen)
            review.action("Anuluj",run=::reload)
            listen()
        }
        ui.action("Anuluj",run=::reload)
    }

    private fun rateName(value: Float) = when (value) {
        0.85f -> "Wolniej o 15 procent"
        1.15f -> "Szybciej o 15 procent"
        else -> "Standardowe"
    }

    private fun contextChoice(state:Snapshot80,entry:Entry80?=null) {
        val ui=page("Jedna prośba o wybrany kontekst")
        val n=pageId
        val epoch=Memory80.epoch
        val profile=runCatching { MilaVault.read(this) }.getOrNull()
        if(profile==null || !profile.context93 || !profile.selectiveContext || !profile.orchestration71 || !profile.supports81) {
            val text="Ta funkcja wymaga nowego parowania ze zgodnym serwerem. Wpisy działają lokalnie."
            ui.label(text)
            ui.action("Wróć do pamięci",run=::reload)
            return speak(text,1f)
        }
        val selection=if(entry==null)"preferowane tempo. "+rateName(state.rate)
            else "wyłącznie rodzaj wpisu. "+kinds81.getValue(entry.kind)
        val message="Odbiorca. "+profile.processor.display+". Wyślę treść jednego pytania oraz "+selection+
            ". Bez historii, nazw i treści zapisanych wpisów. Nie wypowiadaj prywatnych danych."+
            (if(profile.scribe)" Nagranie pytania otrzyma także ElevenLabs Scribe." else " Rozpoznawanie na telefonie.")+
            " Odpowiedź przeczytam lokalnie."
        ui.label(message)
        val go=ui.action("Zgadzam się na jedną prośbę",true) {
            if(!current(n) || !profile.identity90.current || epoch!=Memory80.epoch)return@action close()
            val now=android.os.SystemClock.elapsedRealtime()
            val pick=if(entry==null)Selection93.rate(state.rate,now) else Selection93.entry(entry,now)
            runCatching { startActivity(MemoryLaunch81.selected(this,state,pick,profile)) }
                .onFailure { return@action reload() }
            close()
        }
        fun explain(){
            go.isEnabled=false
            speak(message,state.rate,state){go.isEnabled=current(n) && epoch==Memory80.epoch}
        }
        ui.action("Odsłuchaj ponownie",run=::explain)
        ui.action("Anuluj",run=::reload)
        explain()
    }

    private fun rate(state: Snapshot80) {
        with(page("Tempo odczytu")) {
            label("Lokalny głos Mili. Obecne tempo. ${rateName(state.rate)}.")
            action("Dostosuj wypowiedź AI do mojego tempa jeden raz"){ contextChoice(state) }
            for (value in listOf(0.85f, 1f, 1.15f)) {
                action("Ustaw tempo. ${rateName(value)}") {
                    commit(state, Edit80.Rate(value), "Ustawiłam tempo. ${rateName(value)}.")
                }
            }
            action("Anuluj", run = ::reload)
        }
    }

    private fun search(state: Snapshot80) {
        page("Szukaj w pamięci").search(::dictate, { kind, terms, related ->
            results(state) { Entity81.find(state, kind, terms, related, System.currentTimeMillis()) }
        }, ::reload)
    }

    private fun results(state: Snapshot80, modelRequest:Boolean=false, find: () -> List<Entry80>?) {
        page("Szukam na telefonie")
        val n=pageId
        val epoch=Memory80.epoch
        kotlin.concurrent.thread(isDaemon=true){
            val result=runCatching { find() }
            runOnUiThread {
                if(current(n) && Memory80.epoch==epoch)showFound(state,modelRequest,result)
                else if(current(n))reload()
            }
        }
    }

    private fun showFound(state:Snapshot80,modelRequest:Boolean,result:Result<List<Entry80>?>) {
        fun report(message: String) {
            val form = page("Wyniki")
            form.label(message)
            form.action("Szukaj ponownie", primary = true) { search(state) }
            form.action("Wróć do pamięci", run = ::reload)
            speak(message, state.rate, state)
        }
        val found = result.getOrElse { error ->
            return report(when (error) {
                is Ambiguous81 -> "Nazwa pasuje do kilku wpisów. Podaj dokładniejsze powiązanie."
                is Expired81 -> "Wpis wygasł. Wyszukaj inny wpis."
                is Conflict81 -> "Wpisy zawierają sprzeczne informacje. Sprawdź je w pamięci."
                else -> "Nie mogę sprawdzić wpisu. Spróbuj ponownie."
            })
        }
        if (found == null || !state.entries.containsAll(found)) return report("Wyszukiwanie wygasło.")
        if (found.isEmpty()) return report("Nie znalazłam pasującego wpisu.")
        if (modelRequest && found.size==1) {
            val entry=found.single()
            val prompt="Czy odczytać ten wpis? ${kinds81.getValue(entry.kind)}. ${entry.name}."
            with(page("Znaleziony wpis")) {
                label(prompt)
                action("Odczytaj wpis", primary=true) { list(state,found,true) }
                action("Inne wyszukiwanie") { search(state) }
                action("Anuluj",run=::reload)
            }
            speak(prompt,state.rate,state)
        } else list(state, found, true)
    }

    private fun list(state: Snapshot80, entries: List<Entry80>, results: Boolean = false, offset:Int=0) {
        val portion=entries.drop(offset).take(12)
        with(page(if (results) "Wyniki" else "Twoje wpisy")) {
            if (entries.isEmpty()) label("Brak aktywnych wpisów.")
            if (results && entries.size > 1) {
                val count = "Liczba pasujących wpisów. ${entries.size}. Wybierz wpis do odczytu."
                label(count)
                portion.forEachIndexed { index, entry ->
                    action("${offset + index + 1}. ${entry.choice81(state.entries)}") { list(state, listOf(entry), true) }
                }
                speak(count, state.rate, state)
            } else portion.forEachIndexed { index, entry ->
                val title = "${offset + index + 1}. ${entry.name}"
                val facts = "${entry.description81(state.entries)} Wpis zatwierdzony na tym telefonie. Ostatnia zmiana ${memoryDate80(entry.changedAt)}."
                label(title, true)
                label(facts)
                fun read() {
                    mark(entry)
                    speak(facts, state.rate, state)
                }
                action("Odsłuchaj wpis $title",run=::read)
                if (results) {
                    action("Skąd pochodzi ta informacja?") {
                        speak("To wpis zatwierdzony na tym telefonie. Ostatnia zmiana ${memoryDate80(entry.changedAt)}. " +
                            "Mila nie sprawdzała teraz stanu urządzenia ani aplikacji.",state.rate,state)
                    }
                }
                action("Udostępnij AI sam rodzaj wpisu $title jeden raz"){contextChoice(state,entry)}
                action("Popraw wpis $title") { edit(state, entry) }
                action("Usuń wpis $title", danger = true) { reviewEntry(state, Edit80.Remove(entry.id)) }
                if (results) read()
            }
            if(offset>0)action("Wcześniejsze wpisy") { list(state,entries,results,offset-12) }
            if(offset+12<entries.size)action("Następne wpisy") { list(state,entries,results,offset+12) }
            if (results) {
                val last=recent.firstOrNull { id-> entries.none { it.id==id } }
                state.entries.singleOrNull { it.id==last }?.let { other ->
                    action("Wróć do poprzedniego wpisu. ${other.name}") { list(state,listOf(other),true) }
                }
                action("Szukaj ponownie") { search(state) }
            }
            action("Wróć do pamięci", run = ::reload)
        }
    }

    private fun edit(state: Snapshot80, entry: Entry80) {
        val title = if (entry.id.isEmpty()) "Nowy wpis" else "Popraw wpis"
        page("$title. ${kinds81.getValue(entry.kind)}").editor(entry, state.entries, ::dictate,
            { reviewEntry(state, Edit80.Put(it)) }, ::reload)
    }

    private fun reviewEntry(state: Snapshot80, action: Edit80) {
        val message = when (action) {
            is Edit80.Put -> {
                val draft = action.entry
                if (draft.kind !in kinds81) return home(state, "Nieznany rodzaj wpisu. Niczego nie zmieniłam.")
                val prior = state.entries.singleOrNull { it.id == draft.id && it.version == draft.version }
                val intro = when {
                    draft.id.isEmpty() -> "Dodam wpis na tym telefonie."
                    prior != null -> "Zastąpię wpis. ${prior.choice81(state.entries)} Nowa treść."
                    else -> return home(state, "Wpis się zmienił. Sprawdź go ponownie.")
                }
                "$intro ${draft.description81(state.entries)}"
            }
            is Edit80.Remove -> {
                val entry = state.entries.singleOrNull { it.id == action.id }
                    ?: return home(state, "Wpis jest już niedostępny.")
                "Usunę wpis. ${entry.description81(state.entries)} Usunę także jego powiązania."
            }
            else -> return home(state, "Nie mogę potwierdzić tej zmiany.")
        }
        review(state, action, message)
    }

    private fun wipe(state: Snapshot80?) = review(state, Edit80.Wipe,
        "Trwale usunę wszystkie wpisy z pamięci Mili na telefonie. Wyłączę pamięć osobistą i uczenie aplikacji. Przywrócę standardowe tempo. Tej operacji nie da się cofnąć.")

    private fun speak(text: String, rate: Float, state: Snapshot80? = null, done: () -> Unit = {}) {
        stopAudio()
        val id = pageId
        val token = audioId
        if (audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            heading.text = "Odsłuch niedostępny"
            return
        }
        val parts = privateChunks(text)
        var checkedEpoch = -1L
        fun play(index: Int) {
            if (token != audioId || !current(id)) return
            if (index>0 && state!=null && checkedEpoch!=Memory80.epoch) return reload()
            if (index == parts.size) {
                if (index > 0) done()
                return
            }
            fun output() {
                voice.say(parts[index], rate, {}) { ok ->
                    if (token != audioId || !current(id)) return@say
                    if (ok) play(index + 1)
                    else heading.text = "Odsłuch przerwany"
                }
            }
            if (state == null || index>0) output() else Memory80.load(this) { result ->
                if (token != audioId || !current(id)) return@load
                val latest = result.getOrNull()
                if (latest == null) unavailable()
                else if (latest.revision != state.revision) home(latest, "Pamięć się zmieniła. Sprawdź wpisy.")
                else {
                    checkedEpoch=Memory80.epoch
                    output()
                }
            }
        }
        play(0)
    }

    private fun commit(state: Snapshot80?, action: Edit80, notice: String, proof:NativeApproval93.Proof?=null) {
        page("Zmieniam pamięć").label("STOP zamyka ekran. Jeśli zapis już się rozpoczął, sprawdź wynik po ponownym otwarciu.")
        val writing = pageId
        Memory80.edit(this, state?.revision.orEmpty(), action, { current(writing) }, proof) { result ->
            if (!current(writing)) return@edit
            result.fold({ home(it, notice) }, { error ->
                val text = if (error is IllegalArgumentException) "Sprawdź treść, długość i termin wpisu. Nie podawaj danych poufnych."
                    else "Nie mogę potwierdzić zmiany. Sprawdź aktualną pamięć."
                val retry = page("Sprawdź pamięć")
                retry.label(text)
                if (action is Edit80.Put && state != null && error is IllegalArgumentException)
                    retry.action("Popraw wpis") { edit(state, action.entry) }
                retry.action("Odśwież pamięć", run = ::reload)
                speak(text, 1f)
            })
        }
    }

    private fun review(state: Snapshot80?, action: Edit80, message: String) {
        if(action !is Edit80.Put)return reviewed(state,action,message,true)
        page("Sprawdzam wpis na telefonie")
        val n=pageId
        val epoch=Memory80.epoch
        kotlin.concurrent.thread(isDaemon=true){
            val valid=state!=null && runCatching {
                Core80.apply(state,action,System.currentTimeMillis())
            }.isSuccess
            runOnUiThread {
                if(current(n) && Memory80.epoch==epoch)reviewed(state,action,message,valid)
                else if(current(n))reload()
            }
        }
    }

    private fun reviewed(state:Snapshot80?,action:Edit80,message:String,valid:Boolean) {
        if(action is Edit80.Put && !valid) {
            val warning="Sprawdź treść, długość, termin i dostępne miejsce w pamięci. Nie podawaj danych poufnych."
            val retry=page("Nie mogę zapisać wpisu")
            retry.label(warning)
            if(state!=null) retry.action("Popraw wpis") { edit(state,action.entry) }
            retry.action("Anuluj",run=::reload)
            speak(warning,1f)
            return
        }
        val ui = page("Sprawdź zmianę")
        val danger = action==Edit80.ClearCases || action is Edit80.Cases || action is Edit80.Remove || action == Edit80.Wipe || action==Edit80.ClearPaths ||
            action is Edit80.Allow && !action.enabled
        val notice=if(Policy93.fresh(action))message+
            " Po zatwierdzeniu potwierdź usunięcie w oknie Androida. Nie dyktuj kodu." else message
        ui.label(notice)
        val progress = ui.label("Po odsłuchu możesz potwierdzić lub anulować.")
        progress.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        val confirm = ui.action(if (danger) "Potwierdzam usunięcie" else "Potwierdzam zmianę", !danger, danger) {
            if(!Policy93.fresh(action))return@action commit(state,action,if(danger)"Usunięto." else "Zmiana zapisana.")
            page("Potwierdzenie systemowe").label("Zatrzymuję mikrofon Mili. Możesz anulować operację.")
            val id=pageId
            val epoch=Memory80.epoch
            if (LiveSetup.closeLive===closePanel) LiveSetup.closeLive=null
            audio.abandonAudioFocusRequest(focus)
            approval.authorize(action,state?.revision.orEmpty(),{ current(id) && Memory80.epoch==epoch }) { ok->
                if(!current(id))return@authorize
                if(LiveSetup.closeLive!=null)return@authorize close()
                LiveSetup.closeLive=closePanel
                if(ok!=null)commit(state,action,"Usunięto.",ok)
                else {
                    val text="Brak potwierdzenia systemowego. Nie usunęłam danych. Wymagany jest Android 11 lub nowszy i blokada ekranu."
                    val retry=page("Anulowano")
                    retry.label(text)
                    retry.action("Wróć do pamięci",run=::reload)
                    speak(text,1f)
                }
            }
        }
        fun play() {
            confirm.isEnabled = false
            confirm.alpha = 0.55f
            progress.text = "Po odsłuchu możesz potwierdzić lub anulować."
            speak(notice, state?.rate ?: 1f, state) {
                progress.text = "Wybierz potwierdzenie lub anuluj."
                confirm.isEnabled = true
                confirm.alpha = 1f
            }
        }
        ui.action("Odsłuchaj ponownie", run = ::play)
        if (action is Edit80.Put && state != null) ui.action("Popraw wpis") { edit(state, action.entry) }
        ui.action("Anuluj", run = ::reload)
        play()
    }

    private fun dictate(field: EditText, limit: Int) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            field.error = "Brak dostępu do mikrofonu. Wpisz tekst klawiaturą."
            return
        }
        val id = pageId
        val token = audioId
        if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            field.error="Mikrofon niedostępny."
            return
        }
        val before = field.text.toString()
        fun listening() = audioId == token && current(id)
        fun failed() {
            if (!listening()) return
            stopAudio()
            field.error = "Nie udało się podyktować. Spróbuj ponownie lub wpisz tekst."
        }
        timer.postDelayed(::failed, dictation, 16_000)
        ear.start(onReady = {
            if (listening()) field.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }, onPartial = {}, onSpeech = {}, onFinal = { words ->
            if (!listening()) return@start
            stopAudio()
            when {
                milaStop(words) -> close()
                before != field.text.toString() -> field.error = "Pole zmienione. Pomijam dyktowanie."
                words.isBlank() || words.length > limit -> field.error = "Podyktuj krótszą, wyraźną frazę."
                else -> {
                    field.setText(words)
                    field.requestFocus()
                    field.setSelection(words.length)
                }
            }
        }, onError = ::failed)
    }
}
