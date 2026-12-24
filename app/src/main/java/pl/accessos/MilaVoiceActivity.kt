package pl.accessos

import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowInsets
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

@SuppressLint("SetTextI18n")
class MilaVoiceActivity : Activity() {
    private val reader = Executors.newSingleThreadExecutor()
    private val local get() = (application as AccessApp).voice
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(speechAttributes)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener { if (it < 0 && active) interrupt() }
            .build()
    }
    private val unplug = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && active) interrupt()
        }
    }

    private lateinit var status: TextView
    private lateinit var current: TextView
    private val choices = mutableMapOf<String, Button>()
    private var stream: MilaVoiceStream? = null
    private var query: MilaClient? = null
    private var generation = 0L
    private var active = false
    private var foreground = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        title = "Głos Mili"
        val root = column().apply {
            setBackgroundColor(Ice.night)
            setOnApplyWindowInsetsListener { _, insets ->
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT >= 30) {
                    val area = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    setPadding(area.left, area.top, area.right, area.bottom)
                } else {
                    setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                        insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        // Keep the STOP node and its meaning fixed even while the list scrolls or reloads.
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ice(6), ice(8), ice(12), ice(8))
            addView(iconAction(Glyph.BACK, "Wróć do ustawień") { halt(); finish() })
            addView(type("Głos Mili", 21, strong = true).apply { isAccessibilityHeading = true },
                LinearLayout.LayoutParams(0, -2, 1f))
            addView(VoiceAction(this@MilaVoiceActivity, true, true).apply {
                contentDescription = "STOP. Przerwij odsłuch"
                setOnClickListener {
                    halt()
                    status.text = "Zatrzymano."
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
            })
        }
        root.addView(header, -1, -2)
        val list = column().apply { setPadding(ice(18), ice(10), ice(18), ice(24)) }
        current = label("", 20, Ice.frost, true)
        status = label("Odsłuch działa bez internetu i nie zmienia wyboru.", 16).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        list.addView(current)
        list.addView(status)
        list.addView(action("Odczytaj dostępne głosy") {
            val names = MilaVoices.available(this).joinToString(", ") { MilaVoices.name(it) }
            speak("Do wyboru masz głosy. $names. " + current.text + " Przycisk Stop u góry przerywa odsłuch.")
        })
        val catalog = MilaVoices.catalog(this)
        list.addView(profile("local", "Głos lokalny. Działa bez połączenia z internetem.", catalog))
        list.addView(label("ElevenLabs", 22, Ice.white, true).apply { isAccessibilityHeading = true })
        list.addView(label("Podczas rozmowy ten głos wymaga wysłania tekstu odpowiedzi do ElevenLabs.", 16))
        MilaVoices.profiles.forEach { (id, description) -> list.addView(profile(id, description, catalog)) }
        list.addView(label("Wspólny tekst próbek", 19, Ice.white, true).apply { isAccessibilityHeading = true })
        list.addView(label(MilaVoices.SAMPLE, 17))
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun label(value: String, size: Int, tint: Int = Ice.quiet, strong: Boolean = false) =
        type(value, size, tint, strong).apply {
            gravity = Gravity.START
            setPadding(0, ice(6), 0, ice(8))
        }

    private fun action(value: String, run: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        setTextColor(Ice.frost)
        textSize = 17f
        minimumHeight = ice(52)
        setPadding(ice(10), ice(8), ice(10), ice(8))
        background = touch(Ice.night, 15)
        setOnClickListener { if (this@MilaVoiceActivity.foreground) run() }
    }

    private fun profile(id: String, description: String, catalog: MilaVoiceCatalog): View {
        val name = MilaVoices.name(id)
        return column().apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, ice(10), 0, ice(10)) }
            setPadding(ice(16), ice(10), ice(16), ice(14))
            background = surface(Ice.surface, 22)
            addView(label(name, 21, Ice.white, true).apply { isAccessibilityHeading = true })
            addView(label(description, 16))
            if (catalog.canPreview(id)) {
                addView(action("Posłuchaj głosu $name") { preview(id) })
                val choose = action("") { selectVoice(id) }
                choices[id] = choose
                addView(choose, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ice(8) })
            } else {
                addView(label("Brak oryginalnej próbki. Głos niedostępny.", 16, Ice.warm))
            }
        }
    }

    private fun refresh() {
        val selected = MilaVoices.selected(this)
        val catalog = MilaVoices.catalog(this)
        val available = catalog.available
        current.text = "Wybrany głos to " + MilaVoices.name(selected) + when {
            selected in available -> "."
            !catalog.canPreview(selected) -> ". Brak oryginalnej próbki."
            catalog.unconfirmed -> ". Dostępność jeszcze niepotwierdzona."
            else -> ". Obecnie niedostępny."
        }
        for ((id, button) in choices) {
            val name = MilaVoices.name(id)
            button.isEnabled = id in available && id != selected
            button.isSelected = id == selected
            button.text = when {
                id !in available && catalog.unconfirmed -> "$name. Czekam na listę głosów."
                id !in available -> "$name. Głos niedostępny na serwerze."
                id == selected -> "$name. Wybrany głos"
                else -> "Wybierz głos $name"
            }
            button.setTextColor(if (button.isEnabled) Ice.ink else Ice.quiet)
            button.background = touch(if (button.isEnabled) Ice.frost else Ice.surface, 15)
        }
    }

    private fun selectVoice(id: String) {
        halt()
        val ok = MilaVoices.choose(this, id)
        refresh()
        val message = if (ok) "Wybrano głos " + MilaVoices.name(id) + "."
            else "Ten głos jest niedostępny. Możesz wybrać Justynę."
        status.text = message
        current.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        if (!getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled) speak(message)
    }

    private fun acquire(): Boolean {
        halt()
        active = foreground && runCatching {
            audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }.getOrDefault(false)
        if (!active) status.text = "Dźwięk jest zajęty. Spróbuj ponownie."
        return active
    }

    private fun speak(text: String) {
        if (!acquire()) return
        val id = generation
        local.say(text, 1f, {}) { ok -> complete(id, ok) }
    }

    private fun preview(voice: String) {
        if (voice == "local") return speak(MilaVoices.SAMPLE)
        if (!acquire()) return
        val id = generation
        val player = runCatching {
            MilaVoiceStream(this, {}, { ok -> complete(id, ok) })
        }.getOrElse { return complete(id, false) }
        stream = player
        reader.execute {
            val bytes = MilaVoices.preview(applicationContext, voice)
            if (bytes != null) player.write(bytes)
            player.finish()
        }
    }

    private fun complete(id: Long, ok: Boolean) {
        if (generation != id || !active) return
        halt()
        if (!ok) status.text = "Nie udało się odtworzyć dźwięku. Spróbuj jeszcze raz lub wybierz Justynę."
    }

    private fun interrupt() {
        halt()
        status.text = "Odsłuch przerwany. Sprawdź wyjście dźwięku i spróbuj ponownie."
    }

    private fun halt() {
        generation++
        stream?.stop()
        stream = null
        if (!active) return
        active = false
        local.stop()
        audio.abandonAudioFocusRequest(focus)
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        MilaVoices.observe { runOnUiThread { if (foreground) refresh() } }
        val profile = runCatching { MilaVault.read(this) }.getOrNull()
        if (profile?.externalVoice == true) {
            val client = MilaClient(profile)
            query = client
            kotlin.concurrent.thread(name = "Mila-catalog", isDaemon = true) {
                val voices = runCatching { client.voices() }.getOrDefault(emptyList())
                runOnUiThread {
                    if (foreground && query === client) {
                        query = null
                        MilaVoices.updateServer(this,voices)
                    }
                }
            }
        } else MilaVoices.updateServer(this, emptyList())
        local.onRouteLost = ::interrupt
        registerReceiver(unplug, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        refresh()
    }

    override fun onPause() {
        foreground = false
        query?.stop()
        query = null
        MilaVoices.observe(null)
        halt()
        local.onRouteLost = null
        unregisterReceiver(unplug)
        super.onPause()
    }

    override fun onDestroy() {
        reader.shutdownNow()
        super.onDestroy()
    }
}
