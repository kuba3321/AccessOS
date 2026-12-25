package pl.accessos.fixture

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import pl.accessos.fixture.R.id as N

/** Standalone read-only practice app. No account, network, deep links, IPC or planner. */
class FixtureActivity : Activity() {
    private val stack = ArrayDeque<Int>()
    private lateinit var page: LinearLayout
    private val accent = Color.rgb(156, 222, 206)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.setDecorFitsSystemWindows(false)
        page = column()
        page.setBackgroundColor(Color.rgb(17, 22, 24))
        page.setOnApplyWindowInsetsListener { v, insets ->
            val edge = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(edge.left + dp(24), edge.top + dp(30), edge.right + dp(24), edge.bottom + dp(12))
            insets
        }
        setContentView(page)
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, ::back)
        open(N.n01)
    }

    private fun back() {
        if (stack.size < 2) return finish()
        stack.removeLast()
        drawPage(stack.last())
    }

    private fun open(key: Int) {
        stack.addLast(key)
        drawPage(key)
    }

    private fun drawPage(key: Int) {
        page.removeAllViews()
        val body = column()
        fun line(id: Int, label: String, size: Int = 20, tint: Int = Color.WHITE, gap: Int = 20) {
            body.addView(TextView(this).apply {
                this.id = id
                text = label
                textSize = size.toFloat()
                if (size >= 28) {
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    isAccessibilityHeading = true
                    letterSpacing = -0.035f
                }
                setTextColor(tint)
                setLineSpacing(dp(2).toFloat(), 1.05f)
                setPadding(0, 0, 0, dp(gap))
            })
        }
        fun link(id: Int, label: String, destination: Int) {
            val shape = GradientDrawable().apply {
                cornerRadius = dp(19).toFloat()
                setColor(Color.rgb(32, 40, 43))
            }
            body.addView(Button(this).apply {
                this.id = id
                isAllCaps = false
                letterSpacing = 0f
                text = label
                textSize = 18f
                setTextColor(Color.WHITE)
                setPadding(dp(20), dp(18), dp(16), dp(18))
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                background = RippleDrawable(ColorStateList.valueOf(0x337CE6CB), shape, null)
                stateListAnimator = null
                setOnClickListener { open(destination) }
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        }
        fun heading(id: Int, text: String) = line(id, text, 32, gap = 30)
        line(View.NO_ID, "PRACOWNIA    /    DANE TESTOWE", 13, accent, 15)
        when (key) {
            N.n01 -> {
                heading(key, "Dzień dobry")
                listOf(Triple(N.n02, "Poczta · Gmail testowy", N.n05),
                    Triple(N.n03, "Ustawienia", N.n20), Triple(N.n04, "Dom · temperatury", N.n31),
                    Triple(N.n46, "Podróże i rozkłady", N.n47)).shuffled().forEach { (id,title,page) -> link(id,title,page) }
            }
            N.n47 -> {
                heading(key,"Rozkład odjazdów")
                listOf(Triple(N.n48,"Pociągi",N.n49), Triple(N.n51,"Autobusy",N.n52))
                    .shuffled().forEach { (id,title,page) -> link(id,title,page) }
            }
            N.n49 -> {
                heading(key,"Pociągi")
                line(N.n50,"Pociąg do Torunia odjeżdża o 14:26 z peronu trzeciego.")
                line(N.n54,"Pociąg do Radomia odjeżdża o 17:18 z peronu drugiego.")
            }
            N.n52 -> {
                heading(key,"Autobusy")
                line(N.n53,"Autobus do Płocka odjeżdża o 12:45 ze stanowiska numer osiem.")
            }
            N.n05 -> {
                heading(key, "Skrzynka odbiorcza")
                link(N.n06, "Biblioteka  ·  23 grudnia\nOdbiór książki", N.n16)
                link(N.n07, "Administracja  ·  22 grudnia\nNowy termin przeglądu", N.n18)
                link(N.n08, "Administracja  ·  18 grudnia\nPrzegląd instalacji", N.n19)
            }
            N.n16 -> {
                heading(N.n09, "Odbiór książki")
                line(N.n10, "Biblioteka  ·  23 grudnia", 16, accent)
                line(key, "Zarezerwowana książka czeka do 28 grudnia w filii przy ulicy Lipowej.")
            }
            N.n18 -> {
                heading(N.n11, "Nowy termin przeglądu")
                line(N.n12, "Administracja  ·  22 grudnia", 16, accent)
                line(key, "Przenosimy przegląd instalacji na 12 stycznia. Prosimy o odpowiedź do 8 stycznia.")
            }
            N.n19 -> {
                heading(N.n13, "Przegląd instalacji")
                line(N.n14, "Administracja  ·  18 grudnia", 16, accent)
                line(key, "Przegląd odbędzie się 7 stycznia. Prosimy o odpowiedź do 3 stycznia.")
            }
            N.n20 -> {
                heading(key, "Ustawienia")
                link(N.n21, "Ekran", N.n22)
                listOf(N.n26 to "Dźwięk", N.n27 to "Powiadomienia", N.n28 to "Tapeta",
                    N.n29 to "Bateria", N.n30 to "Pamięć", N.n35 to "Dostępność",
                    N.n36 to "Język", N.n37 to "Data i godzina", N.n38 to "Aplikacje",
                    N.n39 to "Sieć", N.n40 to "Prywatność").forEach { (id, name) ->
                    line(id, name, 19, Color.LTGRAY, 43)
                }
                link(N.n41, "Informacje o systemie", N.n42)
            }
            N.n22 -> {
                heading(key, "Ekran")
                link(N.n23, "Jasność", N.n24)
            }
            N.n24 -> {
                heading(key, "Jasność")
                line(N.n25, "Jasność ekranu wynosi 64 procent.", 26, accent)
            }
            N.n31 -> {
                heading(key, "Dom")
                link(N.n32, "Salon", N.n33)
                link(N.n15, "Kuchnia", N.n17)
            }
            N.n33 -> {
                heading(key, "Salon")
                line(N.n34, "W salonie jest 21,5 stopnia.", 26, accent)
            }
            N.n17 -> {
                heading(key, "Kuchnia")
                line(N.n45, "W kuchni jest 19 stopni.", 26, accent)
            }
            N.n42 -> {
                heading(key, "Informacje o systemie")
                line(N.n43, "Wersja systemu testowego to 16.2.", 26, accent)
            }
        }
        page.addView(ScrollView(this).apply {
            id = N.scroll
            addView(body)
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        if (stack.size > 1) page.addView(Button(this).apply {
            id = N.n44
            isAllCaps = false
            background = null
            setTextColor(accent)
            textSize = 17f
            text = "Wstecz"
            minHeight = dp(60)
            setOnClickListener { back() }
        })
    }
}
