package pl.accessos

import android.content.Context
import androidx.core.content.edit

internal object ContactVoice102 {
    const val TOOL = "contact_lookup"
    private const val CONSENT = "contactsVoice102"
    private val names = Regex("""[\p{L}\p{M} .’'\-]+""")
    private val grants = Epoch90()

    fun validName(value: String) = value.length in 2..CONTACT_QUERY_LIMIT101 &&
        value == value.trim(' ') && "  " !in value && value.any(Char::isLetter) && names.matches(value)

    fun lease() = grants.now()

    fun consented(c: Context) = MilaVault.permissions(c, "integrations50").getBoolean(CONSENT, false)

    fun available(c: Context, receiver: Recipient70) = receiver.openai101 &&
        MilaVault.recipient(c).wire == receiver.wire && c.dailyUnlocked() &&
        DailyAccess.allowsVoice(c) && Contact101.enabled(c)

    fun setConsent(c: Context, receiver: Recipient70, enabled: Boolean): Boolean {
        if (enabled && !available(c, receiver)) return false
        grants.advance()
        MilaVault.permissions(c, "integrations50").edit { putBoolean(CONSENT, enabled) }
        return true
    }

    fun offered(c: Context, profile: MilaProfile?) = profile != null && profile.identity90.current &&
        profile.orchestration71 && profile.selectiveContext && available(c, profile.processor) && consented(c)

    fun disclosure(receiver: Recipient70) = "Imię, nazwisko lub przydomek wypowiedziane w pytaniu otrzyma ${receiver.name}. " +
        "Książka kontaktów i znalezione numery pozostają na telefonie. Wynik usłyszysz lokalnie."
}
