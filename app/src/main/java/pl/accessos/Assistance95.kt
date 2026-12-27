package pl.accessos

import android.content.Context

internal interface Panel95 {
    val ready95: Boolean
    fun needsClarification96(): Boolean = false
    fun trustedReturn96(): Boolean = false
    fun canRemind95(): Boolean = canContinue95()
    fun canContinue95(): Boolean
    fun canFocus95(): Boolean
    fun continue95()
    fun focus95()
    fun reminder95()
}

internal enum class Shortcut95 { LIVE, PANEL, HIDE }
internal enum class Return95 { READ, CHECK, FOCUS, REMIND }

// Occupy closePanel synchronously until the matching private Activity can replace it.
internal class PendingPanel96 : () -> Unit {
    val id = java.util.UUID.randomUUID().toString()
    override fun invoke() = Unit
}

internal object Assistance95 {
    fun delay(minutes: Any?): Long = when (minutes) {
        1 -> 60_000L
        5 -> 300_000L
        else -> 120_000L
    }

    private fun prefs(context: Context) = MilaVault.permissions(context, "integrations50")
    fun waitMs(context: Context) = runCatching { delay(prefs(context).all["minutes95"]) }.getOrDefault(120_000L)
    fun samePair(page: String?, now: String?) = !page.isNullOrBlank() && page == now

    fun remember(context: Context): Boolean = runCatching {
        MilaVault.configured(context) && !MilaVault.generation82(context).isNullOrBlank() &&
            prefs(context).getBoolean("remind95", false)
    }.getOrDefault(false)

    fun mayRead95(remember:Boolean, approved:Boolean, compatible:Boolean) = remember && approved && compatible

    fun read(context:Context, compatible:Boolean) = runCatching {
        mayRead95(remember(context),prefs(context).getBoolean("continue95",false),compatible)
    }.getOrDefault(false)

    fun save(context: Context, pairing: String?, minutes: Int? = null, enabled: Boolean? = null,
        localOnly:Boolean = false) =
        runCatching {
            if (!samePair(pairing, MilaVault.generation82(context)) || !MilaVault.configured(context)) return false
            val change = prefs(context).edit()
            if (minutes != null) change.putInt("minutes95", minutes)
            if (enabled != null) change.putBoolean("remind95", enabled).putBoolean("continue95", enabled && !localOnly)
            val saved = change.commit()
            // Failed commit() can still update the in-memory SharedPreferences.
            if (!saved && enabled != null) prefs(context).edit().putBoolean("remind95",false).putBoolean("continue95",false).commit()
            saved
        }.getOrDefault(false)

    fun route(blocked: Boolean, hasOwner: Boolean) = when {
        blocked && hasOwner -> Shortcut95.PANEL
        blocked || hasOwner -> Shortcut95.HIDE
        else -> Shortcut95.LIVE
    }

    fun actions(panel: Panel95): List<Return95> = buildList {
        if (!panel.ready95) return@buildList
        val retained = !panel.needsClarification96()
        if (retained && panel.canContinue95()) add(Return95.READ)
        add(Return95.CHECK)
        if (panel.canFocus95()) add(Return95.FOCUS)
        if (retained && panel.canRemind95()) add(Return95.REMIND)
    }

    // The private return panel is available starting at API 34.
    fun systemReturn96(panel: Panel95, flags: Int?, sdk: Int) =
        sdk >= 34 && flags != null && systemGesture96(flags, sdk) && panel.ready95 && panel.trustedReturn96()

    fun return96(panel: Panel95, active: (() -> Unit)?, flags: Int?, sdk: Int, open: (PendingPanel96) -> Unit) {
        if (active == null && !systemReturn96(panel, flags, sdk)) open(PendingPanel96())
    }

    fun instruction(panel: Panel95): String {
        val options = actions(panel)
        if (options.isEmpty()) return "Czekam na wyłączenie mikrofonu. Nie podawaj danych. STOP anuluje."
        return buildString {
            append("Mikrofon Mili wyłączony. Aby przerwać, wybierz STOP u dołu ekranu lub Wstecz. ")
            if (panel.needsClarification96())
                append("Po prywatnym kroku doprecyzuj polecenie bez podawania prywatnych danych. ")
            if (Return95.READ in options)
                append("Kontynuuj odczyt pozwoli ponownie wysłać polecenie i grupy pasujących słów do tej samej usługi. ")
            if (Return95.REMIND in options && Return95.READ !in options) append("Mogę przypomnieć cel. Dostępne jest tylko lokalne przypomnienie. ")
            append("Okno sprawdzam na telefonie. Nie potwierdzę zalogowania. ")
            if (Return95.FOCUS in options)
                append("Jeśli wybierzesz Ustaw kursor, poszukam pustego pola loginu lub adresu e-mail. Android może pokazać zapisane konta. ")
            append("Wybierz metodę dostępną u dostawcy lub skorzystaj z czytnika ekranu. Nie dyktuj haseł ani kodów.")
        }
    }
}
