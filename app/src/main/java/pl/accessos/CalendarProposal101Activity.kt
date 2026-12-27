package pl.accessos

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.concurrent.thread

/** No calendar text, time, or consent is serialized into an Android Intent or saved state. */
internal object CalendarOffer101 {
    class Offer(val draft: CalendarDraft101, val identity: Epoch90.Lease, val id: String)
    private var pending: Offer? = null

    fun intent(context: Context, draft: CalendarDraft101, identity: Epoch90.Lease): Intent {
        check(identity.current && Looper.myLooper() == Looper.getMainLooper())
        val offer = Offer(draft, identity, UUID.randomUUID().toString())
        pending = offer
        Handler(Looper.getMainLooper()).postDelayed({ if (pending === offer) pending = null }, 30_000)
        return Intent(context, CalendarProposal101Activity::class.java).putExtra("offer101", offer.id)
    }

    fun take(id: String?): Offer? {
        val offer = pending?.takeIf { it.id == id } ?: return null
        pending = null
        return offer.takeIf { it.identity.current }
    }
}

class CalendarProposal101Activity : Activity() {
    private val voice get() = (application as AccessApp).voice
    private var offer: CalendarOffer101.Offer? = null
    private var slot: CalendarSlot101? = null
    private var ticket: Handoff91.Ticket? = null
    private var signal: CancellationSignal? = null
    private var write: CalendarWrite101? = null
    private lateinit var panel: LinearLayout
    private lateinit var status: TextView
    private lateinit var scroll: ScrollView
    @Volatile private var epoch = 0L
    @Volatile private var active = false
    private var askingPermission = false
    private val invalidated: () -> Unit = { stop(); finish() }
    private val now get() = SystemClock.elapsedRealtime()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        offer = CalendarOffer101.take(intent.getStringExtra("offer101"))
        intent.removeExtra("offer101")
        val source = offer ?: return finish()
        slot = runCatching { source.draft.resolve(Instant.now(),ZoneId.systemDefault()) }.getOrNull()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = milaBackground()
            setOnApplyWindowInsetsListener { view, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    view.setPadding(ice(20)+bars.left, ice(16)+bars.top, ice(20)+bars.right, ice(12)+bars.bottom)
                } else {
                    @Suppress("DEPRECATION")
                    view.setPadding(ice(20)+insets.systemWindowInsetLeft, ice(16)+insets.systemWindowInsetTop,
                        ice(20)+insets.systemWindowInsetRight, ice(12)+insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        val heading = type("Propozycja z rozmowy", 24, strong = true).apply {
            id = View.generateViewId()
            isAccessibilityHeading = true
        }
        root.addView(heading,-1,-2)
        status = type("Zatrzymuję mikrofon Mili", 17, Ice.quiet).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            isSaveEnabled = false
        }
        root.addView(status,-1,-2)
        panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = ScrollView(this).apply { addView(panel) }
        root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        root.addView(makeButton("Stop i zamknij", true) { stop(); finish() }.apply {
            accessibilityTraversalBefore = heading.id
        }, -1,-2)
        setContentView(root)
        Identity90.attach(invalidated)
    }

    override fun onResume() {
        super.onResume()
        if (offer == null || !settingsCurrent()) return finish()
        active = true
        voice.onRouteLost = invalidated
        val expected = epoch
        ticket = Handoff91.begin(this) { opened ->
            if (!active || expected != epoch) return@begin Handoff91.end(opened)
            if (opened == null || ticket !== opened || !current(expected)) {
                status.text = "Nie potwierdziłam zatrzymania mikrofonu. Zamknij i spróbuj ponownie."
                return@begin
            }
            overview()
        }
    }

    override fun onPause() {
        active = false
        stop()
        if (!askingPermission) finish()
        super.onPause()
    }

    override fun onDestroy() {
        Identity90.detach(invalidated)
        slot = null
        offer = null
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code,permissions,results)
        if (code != 101) return
        askingPermission = false
        if (::status.isInitialized) window.decorView.post {
            if (active && Handoff91.ready(ticket)) overview()
        }
    }

    private fun settingsCurrent() = offer?.identity?.current == true && dailyUnlocked() &&
        MilaVault.recipient(this).openai101 && "proposal" in IntegrationHub50.offered(this)

    private fun current(expected: Long) =
        active && epoch == expected && Handoff91.ready(ticket) && settingsCurrent()

    private fun invalidateWork() {
        epoch++
        signal?.cancel()
        signal = null
        write?.cancel()
        write = null
        voice.interruptClip()
    }

    private fun stop() {
        if (!::status.isInitialized) return
        invalidateWork()
        voice.onRouteLost = null
        Handoff91.end(ticket)
        ticket = null
        voice.stop()
        panel.removeAllViews()
    }

    private fun page(text: String): Long {
        invalidateWork()
        panel.removeAllViews()
        scroll.scrollTo(0,0)
        status.text = text
        return epoch
    }

    private fun makeButton(text: String, strong: Boolean = false, action: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 17f
        minHeight = ice(52)
        setTextColor(if (strong) Ice.ink else Ice.white)
        background = touch(if (strong) Ice.frost else Ice.surface, 18)
        filterTouchesWhenObscured = true
        isSaveEnabled = false
        setOnClickListener { if (isEnabled && isShown && hasWindowFocus()) action() }
    }

    private fun option(text: String, strong: Boolean = false, action: () -> Unit): Button =
        makeButton(text,strong) { if (current(epoch)) action() }.also { button ->
            panel.addView(button, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = ice(8) })
        }

    private fun label(text: String) {
        panel.addView(type(text,17).apply { isSaveEnabled = false; setPadding(0,ice(12),0,ice(16)) }, -1,-2)
    }

    private fun permission(name: String) {
        if (askingPermission) return
        askingPermission = true
        page("Sprawdź uprawnienie w oknie Androida")
        requestPermissions(arrayOf(name),101)
    }

    private fun stillValid(value: CalendarSlot101) =
        value.zone == ZoneId.systemDefault() && value.start > Instant.now()

    private fun overview() {
        page("Przygotowanie na telefonie")
        val prepared = slot
        if (prepared == null || !stillValid(prepared)) {
            return message("Termin minął albo jest niejednoznaczny w strefie telefonu. Podaj nową datę i godzinę.")
        }
        if (prepared.end == null) {
            if (Day48.reminderReady(this)) {
                option("Odsłuchaj propozycję przypomnienia",true) { review(CalendarReview101(prepared,null)) }
            } else {
                label("Przypomnienie wymaga powiadomień Mili. Włącz powiadomienia i sprawdź stan ponownie.")
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    option("Zezwól na powiadomienia Mili") { permission(Manifest.permission.POST_NOTIFICATIONS) }
                option("Sprawdź dostęp do powiadomień") { overview() }
            }
            return
        }
        if (!Day48.agendaSourceCurrent(this,prepared.zone)) {
            label("Zezwól na odczyt widocznych kalendarzy, aby sprawdzić kolizje.")
            option("Zezwól na odczyt kalendarzy",true) { permission(Manifest.permission.READ_CALENDAR) }
            return
        }
        option("Sprawdź kolizje i odsłuchaj propozycję",true) { check(prepared) }
    }

    private fun check(value: CalendarSlot101) {
        val expected = page("Sprawdzam kolizje na telefonie")
        val cancelled = CancellationSignal()
        signal = cancelled
        thread(isDaemon = true) {
            val observed = if (current(expected) && stillValid(value)) Day48.agendaAvailability(this,value,cancelled) else null
            runOnUiThread {
                if (!current(expected) || cancelled.isCanceled) return@runOnUiThread
                if (observed != null && stillValid(value)) review(CalendarReview101(value,observed))
                else showAgain("Nie udało się potwierdzić dostępności. Sprawdź uprawnienie i termin.")
            }
        }
    }

    private fun review(model: CalendarReview101) {
        val expected = page("Odsłuch propozycji")
        val issued = now
        val gate = CalendarConfirmation101(model,issued)
        val value = model.slot
        val caption = if (value.end == null) "Potwierdzam przypomnienie" else "Potwierdzam zapis w lokalnym kalendarzu Mili"
        label(model.speech)
        val approve = option(caption,true) {
            val attempt = if (stillValid(value) && canCommit(value)) gate.confirm(model,now) else null
            if (attempt == null)
                showAgain("Potwierdzenie wygasło. Sprawdź aktualną propozycję.")
            else commit(model,attempt,issued)
        }.apply { isEnabled = false }
        if (value.end != null && !DailyCalendar.writable(this))
            option("Zezwól na zapis w kalendarzu Androida") { permission(Manifest.permission.WRITE_CALENDAR) }
        option("Powtórz sprawdzenie propozycji") { overview() }
        playCalendarReview101(voice,model,{ current(expected) && stillValid(value) }) { ok ->
            approve.isEnabled = gate.played(ok) && canCommit(value)
            status.text = when {
                !ok -> "Przerwano odsłuch. Sprawdź propozycję ponownie."
                approve.isEnabled -> "Odsłuch zakończony. Możesz potwierdzić."
                else -> "Sprawdź uprawnienie i ponownie odsłuchaj propozycję."
            }
        }
    }

    private fun canCommit(value: CalendarSlot101) = if (value.end == null) Day48.reminderReady(this)
        else Day48.agendaSourceCurrent(this,value.zone) && DailyCalendar.writable(this)

    private fun commit(model: CalendarReview101, attempt: CalendarWrite101, issued: Long) {
        val expected = page("Sprawdzam przed zapisem")
        val value = model.slot
        val cancelled = CancellationSignal()
        signal = cancelled
        write = attempt
        fun allowed() = current(expected) && !cancelled.isCanceled && stillValid(value) &&
            now-issued in 0 until 120_000L && canCommit(value)
        thread(isDaemon = true) {
            val observed = if (value.end != null && allowed()) Day48.agendaAvailability(this,value,cancelled) else null
            val revised = value.end != null && (observed == null || observed != model.availability)
            val outcome = when {
                !allowed() || revised -> null
                value.end != null -> DailyCalendar.save(this,value,attempt,::allowed).speech
                else -> Day48.reminder(this,value,attempt,::allowed)
            }
            runOnUiThread {
                if (!current(expected) || cancelled.isCanceled) return@runOnUiThread
                if (outcome == null) showAgain(if (revised)
                    "Odczyt kalendarza się zmienił lub jest niedostępny. Sprawdź i odsłuchaj propozycję ponownie."
                else "Dostęp albo potwierdzenie wygasło. Sprawdź propozycję ponownie.")
                else {
                    page("Wynik")
                    message(outcome)
                }
            }
        }
    }

    private fun showAgain(text: String) {
        page("Sprawdź propozycję ponownie")
        message(text)
        option("Wróć do propozycji",true) { overview() }
    }

    private fun message(text: String) {
        label(text)
        val expected = epoch
        sayInfo50(voice,text,{ current(expected) }) {}
    }
}
