package pl.accessos

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.*
import kotlin.concurrent.thread

/** Provisioned by the owner once, independently of the assistant role. */
class MilaSetupActivity : Activity() {
    private var checking: MilaClient? = null
    private lateinit var token: EditText
    private lateinit var address: EditText
    private lateinit var status: TextView
    private lateinit var speech: CheckBox
    private lateinit var allow: CheckBox
    private lateinit var checkButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ice(22), ice(36), ice(22), ice(40))
        }
        val panel = ScrollView(this).apply {
            setBackgroundColor(Ice.night)
            fitsSystemWindows = true
            addView(column)
        }
        fun label(value: String, size: Float = 17f) = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(Ice.white)
            setPadding(0, ice(10), 0, ice(12))
            column.addView(this)
        }
        fun field(title: String, mode: Int) = EditText(this).apply {
            id = View.generateViewId()
            label(title).labelFor = id
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or mode or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            if (android.os.Build.VERSION.SDK_INT >= 30) importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO
            setTextColor(Ice.white)
            minimumHeight = ice(54)
            column.addView(this)
        }
        fun consent(value: String) = CheckBox(this).apply {
            text = value
            setTextColor(Ice.white)
            textSize = 17f
            minimumHeight = ice(64)
            isSaveEnabled = false
            filterTouchesWhenObscured = true
            column.addView(this)
        }
        fun button(value: String, action: () -> Unit) = Button(this).apply {
            text = value
            setTextColor(Ice.frost)
            isAllCaps = false
            textSize = 18f
            background = touch(Ice.surface, 18)
            minimumHeight = ice(56)
            filterTouchesWhenObscured = true
            setOnClickListener { action() }
            column.addView(this, LinearLayout.LayoutParams(-1,-2).apply { topMargin = ice(10) })
        }

        label("Połączenie Mili", 26f).isAccessibilityHeading = true
        status = label(if (MilaVault.configured(this)) "Połączenie zapisane. Możesz je odłączyć lub zastąpić."
            else "Tryb lokalny. Do korzystania z Qwena potrzebny jest własny serwer.").apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        val ready = MilaEndpoint.provisionable
        label(if (ready) "Sprawdź adres i wpisz kod wydany dla tego telefonu. Nie wpisuj kluczy Qwen ani ElevenLabs."
            else "To wydanie działa lokalnie. Połączenie wymaga wersji ze sprawdzonym adresem serwera.")
        address = field("Adres serwera HTTPS", InputType.TYPE_TEXT_VARIATION_URI)
        if (ready) address.setText(BuildConfig.MILA_ORIGIN)
        token = field("Kod telefonu, 43 znaki", InputType.TYPE_TEXT_VARIATION_PASSWORD)
        allow = consent("Zgadzam się na przekazanie kodu serwerowi oraz na przesyłanie tekstu moich pytań i maksymalnie sześciu poprzednich tur rozmowy przez ten serwer do Qwena przez punkt dostępu w Singapurze. Przetwarzanie może odbywać się także w innych krajach. Nagranie zostaje w telefonie.")
        speech = consent("Opcjonalnie zezwalam na odczyt głosem ElevenLabs. Tekst odpowiedzi, także wyniki odczytów telefonu, trafi wtedy przez serwer do ElevenLabs.")
        checkButton = button("Sprawdź połączenie i zapisz", ::connect)
        cancel()
        button("Odłącz i usuń kod z telefonu") {
            cancel()
            LiveSetup.closeLive?.invoke()
            val cleared = runCatching { MilaVault.clear(this) }.isSuccess
            MilaVoices.updateServer(this, emptyList())
            MilaVoices.choose(this,"local")
            allow.isChecked = false
            speech.isChecked = false
            status.text = if (cleared) "Kod usunięty. Unieważnij go też na serwerze." else "Nie udało się potwierdzić usunięcia. Unieważnij kod na serwerze."
        }
        button("Wróć do ustawień") { finish() }
        setContentView(panel)
    }

    private fun connect() {
        if (!MilaEndpoint.provisionable) return
        if (!allow.isChecked) {
            status.setText(R.string.mila_setup_2)
            return
        }
        val profile = runCatching {
            MilaProfile(address.text.toString().trim(), token.text.toString().trim(), speech.isChecked)
        }.getOrNull()
        if (profile == null) {
            status.setText(R.string.mila_setup_3)
            return
        }
        cancel()
        val client = MilaClient(profile)
        checking = client
        listOf(address,token,allow,speech,checkButton).forEach { it.isEnabled = false }
        status.setText(R.string.mila_setup_4)
        thread(isDaemon = true) {
            val voices = runCatching { client.voices() }.getOrNull()
            runOnUiThread {
                if (checking !== client) return@runOnUiThread
                cancel()
                if (voices == null) {
                    status.setText(R.string.mila_setup_5)
                    return@runOnUiThread
                }
                if (client.checkOnly) {
                    status.text = "Połączenie sprawdzone. Serwer jest w trybie kontroli. " +
                        if (MilaVault.configured(this)) "Zachowano poprzednie połączenie." else "Nie zapisano kodu."
                    return@runOnUiThread
                }
                LiveSetup.closeLive?.invoke()
                if (runCatching { MilaVault.save(this,profile) }.isFailure) {
                    status.setText(R.string.mila_setup_6)
                    return@runOnUiThread
                }
                MilaVoices.updateServer(this, if (profile.externalVoice) voices else emptyList())
                if (MilaVoices.selected(this) !in MilaVoices.available(this)) MilaVoices.choose(this,"local")
                status.setText(R.string.mila_setup_7)
            }
        }
    }

    private fun cancel() {
        checking?.stop()
        checking = null
        token.text.clear()
        address.isEnabled = false
        listOf(token,allow,speech,checkButton).forEach { it.isEnabled = MilaEndpoint.provisionable }
    }
    override fun onPause() {
        if (checking != null) status.setText(R.string.mila_setup_8)
        cancel()
        super.onPause()
    }
}
