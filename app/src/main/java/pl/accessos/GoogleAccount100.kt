package pl.accessos

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.common.api.Scope
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Registration must be audited for the Android AI-agent OAuth client before enabling this build. */
internal class GoogleAccount100 {
    private val tester=BuildConfig.MCP_TEST_MAIL102.isNotEmpty()
    private val approvedAgent = GoogleClient100.pilot(BuildConfig.MCP_TEST_CERT100,
        if(tester) BuildConfig.MCP_TEST_MAIL102 else BuildConfig.MCP_TEST_SUB100)
    private val slot = GoogleSlot100()

    @Suppress("DEPRECATION")
    fun configured(context: Context): Boolean {
        val client = approvedAgent ?: return false
        return runCatching {
            val pkg = context.packageName
            val info = context.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            val cert = info.signingInfo?.apkContentsSigners?.singleOrNull() ?: return false
            val digest = MessageDigest.getInstance("SHA-256").digest(cert.toByteArray())
                .joinToString("") { "%02x".format(it) }
            client.matches(pkg, digest)
        }.getOrDefault(false)
    }

    fun lease() = slot.lease()
    fun disconnect() { slot.reset() }

    // Only after the dedicated disclosure, explicit consent and microphone handoff.
    // The policy must remain valid for the pairing, independently of the foreground Activity.
    fun begin(context: Context, agentConsent: Boolean, allowed: () -> Boolean): Attempt? {
        val id = slot.reset()
        val client = approvedAgent ?: return null
        if (!agentConsent || !configured(context)) return null
        val app = context.applicationContext
        val pair = MilaVault.generation82(app)
        val grant = GoogleLease100.Grant(client.pin, Identity90.lease(), id, agentConsent, SystemClock::elapsedRealtime, {
            app.dailyUnlocked() && MilaVault.configured(app) &&
                Assistance95.samePair(pair, MilaVault.generation82(app)) && allowed()
        },tester)
        return if (grant.pending()) Attempt(id, grant, app) else null
    }

    inner class Attempt internal constructor(private val id: Epoch90.Lease, private val grant: GoogleLease100.Grant, private val app:Context) {
        private val requested = AtomicBoolean()
        @Volatile var issue = "Nie potwierdziłam sesji odczytu."
            private set

        fun request(): AuthorizationRequest {
            check(grant.pending() && requested.compareAndSet(false, true))
            return AuthorizationRequest.builder()
                .setRequestedScopes(if(tester) listOf(Scope(Tester102.READ), Scope("openid"), Scope(Tester102.EMAIL))
                    else listOf(Scope(GoogleLease100.READ), Scope("openid")))
                .setOptOutIncludingGrantedScopes(true)
                .setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
                .build()
        }

        /** Worker thread, after explicit confirmation on return. */
        fun bind(result: AuthorizationResult) = slot.bind(id) { verify(result) }

        private fun verify(result: AuthorizationResult): GoogleLease100? {
            if (!requested.get() || result.hasResolution() || result.serverAuthCode != null) return null
            issue=when {
                !grant.pending() -> "Minął czas na połączenie lub zmieniła się sesja."
                result.accessToken.isNullOrBlank() -> "Google nie przekazało poświadczenia sesji."
                tester && Tester102.READ !in result.grantedScopes -> "Brakuje zgody Google na odczyt Gmaila."
                tester && Tester102.EMAIL !in result.grantedScopes -> "Brakuje potwierdzenia adresu testera."
                tester && "openid" !in result.grantedScopes -> "Brakuje potwierdzenia identyfikatora."
                tester && !Tester102.scopes(result.grantedScopes) -> Tester102.issue(result.grantedScopes)
                else -> "Nie potwierdziłam ważności zgody."
            }
            val local = app.getSharedPreferences("pilot-google-102", Context.MODE_PRIVATE)
            val previous = if(tester) local.getString("subject",null) else null
            var verified:String? = null
            fun userInfo(token:String):Response? {
                val call = OkHttpClient.Builder()
                    .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                    .callTimeout(8, TimeUnit.SECONDS).build().newCall(GoogleUserInfo100.request(token))
                if (!slot.checking(id, call::cancel) || !grant.pending()) return null
                issue="Nie otrzymałam potwierdzenia tożsamości od Google."
                val response=call.execute()
                if(response.isSuccessful)issue="Adres lub identyfikator nie odpowiada testowemu profilowi Google."
                return response
            }
            val lease = (if(tester) grant.enroll(result.accessToken,result.grantedScopes,previous,::userInfo){verified=it}
                else grant.bind(result.accessToken,result.grantedScopes){userInfo(it)?.use(GoogleUserInfo100::subject)}) ?: return null
            issue="Nie mogę powiązać konta z sesją Mili."
            if(tester && (verified==null || !lease.valid() || !synchronized(local) {
                val prior=local.getString("subject",null)
                if(prior!=null) prior==verified else local.edit().putString("subject",verified).commit()
            })) {
                lease.revoke()
                return null
            }
            val timer = Handler(Looper.getMainLooper())
            val expire = Runnable { lease.revoke() }
            if (!timer.postDelayed(expire, GoogleLease100.LIFETIME)) {
                lease.revoke()
                return null
            }
            lease.onRevoke { timer.removeCallbacks(expire) }
            return lease
        }

        fun cancel() = slot.cancel(id)
    }
}

internal class GoogleClient100(private val pkg: String, private val signer: String, val pin: String) {
    companion object {
        fun pilot(cert: String, pin: String): GoogleClient100? =
            GoogleClient100("pl.accessos.pilot", cert, pin).takeIf {
                cert != pin && it.matches("pl.accessos.pilot", cert)
            }
    }

    fun matches(packageName: String, digest: String): Boolean {
        val sha256 = Regex("[0-9a-f]{64}")
        return pkg.isNotBlank() && pkg == packageName && signer == digest &&
            sha256.matches(signer) && sha256.matches(pin)
    }
}

internal object GoogleUserInfo100 {
    // Strict openid-only shape. Reject extra or duplicate claims, coercion and truncated bodies.
    private val response = Regex("""[ \t\r\n]*\{[ \t\r\n]*"sub"[ \t\r\n]*:[ \t\r\n]*"([a-zA-Z0-9._-]{1,255})"[ \t\r\n]*\}[ \t\r\n]*""")

    fun request(token: String): Request = Request.Builder()
        .url("https://openidconnect.googleapis.com/v1/userinfo")
        .header("Authorization", "Bearer $token").header("Cache-Control", "no-store").build()

    fun subject(reply: Response): String? {
        val type = reply.body?.contentType() ?: return null
        if (reply.code != 200 || type.type != "application" || type.subtype != "json") return null
        val bytes = reply.peekBody(2049).bytes()
        if (bytes.size > 2048) return null
        return response.matchEntire(bytes.decodeToString())?.groupValues?.get(1)
    }
}

/** Separate generation for replacement, failed sign-in, lock and independent local sign-out. */
internal class GoogleSlot100 {
    private val epoch = Epoch90()
    private var generation = epoch.now()
    private var claimed = false
    private var checking: (() -> Unit)? = null
    private var active: GoogleLease100? = null

    fun reset(): Epoch90.Lease = checkNotNull(replace(null))
    fun cancel(id: Epoch90.Lease) { replace(id) }

    private fun replace(expected: Epoch90.Lease?): Epoch90.Lease? {
        val cancel: (() -> Unit)?
        val old: GoogleLease100?
        val next = synchronized(this) {
            if (expected != null && expected !== generation) return null
            epoch.advance()
            claimed = false
            cancel = checking
            checking = null
            old = active
            active = null
            epoch.now().also { generation = it }
        }
        old?.revoke()
        cancel?.let { runCatching(it) }
        return next
    }

    @Synchronized fun checking(id: Epoch90.Lease, cancel: () -> Unit): Boolean {
        if (id !== generation || !claimed || checking != null || active != null) return false
        checking = cancel
        return true
    }

    fun bind(id: Epoch90.Lease, verify: () -> GoogleLease100?): GoogleLease100? {
        synchronized(this) {
            if (id !== generation || claimed) return null
            claimed = true
        }
        val lease = try { verify() } catch (_: Exception) { null }
        if (lease == null) {
            cancel(id)
            return null
        }
        val accepted = lease.valid() && synchronized(this) {
            if (id !== generation || checking == null || active != null) false
            else {
                checking = null
                active = lease
                true
            }
        }
        if (!accepted) {
            lease.revoke()
            cancel(id)
            return null
        }
        lease.onRevoke { cancel(id) }
        return lease.takeIf { it.valid() }
    }

    fun lease() = synchronized(this) { active }?.takeIf { it.valid() }
}
