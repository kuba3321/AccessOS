package pl.accessos

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import kotlin.concurrent.thread

/** Provisioned by the owner once, independently of the assistant role. */
class MilaSetupActivity : Activity() {
    private val scribeConsent = "Zgadzam się na rozpoznawanie głosu przez ElevenLabs Scribe. Fragmenty dźwięku z mikrofonu, także głosy w tle, trafią przez serwer w Warszawie do globalnej usługi ElevenLabs. Przetwarzanie i przechowywanie zależą od warunków usługi. Bez tej zgody telefon rozpoznaje mowę lokalnie."
    private val flashConsent = "Opcjonalnie zezwalam na głos ElevenLabs Flash. Tekst odpowiedzi modelu, odmów i potwierdzeń zmiany głosu trafi przez serwer do ElevenLabs. Odczyty telefonu pozostaną lokalne."
    private val ownerDisclosure106 = "Zgadzam się na przekazanie kodu serwerowi. OpenAI otrzyma przez serwer bieżące pytanie i korekty, nazwy dozwolonych aplikacji, publiczne etykiety, układ ekranu i ruchy w zadaniu. Dane mogą być przetwarzane za granicą. Bez historii rozmów i pamięci. Po parowaniu wybierzesz zakres dostępu. Przesyłamy całe dozwolone okno bez zasłaniania fragmentów. Przy rozpoznanym logowaniu przerywamy transmisję. Mikrofon wymaga osobnej zgody. Zależnie od ustawień serwera zadanie, w tym analizę udostępnionego obrazu, może wykonać model Terra lub Sol firmy OpenAI. Bez kont, haseł, płatności i wysyłania. Stop przerywa zadanie."
    private val audioChoices106=mutableListOf<CheckBox>()
    private lateinit var audioConsent: CheckBox
    private var recipient=if(BuildConfig.MILA_ORIGIN==OwnerConsent106.ORIGIN)
        Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk")
        else Recipient70.standard
    private fun disclosure()="Zgadzam się na przekazanie kodu serwerowi. Tekst moich pytań i maksymalnie sześć tur wybranych spośród ostatnich szesnastu w bieżącej rozmowie, w tym nazwy odczytów, otrzyma przez ten serwer ${recipient.display}. Otrzyma też powiązania między wypowiedziami, do pięciu pytań uzupełniających i moje odpowiedzi, opis obliczeń i oznaczenia nieudanych odczytów, bez wartości pomiarów. "+
        (if(recipient.openai101)"Zależnie od ustawień serwera zadanie może trafić do modeli Terra i Sol. " else "")+
        "Kontakty zostają na telefonie. Analiza fikcyjnego listu wymaga oddzielnej zgody na wybrany fragment. Nie podawaj haseł ani kodów. Przetwarzanie może odbywać się także w innych krajach. Nowe parowanie wymaga ponownego wyboru dostępu do aplikacji. Jeśli serwer obsługuje pojedyncze pytania z rodzajem wpisu lub tempem odczytu, każdą taką prośbę zatwierdzisz osobno w pamięci Mili."
    private var replacing = false
    private val feedback90 get() = (application as AccessApp).voice
    private var gate91:Handoff91.Ticket?=null
    private var checking: MilaClient? = null
    private lateinit var token: EditText
    private lateinit var address: EditText
    private lateinit var status: TextView
    private lateinit var speech: CheckBox
    private lateinit var owner105: CheckBox
    private lateinit var owner106: CheckBox
    private lateinit var allow: CheckBox
    private lateinit var checkButton: Button
    private lateinit var form: LinearLayout
    private lateinit var disconnect: Button
    private lateinit var stop: VoiceAction
    private lateinit var panel: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        title = "Połączenie Mili"
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = this@MilaSetupActivity.milaBackground()
            setOnApplyWindowInsetsListener { _, insets ->
                @Suppress("DEPRECATION")
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    val safe = insets.getInsets(WindowInsets.Type.systemBars() or
                        WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                    setPadding(safe.left, safe.top, safe.right, safe.bottom)
                } else {
                    setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                        insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        val heading = type(title.toString(), 22, strong = true).apply {
            id = View.generateViewId()
            isAccessibilityHeading = true
            gravity = Gravity.START
        }
        stop = VoiceAction(this, true, true).apply {
            contentDescription = "STOP. Przerwij sprawdzanie połączenia"
            accessibilityTraversalBefore = heading.id
            setOnClickListener {
                feedback90.stop()
                if (checking != null) {
                    cancel()
                    report(R.string.mila_setup_8)
                }
            }
        }
        root.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ice(6), ice(8), ice(12), ice(8))
            addView(iconAction(Glyph.BACK, "Wróć do ustawień") { cancel(); finish() })
            addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
            addView(stop)
        }, -1, -2)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ice(20), ice(12), ice(20), ice(32))
        }
        form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel = ScrollView(this).apply { addView(column) }
        root.addView(panel, LinearLayout.LayoutParams(-1, 0, 1f))
        fun label(value: String, parent: LinearLayout = column) = type(value, 17, Ice.quiet).apply {
            gravity = Gravity.START
            setLineSpacing(ice(3).toFloat(), 1f)
            setPadding(0, ice(12), 0, ice(12))
            parent.addView(this)
        }
        fun field(title: String, mode: Int) = EditText(this).apply {
            id = View.generateViewId()
            label(title, form).labelFor = id
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or mode or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            if (android.os.Build.VERSION.SDK_INT >= 30) importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO
            setTextColor(Ice.white)
            minimumHeight = ice(56)
            setPadding(ice(13), ice(10), ice(13), ice(10))
            background = surface(Ice.surface, 15, Ice.quiet)
            form.addView(this)
        }
        fun consent(value: String) = CheckBox(this).apply {
            text = value
            setTextColor(Ice.white)
            textSize = 17f
            minimumHeight = ice(64)
            isSaveEnabled = false
            filterTouchesWhenObscured = true
            setPadding(ice(8), ice(14), 0, ice(14))
            form.addView(this)
        }
        fun button(value: String, parent: LinearLayout = column, action: () -> Unit) = Button(this).apply {
            text = value
            setTextColor(Ice.frost)
            isAllCaps = false
            textSize = 18f
            background = touch(Ice.surface, 18)
            minimumHeight = ice(56)
            filterTouchesWhenObscured = true
            setOnClickListener { action() }
            parent.addView(this, LinearLayout.LayoutParams(-1,-2).apply { topMargin = ice(10) })
        }

        val ready = MilaEndpoint.provisionable
        val configured = MilaVault.configured(this)
        val saved = runCatching { MilaVault.read(this) }.getOrNull()
        val renew = ready && configured && saved==null && dailyUnlocked()
        if(renew)replacing=true
        status = label(when {
            renew -> "Nie mogę użyć zapisanego połączenia. Sparuj ponownie nowym kodem. Poprzedni dostęp trzeba odwołać osobno na serwerze."
            ready && configured -> "Połączenie zapisane. Możesz je odłączyć lub zastąpić."
            configured -> "Na telefonie jest zapisany kod. Możesz go usunąć."
            else -> "Tryb lokalny. Pytania o telefon działają bez internetu."
        }).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            background = surface(Ice.surface, 20, Ice.stroke)
            setPadding(ice(18), ice(18), ice(18), ice(18))
            setTextColor(Ice.frost)
            typeface = Ice.medium
        }
        if (saved?.owner106==true && ready) {
            recipient=saved.processor
            label("Profil właściciela 106. Odbiorca pytań i publicznych ekranów. "+recipient.display+".")
            label("Rozpoznawanie mowy i głos odpowiedzi").isAccessibilityHeading = true
            val paired=MilaVault.generation82(this)
            fun choice(scribe:Boolean,selected:Boolean) {
                val control=CheckBox(this).apply {
                    text=if(scribe)scribeConsent else flashConsent
                    setTextColor(Ice.white)
                    textSize=17f
                    minimumHeight=ice(64)
                    isSaveEnabled=false
                    filterTouchesWhenObscured=true
                    isChecked=selected
                    setOnClickListener {
                        if(!changeVoice106(paired,scribe,isChecked))isChecked=!isChecked
                    }
                }
                audioChoices106.add(control)
                column.addView(control)
            }
            choice(true,saved.scribe)
            choice(false,saved.externalVoice)
        }else if (saved != null && ready) {
            recipient=saved.processor
            label("Odbiorca pytań i kontekstu. ${recipient.display}.")
            label("Rozpoznawanie głosu",column).isAccessibilityHeading = true
            val choice = CheckBox(this).apply {
                text = scribeConsent
                setTextColor(Ice.white)
                textSize = 17f
                minimumHeight = ice(64)
                isEnabled = !MilaEndpoint.localAudioOnly101 && saved.access96!=Access96.OWNER
                isChecked = saved.scribe && isEnabled
                isSaveEnabled = false
                filterTouchesWhenObscured = true
                setOnClickListener {
                    val updated = runCatching {
                        val current = checkNotNull(MilaVault.read(this@MilaSetupActivity))
                        check(current.bearer == saved.bearer && checking == null)
                        closeSession()
                        MilaVault.save(this@MilaSetupActivity, MilaProfile(current.origin,current.bearer,current.externalVoice,isChecked,current.processor,current.selectiveContext,current.orchestration71,current.supports81,current.paths82,current.identityServer90,context93=current.context93,access96=current.access96,integrations100=current.integrations100,offers103=current.offers103))
                    }.isSuccess
                    if (!updated) isChecked = !isChecked
                    status.text = when {
                        !updated -> "Nie udało się zmienić ustawienia. Wróć i spróbuj ponownie."
                        isChecked -> "Scribe włączony. Potwierdź mikrofon przed rozmową."
                        else -> "Mowa rozpoznawana na telefonie."
                    }
                }
            }
            column.addView(choice)
        }
        if (configured && ready && !renew) button("Połącz ponownie innym kodem") {
            replacing = true
            refresh()
            panel.post { panel.smoothScrollTo(0,form.top) }
        }
        val pilotNumber = when (BuildConfig.MILA_ORIGIN) {
            OwnerConsent106.PILOT75 -> 75
            OwnerConsent106.PILOT74 -> 74
            else -> null
        }
        val directions = if (ready && pilotNumber!=null)
            "Dla profilu właściciela użyj nowego kodu z okna Pilot $pilotNumber OWNER. Zaznacz profil właściciela 106. Kod jest ważny pięć minut. Wyłącznie do prób bez prywatnych danych."
            else if (ready) "Wpisz jednorazowy kod z okna „Połącz Milę”. Masz pięć minut i pięć prób. Nowe połączenie zastąpi poprzedni telefon."
            else "To wydanie działa lokalnie. Połączenie wymaga wersji ze sprawdzonym adresem serwera."
        label(directions,form)
        column.addView(form, -1, -2)
        address = field("Adres serwera HTTPS", InputType.TYPE_TEXT_VARIATION_URI)
        if (ready) address.setText(BuildConfig.MILA_ORIGIN)
        address.isFocusable = false
        token = field("Jednorazowy kod, 8 cyfr", InputType.TYPE_TEXT_VARIATION_PASSWORD).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(android.text.InputFilter.LengthFilter(8))
            filterTouchesWhenObscured = true
        }
        owner105=consent("Sparuj jako właściciel. Dostęp trwa do odłączenia telefonu lub odwołania przez właściciela. Tylko osobno wybrane aplikacje bez internetu.").apply {
            visibility=if(BuildConfig.MILA_ORIGIN.startsWith("https://oai-runtime103---")) View.VISIBLE else View.GONE
        }
        owner106=consent("Sparuj nowym kodem właściciela 106. Wybierzesz publiczne aplikacje, także z internetem. Możesz zezwolić na obraz wybranych aplikacji albo objąć jedną zgodą zgodne aplikacje, także nowe, i ustawić wyjątki. Dostęp trwa do odłączenia lub odwołania. Po parowaniu ponownie wybierzesz aplikacje.").apply {
            visibility=if(OwnerConsent106.available(BuildConfig.MILA_ORIGIN,recipient))View.VISIBLE else View.GONE
        }
        allow = consent(disclosure())
        if(BuildConfig.MILA_ORIGIN==OwnerConsent106.ORIGIN)
            label("Próba głosu OpenAI i ElevenLabs. Używaj wyłącznie fikcyjnych danych. Mikrofon i synteza online wymagają oddzielnych zgód.",column)
        if(MilaEndpoint.localAudioOnly101)label("W wersji kontrolnej telefon rozpoznaje i odczytuje mowę lokalnie. Pytania tekstowe po sparowaniu trafią do wskazanego dostawcy. Używaj tylko fikcyjnych danych.",column)
        val audio = consent(scribeConsent)
        audioConsent = audio
        speech = consent("Opcjonalnie zezwalam na odczyt głosem ElevenLabs. Tekst odpowiedzi modelu, odmów i potwierdzeń zmiany głosu trafi wtedy przez serwer do ElevenLabs. Wyniki odczytów telefonu są wypowiadane lokalnie.")
        val originalSpeech=speech.text
        owner105.setOnCheckedChangeListener { _, requested ->
            if(requested)owner106.isChecked=false
            allow.isChecked=false
            audioConsent.isChecked=false
            speech.isChecked=false
            allow.text=if(requested) "Zgadzam się na przekazanie kodu serwerowi. OpenAI otrzyma przez serwer moje bieżące pytanie, nazwy dozwolonych aplikacji oraz etykiety, układ ekranu i historię ruchów w bieżącym zadaniu. Dane mogą być przetwarzane za granicą. Głos zostaje na telefonie. Bez zdjęć ekranu i prywatnych danych. Tylko do prób." else disclosure()
            refresh()
        }
        owner106.setOnCheckedChangeListener { _, requested ->
            if(requested)owner105.isChecked=false
            allow.isChecked=false
            audioConsent.isChecked=false
            speech.isChecked=false
            allow.text=if(requested)ownerDisclosure106 else disclosure()
            speech.text=if(requested)flashConsent else originalSpeech
            refresh()
        }
        checkButton = button("Sprawdź połączenie i zapisz", form, ::connect).apply {
            setTextColor(Ice.ink)
            background = touch(Ice.frost, 18)
        }
        disconnect = button("Odłącz i usuń kod z telefonu") {
            if (checking != null || !MilaVault.configured(this)) return@button
            cancel()
            val old=runCatching { MilaVault.read(this) }.getOrNull()
            closeSession()
            val cleared = runCatching { MilaVault.clear(this) }.isSuccess
            MilaVoices.updateServer(this, emptyList())
            MilaVoices.choose(this,"local")
            allow.isChecked = false
            speech.isChecked = false
            owner106.isChecked=false
            owner105.isChecked=false
            audioChoices106.forEach { it.isChecked=false; it.visibility=View.GONE }
            val after=Identity90.lease()
            audioConsent.isChecked=false
            status.text = if (cleared) "Odłączono lokalnie. Sprawdzam odwołanie na serwerze." else "Nie potwierdzono usunięcia kodu z telefonu."
            thread(isDaemon=true) {
                val remote=old!=null && Identity90.disconnect(old)
                runOnUiThread {
                    if(!after.current || isDestroyed || isFinishing || !dailyUnlocked())return@runOnUiThread
                    status.text=(if(cleared)"Odłączono lokalnie. " else "Nie potwierdzono usunięcia kodu z telefonu. ")+
                        if(remote)"Serwer odwołał dostęp." else "Serwer nie potwierdził odwołania. Właściciel musi odwołać dostęp lub ponownie sparować telefon."
                    if(Handoff91.ready(gate91)) feedback90.say(status.text.toString(),1f,{}){}
                }
            }
            refresh()
            panel.scrollTo(0, 0)
        }.apply { setTextColor(Ice.warm) }
        button("Wróć do ustawień") { cancel(); finish() }
        cancel()
        setContentView(root)
    }

    private fun changeVoice106(pair:String?,scribe:Boolean,on:Boolean):Boolean {
        val updated=runCatching {
            check(!replacing && checking==null && hasWindowFocus() && dailyUnlocked() &&
                Handoff91.ready(gate91) && pair!=null && MilaVault.generation82(this)==pair)
            val current=checkNotNull(MilaVault.read(this))
            check(OwnerConsent106.available(current.origin,current.processor) && current.owner106)
            if (scribe) check(current.scribe != on && MilaVault.currentOwner106(this,current))
            val next=if(scribe)OwnerConsent106.withAudio(current,scribe=on)
                else OwnerConsent106.withAudio(current,externalVoice=on)
            closeSession()
            check(Handoff91.ready(gate91) && dailyUnlocked() && MilaVault.generation82(this)==pair)
            MilaVault.save(this,next)
        }.isSuccess
        if(updated && !scribe) {
            MilaVoices.updateServer(this,emptyList())
            MilaVoices.choose(this,"local")
        }
        status.text=when {
            !updated -> "Nie potwierdzono zmiany zgody. Wróć do ustawień i sprawdź stan połączenia."
            scribe && on -> "Scribe włączony. Przed rozmową potwierdź mikrofon. Mikrofon podczas nawigacji i przerywanie głosem wymagają osobnych zgód."
            scribe -> "Rozpoznawanie mowy na telefonie. Wyłączyłam mikrofon podczas nawigacji i przerywanie głosem."
            on -> "Zgoda na głos ElevenLabs zapisana. W ustawieniach głosu sprawdź dostępność i wybierz głos."
            else -> "Wyłączono głos ElevenLabs. Aktywny jest głos lokalny."
        }
        if(Handoff91.ready(gate91) && dailyUnlocked() && !getSystemService(android.view.accessibility.AccessibilityManager::class.java).isTouchExplorationEnabled)
            feedback90.say(status.text.toString(),1f,{}){}
        return updated
    }

    private fun report(message: Int) {
        status.setText(message)
        panel.scrollTo(0, 0)
    }

    private fun refresh() {
        val ui = ConnectionPresentation(MilaEndpoint.provisionable, MilaVault.configured(this), checking != null)
        form.visibility = if (ui.form && (!MilaVault.configured(this) || replacing)) View.VISIBLE else View.GONE
        val voiceSettings=audioChoices106.isNotEmpty() && MilaVault.configured(this) && !replacing
        stop.visibility = if (ui.stop || voiceSettings) View.VISIBLE else View.GONE
        stop.contentDescription=if(voiceSettings)"STOP. Przerwij odczyt ustawienia"
            else "STOP. Przerwij sprawdzanie połączenia"
        disconnect.visibility = if (ui.disconnect) View.VISIBLE else View.GONE
        address.isEnabled = false
        val enabled=ui.enabled && Handoff91.ready(gate91) && dailyUnlocked()
        listOf(token, owner105, owner106, allow, audioConsent, speech, checkButton).forEach { it.isEnabled = enabled }
        audioChoices106.forEach { it.isEnabled=enabled && !replacing && MilaVault.configured(this) }
        if(MilaEndpoint.localAudioOnly101 || owner105.isChecked)listOf(audioConsent,speech).forEach {
            it.isChecked=false
            it.isEnabled=false
        }
    }

    private fun connect() {
        if (!MilaEndpoint.provisionable || checking != null || !Handoff91.ready(gate91) || !dailyUnlocked()) return
        if (!allow.isChecked) {
            report(R.string.mila_setup_2)
            return
        }
        val pin = token.text.toString()
        val external = speech.isChecked && !MilaEndpoint.localAudioOnly101
        val cloud = audioConsent.isChecked && !MilaEndpoint.localAudioOnly101
        val policy = recipient
        val nextOwner=owner106.isChecked
        val owner=owner105.isChecked || nextOwner
        if(nextOwner && (owner105.isChecked || owner106.visibility!=View.VISIBLE ||
                !OwnerConsent106.available(BuildConfig.MILA_ORIGIN,policy)))return report(R.string.mila_setup_5)
        if(owner105.isChecked && (!policy.openai101 || owner105.visibility!=View.VISIBLE || external || cloud))return report(R.string.mila_setup_5)
        if (!pin.matches(Regex("[0-9]{8}"))) {
            report(R.string.mila_setup_3)
            return
        }
        cancel()
        val authority=Identity90.lease()
        val client = MilaClient()
        checking = client
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(token.windowToken, 0)
        refresh()
        report(R.string.mila_setup_4)
        thread(isDaemon = true) {
            val result = runCatching {
                val paired=client.exchange(pin,external,policy,owner,owner106=nextOwner)
                if(nextOwner)OwnerConsent106.withAudio(paired,scribe=cloud)
                else MilaProfile(paired.origin,paired.bearer,external,cloud,paired.processor,orchestration71=!owner,
                    supports81=paired.supports81,paths82=paired.paths82,identityServer90=paired.identityServer90,
                    context93=paired.context93,access96=paired.access96,integrations100=paired.integrations100,offers103=paired.offers103)
            }
            runOnUiThread {
                if (checking !== client) return@runOnUiThread
                cancel()
                if(!authority.current || !dailyUnlocked() || !Handoff91.ready(gate91))return@runOnUiThread report(R.string.mila_setup_8)
                val changed=result.exceptionOrNull() as? NewRecipient70
                if(changed!=null){
                    owner105.isChecked=false
                    owner106.isChecked=false
                    recipient=changed.recipient
                    owner106.visibility=if(OwnerConsent106.available(BuildConfig.MILA_ORIGIN,recipient))View.VISIBLE else View.GONE
                    allow.isChecked=false
                    audioConsent.isChecked=false
                    speech.isChecked=false
                    allow.text=disclosure()
                    status.text="Zmienił się odbiorca danych. ${recipient.display}. Przeczytaj nową zgodę i wpisz kod ponownie. Zgody na inne usługi nie zostaną przeniesione."
                    panel.scrollTo(0,0)
                    return@runOnUiThread
                }
                val profile = result.getOrNull()
                if (profile == null) {
                    report(if ((result.exceptionOrNull() as? MilaHttpFailure)?.code in listOf(400, 401)) R.string.mila_setup_3 else R.string.mila_setup_5)
                    return@runOnUiThread
                }
                closeSession()
                if (runCatching { MilaVault.save(this,profile) }.isFailure) {
                    report(R.string.mila_setup_6)
                    return@runOnUiThread
                }
                MilaVoices.updateServer(this, emptyList())
                if (!profile.externalVoice || profile.owner106) MilaVoices.choose(this,"local")
                refresh()
                report(R.string.mila_setup_7)
                recreate()
            }
        }
    }

    private fun closeSession() {
        Identity90.invalidate()
    }

    private fun cancel() {
        checking?.stop()
        checking = null
        token.text.clear()
        refresh()
    }
    override fun onResume() {
        super.onResume()
        if (!dailyUnlocked()) return finish()
        if (MilaEndpoint.provisionable) {
            gate91=Handoff91.begin(this) { ticket->
                if(isDestroyed || isFinishing)return@begin Handoff91.end(ticket)
                if(ticket==null || ticket!==gate91 || !dailyUnlocked()) {
                    status.text="Nie mogę bezpiecznie rozpocząć parowania. Nie podawaj kodu. Wróć i spróbuj ponownie."
                } else if(!MilaVault.configured(this)) {
                    status.text="Mikrofon Mili jest wyłączony. Wpisz kod na telefonie. Nie dyktuj go."
                }
                refresh()
            }
        }
    }

    override fun onPause() {
        feedback90.stop()
        Handoff91.end(gate91)
        gate91=null
        if (checking != null) report(R.string.mila_setup_8)
        owner106.isChecked=false
        cancel()
        super.onPause()
    }
}
