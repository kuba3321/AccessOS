package pl.accessos

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.edit
import java.time.Instant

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
    val now: Instant = Instant.MAX,
    val mcp100:Boolean=false,
    val voice100:Boolean=false,
    val contactVoice:Boolean=false,
    val sharedReader103:Boolean=false
) {
    val supportsControl get() = api >= 33 && (build == "pilot" || build == "mobileQa")
    val gmailVoicePeriod get() = Workspace92.legacy(now)

    val offered: List<String> get() = buildList {
        if (!unlocked) return@buildList
        if (control && supportsControl && navigation && signed) add("android_control")
        if (!daily) return@buildList
        if (listenerAllowed && listenerConnected) add("notifications")
        if (calendarRead) add("agenda")
        if (mcp100 && gmail && voice100) add(Wire100.GMAIL)
        else add("proposal")
        if (!mcp100 && gmail && gmailVoicePeriod) add("gmail_read")
        if (contactVoice && "gmail_read" !in this && (Wire100.GMAIL !in this || sharedReader103))
            add(ContactVoice102.TOOL)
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
        mcp100 && daily && voice100 -> "Testowy Gmail przez Google MCP. Odczyt także w rozmowie."
        mcp100 -> "Testowy Gmail przez Google MCP. Odczyt tylko z panelu."
        !gmailVoicePeriod -> "Do poczty potrzebuję zgodnego połączenia Google MCP."
        !daily -> "Gmail połączony. Odczyt tylko z panelu."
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

    fun contactCurrent103(lease:Epoch90.Lease, granted:(()->Boolean)?) =
        lease.current && available { granted?.invoke()==true } && lease.current

    fun optedIn(c: Context): Boolean = available {
        MilaVault.permissions(c,STORE).getBoolean(CONTROL, false)
    }

    fun setOptedIn(c: Context, enabled: Boolean) {
        if(!enabled)Identity90.stopWork()
        MilaVault.permissions(c,STORE).edit { putBoolean(CONTROL, enabled) }
    }

    fun offered(c: Context, contactProfile: MilaProfile? = null): List<String> {
        val scope=Access96.current(c)
        val apps=Apps60.grants(c,scope)
        val ordinaryProfile=contactProfile.takeUnless { apps.isNotEmpty() && scope==Access96.READER }
        return status(c,ordinaryProfile).offered.filter { it!="android_control" || scope==Access96.DEV } + apps
    }

    fun status(c: Context, contactProfile: MilaProfile? = null): IntegrationStatus50 {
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
            mcp100 = DailyAccess.bound100(),
            voice100 = DailyAccess.voice100(),
            contactVoice = available { ContactVoice102.offered(c,contactProfile) },
            sharedReader103 = contactProfile?.offers103==true && contactProfile.integrations100 &&
                contactProfile.access96==Access96.READER && contactProfile.identity90.current,
            now = Instant.now()
        )
    }
}

// The mail reader is the single validator of search words and addresses.
internal fun mailRequest50(mode: String, index: String, text: String, mail101: Boolean = false): String? {
    val number = index.ifEmpty { "0" }
    if (!mailIndex50(mode, number, mail101)) return null
    val value = when (mode) {
        "read", "thread" -> ""
        "more", "next" -> if (text.isBlank()) "" else return null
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
