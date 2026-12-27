package pl.accessos

/** RAM only. Do not retain the bearer in the block or send it anywhere except Gmail MCP. */
internal class GoogleLease100 private constructor(
    private var token: String?,
    private val current: () -> Boolean
) {
    companion object {
        const val READ = "https://www.googleapis.com/auth/gmail.messages.readonly"
        const val LIFETIME = 15 * 60_000L
        private val bearer = Regex("[a-zA-Z0-9._~+/-]+=*")
    }

    /** One OAuth attempt. The subject must come directly from Google for the very same token. */
    internal class Grant(
        pin: String, device: Epoch90.Lease, account: Epoch90.Lease,
        private val consent: Boolean, private val clock: () -> Long, private val allowed: () -> Boolean, private val enrollment:Boolean=false
    ) {
        private val scope = AccountScope96(Workspace92.MCP, pin, if(enrollment) "gmail.readonly + email + openid" else "gmail.messages.readonly", device, account)
        private val started = clock()
        private val permit = Permit90(account, started, scope.task)
        private val proof = ProviderCheck96(scope)

        private fun current() = consent && scope.device.current && scope.session.current && allowed()
        fun pending() = runCatching { current() && clock() - started in 0L until 120_000L }.getOrDefault(false)

        fun bind(token: String?, scopes: Collection<String>, subject: (String) -> String?) =
            verify(token,scopes,false) { subject(it)?.let { sub -> hash82("https://accounts.google.com/$sub") } }

        fun enroll(token:String?,scopes:Collection<String>,previous:String?, userInfo:(String)->okhttp3.Response?,
                   remember:(String)->Unit) = verify(token,scopes,true) { bearer ->
            val id=userInfo(bearer)?.use { Tester102.checked(it,scope.account,previous) } ?: return@verify null
            if(!pending())return@verify null
            remember(hash82("https://accounts.google.com/$id"))
            scope.account
        }

        private fun verify(token:String?,scopes:Collection<String>,tester:Boolean,subject:(String)->String?):GoogleLease100? {
            if (!permit.consume(clock(), scope.task) || enrollment!=tester || !pending()) return null
            if (token == null || token.length !in 1..2048 || !bearer.matches(token) ||
                (if(tester) !Tester102.scopes(scopes) else scopes.size != 2 || READ !in scopes || "openid" !in scopes)) return null
            val sub = runCatching { subject(token) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
            // Tester102 has verified the pinned address against UserInfo and binds the
            // stable subject separately. Never let a sub-only proof use this scope.
            val observed = scope.copy(account=sub)
            if (proof.take(observed, pending()) != Level96.V3) return null
            val issued = clock()
            return GoogleLease100(token) { current() && clock() - issued in 0L until LIFETIME }
        }
    }

    private val listeners = mutableSetOf<() -> Unit>()

    fun valid(): Boolean {
        if (synchronized(this) { token == null }) return false
        if (!runCatching(current).getOrDefault(false)) revoke()
        return synchronized(this) { token != null }
    }

    fun <T> withToken(block: (String) -> T): T {
        check(valid())
        // Neither the transport nor a cancellation callback may hold the lease lock.
        val result = block(synchronized(this) { checkNotNull(token) })
        check(valid())
        return result
    }

    fun onRevoke(cancel: () -> Unit) {
        if (valid()) synchronized(this) {
            if (token != null) {
                listeners.add(cancel)
                return
            }
        }
        runCatching(cancel)
    }

    @Synchronized fun forget(cancel: () -> Unit) { listeners.remove(cancel) }

    fun revoke() {
        val callbacks = synchronized(this) {
            token = null
            listeners.toList().also { listeners.clear() }
        }
        callbacks.forEach { runCatching(it) }
    }
}
