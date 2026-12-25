package pl.accessos

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.edit
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val gmailVoiceEnd = LocalDate.of(2027, 2, 1)
    .atStartOfDay(ZoneId.of("Europe/Warsaw")).toInstant()

internal data class IntegrationStatus50(
    val unlocked: Boolean = false,
    val daily: Boolean = false,
    val control: Boolean = false,
    val build: String = "",
    val api: Int = 0,
    val navigation: Boolean = false,
    val signed: Boolean = false,
    val listenerAllowed: Boolean = false,
    val listenerConnected: Boolean = false,
    val calendarRead: Boolean = false,
    val calendarWrite: Boolean = false,
    val gmail: Boolean = false,
    val now: Instant = Instant.MAX
) {
    val supportsControl get() = api >= 33 && (build == "pilot" || build == "mobileQa")
    val gmailVoicePeriod get() = now < gmailVoiceEnd

    val offered: List<String> get() = buildList {
        if (!unlocked) return@buildList
        if (control && supportsControl && navigation && signed) add("android_control")
        if (!daily) return@buildList
        if (listenerAllowed && listenerConnected) add("notifications")
        if (calendarRead) add("agenda")
        add("proposal")
        if (gmail && gmailVoicePeriod) add("gmail_read")
    }

    val controlState get() = when {
        !supportsControl -> "To wydanie lub wersja Androida nie obsługuje sterowania."
        !control -> "Sterowanie w rozmowie wyłączone."
        !signed -> "Zgoda włączona. Nie potwierdziłam podpisu Pracowni."
        !navigation -> "Zgoda włączona. Brak połączenia z usługą dostępności."
        else -> "Sterowanie Pracownią jest gotowe."
    }

    val noticeState get() = when {
        !listenerAllowed -> "Brak dostępu do powiadomień."
        !listenerConnected -> "Dostęp do powiadomień włączony. Brak połączenia z Androidem."
        else -> "Odczyt powiadomień dostępny."
    }

    val calendarState get() = when {
        calendarRead && calendarWrite -> "Kalendarz pozwala na odczyt i zapis."
        calendarRead -> "Kalendarz pozwala na odczyt."
        calendarWrite -> "Zgoda na zapis kalendarza bez dostępu do odczytu."
        else -> "Brak dostępu do kalendarza."
    }

    val mailState get() = when {
        !gmail -> "Testowy Gmail odłączony."
        !daily || !gmailVoicePeriod -> "Gmail połączony. Odczyt tylko z panelu."
        else -> "Gmail połączony. Odczyt dostępny też w rozmowie."
    }
}

// Inspect permissions and connections only. No account data, notification or
// calendar contents, accessibility nodes or previous turn enter the offer.
internal object IntegrationHub50 {
    private const val STORE = "integrations50"
    private const val CONTROL = "android_control"

    private inline fun available(check: () -> Boolean) = try { check() }
        catch (_: RuntimeException) { false }

    fun optedIn(c: Context): Boolean = available {
        c.getSharedPreferences(STORE, Context.MODE_PRIVATE).getBoolean(CONTROL, false)
    }

    fun setOptedIn(c: Context, enabled: Boolean) {
        c.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit { putBoolean(CONTROL, enabled) }
    }

    fun offered(c: Context): List<String> = status(c).offered + Apps60.grants(c)

    fun status(c: Context): IntegrationStatus50 {
        if (!available { c.dailyUnlocked() }) return IntegrationStatus50()
        fun allowed(permission: String) = available {
            c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        }
        return IntegrationStatus50(
            unlocked = true,
            daily = available { DailyAccess.allowsVoice(c) },
            control = optedIn(c),
            build = BuildConfig.BUILD_TYPE,
            api = Build.VERSION.SDK_INT,
            navigation = NavService.current != null,
            signed = available {
                c.packageManager.checkSignatures(c.packageName, NAV_PACKAGE) == PackageManager.SIGNATURE_MATCH
            },
            listenerAllowed = available {
                c.getSystemService(NotificationManager::class.java)?.isNotificationListenerAccessGranted(
                    ComponentName(c, Day48Listener::class.java)) == true
            },
            listenerConnected = Day48Listener.current.get() != null,
            calendarRead = allowed(Manifest.permission.READ_CALENDAR),
            calendarWrite = allowed(Manifest.permission.WRITE_CALENDAR),
            gmail = DailyAccess.connected(),
            now = Instant.now()
        )
    }
}

// The mail reader is the single validator of search words and addresses.
internal fun mailRequest50(mode: String, index: String, text: String): String? {
    val number = index.ifEmpty { "0" }
    if (number.length != 1 || number[0] !in '0'..'5') return null
    val value = when (mode) {
        "read", "thread" -> ""
        "search" -> text.trim()
        "draft", "find" -> text.trim().ifEmpty { return null }
        else -> return null
    }
    if ('|' in value || value.length > 160) return null
    return "mail|$mode|$number|$value"
}

// Local audio has a per-clip timeout. Activate the consent action only after
// the last sentence, while the same page is still active and unlocked.
internal fun sayInfo50(voice: Voice, text: String, current: () -> Boolean, done: (Boolean) -> Unit) {
    val parts = privateChunks(text)
    fun play(index: Int) {
        if (!current()) return
        if (index == parts.size) return done(parts.isNotEmpty())
        var answered = false
        fun finish(ok: Boolean) {
            if (answered) return
            answered = true
            if (!current()) return
            if (ok) play(index + 1) else done(false)
        }
        try {
            voice.say(parts[index], 1f, {}, ::finish)
        } catch (_: RuntimeException) {
            finish(false)
        }
    }
    play(0)
}
