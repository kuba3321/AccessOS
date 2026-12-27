package pl.accessos

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView

/** Returned to by the user. No saved state, intent payload or overlay on login. */
class Handoff91Activity : Activity() {
    private var request: Handoff91Navigation? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val owner = NavService.current?.handoff91 ?: return finish()
        val pending = owner.closePanel as? PendingPanel96 ?: return finish()
        if (owner.busy95 || Build.VERSION.SDK_INT < 34 || intent.identifier != pending.id) return finish()
        if (savedInstanceState != null || !unlocked() || !Handoff91.blocked) {
            owner.cancel()
            return finish()
        }
        request = owner
        owner.closePanel = { if (!isFinishing) finish() }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        title = "Powrót do Mili"
        onBackInvokedDispatcher.registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, owner::cancel)
        fun current() = hasWindowFocus() && !isFinishing && request === owner && NavService.current?.handoff91 === owner
        val form = MemoryForm80(this, ::current)
        fun pulse() { form.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
        val footer = MemoryForm80(this, ::current).apply {
            setPadding(ice(20), 0, ice(20), ice(12))
            action("STOP. Anuluj", danger = true) { pulse(); owner.cancel() }.apply {
                minimumHeight = ice(76)
                textSize = 22f
                typeface = Ice.medium
                background = context.touch(Ice.warm, 18)
                setTextColor(Ice.ink)
            }
        }
        form.label("Powrót do Mili", heading = true)
        val status = form.label("Czekam na wyłączenie mikrofonu. Nie podawaj danych.")
        fun leave(action: () -> Unit) {
            pulse()
            if (!unlocked() || !owner.ready95 || !runCatching { moveTaskToBack(true) }.getOrDefault(false))
                return owner.cancel()
            request = null
            action()
            finish()
        }
        fun showChoices() {
            if (request !== owner || isFinishing || isDestroyed) return
            val choices = Assistance95.actions(owner)
            if (choices.isEmpty()) {
                // Handoff91 closes the panel on failure or timeout of recorder release.
                form.postDelayed(::showChoices, 100)
                return
            }
            status.text = if (owner.needsClarification96())
                "Mikrofon wyłączony. Po prywatnym kroku doprecyzuj polecenie bez podawania prywatnych danych."
            else "Mikrofon wyłączony. Wyboru konta dokonujesz w Androidzie."
            for (choice in choices) when (choice) {
                Return95.READ -> form.action("Kontynuuj odczyt. Wyślij polecenie i grupy słów", primary = true) {
                    leave(owner::continue95)
                }.apply { minimumHeight = ice(82) }
                Return95.CHECK -> form.action("Sprawdź okno na telefonie", primary = Return95.READ !in choices) {
                    leave(owner::recheck)
                }.apply { minimumHeight = ice(72) }
                Return95.FOCUS -> form.action("Ustaw kursor w polu loginu. Android może pokazać konta") {
                    leave(owner::focus95)
                }.apply { minimumHeight = ice(72) }
                Return95.REMIND -> form.action("Przypomnij moje polecenie na głos") {
                    pulse()
                    owner.reminder95()
                }
            }
            form.action("Powtórz instrukcję na telefonie") { pulse(); owner.explain() }
            form.label(Assistance95.instruction(owner))
            pulse()
            owner.explain()
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isSaveFromParentEnabled = false
            background = milaBackground()
            setOnApplyWindowInsetsListener { _, insets ->
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                setPadding(safe.left, safe.top, safe.right, safe.bottom)
                insets
            }
            addView(ScrollView(context).apply { addView(form, -1, -2) }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(footer, -1, -2)
        })
        form.post { showChoices() }
    }

    override fun onPause() {
        request?.cancel()
        super.onPause()
    }
}
