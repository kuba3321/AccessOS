package pl.accessos

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.Process
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.core.content.edit

internal data class ContactRoute101(
    val channel: ContactChannel101,
    val component: ComponentName,
    val label: String,
    val signer: String? = null
)

internal object Contact101 {
    private const val OPT_IN = "contacts101"
    private const val PHONE_LIMIT = 12

    fun open(context: Context) {
        val intent = Intent(context, ContactActivity101::class.java)
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun optedIn(context: Context) = MilaVault.permissions(context, "integrations50").getBoolean(OPT_IN, false)

    fun optIn(context: Context, enabled: Boolean) {
        if (!enabled) ContactVoice102.setConsent(context, MilaVault.recipient(context), false)
        MilaVault.permissions(context, "integrations50").edit { putBoolean(OPT_IN, enabled) }
    }

    fun permitted(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun enabled(context: Context) = optedIn(context) && permitted(context)

    /** The caller owns a confirmed microphone barrier and must use this result only for local playback. */
    fun lookup(context: Context, query: String, signal: CancellationSignal? = null, valid: () -> Boolean): LocalResult100 {
        val identity = Identity90.lease()
        val cancellation = signal ?: CancellationSignal()
        fun current() = valid() && identity.current && context.dailyUnlocked() && Handoff91.blocked && !cancellation.isCanceled
        fun access() = current() && enabled(context)
        fun unavailable(text: String) = LocalResult100(Origin100.CONTACT, text, ::current)
        val term = contactQuery101(query) ?: return unavailable("Podaj imię, nazwisko lub przydomek.")
        if (!access()) return unavailable("Aby szukać w książce, włącz dostęp w zakładce Kontakty.")
        val answer = runCatching {
            val people = search(context, term, cancellation, ::access)
            when {
                people == null -> "Wiele osób pasuje. Podaj pełne imię i nazwisko lub wybierz osobę w Kontaktach."
                people.isEmpty() -> "Brak pasujących osób. Podaj inną nazwę lub wybierz osobę w Kontaktach."
                people.size > 1 -> "Pasuje kilka osób. Wybierz właściwą osobę w Kontaktach."
                else -> {
                    val person = people.single()
                    val numbers = phones(context, person, cancellation, ::access)
                    when (numbers.size) {
                        0 -> "${person.name}. Brak dostępnego numeru."
                        1 -> "${person.name}. Numer ${contactDigits101(numbers.single().number)}."
                        else -> "${person.name} ma kilka numerów. Wybierz numer w Kontaktach."
                    }
                }
            }
        }.getOrElse { return unavailable("Nie udało się odczytać kontaktu. Sprawdź dostęp i spróbuj ponownie.") }
        return LocalResult100(Origin100.CONTACT, answer, ::access)
    }

    fun picker() = Intent(Intent.ACTION_PICK).setType(Phone.CONTENT_TYPE)

    fun chosenUri(uri: Uri?): Uri? {
        if (uri?.scheme != "content" || uri.authority != ContactsContract.AUTHORITY ||
            uri.query != null || uri.fragment != null) return null
        val path = uri.pathSegments
        val id = path.lastOrNull()?.toLongOrNull() ?: return null
        return uri.takeIf { id > 0 && (path.dropLast(1) == listOf("data") || path.dropLast(1) == listOf("data", "phones")) }
    }

    fun search(context: Context, query: String, signal: CancellationSignal, valid: () -> Boolean): List<ContactPerson101>? {
        val name = requireNotNull(contactQuery101(query))
        fun current() = valid() && enabled(context)
        check(current())
        val people = mutableSetOf<ContactPerson101>()
        val resolver = context.contentResolver
        val filter = Contacts.CONTENT_FILTER_URI.buildUpon().appendPath(name).build()
        checkNotNull(resolver.query(filter, arrayOf(Contacts._ID, Contacts.DISPLAY_NAME_PRIMARY),
            null, null, null, signal)).use { rows ->
            while (rows.moveToNext()) {
                check(current())
                people.add(person(rows.getLong(0), rows.getString(1)))
                if (people.size > CONTACT_MATCH_LIMIT101) return null
            }
        }
        check(current())
        // The validated phrase contains no SQL wildcard. Match the beginning of a stored nickname.
        checkNotNull(resolver.query(Data.CONTENT_URI, arrayOf(Data.CONTACT_ID, Data.DISPLAY_NAME_PRIMARY),
            "${Data.MIMETYPE}=? AND ${Nickname.NAME} LIKE ?",
            arrayOf(Nickname.CONTENT_ITEM_TYPE, "$name%"), null, signal)).use { rows ->
            while (rows.moveToNext()) {
                check(current())
                people.add(person(rows.getLong(0), rows.getString(1)))
                if (people.size > CONTACT_MATCH_LIMIT101) return null
            }
        }
        check(current())
        return contactMatches101(people.toList())
    }

    fun phones(context: Context, person: ContactPerson101, signal: CancellationSignal, valid: () -> Boolean): List<ContactPhone101> {
        fun current() = valid() && enabled(context)
        val numbers = readPhones(context, Phone.CONTENT_URI, "${Phone.CONTACT_ID}=?", arrayOf(person.id.toString()),
            signal, ::current)
        check(numbers.all { it.person == person })
        return numbers
    }

    fun fresh(context: Context, phone: ContactPhone101, picked: Uri?, signal: CancellationSignal, valid: () -> Boolean): ContactPhone101? {
        if (picked != null) return picked(context, picked, signal, valid)
        fun current() = valid() && enabled(context)
        return readPhones(context, Phone.CONTENT_URI, "${Phone._ID}=?", arrayOf(phone.id.toString()),
            signal, ::current).singleOrNull()
    }

    fun granted(context: Context, uri: Uri) =
        context.checkUriPermission(uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION) ==
            PackageManager.PERMISSION_GRANTED

    fun picked(context: Context, uri: Uri, signal: CancellationSignal, valid: () -> Boolean): ContactPhone101? {
        val selected = requireNotNull(chosenUri(uri))
        return readPhones(context, selected, null, null, signal) { valid() && granted(context, selected) }.singleOrNull()
    }

    private fun readPhones(context: Context, uri: Uri, selection: String?, args: Array<String>?,
        signal: CancellationSignal, valid: () -> Boolean): List<ContactPhone101> {
        check(valid())
        val columns = arrayOf(Phone._ID, Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER,
            Phone.TYPE, Phone.LABEL, Phone.MIMETYPE)
        val phones = mutableListOf<ContactPhone101>()
        checkNotNull(context.contentResolver.query(uri, columns, selection, args, null, signal)).use { rows ->
            while (rows.moveToNext()) {
                check(valid() && phones.size < PHONE_LIMIT)
                phones.add(phone(context, rows))
            }
        }
        check(valid())
        return phones
    }

    private fun person(id: Long, name: String?): ContactPerson101 {
        require(id > 0 && !Contacts.isEnterpriseContactId(id))
        val safeName = name?.trim()?.takeIf { it.isNotEmpty() && contactText101(it, 120) } ?: "Kontakt bez nazwy"
        return ContactPerson101(id, safeName)
    }

    private fun phone(context: Context, row: Cursor): ContactPhone101 {
        check(row.getString(6) == Phone.CONTENT_ITEM_TYPE)
        val label = Phone.getTypeLabel(context.resources, row.getInt(4), row.getString(5)).toString()
        val number = requireNotNull(row.getString(3)?.let(::contactNumber101))
        return ContactPhone101(person(row.getLong(1), row.getString(2)), row.getLong(0), number,
            label.takeIf { contactText101(it, 36) }.orEmpty())
    }

    fun route(context: Context, channel: ContactChannel101): ContactRoute101? = runCatching {
        val probe = rawIntent(context, ContactDestination101(channel, "12025550129", "")) ?: return null
        val manager = context.packageManager
        val resolved = probe.resolveActivity(manager) ?: return null
        val signer = if (channel == ContactChannel101.WHATSAPP)
            WhatsAppSigner101.current(manager, resolved.packageName) ?: return null else null
        val label = manager.getApplicationLabel(manager.getApplicationInfo(resolved.packageName, 0)).toString()
        ContactRoute101(channel, resolved, label.takeIf { it.isNotBlank() && contactText101(it, 80) } ?: channel.displayName, signer)
    }.getOrNull()

    // Pin the reviewed component and recheck the operating system's preferred handler before opening it.
    fun intent(context: Context, destination: ContactDestination101, expected: ContactRoute101): Intent? {
        if (route(context, destination.channel) != expected) return null
        val intent = rawIntent(context, destination) ?: return null
        val manager = context.packageManager
        if (intent.resolveActivity(manager) != expected.component) return null
        if (destination.channel == ContactChannel101.WHATSAPP &&
            (expected.signer == null || WhatsAppSigner101.current(manager, expected.component.packageName) != expected.signer)) return null
        return intent.setComponent(expected.component)
    }

    private fun rawIntent(context: Context, destination: ContactDestination101): Intent? = when (destination.channel) {
        ContactChannel101.PHONE -> context.getSystemService(TelecomManager::class.java)?.let { telecom ->
            (telecom.defaultDialerPackage ?: telecom.systemDialerPackage)?.let {
                Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", destination.address, null)).setPackage(it)
            }
        }
        ContactChannel101.SMS -> Telephony.Sms.getDefaultSmsPackage(context)?.let {
            Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", destination.address, null))
                .setPackage(it).putExtra("sms_body", destination.body)
        }
        ContactChannel101.WHATSAPP -> {
            val uri = Uri.Builder().scheme("https").authority("wa.me").appendPath(destination.address)
            if (destination.body.isNotEmpty()) uri.appendQueryParameter("text", destination.body)
            Intent(Intent.ACTION_VIEW, uri.build()).setPackage(WhatsAppSigner101.PACKAGE).addCategory(Intent.CATEGORY_BROWSABLE)
        }
    }
}
