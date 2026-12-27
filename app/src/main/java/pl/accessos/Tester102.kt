package pl.accessos

import okhttp3.Response

/** Enrollment only for the explicitly approved Gmail tester in the signed pilot.
 * Google UserInfo is requested directly with the same bearer as MCP. No ID token
 * from another client, label from the picker, or unverified mail claim is accepted.
 */
internal object Tester102 {
    const val READ = "https://www.googleapis.com/auth/gmail.readonly"
    const val EMAIL = "https://www.googleapis.com/auth/userinfo.email"
    // No additional scopes are requested. GMS can return repeated grants and
    // basic sign-in claims. Never treat a profile claim as Gmail or user identity.
    private val required = setOf(READ, EMAIL, "openid")
    private val identity = setOf("https://www.googleapis.com/auth/userinfo.profile", "profile", "email")
    fun scopes(scopes: Collection<String>) =
        scopes.containsAll(required) && scopes.all { it in required || it in identity }
    fun issue(scopes: Collection<String>): String {
        val reason = scopes.firstOrNull { it !in required && it !in identity } ?: return "Sprawdź zakresy logowania."
        val name = reason.removePrefix("https://www.googleapis.com/auth/").takeIf {
            reason.startsWith("https://www.googleapis.com/auth/") && it.matches(Regex("[a-z.]{1,48}"))
        } ?: "spoza listy"
        return "Odmówiłam dodatkowego uprawnienia Google $name."
    }
    fun subject(fields: Map<*,*>, pin: String, previous: String?): String? {
        val email = (fields["email"] as? String)?.lowercase() ?: return null
        val id = fields["sub"] as? String ?: return null
        if (!email.endsWith("@gmail.com") || !Regex("[0-9]{1,64}").matches(id) ||
            fields["email_verified"] != true || pin != hash82("test-mail:$email") ||
            previous != null && previous != hash82("https://accounts.google.com/$id")) return null
        return id
    }
    fun checked(reply: Response, pin:String, previous:String?):String? {
        val type=reply.body?.contentType() ?: return null
        if(reply.code!=200 || type.type!="application" || type.subtype!="json") return null
        val body=reply.peekBody(4097).bytes()
        if(body.size>4096)return null
        return subject(WireObject100(body.decodeToString(throwOnInvalidSequence=true)).read(),pin,previous)
    }
}
