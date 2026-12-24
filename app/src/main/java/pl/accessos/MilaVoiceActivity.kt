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
    private lateinit var access: TextView
    private lateinit var checkServer: Button
    private lateinit var catalog: MilaVoiceCatalog
    private val auditions by lazy { MilaVoices.auditions(this) }
    private val hasSamples by lazy { MilaVoices.profiles.keys.any { auditions.variants(it).isNotEmpty() } }
    private val exploring get() = getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled
    private val choices = mutableMapOf<Button, () -> String?>()
    private var stream: MilaVoiceStream? = null
    private var sampleName: String? = null
    private var query: MilaClient? = null
    private var generation = 0L
    private var active = false
    private var readingChoices = false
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
            addView(iconAction(Glyph.BACK, "Wróć") { halt(); finish() })
            addView(type("Głos Mili", 21, strong = true).apply { isAccessibilityHeading = true },
                LinearLayout.LayoutParams(0, -2, 1f))
            addView(VoiceAction(this@MilaVoiceActivity, true, true).apply {
                contentDescription = "STOP. Przerwij odsłuch lub sprawdzanie głosów"
                isHapticFeedbackEnabled = true
                setOnClickListener {
                    val sample = sampleName
                    halt()
                    status.text = if (sample == null) "Zatrzymano." else "Zatrzymano próbkę $sample."
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
            })
        }
        root.addView(header, -1, -2)
        val list = column().apply { setPadding(ice(18), ice(10), ice(18), ice(24)) }
        current = label("", 20, Ice.frost, true)
        status = label("Odsłuch działa bez internetu. STOP przerywa odtwarzanie.", 16).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        list.addView(current)
        list.addView(status)
        list.addView(action("Odczytaj głosy i moje wybory", ::readChoices))
        catalog = MilaVoices.catalog(this)
        list.addView(profile("local", "Justyna"))
        list.addView(label("Próbki ElevenLabs", 22, Ice.white, true).apply { isAccessibilityHeading = true })
        if (hasSamples) list.addView(label(
            "Naciśnij imię, by posłuchać. Zapamiętanie próbki na telefonie nie zmienia głosu rozmowy.", 16))
        access = label("", 16)
        list.addView(access)
        checkServer = action("Sprawdź głosy na serwerze", ::checkVoices).apply { visibility = View.GONE }
        list.addView(checkServer)
        MilaVoices.profiles.forEach { (id, group) -> list.addView(profile(id, group.heading)) }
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
        isSingleLine = false
        ellipsize = null
        setTextColor(Ice.frost)
        textSize = 17f
        minimumHeight = ice(52)
        setPadding(ice(10), ice(8), ice(10), ice(8))
        background = touch(Ice.night, 15)
        filterTouchesWhenObscured = true
        setOnClickListener { if (this@MilaVoiceActivity.foreground) run() }
    }

    private fun readChoices() {
        val checking = query != null
        if (!acquire()) return
        // Acquiring audio cancels any in-flight check. Read one snapshot after cancellation.
        if (checking) status.text = "Przerwano sprawdzanie głosów."
        refresh()
        val selected = MilaVoices.selected(this)
        val messages = mutableListOf("Stop u góry przerywa odsłuch. ${current.text}")
        messages.addAll(access.text.toString().split(". ").map { it.trimEnd('.') + "." })
        val favorites = MilaVoices.profiles.keys.mapNotNull { group ->
            auditions.favorite(group)?.let { MilaVoices.variantId(group, it) }
        }
        val previews = MilaVoices.profiles.keys.flatMap { group ->
            auditions.variants(group).map { MilaVoices.variantId(group, it) }
        }
        if (selected in favorites) messages[0] += " Ta próbka jest zapamiętana."
        fun listNames(label: String, ids: List<String>) {
            for (group in ids.chunked(5)) {
                messages.add("$label. " + group.joinToString(". ") {
                    MilaVoices.name(it) + if (it in favorites) ", zapamiętana" else ""
                } + ".")
            }
        }
        listNames("Pozostałe głosy do rozmowy", catalog.available - selected)
        listNames("Próbki do odsłuchu", previews - catalog.available.toSet() - selected)
        listNames("Brak pliku próbki", favorites - previews.toSet() - selected)
        readingChoices = true
        playParts(messages.iterator(), generation)
    }

    // LocalAudio applies its timeout to each utterance. Keep one audio focus and STOP generation.
    private fun playParts(parts: Iterator<String>, id: Long) {
        if (generation != id || !active || !foreground) return
        local.say(parts.next(), 1f, {}) { ok ->
            if (ok && parts.hasNext()) playParts(parts, id) else complete(id, ok)
        }
    }

    private fun LinearLayout.compare(id: String) {
        val samples = auditions.variants(id)
        var heard: Int? = null
        val buttons = mutableMapOf<Int, Button>()
        val stacked = resources.configuration.let { it.fontScale > 1.1f || it.screenWidthDp < 380 }
        val row = if (stacked) column() else LinearLayout(context)
        val choice = label("", 16, Ice.frost, true)
        lateinit var save: Button
        fun update() {
            val favorite = auditions.favorite(id)
            val candidate = auditions.candidate(id, heard)
            choice.text = when {
                favorite == null && samples.isEmpty() -> "Brak próbki w tej wersji."
                favorite == null -> "Posłuchaj i zapamiętaj swój wybór"
                favorite !in samples -> "Brak zapisanej próbki ${auditions.name(id, favorite)}."
                else -> "Zapamiętano głos ${auditions.name(id, favorite)}"
            }
            for ((number, button) in buttons) {
                val chosen = number == candidate
                button.isSelected = chosen
                button.setTextColor(if (chosen) Ice.ink else Ice.frost)
                button.background = touch(if (chosen) Ice.frost else Ice.night, 15)
                button.contentDescription = "Posłuchaj. ${auditions.name(id, number)}" +
                    if (number == favorite) ". Zapamiętana" else ""
            }
            save.isEnabled = candidate != null
            save.setTextColor(if (save.isEnabled) Ice.frost else Ice.quiet)
            save.text = auditions.action(id, heard)
            save.contentDescription = "${save.text}. Tylko próbka na telefonie."
            if (this@MilaVoiceActivity.foreground) refreshChoices()
        }
        for (number in samples) {
            val button = action(auditions.name(id, number)) {
                heard = null
                update()
                preview(id, number) {
                    heard = number
                    update()
                }
            }
            buttons[number] = button
            val params = if (stacked) LinearLayout.LayoutParams(-1, -2)
                else LinearLayout.LayoutParams(0, -2, 1f)
            if (number != samples.first()) {
                if (stacked) params.topMargin = ice(6) else params.marginStart = ice(6)
            }
            row.addView(button, params)
        }
        save = action("") {
            val number = auditions.candidate(id, heard) ?: return@action
            halt()
            val ok = auditions.toggle(id, number)
            val name = auditions.name(id, number)
            update()
            announce(when {
                !ok -> "Próbka $name jest niedostępna. Wybierz inny głos."
                auditions.favorite(id) == number -> "Zapamiętałam głos $name na tym telefonie. Głos rozmowy bez zmian."
                else -> "Usunęłam próbkę $name z ulubionych. Głos rozmowy bez zmian."
            })
        }
        addView(choice)
        if (samples.isNotEmpty()) addView(row)
        addView(save, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ice(8) })
        // STOP during the introduction must not select a previous favorite for conversation.
        if (samples.isNotEmpty()) addVoiceChoice { heard?.let { MilaVoices.variantId(id, it) } }
        update()
    }

    private fun LinearLayout.addVoiceChoice(target: () -> String?) {
        val button = action("") { target()?.let(::selectVoice) }
        choices[button] = target
        addView(button, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ice(8) })
    }

    private fun profile(id: String, heading: String): View {
        val name = MilaVoices.name(id)
        return column().apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, ice(10), 0, ice(10)) }
            setPadding(ice(16), ice(10), ice(16), ice(14))
            background = surface(Ice.surface, 22, Ice.stroke)
            addView(label(heading, 21, Ice.white, true).apply { isAccessibilityHeading = true })
            if (id == "local") addView(label("Czyta odpowiedzi bez internetu.", 16))
            val comparison = auditions.variants(id).isNotEmpty() || auditions.favorite(id) != null
            if (comparison) compare(id)
            if (catalog.canPreview(id)) {
                addView(action("Posłuchaj głosu do rozmowy. $name") { preview(id) })
                addVoiceChoice { id }
            } else if (!comparison) {
                addView(label("Brak próbki w tej wersji.", 16, Ice.warm))
            }
        }
    }

    private fun refresh() {
        val selected = MilaVoices.selected(this)
        val previous = catalog
        val previousTitle = current.text
        catalog = MilaVoices.catalog(this)
        current.text = "Głos rozmowy. " + MilaVoices.name(selected) + when {
            selected in catalog.available -> "."
            !catalog.canPreview(selected) -> ". Brak oryginalnej próbki."
            catalog.unconfirmed -> ". Dostępność jeszcze niepotwierdzona."
            else -> ". Obecnie niedostępny."
        }
        refreshChoices()
        if (readingChoices && (previous.available != catalog.available || previousTitle != current.text)) {
            halt()
            warn("Lista głosów zmieniła się. Odczytaj ją ponownie.")
        }
    }

    private fun refreshChoices() {
        val selected = MilaVoices.selected(this)
        val available = catalog.available
        for ((button, target) in choices) {
            val id = target()
            button.visibility = if (id == "local" || checkServer.visibility == View.VISIBLE) View.VISIBLE else View.GONE
            val name = id?.let(MilaVoices::name)
            button.isEnabled = id != null && id in available && id != selected
            button.isSelected = id == selected
            button.text = when {
                id == null -> "Posłuchaj próbki, aby wybrać głos do rozmowy"
                id !in available && catalog.unconfirmed -> "$name. Najpierw sprawdź głosy na serwerze."
                id !in available -> "$name. Głos niedostępny na serwerze."
                id == selected -> "$name. Wybrany głos rozmowy"
                else -> "Wybierz do rozmowy. $name"
            }
            button.setTextColor(if (button.isEnabled) Ice.ink else Ice.quiet)
            button.background = touch(if (button.isEnabled) Ice.frost else Ice.surface, 15)
        }
    }

    private fun selectVoice(id: String) {
        halt()
        val ok = MilaVoices.choose(this, id)
        refresh()
        val message = if (ok) "Głos rozmowy. " + MilaVoices.name(id) + "."
            else "Ten głos jest niedostępny. Możesz wybrać Justynę."
        announce(message)
    }

    private fun announce(message: String) {
        status.text = message
        current.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        if (!exploring) speak(message)
    }

    private fun warn(message: String) {
        status.text = message
        // Never speak onto a new route after disconnection. Respect system touch feedback settings.
        previewFailureFeedback(Build.VERSION.SDK_INT, foreground)?.let { status.performHapticFeedback(it) }
    }

    private fun acquire(): Boolean {
        halt()
        active = foreground && runCatching {
            audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }.getOrDefault(false)
        if (!active) warn("Dźwięk jest zajęty. Spróbuj ponownie.")
        return active
    }

    private fun speak(text: String) {
        if (!acquire()) return
        val id = generation
        local.say(text, 1f, {}) { ok -> complete(id, ok) }
    }

    private fun preview(voice: String, number: Int? = null, started: () -> Unit = {}) {
        if (voice == "local") return speak(MilaVoices.SAMPLE)
        if (!acquire()) return
        val id = generation
        sampleName = number?.let { auditions.name(voice, it) }
        val previewId = number?.let { MilaVoices.variantId(voice, it) } ?: voice
        if (sampleName != null && !exploring) status.text = "Odsłuch próbki $sampleName."
        val player = runCatching {
            MilaVoiceStream(this, started, { ok -> complete(id, ok) }, local.currentRoute)
        }.getOrElse { return complete(id, false) }
        stream = player
        fun play() {
            if (id != generation || !active) return
            reader.execute {
                val bytes = MilaVoices.preview(applicationContext, previewId)
                if (bytes != null) player.write(bytes)
                player.finish()
            }
        }
        if (number == null || exploring) play()
        else local.say("Próbka. $sampleName.", 1f, {}) { ok ->
            if (ok) play() else complete(id, false)
        }
    }

    private fun complete(id: Long, ok: Boolean) {
        if (generation != id || !active) return
        val sample = sampleName
        halt()
        if (ok && sample != null) status.text = "Koniec próbki $sample."
        if (!ok) warn("Nie udało się odtworzyć dźwięku. Spróbuj jeszcze raz lub wybierz Justynę.")
    }

    private fun interrupt() {
        halt()
        warn("Odsłuch przerwany. Sprawdź wyjście dźwięku i spróbuj ponownie.")
    }

    private fun halt() {
        generation++
        readingChoices = false
        sampleName = null
        query?.stop()
        query = null
        checkServer.isEnabled = true
        stream?.stop()
        stream = null
        if (!active) return
        active = false
        local.stop()
        audio.abandonAudioFocusRequest(focus)
    }

    private fun checkVoices() {
        halt()
        val profile = runCatching { MilaVault.read(this) }.getOrNull()
        if (profile?.externalVoice != true || !MilaEndpoint.provisionable)
            return announce("Brak połączenia z usługą głosową. Próbki działają bez internetu.")
        MilaVoices.updateServer(this, null)
        val client = MilaClient(profile)
        query = client
        checkServer.isEnabled = false
        status.text = "Sprawdzam głosy na serwerze."
        kotlin.concurrent.thread(name = "Mila-catalog", isDaemon = true) {
            val voices = runCatching { client.voices().takeUnless { client.checkOnly } }.getOrNull()
            runOnUiThread {
                if (foreground && query === client) {
                    query = null
                    checkServer.isEnabled = true
                    MilaVoices.updateServer(this, voices)
                    val names = MilaVoices.available(this).joinToString(", ") { MilaVoices.name(it) }
                    announce(if (voices == null) "Nie potwierdziłam głosów. Możesz wybrać Justynę."
                        else "Głosy dostępne do rozmowy. $names.")
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        MilaVoices.updateServer(this, null)
        MilaVoices.observe { runOnUiThread { if (foreground) refresh() } }
        val previews = hasSamples || MilaVoices.profiles.keys.any(catalog::canPreview)
        val allowed = previews && MilaEndpoint.provisionable &&
            runCatching { MilaVault.read(this)?.externalVoice }.getOrNull() == true
        checkServer.visibility = if (allowed) View.VISIBLE else View.GONE
        access.text = when {
            !previews -> "W tej wersji jest tylko Justyna."
            !MilaEndpoint.provisionable -> "To wydanie działa lokalnie. Głosy ElevenLabs są dostępne tylko do odsłuchu."
            !allowed -> "Do rozmowy głosem ElevenLabs potrzebujesz połączenia i zgody w ustawieniach Mili."
            else -> "Sprawdź głosy na serwerze. Po odsłuchu naciśnij Wybierz do rozmowy. " +
                "Po wybraniu głosu ElevenLabs serwer przekaże tam tekst odpowiedzi online. Odczyty telefonu pozostaną lokalne."
        }
        local.onRouteLost = ::interrupt
        registerReceiver(unplug, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        refresh()
    }

    override fun onPause() {
        foreground = false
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

internal fun previewFailureFeedback(api: Int, foreground: Boolean): Int? = when {
    !foreground -> null
    api >= 30 -> HapticFeedbackConstants.REJECT
    else -> HapticFeedbackConstants.LONG_PRESS
}
