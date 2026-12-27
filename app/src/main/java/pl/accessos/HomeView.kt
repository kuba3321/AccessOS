package pl.accessos

import android.Manifest.permission.RECORD_AUDIO
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.animation.ValueAnimator
import android.os.Build
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*

class HomeView @JvmOverloads constructor(
    context: Context,
    onPress: () -> Unit = {},
    onCommand: (String) -> Unit = {},
    private val source: DialogueSource? = null,
    onReset: () -> Unit = {},
    private val onStyle: (StyleAction) -> Unit = {},
    onLocal: () -> Unit = {},
    private val onMicrophone: () -> Unit = {},
    private val onDiagnostic: (String) -> Unit = {},
    private val onReadGuide: () -> Unit = {},
    onSettings: () -> Unit = {}
) : FrameLayout(context) {
    private enum class Page { HOME, SETUP, INFO, PHONE, GUIDE }

    private fun dp(value: Int) = context.ice(value)
    private fun row() = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun vertical() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }
    private fun layout(w: Int = -1, h: Int = -2, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
    private fun LinearLayout.gap(height: Int, weight: Float = 0f) =
        addView(Space(context), layout(-1, dp(height), weight))
    private fun text(value: String, size: Int, color: Int = Ice.white, strong: Boolean = false) =
        context.type(value, size, color, strong)

    internal val mobile = source == null && context is MainActivity && context !is PracticeActivity &&
        context.checkSelfPermission(android.Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED
    internal var localNext = false
    private val screenWidth = resources.configuration.screenWidthDp
    private val screenHeight = resources.configuration.screenHeightDp
    private val lowLandscape = screenWidth > screenHeight && screenHeight < 540
    private val compact = screenWidth < 355 || resources.configuration.fontScale > 1.3f
    private val home = vertical()
    private val upper = vertical()
    private val heading = ScrollView(context)
    private val column = vertical()
    private val lower = ScrollView(context)
    private val pages = ScrollView(context)
    private val options = vertical()
    private var page = Page.HOME
    private var restorePreferences = false
    private val title = text("", if (lowLandscape || compact) 28 else 38, strong = true).apply {
        letterSpacing = -0.035f
        isAccessibilityHeading = true
    }
    private val detail = text("", 17, Ice.quiet).apply { setLineSpacing(dp(3).toFloat(), 1f) }
    private val signature = MilaSculpture(context)
    private val badge = context.modeLabel().apply { id = View.generateViewId() }
    private val shortcuts = vertical()
    private val talk = VoiceAction(context, false)
    private val stop = VoiceAction(context, true).apply { visibility = GONE }
    private val settings = Button(context)
    private val offline = object : Button(context) {
        override fun performClick(): Boolean = isShown && isEnabled &&
            SystemClock.uptimeMillis() >= talk.enableAfterMs && super.performClick()

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN && event.eventTime < talk.enableAfterMs) return false
            return super.dispatchTouchEvent(event)
        }
    }
    private val help = text("", 15, Ice.quiet)
    private val example = text("", 18, Ice.white, true)
    private val mode = Button(context)
    private var questions = false
    private var previous = Screen()
    private val tests = vertical()
    private val keys = mutableListOf<Button>()
    private val draft = EditText(context)
    private val ask = Button(context)
    private val preferences = mutableListOf<Pair<StyleAction, Button>>()
    private var style = SpeakingStyle()
    private val live = Switch(context)
    private val microphone = text("", 15, Ice.quiet)
    private val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        progressTintList = ColorStateList.valueOf(Ice.frost)
        progressBackgroundTintList = ColorStateList.valueOf(Ice.stroke)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    init {
        background = context.milaBackground()
        setOnApplyWindowInsetsListener { _, insets ->
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT >= 30) {
                val area = insets.getInsets(WindowInsets.Type.systemBars() or
                    WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                setPadding(area.left, area.top, area.right, area.bottom)
            } else {
                setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        val span = if (screenWidth > 640) dp(596) else LayoutParams.MATCH_PARENT
        val homeSpan = if (lowLandscape) LayoutParams.MATCH_PARENT else span
        addView(home, LayoutParams(homeSpan, -1, Gravity.CENTER_HORIZONTAL))
        addView(pages, LayoutParams(span, -1, Gravity.CENTER_HORIZONTAL))
        pages.visibility = GONE
        pages.addView(options, LayoutParams(-1, -2))
        options.setPadding(dp(20), dp(12), dp(20), dp(28))

        // Keep the action on the physical centre line, even when a disclosure,
        // large fonts, mail controls or an error need their own scroll area.
        heading.isFillViewport = true
        heading.addView(upper, LayoutParams(-1, -2))
        lower.isFillViewport = true
        lower.addView(column, LayoutParams(-1, -2))
        if (mobile) {
            talk.filterTouchesWhenObscured = true
            stop.accessibilityTraversalBefore = badge.id
        }
        talk.setOnClickListener { if (!previous.active) onPress() }
        stop.setOnClickListener { if (previous.active) onPress() }
        home.setPadding(0, dp(4), 0, dp(4))
        if (lowLandscape) {
            // Share the width instead of using two short vertical scrollports.
            // Both side columns may scroll independently; STOP never scrolls.
            home.addView(header(), layout())
            val body = row().apply { isBaselineAligned = false }
            body.addView(heading, layout(0, -1, 1f))
            val action = FrameLayout(context)
            action.addView(talk, LayoutParams(-2, -2, Gravity.CENTER))
            action.addView(stop, LayoutParams(-2, -2, Gravity.CENTER))
            body.addView(action, layout(if (compact) -2 else dp(166)))
            body.addView(lower, layout(0, -1, 1f))
            home.addView(body, layout(-1, 0, 1f))
            // Balance the app bar while keeping space for the controls on small displays.
            home.gap(if (screenHeight >= 360) 54 else 30)
            upper.setPadding(dp(14), 0, dp(12), 0)
            column.setPadding(dp(6), 0, dp(12), 0)
            column.gravity = Gravity.CENTER
        } else {
            val head = vertical()
            head.addView(header(), layout())
            head.addView(heading, layout(-1, 0, 1f))
            home.addView(head, layout(-1, 0, 1f))
            home.addView(talk, layout(-2))
            home.addView(stop, layout(-2))
            home.addView(lower, layout(-1, 0, 1f))
            upper.setPadding(dp(24), dp(8), dp(24), dp(18))
            column.setPadding(dp(20), dp(20), dp(20), dp(16))
        }
        upper.gap(0, 1f)
        val artHeight = if (lowLandscape) 56 else ((screenHeight - 560) / 2).coerceIn(60, 156)
        upper.addView(signature, layout(-1, dp(artHeight)).apply { bottomMargin = dp(12) })
        upper.addView(title, layout())
        upper.gap(10)
        upper.addView(detail, layout())
        upper.gap(8, .65f)

        settings.apply {
            setText(R.string.open_permissions)
            isAllCaps = false
            minimumHeight = dp(50)
            setTextColor(Ice.frost)
            background = context.touch()
            setOnClickListener { onSettings() }
            visibility = GONE
        }
        column.addView(settings, layout())
        if (source == null && !mobile) column.addView(shortcut().apply {
            setText(R.string.mila_launch)
            setOnClickListener {
                if (!previous.active) {
                    if (!SystemAssistant.isSelected(context) || !LiveSetup.enabled(context) ||
                        context.checkSelfPermission(RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) open(Page.SETUP)
                    else context.startActivity(Intent(context, AssistantShortcut::class.java).setAction(Intent.ACTION_MAIN))
                }
            }
        }, layout())
        column.addView(help, layout())
        column.addView(progress, layout(-1, dp(12)).apply { setMargins(dp(24), 0, dp(24), 0) })
        example.setPadding(0, dp(7), 0, dp(8))
        if (!mobile) column.addView(example, layout())
        if (lowLandscape) column.gap(4) else column.gap(8, 1f)
        when {
            mobile -> {
                shortcuts.apply {
                    background = null
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                }
                fun rowAction(button: Button, title: Int, icon: Glyph, action: () -> Unit) {
                    button.apply {
                        setText(title)
                        isAllCaps = false
                        textSize = 17f
                        typeface = Ice.medium
                        setTextColor(Ice.white)
                        minimumHeight = dp(56)
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                        background = context.touch(0, 20)
                        stateListAnimator = null
                        isSingleLine = false
                        ellipsize = null
                        setPadding(dp(18), dp(12), dp(14), dp(12))
                        compoundDrawablePadding = dp(14)
                        setCompoundDrawablesRelative(
                            IceIcon(context, icon, Ice.frost, 24), null,
                            IceIcon(context, Glyph.NEXT, Ice.quiet, 19), null)
                        filterTouchesWhenObscured = true
                        setOnClickListener { if (!previous.active && page == Page.HOME) action() }
                    }
                    shortcuts.addView(button, layout())
                }
                rowAction(shortcut(), R.string.day48, Glyph.MARK) {
                    context.startActivity(Intent(context, DailyActivity::class.java))
                }
                rowAction(shortcut(), R.string.mila_voices, Glyph.VOICE) {
                    context.startActivity(Intent(context, MilaVoiceActivity::class.java))
                }
                rowAction(shortcut(), R.string.mila_phone, Glyph.PHONE) { open(Page.PHONE) }
                rowAction(offline, R.string.mila_local_action, Glyph.LOCAL, onLocal)
                rowAction(shortcut(), R.string.mila_guide, Glyph.INFO) { open(Page.GUIDE) }
                rowAction(shortcut(), R.string.mila_settings, Glyph.SETUP) { open(Page.SETUP) }
                column.addView(shortcuts, layout())
            }
            source == null -> buildShortcuts(onCommand)
            !source.realtime -> buildDialogue(onCommand, onReset)
            source.deviceMode -> column.addView(ScreenLab.panel(context), layout())
            source == DialogueSource.PRACTICE -> buildPreferences(column, false)
        }
    }

    private fun header() = row().apply {
        setPadding(dp(18), dp(6), dp(8), 0)
        if (!compact && !mobile) addView(ImageView(context).apply {
            setImageDrawable(IceIcon(context, Glyph.VOICE, Ice.frost, 25))
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, layout(dp(32), dp(48)))
        addView(text(if (mobile) "Mila" else "AccessOS", 24, strong = true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            letterSpacing = -.025f
            setPadding(dp(6), 0, 0, 0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, layout(0, -2, 1f))
        if (mobile) addView(badge, layout(-2))
        else addView(text("●  " + (source?.label ?: "Offline"), 13,
            if (source?.isCloud == true) Ice.warm else Ice.frost, true).apply {
            setPadding(dp(4), 0, dp(6), 0)
            maxLines = 2
        }, layout(-2))
        addView(context.iconAction(Glyph.SETUP, "Ustawienia AccessOS") {
            if (!previous.active) open(Page.SETUP)
        }, layout(dp(48), dp(48)))
    }

    internal fun showStart() {
        if (previous.active) return
        open(Page.HOME)
        guardStart()
    }

    internal fun back(): Boolean {
        if (page == Page.HOME) return false
        open(if (page == Page.INFO) Page.SETUP else Page.HOME)
        return true
    }

    internal fun refreshSetup() {
        if (mobile && page == Page.HOME) render(previous)
        if (page != Page.SETUP) return
        live.isChecked = LiveSetup.enabled(context)
        microphone.text = if (context.checkSelfPermission(RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            "Dostęp do mikrofonu przyznany" else "Brak dostępu do mikrofonu"
    }

    private fun open(next: Page) {
        if (next != Page.HOME && previous.active) return
        page = next
        home.visibility = if (page == Page.HOME) VISIBLE else GONE
        pages.visibility = if (page == Page.HOME) GONE else VISIBLE
        preferences.removeAll { it.second.tag == "settings" }
        options.removeAllViews()
        if (page == Page.HOME) return refreshSetup()
        val name = when (page) {
            Page.SETUP -> "Ustawienia"
            Page.PHONE -> context.getString(R.string.mila_phone)
            Page.GUIDE -> context.getString(R.string.mila_guide)
            else -> "Diagnostyka"
        }
        pages.accessibilityPaneTitle = name
        options.addView(row().apply {
            addView(context.iconAction(Glyph.BACK, "Wróć") { back() }, layout(dp(48), dp(48)))
            addView(text(name, 25, strong = true).apply {
                isAccessibilityHeading = true
                gravity = Gravity.START
            }, layout(0, -2, 1f))
        }, layout())
        when (page) {
            Page.SETUP -> buildSettings()
            Page.GUIDE -> buildGuide()
            Page.PHONE -> {
                note("Wybierz informację. Mila odczyta ją na głos bez mikrofonu i internetu. Środek ekranu zatrzymuje mowę.")
                diagnosticNames.forEach { (field, title) ->
                    setting(title) { if (!previous.active) { open(Page.HOME); onDiagnostic(field) } }
                }
            }
            else -> buildDiagnostics()
        }
        pages.scrollTo(0, 0)
        pages.animate().cancel()
        pages.alpha = 1f
        if (ValueAnimator.areAnimatorsEnabled() && !context.reducedMilaMotion) {
            pages.alpha = .75f
            pages.animate().alpha(1f).setDuration(150).start()
        }
    }

    private fun section(name: String) {
        options.gap(24)
        options.addView(text(name, 16, Ice.frost, true).apply {
            gravity = Gravity.START
            isAccessibilityHeading = true
        }, layout())
        options.gap(10)
    }

    private fun note(content: String) {
        options.addView(text(content, 16, Ice.quiet).apply {
            gravity = Gravity.START
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(6), 0, dp(10))
        }, layout())
    }

    private fun setting(label: String, action: () -> Unit) {
        val ownerPage = page
        options.addView(Button(context).apply {
            text = label
            filterTouchesWhenObscured = true
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            textSize = 17f
            isAllCaps = false
            minimumHeight = dp(58)
            setTextColor(Ice.white)
            setPadding(dp(16), dp(10), dp(12), dp(10))
            compoundDrawablePadding = dp(8)
            background = context.touch(0, 17)
            setCompoundDrawablesRelative(null, null, IceIcon(context, Glyph.NEXT, Ice.quiet, 20), null)
            setOnClickListener { if (!previous.active && page == ownerPage) action() }
        }, layout().apply { topMargin = dp(7) })
    }

    private fun buildGuide() {
        setting("Odczytaj krótką instrukcję") {
            open(Page.HOME)
            onReadGuide()
        }
        section("Zacznij od środka ekranu")
        note("Wybierz Mów. Jeśli usłyszysz informację o połączeniu, naciśnij Mów ponownie, żeby się zgodzić. Po podwójnej wibracji zadaj pytanie.")
        section("Rozmawiaj online")
        note("Zapytaj na przykład „Jak działa Bluetooth?”. Po odpowiedzi poczekaj na sygnał i dopytaj bez naciskania przycisku.")
        section("Sprawdź swój telefon")
        note("Zapytaj „Ile mam baterii?” albo wybierz Sprawdź telefon na ekranie głównym. Ten przycisk działa także bez mikrofonu i internetu.")
        section("Zmień głos")
        note("Jeśli masz dostęp do głosów online, poproś o zmianę głosu na Elarę, Hekate lub Lirę. W ustawieniach możesz posłuchać próbek.")
        section("Zatrzymaj i zacznij od nowa")
        note("Wybierz Zakończ rozmowę na dole lub dotknij środka ekranu. Jeśli stracisz połączenie, wybierz rozmowę bez internetu albo sprawdź połączenie w ustawieniach.")
    }

    private fun buildSettings() {
        val lab = !mobile && context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        val disclosure = "Mila słucha kolejnych pytań do końca rozmowy. Stop natychmiast wyłącza mikrofon. " +
            "Bez serwera dostępne są podstawowe informacje z telefonu. Przed rozmową online usłyszysz, kto otrzyma głos i tekst." +
            if (lab) " W trybie testowym po sparowaniu tekst i etykiety z Pracowni mogą trafić na komputer." else ""
        section("Rozmowa")
        live.apply {
            setText(if (mobile) R.string.mila_role else R.string.mila_option)
            textSize = 20f
            typeface = Ice.medium
            setTextColor(Ice.white)
            isSaveEnabled = false
            minimumHeight = dp(56)
            switchPadding = dp(10)
            setOnClickListener {
                if (isChecked) {
                    isChecked = false
                    AlertDialog.Builder(context)
                        .setTitle("Włączyć AccessOS Live?")
                        .setMessage(disclosure)
                        .setNegativeButton("Anuluj", null)
                        .setPositiveButton("Włącz") { _, _ ->
                            if (!previous.active && page == Page.SETUP) {
                                LiveSetup.enable(context, true)
                                refreshSetup()
                            }
                        }.create().apply {
                            window?.setBackgroundDrawable(android.graphics.drawable.InsetDrawable(
                                context.surface(Ice.surface, 24, Ice.stroke), dp(12)
                            ))
                            show()
                            getButton(AlertDialog.BUTTON_NEGATIVE).apply {
                                isAllCaps = false
                                setTextColor(Ice.quiet)
                                background = context.touch(0, 24)
                                minimumHeight = dp(48)
                            }
                            getButton(AlertDialog.BUTTON_POSITIVE).apply {
                                isAllCaps = false
                                setTextColor(Ice.ink)
                                background = context.touch(Ice.frost, 24)
                                minimumHeight = dp(48)
                                setPadding(dp(20), 0, dp(20), 0)
                            }
                        }
                } else {
                    LiveSetup.enable(context, false)
                    refreshSetup()
                }
            }
        }
        options.addView(live, layout())
        note(disclosure)
        setting("Pamięć Mili") { context.startActivity(Intent(context, MemoryActivity80::class.java)) }
        setting("Głos Mili") { context.startActivity(Intent(context, MilaVoiceActivity::class.java)) }
        if (context.checkSelfPermission(android.Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED)
            setting("Połączenie Mili") { context.startActivity(Intent(context, MilaSetupActivity::class.java)) }
        if (mobile) {
            options.addView(Switch(context).apply {
                setText(R.string.mila_motion)
                textSize = 17f
                setTextColor(Ice.white)
                isSaveEnabled = false
                minimumHeight = dp(58)
                switchPadding = dp(12)
                isChecked = context.reducedMilaMotion
                setOnCheckedChangeListener { _, disabled ->
                    context.reducedMilaMotion = disabled
                    signature.setMotionAllowed(!disabled)
                }
            }, layout())
        }
        section("Uprawnienia")
        setting("Domyślny asystent") { LiveSetup.requestRole(context) }
        if (lab && !mobile) setting("Usługa dostępności") { LiveSetup.accessibility(context) }
        setting("Mikrofon", onMicrophone)
        microphone.gravity = Gravity.START
        options.addView(microphone, layout())
        refreshSetup()
        if (source?.realtime == true) {
            section("Sposób mówienia")
            buildPreferences(options, true)
        }
        if (mobile) section("Ćwiczenia")
        if (mobile) setting("Ćwiczenia offline z przykładowym mailem") {
            context.startActivity(Intent(context,PracticeActivity::class.java))
        }
        if (!mobile || lab) {
            section("Dla dewelopera")
            setting("Diagnostyka") { open(Page.INFO) }
        }
    }

    private fun buildDiagnostics() {
        section("Aplikacja")
        @Suppress("DEPRECATION")
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        note("AccessOS " + version + "\nAndroid " + Build.VERSION.RELEASE + "  ·  API " + Build.VERSION.SDK_INT)
        section("Rozmowa")
        note((source?.label ?: "Offline") + "\n" + (source?.recipientHint ?: "Lokalne rozpoznawanie i synteza mowy"))
        val stats = previous.stats
        if (stats != null) {
            note("Pierwszy fragment odpowiedzi po " + stats.ttftMs + " ms\nOdczyty urządzenia: " + stats.tools.size)
        }
        section("AccessOS Live")
        note(if (LiveSetup.enabled(context)) "Włączony w aplikacji" else "Wyłączony w aplikacji")
        note(if (context.checkSelfPermission(RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            "Dostęp do mikrofonu przyznany" else "Brak dostępu do mikrofonu")
    }

    private fun buildPreferences(parent: LinearLayout, settingsPage: Boolean) {
        StyleAction.entries.chunked(if (compact) 1 else 2).forEach { actions ->
            val strip = row()
            for (action in actions) {
                val control = shortcut().apply {
                    if (settingsPage) tag = "settings"
                    setTextColor(when (action) {
                        StyleAction.HEAR -> Ice.frost
                        StyleAction.CLEAR -> Ice.warm
                        else -> Ice.white
                    })
                    setOnClickListener {
                        if (!previous.active) {
                            restorePreferences = page == Page.SETUP
                            onStyle(action)
                        }
                    }
                }
                preferences.add(action to control)
                strip.addView(control, layout(0, -2, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
            }
            parent.addView(strip, layout())
        }
        style(style)
    }

    internal fun style(value: SpeakingStyle?) {
        if (value == null) return
        style = value
        for ((action, button) in preferences) {
            val (label, description) = when (action) {
                StyleAction.LENGTH -> value.lengthLabel to "Długość odpowiedzi. " + value.lengthLabel + ". Naciśnij, aby zmienić"
                StyleAction.ADDRESS -> value.addressLabel to "Forma zwracania się. " + value.addressLabel + ". Naciśnij, aby zmienić"
                StyleAction.HEAR -> "Odsłuchaj" to "Odsłuchaj zapisane preferencje"
                StyleAction.CLEAR -> "Usuń" to "Usuń zapisane preferencje i przywróć ustawienia początkowe"
            }
            if (button.text != label) button.text = label
            if (button.contentDescription != description) button.contentDescription = description
        }
    }

    fun clearDraft() {
        draft.text.clear()
        draft.clearFocus()
    }

    private fun shortcut() = Button(context).apply {
        isAllCaps = false
        textSize = 16f
        setTextColor(Ice.white)
        setPadding(dp(4), dp(9), dp(4), dp(9))
        minHeight = dp(52)
        minimumHeight = dp(52)
        stateListAnimator = null
        background = context.touch()
    }

    private fun buildDialogue(onCommand: (String) -> Unit, onReset: () -> Unit) {
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(text("Rozmowa", 16, Ice.quiet, true).apply {
            gravity = Gravity.START
        }, layout(0, -2, 1f))
        row.addView(mode.apply {
            setText(R.string.new_conversation)
            contentDescription = "Nowa rozmowa. Wyczyść pamięć rozmowy"
            isAllCaps = false
            textSize = 16f
            setTextColor(Ice.frost)
            minimumHeight = dp(48)
            background = context.touch(0)
            setPadding(dp(14), 0, dp(14), 0)
            setOnClickListener {
                clearDraft()
                onReset()
            }
        }, layout(-2))
        column.addView(row, layout())
        column.gap(10)
        fun submit() {
            val text = draft.text.toString().trim()
            if (previous.active || text.isBlank()) return
            context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
            onCommand(text)
        }
        val editor = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        draft.apply {
            isSaveEnabled = false
            importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
            hint = "Wpisz pytanie"
            setHintTextColor(Ice.quiet)
            textSize = 18f
            setTextColor(Ice.white)
            isSingleLine = true
            minimumHeight = dp(56)
            gravity = Gravity.CENTER_VERTICAL
            imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_SEND) { submit(); true } else false
            }
            setPadding(dp(14), 0, dp(14), 0)
            background = context.surface(Ice.surface, 16, Ice.stroke)
        }
        editor.addView(draft, layout(0, dp(56), 1f))
        editor.addView(ask.apply {
            setText(R.string.ask)
            isAllCaps = false
            textSize = 17f
            setTextColor(Ice.ink)
            minHeight = dp(56)
            minimumHeight = dp(56)
            typeface = Ice.medium
            background = context.touch(Ice.frost)
            setPadding(dp(15), 0, dp(15), 0)
            setOnClickListener { submit() }
        }, layout(-2).apply { marginStart = dp(8) })
        column.addView(editor, layout())
    }

    private fun buildShortcuts(onCommand: (String) -> Unit) {
        column.addView(row().apply {
            addView(text("Skróty", 16, Ice.quiet, true).apply {
                gravity = Gravity.START
                isAccessibilityHeading = true
                setPadding(dp(6), 0, 0, 0)
            }, layout(0, -2, 1f))
            addView(mode.apply {
                isAllCaps = false
                textSize = 16f
                setTextColor(Ice.frost)
                background = context.touch(0)
                minimumHeight = dp(48)
                setPadding(dp(14), 0, dp(8), 0)
                setOnClickListener {
                    questions = !questions
                    render(previous)
                }
            }, layout(-2))
        }, layout())
        repeat(2) {
            val strip = row()
            if (compact) strip.orientation = LinearLayout.VERTICAL
            repeat(3) {
                val key = shortcut().apply {
                    setOnClickListener { if (!previous.active) onCommand(tag as String) }
                }
                keys.add(key)
                val param = if (compact) layout() else layout(0, -2, 1f)
                param.setMargins(dp(3), dp(3), dp(3), dp(3))
                strip.addView(key, param)
            }
            tests.addView(strip, layout())
        }
        column.addView(tests, layout())
    }

    internal fun guardStart() {
        talk.enableAfterMs = SystemClock.uptimeMillis() + maxOf(320, ViewConfiguration.getDoubleTapTimeout())
    }

    fun render(state: Screen) {
        if (previous.mail != null && state.mail == null) questions = false
        if (previous.active && !state.active) guardStart()
        if (state.active && page != Page.HOME) open(Page.HOME)
        if (previous.title != state.title || previous.hint != state.hint) heading.scrollTo(0, 0)
        if (state.active && !previous.active) lower.scrollTo(0, 0)
        previous = state
        title.text = state.title
        detail.text = state.hint
        val signatureHeight = if (lowLandscape) 340 else 690
        signature.visibility = if (state.hint.length > 105 || screenHeight < signatureHeight ||
            resources.configuration.fontScale > 1.3f) GONE else VISIBLE
        stop.visibility = if (state.active) VISIBLE else GONE
        talk.visibility = if (state.active) GONE else VISIBLE
        settings.visibility = if (state.settings) VISIBLE else GONE
        progress.visibility = GONE
        if (mobile) {
            val configured = MilaVault.configured(context)
            val privateMode = localNext || VoicePrivacy96.local(context)
            badge.showMode(homeMode(configured, privateMode, state.active))
            signature.stage(when (state.phase) {
                Phase.SPEAKING -> "Odpowiadam"
                Phase.THINKING -> "Sprawdzam"
                else -> ""
            })
            shortcuts.visibility = if (state.active) GONE else VISIBLE
            val online = !privateMode && configured
            val permission = context.checkSelfPermission(RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            talk.contentDescription = when {
                !permission -> "Mów. Poproś o dostęp do mikrofonu"
                online -> "Mów. Odsłuchaj informację o połączeniu"
                else -> "Mów. Uruchom mikrofon bez internetu"
            }
            offline.visibility = if (configured && !state.active) VISIBLE else GONE
            if (state.phase == Phase.IDLE && !state.settings) {
                title.setText(R.string.mila_title)
                detail.setText(if (online) R.string.mila_online_hint else R.string.mila_hint)
            }
            help.setText(if (state.active) R.string.mila_stop else if (online)
                R.string.mila_cloud else R.string.mila_example)
            return
        }
        if (source?.realtime == true) {
            for ((_, button) in preferences) {
                button.isEnabled = !state.active
                button.alpha = if (state.active) 0.6f else 1f
            }
            help.setTextColor(if (state.liveStatus == null) Ice.quiet else Ice.frost)
            help.text = state.jobStatus ?: state.liveStatus ?: source.recipientHint
            example.text = when {
                state.liveStatus != null -> "STOP wyłącza mikrofon"
                state.active -> "Naciśnij STOP, aby przerwać"
                source.deviceMode -> "„Co zdążę zrobić przed wyjściem?”"
                else -> "„Czy telefon się ładuje?”"
            }
            if (!state.active && restorePreferences) {
                restorePreferences = false
                open(Page.SETUP)
            }
            return
        }
        if (source != null) {
            if (state.acceptedInput) clearDraft()
            mode.isEnabled = !state.active
            draft.isEnabled = !state.active
            ask.isEnabled = !state.active
            ask.alpha = if (state.active) 0.55f else 1f
            val sources = state.stats?.tools?.mapNotNull { toolLabels[it] }
            help.text = when {
                sources == null -> if (source.isCloud) "Test w chmurze • tylko odczyt" else "Lokalny model • tylko odczyt"
                sources.isEmpty() -> "Odpowiedź bez odczytu telefonu"
                else -> "Odczyt z telefonu • " + sources.joinToString(", ")
            }
            example.text = when {
                state.active -> "Naciśnij STOP, aby przerwać"
                state.stats != null -> "Możesz dopytać"
                else -> "„Ile mam miejsca na zdjęcia?”"
            }
            return
        }
        val mark = state.mail
        help.visibility = if (mark == null && state.active) GONE else VISIBLE
        if (mark != null) {
            val number = (state.readingIndex ?: mark.current) + 1
            progress.visibility = VISIBLE
            progress.max = mark.size
            progress.progress = number
            help.text = context.getString(R.string.position, number, mark.size, mark.pace.label)
            example.text = when {
                state.active -> "Naciśnij STOP, aby przerwać"
                mark.finished -> "„Czytaj od początku”"
                else -> "„Czytaj dalej” lub „Zakończ”"
            }
        } else {
            help.setText(R.string.mila_example_label)
            example.text = if (state.active) "" else "„Przeczytaj wiadomość”"
        }
        mode.text = if (questions) "Sterowanie" else "Pytania"
        mode.contentDescription = if (questions) "Pokaż sterowanie bez mikrofonu" else "Pokaż przykładowe pytania"
        mode.isEnabled = !state.active
        val actions = if (questions && mark != null) listOf(
            "Start" to "O której zaczyna się spotkanie?", "Na którą?" to "O której mam tam być?",
            "Miejsce" to "Gdzie się spotykamy?", "Termin" to "Do kiedy mam potwierdzić?",
            "Skąd wiesz?" to "Skąd wiesz?", "Powtórz" to "Powtórz"
        ) else if (questions) listOf(
            "Salon" to "Jaka jest temperatura w salonie?", "A gabinet?" to "A w gabinecie?",
            "Nastawa" to "Jaka jest nastawa w gabinecie?", "Skąd wiesz?" to "Skąd wiesz?",
            "Powtórz" to "Powtórz", "Czytaj mail" to "Przeczytaj wiadomość"
        ) else if (mark == null) listOf(
            "Godzina" to "Która jest godzina?", "Powtórz" to "Powtórz", "Czytaj mail" to "Przeczytaj wiadomość"
        ) else listOf(
            if (mark.finished) "Od nowa" to "Czytaj od początku" else "Dalej" to "Czytaj dalej",
            "Cofnij" to "Wróć o jedno zdanie", "Powtórz" to "Powtórz ostatnie zdanie",
            if (mark.pace == Pace.NORMAL) "Zwolnij" to "Zwolnij" else "Normalnie" to "Normalne tempo",
            "Godzina" to "Która jest godzina?", "Zakończ" to "Zakończ"
        )
        tests.getChildAt(1).visibility = if (actions.size > 3) VISIBLE else GONE
        tests.alpha = if (state.active) 0.6f else 1f
        actions.forEachIndexed { index, (name, command) ->
            keys[index].apply {
                text = name
                tag = command
                contentDescription = "Test bez mikrofonu. $command"
                isEnabled = !state.active && !(!questions && index == 3 && mark?.finished == true)
                setTextColor(when {
                    index == 0 && mark != null -> Ice.frost
                    index == 5 && !questions -> Ice.warm
                    else -> Ice.white
                })
            }
        }
    }
}
