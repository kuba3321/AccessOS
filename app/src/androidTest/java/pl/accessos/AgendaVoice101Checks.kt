package pl.accessos

import android.Manifest
import android.accounts.AccountManager
import android.app.Instrumentation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.ContactsContract
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.RawContacts
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

/** One authorised QA clip, one question, an in-memory pairing and a local-only result. */
internal object AgendaVoice101Checks {
    private const val ORIGIN = "https://oai-voice101---mila-example.invalid"
    private const val OPENAI = "c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk"
    private const val TITLE = "Jantarunikat"
    private const val CONTACT_NAME = "Jan Kowalski"
    private const val CONTACT_NUMBER = "+12025550114"
    private const val CONTACT_COMMAND = "contact|lookup|0|Jan Kowalski"
    private val date = LocalDate.of(2030,7,14)
    private val start = LocalTime.of(10,15)
    private val end = LocalTime.of(10,45)

    fun run(host: Instrumentation, report: Bundle, contact: Boolean = false) {
        val context = host.targetContext
        val zone = ZoneId.systemDefault()
        val file = context.filesDir.resolve("clip3.pcm")
        val pairing = context.filesDir.resolve("one.pin")
        check(Build.HARDWARE == "ranchu" && BuildConfig.BUILD_TYPE == "mobileQa" &&
            context.packageName == "pl.accessos.qa" && BuildConfig.MILA_ORIGIN == ORIGIN &&
            !MilaEndpoint.provisionable && context.dailyUnlocked())
        check(!MilaVault.configured(context) && !DailyAccess.connected() && !DailyAccess.allowsVoice(context))
        // The operator verifies the account-free AVD before staging. This also rejects accounts visible to the app.
        check(AccountManager.get(context).accounts.isEmpty())
        fun has(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        check(!has(Manifest.permission.RECORD_AUDIO) && has(Manifest.permission.READ_CONTACTS) == contact &&
            has(Manifest.permission.READ_CALENDAR) != contact && has(Manifest.permission.WRITE_CALENDAR) != contact &&
            has(Manifest.permission.INTERNET))
        val r = context.contentResolver
        val source = if (contact) Contacts.CONTENT_URI else Calendars.CONTENT_URI
        checkNotNull(r.query(source,arrayOf("_id"),null,null,null)).use {
            check(!it.moveToFirst()) { "Provider must be empty before this run" }
        }

        val samples = readClip(file)
        val requests = Requests()
        val originalPrefs = MilaVault.permissions(context,"access48")
        val hadGrant = originalPrefs.contains("daily")
        var fixture: (() -> Unit)? = null
        var profile: MilaProfile? = null
        var activity: MilaFrontActivity? = null
        var contactLabel = false
        try {
            fixture = if (contact) contactFixture(host) else fixture(context,zone).let { uri ->
                { check(r.delete(uri,null,null) == 1) }
            }
            if (!contact) {
                DailyAccess.setVoice(context,true)
                check(IntegrationHub50.offered(context).toSet() == setOf("agenda","proposal"))
            }
            activity = host.startActivitySync(Intent(context,MilaFrontActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("localOnly",true).putExtra("noMemory80",true)) as MilaFrontActivity
            host.waitForIdleSync()
            check(!activity.isFinishing && !activity.isDestroyed && Handoff91.audio.permit() != null)
            require(pairing.length() in 8..12)
            val pin = try { pairing.readText().trim() } finally { check(pairing.delete()) }
            val paired = requests.client(null).exchange(pin,false,Recipient70.parse(OPENAI))
            if (contact) check(paired.access96 == Access96.DEV) { "Expected the dedicated DEV pairing" }
            profile = paired
            check(paired.identityServer90 && paired.processor.openai101 && (contact || paired.access96 == Access96.READER))
            val withAsr = MilaProfile(ORIGIN,paired.bearer,externalVoice = false,scribe = true,processor = paired.processor,
                orchestration71 = true,identityServer90 = paired.identityServer90,identity90 = paired.identity90,
                access96 = paired.access96,integrations100 = paired.integrations100)
            if (contact) {
                // This mirrors only the public receiver label. The one-time pairing stays in memory.
                check(context.getSharedPreferences("mila42",Context.MODE_PRIVATE).edit().putString("recipient70",OPENAI).commit())
                contactLabel = true
                DailyAccess.setVoice(context,true)
                Contact101.optIn(context,true)
                check(ContactVoice102.setConsent(context,withAsr.processor,true))
                check(IntegrationHub50.offered(context,withAsr).toSet() == setOf("proposal",ContactVoice102.TOOL))
            }
            readResult(host,activity,withAsr,samples,requests,report,contact)
        } finally {
            try {
                activity?.let { host.runOnMainSync { it.finish() } }
                if (contactLabel) {
                    Contact101.optIn(context,false)
                    MilaVault.permissions(context,"integrations50").edit().clear().commit()
                    MilaVault.permissions(context,"access48").edit().clear().commit()
                    check(context.getSharedPreferences("mila42",Context.MODE_PRIVATE).edit().remove("recipient70").commit())
                } else if (!contact) {
                    DailyAccess.setVoice(context,false)
                    if (!hadGrant) originalPrefs.edit().remove("daily").commit()
                }
            } finally {
                try {
                    profile?.let {
                        val code = disconnect(it)
                        report.putInt(if(contact)"contactVoice102Revoked" else "agendaVoice101Revoked",code)
                        check(code == 204) { "One-time profile disconnection was not confirmed" }
                    }
                } finally {
                    samples.fill(0)
                    if (pairing.exists()) check(pairing.delete())
                    fixture?.invoke()
                }
            }
        }
        if (contact) report.putString("contactVoice102Cloud","PASS synthetic Scribe clip, Terra contact lookup, real local contact, completed private playback and cleanup")
        else report.putString("agendaVoice101","PASS synthetic Scribe clip, typed decision, real calendar conflict, completed local playback and cleanup")
    }

    private fun readResult(host: Instrumentation, activity: MilaFrontActivity, profile: MilaProfile,
                           samples: ShortArray, requests: Requests, report: Bundle, contact: Boolean) {
        val sessionField = MilaConversation::class.java.getDeclaredField("session").apply { isAccessible = true }
        val workField = MilaConversation::class.java.getDeclaredField("work").apply { isAccessible = true }
        val clipField = MilaConversation::class.java.getDeclaredField("currentPrivate").apply { isAccessible = true }
        val captureCount = AtomicInteger()
        val released = AtomicInteger()
        val completed = CountDownLatch(1)
        val failure = AtomicReference<String?>()
        var exactDecision = false
        var resultAudible = false
        var asrAccepted = false
        var chat: MilaConversation? = null
        var ear: MilaCloudEar? = null
        fun fail(reason: String) { failure.compareAndSet(null,reason); completed.countDown() }
        val began = SystemClock.elapsedRealtime()
        try {
            host.runOnMainSync {
                runCatching {
                    (activity.application as AccessApp).liveVoice.stop()
                    val microphone = MilaCloudEar(activity,profile) {
                        val ordinal = captureCount.incrementAndGet()
                        // Production re-arms capture while the text plan is pending. Feed silence only.
                        check(ordinal in 1..2)
                        val sample = MilaSample(if (ordinal == 1) samples else ShortArray(0))
                        object : MilaInput by sample {
                            override fun close() {
                                sample.close()
                                released.incrementAndGet()
                            }
                        }
                    }
                    ear = microphone
                    val singleClip = if (contact) object : MilaEar by microphone {
                        private var starts = 0
                        override fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
                            onFinal: (String) -> Unit, onError: () -> Unit) {
                            if (++starts == 1) microphone.start(onReady,onPartial,onSpeech,onFinal,onError)
                        }
                    } else microphone
                    val conversation = MilaConversation(activity,profile,{ state ->
                        when (state) {
                            "Analizuję" -> asrAccepted = true
                            "Wykonuję" -> {
                                exactDecision = runCatching {
                                    val current = checkNotNull(chat)
                                    val session = sessionField.get(current) as MilaSession
                                    val frame = checkNotNull(session.command(workField.getLong(current)))
                                    if (contact) frame.type=="daily" && frame.value==CONTACT_COMMAND
                                    else {
                                        check(frame.type == "agenda_range")
                                        val parsed=Agenda101Request.decode(JSONObject(frame.value))
                                        parsed.mode=="conflict" && parsed.startDate==date && parsed.endDate==date &&
                                            parsed.startTime==start && parsed.endTime==end
                                    }
                                }.getOrDefault(false)
                                if (!exactDecision) fail("Terra did not select the exact fixture request")
                            }
                            "Odczytuję lokalnie" -> {
                                val spoken = clipField.get(chat) as? String
                                if (!Handoff91.blocked || released.get() < 1 || released.get() != captureCount.get() || spoken.isNullOrBlank() ||
                                    spoken.contains(TITLE,ignoreCase = true)) fail("Private playback guard failed")
                                else if (spoken.contains(if (contact) contactDigits101(CONTACT_NUMBER) else "Widzę kolizję")) resultAudible = true
                            }
                            "Rozmowa przerwana", "Powtórz pytanie" -> fail("Voice turn could not complete")
                        }
                    },{ fail("Voice conversation exited before local playback completed") },singleClip,
                        client = { requests.client(it) },
                        contactDisclosure = if(contact)ContactVoice102.lease() else null,
                        armAfterPrivate = {
                            val current = checkNotNull(chat)
                            val session = sessionField.get(current) as MilaSession
                            if (asrAccepted && exactDecision && resultAudible && current.metrics.completed == 1 &&
                                current.metrics.failures == 0 && current.metrics.lastDecisionMs >= 0 &&
                                current.metrics.lastStartMs >= current.metrics.lastDecisionMs &&
                                session.history.isEmpty() && Handoff91.blocked && (!contact || captureCount.get()==1) &&
                                requests.pairs.get() == 1 && requests.turns.get() == 1) {
                                val prefix=if(contact)"contactVoice102" else "agendaVoice101"
                                report.putLong(prefix+"DecisionMs", current.metrics.lastDecisionMs)
                                report.putLong(prefix+"PlaybackMs", current.metrics.lastStartMs)
                                report.putLong(prefix+"TotalMs", SystemClock.elapsedRealtime()-began)
                                completed.countDown()
                            } else fail("Private turn evidence was incomplete")
                            // Operator runs a single clip. Do not invoke the fresh-listen action.
                        })
                    chat = conversation
                    conversation.start()
                }.onFailure { fail("Could not start the authorised QA voice path") }
            }
            check(completed.await(82,TimeUnit.SECONDS)) { "No completed private playback within the QA window" }
            check(failure.get() == null) { failure.get().orEmpty() }
        } finally {
            host.runOnMainSync { chat?.close(); ear?.stop() }
        }
    }

    private fun contactFixture(host: Instrumentation): () -> Unit {
        val c=host.targetContext
        fun <T> write(action:()->T):T {
            val ui=host.uiAutomation
            ui.adoptShellPermissionIdentity(Manifest.permission.WRITE_CONTACTS)
            return try { action() } finally { ui.dropShellPermissionIdentity() }
        }
        val id=write { Contact101ProviderChecks.insert(c,listOf(CONTACT_NUMBER),null,CONTACT_NAME) }
        return {
            write {
                val uri=ContentUris.withAppendedId(RawContacts.CONTENT_URI,id).buildUpon()
                    .appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER,"true").build()
                check(c.contentResolver.delete(uri,null,null)==1)
            }
        }
    }

    private fun fixture(context: Context, zone: ZoneId): Uri {
        val key = "${context.packageName}.agenda-voice-${UUID.randomUUID()}"
        val table = Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER,"true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME,key)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE,CalendarContract.ACCOUNT_TYPE_LOCAL).build()
        val r = context.contentResolver
        val id = ContentUris.parseId(checkNotNull(r.insert(table,ContentValues().apply {
            put(Calendars.ACCOUNT_NAME,key)
            put(Calendars.ACCOUNT_TYPE,CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.OWNER_ACCOUNT,key)
            put(Calendars.NAME,key)
            put(Calendars.CALENDAR_DISPLAY_NAME,"Fikcyjny kalendarz próby głosowej")
            put(Calendars.CALENDAR_ACCESS_LEVEL,Calendars.CAL_ACCESS_OWNER)
            put(Calendars.CALENDAR_COLOR,0xff225588.toInt())
            put(Calendars.VISIBLE,1)
            put(Calendars.SYNC_EVENTS,1)
        })))
        val cleanup = ContentUris.withAppendedId(table,id)
        try {
            fun millis(minute: Int) = date.atTime(10,minute).atZone(zone).toInstant().toEpochMilli()
            checkNotNull(r.insert(Events.CONTENT_URI,ContentValues().apply {
                put(Events.CALENDAR_ID,id)
                put(Events.TITLE,TITLE)
                put(Events.DTSTART,millis(30))
                put(Events.DTEND,millis(35))
                put(Events.AVAILABILITY,Events.AVAILABILITY_BUSY)
                put(Events.EVENT_TIMEZONE,zone.id)
            }))
            return cleanup
        } catch (_: Exception) {
            check(r.delete(cleanup,null,null) == 1)
            error("Could not seed the fictional agenda")
        }
    }

    private fun readClip(file: java.io.File): ShortArray {
        val bytes = try {
            check(file.length() in 16_000..480_000 && file.length() % 2 == 0L)
            file.readBytes()
        } finally { if (file.exists()) check(file.delete()) }
        return try {
            check(bytes.size in 16_000..480_000 && bytes.size % 2 == 0)
            // Short silent pre-roll; the production endpointer handles the silence after playback.
            ShortArray(bytes.size / 2 + 8_000).also { pcm ->
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm,8_000,bytes.size/2)
            }
        } finally { bytes.fill(0) }
    }

    private class Requests {
        val pairs = AtomicInteger()
        val turns = AtomicInteger()
        fun client(profile: MilaProfile?) = MilaClient(profile) { path ->
            when (path) {
                "/v1/pair" -> check(profile == null && pairs.incrementAndGet() == 1)
                "/v2/agent" -> check(profile?.processor?.openai101 == true && !profile.externalVoice && turns.incrementAndGet() == 1)
                else -> error("Unapproved QA route")
            }
            URL(ORIGIN+path).openConnection() as HttpsURLConnection
        }
    }

    private fun disconnect(profile: MilaProfile): Int {
        val connection = URL("$ORIGIN/v1/disconnect").openConnection() as HttpsURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.setRequestProperty("Authorization","Bearer "+profile.bearer)
            connection.setRequestProperty("X-Mila-Recipient",profile.processor.wire)
            connection.setFixedLengthStreamingMode(0)
            connection.doOutput = true
            connection.outputStream.close()
            connection.responseCode
        } finally { connection.disconnect() }
    }
}
