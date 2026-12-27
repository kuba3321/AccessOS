package pl.accessos

import android.Manifest
import android.app.Instrumentation
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.ContactsContract
import android.provider.ContactsContract.AggregationExceptions
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts

/** Run by name on an unlocked offline debug AVD with an empty contact book. */
internal object Contact101ProviderChecks {
    private const val NAME = "Fikcyjna Wrzos"
    private const val ALIAS = "TesterkaWrzos"
    private const val OTHER_NUMBER = "+12025550108"
    private const val UPDATED_NUMBER = "+12025550111"

    fun run(host: Instrumentation, report: Bundle, granted: Boolean) {
        val context = host.targetContext
        check(BuildConfig.DEBUG && Build.HARDWARE in setOf("ranchu", "goldfish") && context.dailyUnlocked())
        check(context.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_DENIED)
        check(Contact101.permitted(context) == granted) { "Unexpected READ_CONTACTS permission state" }
        val ticket = checkNotNull(Handoff91.audio.block())
        check(Handoff91.audio.confirm(ticket))
        fun lookup(name: String) = Contact101.lookup(context, name) { Handoff91.ready(ticket) }.forLocalReading()
        try {
            if (!granted) {
                check(lookup(NAME).contains("włącz dostęp"))
                report.putString("contact101Provider", "PASS permission denied")
                return
            }
            val resolver = context.contentResolver
            checkNotNull(resolver.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID), null, null, null)).use {
                check(!it.moveToFirst()) { "Use an isolated AVD with no contacts" }
            }
            val rawIds = mutableListOf<Long>()
            val previouslyEnabled = Contact101.optedIn(context)
            Contact101.optIn(context, true)
            val ui = host.uiAutomation
            fun <T> write(action: () -> T): T {
                ui.adoptShellPermissionIdentity(Manifest.permission.WRITE_CONTACTS)
                try {
                    check(context.checkSelfPermission(Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                        "The isolated test shell must have WRITE_CONTACTS to seed contact fixtures"
                    }
                    return action()
                } finally {
                    ui.dropShellPermissionIdentity()
                }
            }
            try {
                write {
                    rawIds.add(insert(context, listOf("+12025550103", "+12025550104"), ALIAS))
                    rawIds.add(insert(context, listOf(OTHER_NUMBER), null))
                    resolver.update(AggregationExceptions.CONTENT_URI, ContentValues().apply {
                        put(AggregationExceptions.TYPE, AggregationExceptions.TYPE_KEEP_SEPARATE)
                        put(AggregationExceptions.RAW_CONTACT_ID1, rawIds[0])
                        put(AggregationExceptions.RAW_CONTACT_ID2, rawIds[1])
                    }, null, null)
                }
                fun search(query: String) = requireNotNull(Contact101.search(context, query, CancellationSignal()) {
                    Handoff91.ready(ticket)
                })
                check(search(NAME).size == 2)
                val ambiguous = lookup(NAME)
                check(ambiguous.contains("Pasuje kilka") && !ambiguous.contains("Numer"))
                val alias = search(ALIAS).single()
                check(search(ALIAS.take(5).lowercase()).single() == alias)
                check(lookup(ALIAS).contains("kilka numerów"))
                check(Contact101.phones(context, alias, CancellationSignal()) { Handoff91.ready(ticket) }.size == 2)
                val other = search(NAME).single { it.id != alias.id }
                val phone = Contact101.phones(context, other, CancellationSignal()) { Handoff91.ready(ticket) }.single()
                check(phone.number == OTHER_NUMBER)
                write {
                    val uri = ContentUris.withAppendedId(Data.CONTENT_URI, phone.id)
                    check(resolver.update(uri, ContentValues().apply { put(Phone.NUMBER, UPDATED_NUMBER) }, null, null) == 1)
                }
                val fresh = Contact101.fresh(context, phone, null, CancellationSignal()) { Handoff91.ready(ticket) }
                check(fresh?.number == UPDATED_NUMBER)
                val cancelled = CancellationSignal().apply { cancel() }
                check(runCatching { Contact101.search(context, NAME, cancelled) { true } }.isFailure)
            } finally {
                Contact101.optIn(context, previouslyEnabled)
                if (rawIds.isNotEmpty()) write {
                    for (id in rawIds) {
                        val uri = ContentUris.withAppendedId(RawContacts.CONTENT_URI, id).buildUpon()
                            .appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true").build()
                        check(resolver.delete(uri, null, null) == 1) { "Synthetic contact cleanup failed" }
                    }
                }
            }
            checkNotNull(resolver.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID), null, null, null)).use {
                check(!it.moveToFirst()) { "Synthetic contact cleanup left aggregate rows" }
            }
            report.putString("contact101Provider", "PASS name ambiguity, nickname, multiple numbers, fresh number, cancel and cleanup")
        } finally {
            Handoff91.end(ticket)
        }
    }

    internal fun insert(context: Context, numbers: List<String>, nickname: String?, name: String = NAME): Long {
        val ops = arrayListOf(ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
            .withValue(RawContacts.ACCOUNT_NAME, null).withValue(RawContacts.ACCOUNT_TYPE, null).build())
        fun add(mime: String, field: String, value: String) {
            ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0)
                .withValue(Data.MIMETYPE, mime).withValue(field, value).build())
        }
        add(StructuredName.CONTENT_ITEM_TYPE, StructuredName.DISPLAY_NAME, name)
        for (number in numbers) add(Phone.CONTENT_ITEM_TYPE, Phone.NUMBER, number)
        if (nickname != null) add(Nickname.CONTENT_ITEM_TYPE, Nickname.NAME, nickname)
        val inserted = context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
        return ContentUris.parseId(requireNotNull(inserted.first().uri))
    }
}
