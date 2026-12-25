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
    private lateinit var audioConsent: CheckBox
    private var recipient=Recipient70.standard
    private fun disclosure()="Zgadzam się na przekazanie kodu serwerowi. Tekst moich pytań i maksymalnie sześć tur wybranych spośród ostatnich szesnastu w bieżącej rozmowie, w tym nazwy odczytów, otrzyma przez ten serwer ${recipient.display}. Przetwarzanie może odbywać się także w innych krajach. Zgody na dostęp do aplikacji dotyczą wyłącznie tego odbiorcy."
    private var replacing = false
    private var checking: MilaClient? = null
    private lateinit var token: EditText
    private lateinit var address: EditText
    private lateinit var status: TextView
    private lateinit var speech: CheckBox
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
        status = label(when {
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
        val saved = runCatching { MilaVault.read(this) }.getOrNull()
        if (saved != null && ready) {
            recipient=saved.processor
            label("Odbiorca pytań i kontekstu. ${recipient.display}.")
            label("Rozpoznawanie głosu",column).isAccessibilityHeading = true
            val choice = CheckBox(this).apply {
                text = scribeConsent
                setTextColor(Ice.white)
                textSize = 17f
                minimumHeight = ice(64)
                isChecked = saved.scribe
                isSaveEnabled = false
                filterTouchesWhenObscured = true
                setOnClickListener {
                    val updated = runCatching {
                        val current = checkNotNull(MilaVault.read(this@MilaSetupActivity))
                        check(current.bearer == saved.bearer && checking == null)
                        closeSession()
                        MilaVault.save(this@MilaSetupActivity, MilaProfile(current.origin,current.bearer,current.externalVoice,isChecked,current.processor,current.selectiveContext))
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
        if (configured && ready) button("Połącz ponownie innym kodem") {
            replacing = true
            refresh()
            panel.post { panel.smoothScrollTo(0,form.top) }
        }
        val directions = if (ready) "Wpisz jednorazowy kod z okna „Połącz Milę”. Masz pięć minut i pięć prób. Nowe połączenie zastąpi poprzedni telefon."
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
        allow = consent(disclosure())
        val audio = consent(scribeConsent)
        audioConsent = audio
        speech = consent("Opcjonalnie zezwalam na odczyt głosem ElevenLabs. Tekst odpowiedzi modelu, odmów i potwierdzeń zmiany głosu trafi wtedy przez serwer do ElevenLabs. Wyniki odczytów telefonu są wypowiadane lokalnie.")
        checkButton = button("Sprawdź połączenie i zapisz", form, ::connect).apply {
            setTextColor(Ice.ink)
            background = touch(Ice.frost, 18)
        }
        disconnect = button("Odłącz i usuń kod z telefonu") {
            if (checking != null || !MilaVault.configured(this)) return@button
            cancel()
            closeSession()
            val cleared = runCatching { MilaVault.clear(this) }.isSuccess
            MilaVoices.updateServer(this, emptyList())
            MilaVoices.choose(this,"local")
            allow.isChecked = false
            speech.isChecked = false
            if (cleared) recreate()
            status.text = if (cleared) "Kod usunięty. Unieważnij go też na serwerze." else "Nie udało się potwierdzić usunięcia. Unieważnij kod na serwerze."
            refresh()
            panel.scrollTo(0, 0)
        }.apply { setTextColor(Ice.warm) }
        button("Wróć do ustawień") { cancel(); finish() }
        cancel()
        setContentView(root)
    }

    private fun report(message: Int) {
        status.setText(message)
        panel.scrollTo(0, 0)
    }

    private fun refresh() {
        val ui = ConnectionPresentation(MilaEndpoint.provisionable, MilaVault.configured(this), checking != null)
        form.visibility = if (ui.form && (!MilaVault.configured(this) || replacing)) View.VISIBLE else View.GONE
        stop.visibility = if (ui.stop) View.VISIBLE else View.GONE
        disconnect.visibility = if (ui.disconnect) View.VISIBLE else View.GONE
        address.isEnabled = false
        listOf(token, allow, audioConsent, speech, checkButton).forEach { it.isEnabled = ui.enabled }
    }

    private fun connect() {
        if (!MilaEndpoint.provisionable || checking != null) return
        if (!allow.isChecked) {
            report(R.string.mila_setup_2)
            return
        }
        val pin = token.text.toString()
        val external = speech.isChecked
        val cloud = audioConsent.isChecked
        val policy = recipient
        if (!pin.matches(Regex("[0-9]{8}"))) {
            report(R.string.mila_setup_3)
            return
        }
        cancel()
        val client = MilaClient()
        checking = client
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(token.windowToken, 0)
        refresh()
        report(R.string.mila_setup_4)
        thread(isDaemon = true) {
            val result = runCatching { client.exchange(pin, external,policy).let { MilaProfile(it.origin,it.bearer,external,cloud,it.processor) } }
            runOnUiThread {
                if (checking !== client) return@runOnUiThread
                cancel()
                val changed=result.exceptionOrNull() as? NewRecipient70
                if(changed!=null){
                    recipient=changed.recipient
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
                if (!profile.externalVoice) MilaVoices.choose(this,"local")
                refresh()
                report(R.string.mila_setup_7)
                recreate()
            }
        }
    }

    private fun closeSession() {
        // Navigation outlives the original conversation window.
        NavService.current?.run50?.stop()
        NavService.current?.run60?.stop()
        LiveSetup.closeLive?.invoke()
    }

    private fun cancel() {
        checking?.stop()
        checking = null
        token.text.clear()
        refresh()
    }
    override fun onPause() {
        if (checking != null) report(R.string.mila_setup_8)
        cancel()
        super.onPause()
    }
}