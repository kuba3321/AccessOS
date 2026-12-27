package pl.accessos

import android.Manifest
import android.app.Instrumentation
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.ContactsContract
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.RawContacts
import android.view.accessibility.AccessibilityNodeInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Local dictation and contact selection on the dedicated offline debug AVD. */
internal class ContactVoice102DeviceChecks(private val host: Instrumentation) {
    private val context = host.targetContext
    private val name = "Jan Kowalski"
    private val number = "+12025550114"

    fun run(report: Bundle) {
        check(BuildConfig.BUILD_TYPE == "debug" && Build.HARDWARE in setOf("ranchu", "goldfish") && context.dailyUnlocked())
        check(context.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_DENIED)
        check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        check(Contact101.permitted(context) && !Contact101.optedIn(context))
        val resolver = context.contentResolver
        checkNotNull(resolver.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID), null, null, null)).use {
            check(it.count == 0) { "Expected an empty contacts provider" }
        }
        val fixture = context.filesDir.resolve("contact-voice102.pcm")
        check(fixture.length() in 16_000..224_000 && fixture.length() % 2 == 0L)
        val bytes = try { fixture.readBytes() } finally { check(fixture.delete()) }
        val samples = ShortArray(bytes.size / 2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
        bytes.fill(0)
        val id = write { Contact101ProviderChecks.insert(context, listOf(number), null, name) }
        try {
            val activity = host.startActivitySync(Intent(context, ContactActivity101::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as ContactActivity101
            try {
                click("Włącz wyszukiwanie w kontaktach")
                click("Zezwól Mili na wyszukiwanie", 90_000)
                waitFor("lokalne dyktowanie") { find("Podyktuj nazwę lub przydomek")?.isEnabled == true }
                host.runOnMainSync { activity.queueContactVoiceQa(samples) }
                click("Podyktuj nazwę lub przydomek")
                waitFor("rozpoznana i odczytana nazwa kontaktu", 50_000) {
                    textContains(name) && find("Szukaj rozpoznanej nazwy")?.isEnabled == true
                }
                click("Szukaj rozpoznanej nazwy")
                click(name)
                clickWhere("fikcyjny numer w widoku wyboru") { it.text?.toString()?.contains(contactDigits101(number)) == true }
                click("Odczytaj kontakt lokalnie")
                waitFor("zakończenie odczytu z ContactsContract", 90_000) {
                    textContains(contactDigits101(number)) && textContains("Odczyt kontaktu zakończony")
                }
                check(host.uiAutomation.rootInActiveWindow?.packageName?.toString() == context.packageName)
                click("Stop i powrót")
                waitFor("STOP zwalnia prywatny tor") { activity.isFinishing && !Handoff91.blocked }
            } finally { host.runOnMainSync { activity.finish() } }
        } finally {
            samples.fill(0)
            Contact101.optIn(context, false)
            write {
                val uri = ContentUris.withAppendedId(RawContacts.CONTENT_URI, id).buildUpon()
                    .appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true").build()
                check(resolver.delete(uri, null, null) == 1) { "Synthetic contact cleanup failed" }
            }
        }
        checkNotNull(resolver.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID), null, null, null)).use {
            check(it.count == 0) { "Synthetic contact still visible after cleanup" }
        }
        report.putString("contactVoice102", "PASS local PCM recognition, spoken query review, actual ContactsContract selection and completed local reading, STOP")
    }

    private fun <T> write(action: () -> T): T {
        val ui = host.uiAutomation
        ui.adoptShellPermissionIdentity(Manifest.permission.WRITE_CONTACTS)
        return try { action() } finally { ui.dropShellPermissionIdentity() }
    }

    private fun nodes(): Sequence<AccessibilityNodeInfo> {
        fun tree(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
            yield(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let { yieldAll(tree(it)) }
        }
        return host.uiAutomation.rootInActiveWindow?.let(::tree) ?: emptySequence()
    }

    private fun find(label: String) = nodes().firstOrNull {
        it.text?.toString() == label || it.contentDescription?.toString() == label
    }

    private fun textContains(text: String) = nodes().any { it.text?.toString()?.contains(text, ignoreCase = true) == true }

    private fun click(label: String, timeout: Long = 15_000) = clickWhere(label, timeout) { it.text?.toString() == label }

    private fun clickWhere(label: String, timeout: Long = 15_000, matches: (AccessibilityNodeInfo) -> Boolean) =
        waitFor(label, timeout) {
            val node = nodes().firstOrNull { it.isClickable && it.isEnabled && matches(it) }
            node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }

    private fun waitFor(label: String, timeout: Long = 15_000, ready: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeout
        do {
            if (ready()) return
            SystemClock.sleep(150)
        } while (SystemClock.elapsedRealtime() < deadline)
        val visible = nodes().filter { it.packageName?.toString() == context.packageName }
            .mapNotNull { it.text?.toString() }.take(18)
        error("Timeout: $label. UI: ${visible.joinToString(" | ")}")
    }
}
