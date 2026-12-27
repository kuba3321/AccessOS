package pl.accessos

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import kotlin.concurrent.thread

@SuppressLint("SetTextI18n")
class ContactActivity101 : Activity() {
    private val app get() = application as AccessApp
    private val voice get() = app.voice
    private val identity = Identity90.lease()
    private val invalidated: () -> Unit = { finishSafely() }
    @Volatile private var active = false
    @Volatile private var generation = 0L
    @Volatile private var ticket: Handoff91.Ticket? = null
    private var reading: CancellationSignal? = null
    private var dictating = false
    private var fragmentStop: Button? = null
    private var qaContactInput: ShortArray? = null
    private lateinit var body: LinearLayout
    private lateinit var status: TextView
    private lateinit var scroll: ScrollView
    private var external: External? = null
    private var nextRequest = 700
    private var feedback: String? = null

    private enum class Request { CONTACTS, MICROPHONE, PICK }

    private class External(val request: Request, val code: Int, val afterPermission: ((Boolean) -> Unit)?) {
        var result: (() -> Unit)? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = milaBackground()
            isSaveEnabled = false
        }
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bounds = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                view.setPadding(ice(18) + bounds.left, ice(10) + bounds.top, ice(18) + bounds.right, ice(8) + bounds.bottom)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(ice(18) + insets.systemWindowInsetLeft, ice(10) + insets.systemWindowInsetTop,
                    ice(18) + insets.systemWindowInsetRight, ice(8) + insets.systemWindowInsetBottom)
            }
            insets
        }
        val title = type("Kontakty", 24, strong = true).apply {
            id = View.generateViewId()
            isAccessibilityHeading = true
        }
        root.addView(title, -1, -2)
        status = type("Otwieram kontakty", 17, Ice.quiet).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, ice(8), 0, ice(10))
            isSaveEnabled = false
        }
        root.addView(status, -1, -2)
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = ScrollView(this).apply { addView(body) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(button("Stop i powrót", stop = true, run = ::finishSafely).apply {
            accessibilityTraversalBefore = title.id
        }, -1, -2)
        setContentView(root)
        Identity90.attach(invalidated)
    }

    override fun onResume() {
        super.onResume()
        if (!identity.current || !dailyUnlocked()) return finishSafely()
        active = true
        voice.onRouteLost = ::finishSafely
        if (external != null) {
            resumeExternal()
        } else {
            begin()
        }
    }

    override fun onPause() {
        active = false
        voice.onRouteLost = null
        clearPage("Kontakty")
        if (external == null) release()
        super.onPause()
    }

    override fun onDestroy() {
        release()
        Identity90.detach(invalidated)
        super.onDestroy()
    }

    private fun begin() {
        clearPage("Zatrzymuję mikrofon Mili")
        ticket = Handoff91.begin(this) { key ->
            if (key == null && active) {
                ticket = null
                status.text = "Nie udało się potwierdzić zatrzymania mikrofonu. Wróć i spróbuj ponownie."
            } else if (key != ticket || !ready()) {
                Handoff91.end(key)
            } else {
                val info = feedback
                feedback = null
                home(info)
                if (info != null) say(info)
            }
        }
    }

    private fun current() = active && !isFinishing && identity.current && dailyUnlocked()
    private fun ready() = current() && Handoff91.ready(ticket)
    private fun now() = SystemClock.elapsedRealtime()

    private fun finishSafely() {
        release()
        body.removeAllViews()
        finish()
    }

    private fun cancelWork() {
        generation++
        reading?.cancel()
        reading = null
        if (dictating) app.microphone.cancel()
        dictating = false
        fragmentStop?.visibility = View.GONE
        fragmentStop = null
        voice.stop()
        status.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private fun release() {
        external = null
        qaContactInput = null
        cancelWork()
        Handoff91.end(ticket)
        ticket = null
    }

    internal fun queueContactVoiceQa(samples: ShortArray) {
        check(BuildConfig.BUILD_TYPE == "debug" && Build.HARDWARE in setOf("ranchu", "goldfish") &&
            checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_DENIED)
        check(ready() && !dictating && qaContactInput == null && samples.size in 8_000..112_000)
        qaContactInput = samples
    }

    private fun clearPage(text: String) {
        cancelWork()
        status.text = text
        body.removeAllViews()
        scroll.scrollTo(0, 0)
    }

    private fun button(text: String, stop: Boolean = false, run: () -> Unit) = Button(this).apply {
        this.text = text
        id = View.generateViewId()
        isAllCaps = false
        textSize = 17f
        setTextColor(if (stop) Ice.ink else Ice.white)
        background = touch(if (stop) Ice.warm else Ice.surface, 18)
        minHeight = ice(56)
        setPadding(ice(10), ice(8), ice(10), ice(8))
        filterTouchesWhenObscured = true
        setOnClickListener {
            if (stop || (ready() && !dictating && hasWindowFocus() && isShown && isEnabled)) run()
        }
    }

    private fun row(view: View) {
        body.addView(view, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ice(8) })
    }

    private fun option(text: String, run: () -> Unit) = button(text, run = run).also(::row)

    private fun label(text: String) {
        row(type(text, 17, Ice.quiet).apply { gravity = Gravity.START; setLineSpacing(ice(3).toFloat(), 1f) })
    }

    private fun field(hint: String, limit: Int, multiline: Boolean = false) = EditText(this).apply {
        this.hint = hint
        id = View.generateViewId()
        if (!multiline) setSingleLine()
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            (if (multiline) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
        imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        setTextColor(Ice.white)
        setHintTextColor(Ice.quiet)
        minHeight = ice(54)
        isSaveEnabled = false
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        filters = arrayOf(InputFilter.LengthFilter(limit))
        row(this)
    }

    private fun canDictate() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun say(text: String) {
        val version = generation
        sayInfo50(voice, text, { version == generation && ready() }) {}
    }

    private fun home(info: String? = null, query: String = "") {
        clearPage(info ?: "Wyszukaj osobę lub wybierz numer w Kontaktach Androida.")
        if (!ready()) return
        if (Contact101.enabled(this)) {
            val search = field("Imię, nazwisko lub przydomek", CONTACT_QUERY_LIMIT101).apply { setText(query) }
            if (canDictate()) {
                option("Podyktuj nazwę lub przydomek") {
                    dictate(search, onAccepted = { reviewSpokenQuery(search.text.toString()) }) { phrase ->
                        val query = contactQuery101(phrase) ?: return@dictate false
                        search.setText(query)
                        true
                    }
                }
            } else option("Zezwól na lokalne dyktowanie") { microphonePermission() }
            option("Szukaj w kontaktach") { search(search) }
            val receiver = MilaVault.recipient(this)
            if (ContactVoice102.consented(this)) {
                option("Wyłącz kontakty w rozmowie online") {
                    ContactVoice102.setConsent(this, receiver, false)
                    home("Kontakty w rozmowie online wyłączone.")
                }
            } else if (ContactVoice102.available(this, receiver)) {
                option("Kontakty w rozmowie online") { explainVoiceAccess(receiver) }
            }
            option("Wyłącz wyszukiwanie w kontaktach") {
                if (!ready()) return@option
                Contact101.optIn(this, false)
                home("Wyszukiwanie w książce wyłączone. Nadal możesz wybrać jeden numer.")
            }
        } else {
            option("Włącz wyszukiwanie w kontaktach") { explainAccess() }
        }
        option("Wybierz jeden numer w Kontaktach Androida") { choose() }
    }

    private fun explainVoiceAccess(receiver: Recipient70) {
        clearPage("Kontakty w rozmowie online")
        val info = ContactVoice102.disclosure(receiver) + " Możesz wyłączyć tę zgodę w Kontaktach."
        label(info)
        val version = generation
        fun allowed() = version == generation && ready() && ContactVoice102.available(this, receiver)
        val enable = option("Zezwól na odczyt kontaktów w rozmowie") {
            if (allowed() && ContactVoice102.setConsent(this, receiver, true)) {
                home("Odczyt kontaktów w rozmowie jest włączony.")
            } else home("Sprawdź połączenie i dostęp do kontaktów.")
        }.apply { isEnabled = false }
        option("Odsłuchaj zasady ponownie") { explainVoiceAccess(receiver) }
        option("Wróć do kontaktów") { home() }
        sayInfo50(voice, info, ::allowed) { ok -> if (version == generation) enable.isEnabled = ok && allowed() }
    }

    private fun explainAccess() {
        val explanation = "Mila może szukać nazw i przydomków w kontaktach tego profilu. " +
            "Wynik i wyszukiwana fraza z tego ekranu zostają na telefonie. " +
            "Wyszukiwanie możesz później wyłączyć tutaj."
        clearPage("Dostęp do książki kontaktów")
        label(explanation)
        val version = generation
        val approve = option("Zezwól Mili na wyszukiwanie") {
            if (!ready() || version != generation) return@option
            if (Contact101.permitted(this)) {
                Contact101.optIn(this, true)
                home("Możesz wyszukiwać kontakty.")
            } else requestAccess(Request.CONTACTS, Manifest.permission.READ_CONTACTS)
        }.apply { isEnabled = false }
        option("Wróć do kontaktów") { home() }
        sayInfo50(voice, explanation, { version == generation && ready() }) {
            approve.isEnabled = it
            if (!it) status.text = "Nie udało się dokończyć odsłuchu. Wróć i spróbuj ponownie."
        }
    }

    private fun microphonePermission(afterPermission: ((Boolean) -> Unit)? = null) =
        requestAccess(Request.MICROPHONE, Manifest.permission.RECORD_AUDIO, afterPermission)

    private fun requestAccess(request: Request, permission: String, afterPermission: ((Boolean) -> Unit)? = null) {
        external(request, afterPermission) { code -> requestPermissions(arrayOf(permission), code) }
    }

    @Suppress("DEPRECATION")
    private fun choose() {
        external(Request.PICK) { code -> startActivityForResult(Contact101.picker(), code) }
    }

    private fun external(request: Request, afterPermission: ((Boolean) -> Unit)? = null, launch: (Int) -> Unit) {
        if (!ready() || external != null || nextRequest >= 65_000) return
        hideKeyboard()
        clearPage("Czekam na decyzję w Androidzie")
        val pending = External(request, ++nextRequest, afterPermission)
        external = pending
        body.postDelayed({ if (external === pending) finishSafely() }, 120_000L)
        if (runCatching { launch(pending.code) }.isFailure) {
            external = null
            if (afterPermission != null) afterPermission(false) else home("Nie udało się otworzyć wyboru w Androidzie.")
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        val pending = external?.takeIf { it.code == code && it.request != Request.PICK } ?: return
        pending.result = {
            val permission = if (pending.request == Request.CONTACTS) Manifest.permission.READ_CONTACTS
                else Manifest.permission.RECORD_AUDIO
            val granted = permissions.singleOrNull() == permission && results.singleOrNull() == PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
            if (granted && pending.request == Request.CONTACTS) {
                Contact101.optIn(this, true)
                home("Możesz wyszukiwać kontakty.")
            } else if (pending.afterPermission != null) {
                pending.afterPermission.invoke(granted)
            } else home(if (granted) "Lokalne dyktowanie dostępne." else "Brak zgody. Nadal możesz użyć dostępnych opcji.")
        }
        body.post(::resumeExternal)
    }

    @Deprecated("Receives the temporary, one-number grant from the Android contact picker.")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        val pending = external?.takeIf { it.code == code && it.request == Request.PICK } ?: return
        val uri = Contact101.chosenUri(data?.data.takeIf { result == RESULT_OK })
        pending.result = {
            if (uri == null) home("Nie wybrano dostępnego numeru.")
            else read("Sprawdzam wybrany numer", { signal, valid -> Contact101.picked(this, uri, signal, valid) }) { row ->
                if (row == null) home("Nie udało się odczytać wybranego numeru.")
                else channels(row, uri)
            }
        }
        body.post(::resumeExternal)
    }

    private fun resumeExternal() {
        val pending = external ?: return
        val result = pending.result ?: return
        if (!active) return
        if (!ready()) return finishSafely()
        external = null
        pending.result = null
        result()
    }

    private fun hideKeyboard() {
        currentFocus?.let { getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    private fun search(field: EditText) {
        if (!ready() || !Contact101.enabled(this)) return home("Dostęp do kontaktów wygasł.")
        val query = contactQuery101(field.text.toString())
        if (query == null) {
            field.error = "Podaj imię, nazwisko lub przydomek."
            return
        }
        hideKeyboard()
        searchContacts(query)
    }

    private fun reviewSpokenQuery(query: String) {
        clearPage("Sprawdź rozpoznaną nazwę")
        if (!ready() || !Contact101.enabled(this)) return home("Dostęp do kontaktów wygasł.")
        val version = generation
        val review = Readback100(query, now())
        fun allowed() = version == generation && ready() && Contact101.enabled(this)
        val summary = "Rozpoznana nazwa. $query. Wybierz Szukaj rozpoznanej nazwy albo popraw ją."
        label(summary)
        val submit = option("Szukaj rozpoznanej nazwy") {
            if (allowed() && review.consume(query, now())) searchContacts(query)
            else home("Potwierdzenie wygasło. Sprawdź nazwę przed wyszukaniem.", query)
        }.apply { isEnabled = false }
        option("Odsłuchaj nazwę ponownie") { reviewSpokenQuery(query) }
        option("Popraw nazwę lub podyktuj ponownie") { home(query = query) }
        sayInfo50(voice, summary, ::allowed) { ok ->
            if (version == generation && ready()) {
                submit.isEnabled = review.played(ok && allowed())
                if (!submit.isEnabled) status.text = "Odsłuch przerwany. Możesz powtórzyć nazwę lub ją poprawić."
            }
        }
    }

    private fun searchContacts(query: String) {
        if (!ready() || !Contact101.enabled(this)) return home("Dostęp do kontaktów wygasł.")
        read("Szukam na telefonie", { signal, valid -> Contact101.search(this, query, signal, valid) }) { people ->
            if (!Contact101.enabled(this)) return@read home("Dostęp do kontaktów wygasł.")
            when {
                people == null -> home("Pasuje zbyt wiele osób. Podaj dokładniejsze imię lub nazwisko.")
                people.isEmpty() -> home("Brak pasujących osób. Spróbuj podać inną nazwę.")
                else -> people(people)
            }
        }
    }

    private fun people(people: List<ContactPerson101>) {
        clearPage(if (people.size > 1) "Pasuje kilka osób. Wybierz właściwą osobę." else "Wybierz osobę.")
        val list = people.groupingBy { it.name }.eachCount()
        val occurrences = mutableMapOf<String, Int>()
        for (person in people) {
            val count = occurrences.getOrDefault(person.name, 0) + 1
            occurrences[person.name] = count
            val name = if (list.getValue(person.name) > 1) "${person.name}. Osoba $count" else person.name
            option(name) {
                read("Sprawdzam numery tej osoby", { signal, valid -> Contact101.phones(this, person, signal, valid) }) {
                    if (!Contact101.enabled(this)) home("Dostęp do kontaktów wygasł.") else numbers(person, it) { people(people) }
                }
            }
        }
        option("Szukaj ponownie") { home() }
    }

    private fun numbers(person: ContactPerson101, phones: List<ContactPhone101>, back: () -> Unit) {
        clearPage(if (phones.isEmpty()) "Ta osoba nie ma dostępnego numeru." else "Wybierz numer.")
        label(person.name)
        for (phone in phones) {
            val words = contactDigits101(phone.number)
            val name = if (phone.label.isBlank()) "Numer $words" else "${phone.label}. Numer $words"
            option(name) { channels(phone) { numbers(person, phones, back) } }
        }
        option("Wróć do listy osób", back)
    }

    private fun channels(phone: ContactPhone101, picked: Uri? = null, back: () -> Unit = { home() }) {
        clearPage("Wybierz sposób kontaktu.")
        val info = "${phone.person.name}. Numer ${contactDigits101(phone.number)}."
        label(info)
        option("Odczytaj kontakt lokalnie") {
            read("Sprawdzam wybrany numer", { signal, valid -> Contact101.fresh(this, phone, picked, signal, valid) }) {
                fun allowed() = ready() && (if (picked == null) Contact101.enabled(this) else Contact101.granted(this, picked))
                if (!allowed()) home("Dostęp do kontaktu wygasł.")
                else if (it != phone) home("Kontakt się zmienił. Wybierz ponownie.")
                else {
                    channels(phone, picked, back)
                    val version = generation
                    status.text = "Odczytuję kontakt lokalnie"
                    sayInfo50(voice, info, { version == generation && allowed() }) { ok ->
                        if (version == generation && ready()) {
                            if (!allowed()) home("Dostęp do kontaktu wygasł.")
                            else status.text = if (ok) "Odczyt kontaktu zakończony."
                                else "Odczyt kontaktu przerwany. Możesz powtórzyć od początku."
                        }
                    }
                }
            }
        }
        for (channel in ContactChannel101.entries) {
            when {
                channel == ContactChannel101.WHATSAPP && contactWhatsApp101(phone.number) == null ->
                    label("WhatsApp wymaga numeru z kierunkowym kraju, poprzedzonym plusem lub dwoma zerami.")
                Contact101.route(this, channel) == null -> label("${channel.displayName}. Aplikacja niedostępna.")
                channel == ContactChannel101.PHONE -> option(channel.actionLabel) { review(phone, picked, channel, "") }
                else -> option("Przygotuj ${channel.draftLabel}") { compose(phone, picked, channel) }
            }
        }
        option(if (picked == null) "Wróć do numerów" else "Wybierz inną osobę", back)
    }

    private fun compose(phone: ContactPhone101, picked: Uri?, channel: ContactChannel101, draft: String = "") {
        clearPage(if (channel == ContactChannel101.SMS) "Przygotuj SMS" else "Przygotuj rozmowę WhatsApp")
        label("${phone.person.name}. Numer ${contactDigits101(phone.number)}.")
        val message = field("Treść wiadomości", CONTACT_BODY_LIMIT101, multiline = true)
        message.setText(draft)
        var revision = 0L
        var lastEdit: ContactDraftEdit101? = null
        var readingDraft = false
        lateinit var replace: Button
        lateinit var undo: Button
        val stopFragment = button("Przerwij fragment", stop = true) {
            cancelWork()
            status.text = "Fragment przerwany. Szkic jest dostępny."
        }.apply { visibility = View.GONE }
        fun refreshEdits() {
            replace.visibility = if (lastEdit != null && canDictate()) View.VISIBLE else View.GONE
            undo.visibility = if (lastEdit != null) View.VISIBLE else View.GONE
        }
        fun update(change: ContactDraftEdit101) {
            message.setText(change.after)
            lastEdit = change
            message.setSelection(change.after.length)
            refreshEdits()
        }
        fun capture(replacing: ContactDraftEdit101? = null) {
            val version = revision
            dictate(message, stopFragment) { phrase ->
                if (version != revision) return@dictate false
                val change = contactDraftEdit101(message.text.toString(), phrase, replacing) ?: return@dictate false
                update(change)
                true
            }
        }
        if (canDictate()) {
            label("Dyktuj po jednej krótkiej frazie. Każdy przyjęty fragment pozostaje w szkicu.")
            option("Podyktuj kolejny fragment") { capture() }
        } else option("Zezwól na lokalne dyktowanie") {
            val text = message.text.toString()
            microphonePermission { granted ->
                compose(phone, picked, channel, text)
                status.text = if (granted) "Wybierz dyktowanie, gdy będziesz gotowy."
                    else "Brak dostępu do mikrofonu. Wciąż możesz poprawić szkic klawiaturą."
            }
        }
        row(stopFragment)
        replace = option("Zastąp ostatni podyktowany fragment") {
            lastEdit?.let { capture(it) }
        }.apply { visibility = View.GONE }
        undo = option("Cofnij ostatnie dyktowanie") {
            val change = lastEdit ?: return@option
            if (message.text.toString() != change.after) return@option
            message.setText(change.before)
            message.setSelection(change.before.length)
            status.text = "Cofnięto ostatni fragment."
        }.apply { visibility = View.GONE }
        message.doAfterTextChanged {
            revision++
            lastEdit = null
            refreshEdits()
            if (readingDraft || dictating) {
                cancelWork()
                readingDraft = false
            }
        }
        option("Przeczytaj szkic lokalnie") {
            val value = message.text.toString()
            if (value.isBlank() || !contactText101(value, CONTACT_BODY_LIMIT101, multiline = true)) {
                status.text = "Szkic jest pusty lub zawiera nieobsługiwane znaki."
                return@option
            }
            cancelWork()
            readingDraft = true
            val version = generation
            sayInfo50(voice, value, { version == generation && ready() }) { ok ->
                readingDraft = false
                if (!ok) status.text = "Odczyt szkicu przerwany."
            }
        }
        option("Odsłuchaj przed przekazaniem") {
            val value = message.text.toString()
            if ((value.isNotEmpty() && value.isBlank()) || !contactText101(value, CONTACT_BODY_LIMIT101, multiline = true)) {
                message.error = "Sprawdź treść wiadomości."
            } else {
                hideKeyboard()
                review(phone, picked, channel, value)
            }
        }
        option("Wróć do wyboru sposobu kontaktu") { channels(phone, picked) }
    }

    private fun review(phone: ContactPhone101, picked: Uri?, channel: ContactChannel101, draft: String) {
        clearPage("Odsłuch przed przekazaniem")
        val route = Contact101.route(this, channel)
        if (route == null) {
            status.text = if(channel==ContactChannel101.WHATSAPP)
                "Nie potwierdziłam zaufanej aplikacji WhatsApp. Możesz wrócić i odsłuchać szkic na telefonie."
            else "Aplikacja do przekazania jest niedostępna."
            if (channel != ContactChannel101.PHONE) option("Wróć do szkicu") { compose(phone, picked, channel, draft) }
            option("Wróć do wyboru sposobu kontaktu") { channels(phone, picked) }
            return
        }
        val handoff = ContactHandoff101.create(phone, channel, draft, now(), route.label)
            ?: return home("Nie udało się przygotować przekazania. Wybierz numer jeszcze raz.")
        fun allowed() = ready() && (if (picked != null) Contact101.granted(this, picked) else Contact101.enabled(this))
        if (!allowed()) return home("Dostęp do kontaktu wygasł.")
        val summary = handoff.readback()
        label(summary)
        val version = generation
        val approve = option(channel.actionLabel) {
            if (version != generation || !allowed()) return@option home("Dostęp do kontaktu wygasł.")
            read("Sprawdzam numer przed przekazaniem", { signal, valid ->
                Contact101.fresh(this, phone, picked, signal, valid)
            }) { refreshed ->
                val destination = refreshed?.let { handoff.consume(it, now()) }
                if (!allowed()) {
                    home("Dostęp do kontaktu wygasł.")
                } else if (destination == null || !hasWindowFocus()) {
                    if (channel == ContactChannel101.PHONE) channels(phone, picked)
                    else compose(phone, picked, channel, draft)
                    status.text = "Nie mogę potwierdzić numeru i zgody. Sprawdź kontakt ponownie."
                } else handoff(destination, route) {
                    if (channel == ContactChannel101.PHONE) channels(phone, picked)
                    else compose(phone, picked, channel, draft)
                    status.text = "Aplikacja do przekazania się zmieniła lub jest niedostępna. Sprawdź sposób kontaktu."
                }
            }
        }.apply { isEnabled = false }
        option("Odsłuchaj ponownie") { review(phone, picked, channel, draft) }
        if (channel != ContactChannel101.PHONE) option("Popraw treść") { compose(phone, picked, channel, draft) }
        option("Wróć do kontaktów") { home() }
        sayInfo50(voice, summary, { version == generation && allowed() }) { ok ->
            approve.isEnabled = handoff.played(ok, now())
            if (!ok) status.text = "Odsłuch przerwany. Możesz powtórzyć od początku."
        }
    }

    private fun handoff(destination: ContactDestination101, route: ContactRoute101, failed: () -> Unit) {
        val launched = runCatching {
            val intent = Contact101.intent(this, destination, route) ?: return@runCatching false
            startActivity(intent)
            true
        }.getOrDefault(false)
        if (launched) {
            feedback = "Przekazano do wybranej aplikacji. Sprawdź w niej dalsze kroki. Mikrofon jest wyłączony."
            clearPage(requireNotNull(feedback))
        } else failed()
    }

    private fun <T> read(text: String, work: (CancellationSignal, () -> Boolean) -> T, result: (T) -> Unit) {
        clearPage(text)
        if (!ready()) return
        val version = generation
        val signal = CancellationSignal()
        reading = signal
        fun valid() = version == generation && ready() && !signal.isCanceled
        body.postDelayed({
            if (reading === signal && valid()) home("Kontakty odpowiadają zbyt wolno. Spróbuj ponownie.")
        }, 6_000L)
        thread(name = "ContactRead", isDaemon = true) {
            val answer = runCatching { if (valid()) work(signal, ::valid) else error("Wygasł odczyt kontaktów") }
            runOnUiThread {
                if (reading !== signal || !valid()) return@runOnUiThread
                reading = null
                answer.fold(result) { home("Nie udało się odczytać kontaktu. Sprawdź dostęp lub wybierz numer ręcznie.") }
            }
        }
    }

    private fun dictate(field: EditText, stop: Button? = null,
        onAccepted: () -> Unit = { status.text = "Przyjęto fragment. Możesz go sprawdzić." }, accept: (String) -> Boolean) {
        if (!ready() || dictating) return
        if (!canDictate()) {
            field.error = "Brak dostępu do mikrofonu."
            return
        }
        val key = ticket ?: return
        cancelWork()
        val version = generation
        val before = field.text.toString()
        dictating = true
        fragmentStop = stop
        stop?.visibility = View.VISIBLE
        hideKeyboard()
        status.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE
        status.text = "Uruchamiam dyktowanie na telefonie"
        fun valid() = current() && version == generation && dictating && key == ticket && Handoff91.audio.localAllowed(key)
        val listening = {
            if (valid()) {
                field.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                status.text = "Słucham lokalnie"
            }
        }
        val finished: (Heard) -> Unit = finished@{ heard ->
            if (!valid()) return@finished
            cancelWork()
            val text = (heard as? Heard.Words)?.text.orEmpty()
            when {
                milaStop(text) -> finishSafely()
                before != field.text.toString() -> status.text = "Pole zmienione. Pomijam wynik dyktowania."
                !canDictate() -> status.text = "Dostęp do mikrofonu wygasł."
                text.isBlank() || !accept(text) -> status.text = "Fragment odrzucony. Spróbuj krótszej frazy lub popraw tekst."
                else -> onAccepted()
            }
        }
        val samples = qaContactInput
        qaContactInput = null
        if (samples == null) app.microphone.listenLocal(key, listening, finished)
        else app.microphone.listenLocalQa(key, samples, listening, finished)
    }
}
