package pl.accessos

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Fixed client policy. No caller-supplied host, credentials or automatic fallback. */
internal object Workspace92 {
    const val READ="https://www.googleapis.com/auth/gmail.readonly"
    const val MCP="https://gmailmcp.googleapis.com/mcp/v1"
    private val cutoff=LocalDate.of(2027,2,1).atStartOfDay(ZoneId.of("Europe/Warsaw")).toInstant()
    fun legacy(now:Instant=Instant.now())=now<cutoff
    fun onlyRead(scopes:Collection<String>)=scopes.size==1 && READ in scopes

    // Future adapter must verify the separate AI-agent client, account and consent.
    // No existing OAuth grant in AccessOS can satisfy this condition.
    fun resolve(endpoint:String, scopes:Collection<String>, agentGrant:Boolean, mode:String):String? {
        if(endpoint!=MCP || !agentGrant || !onlyRead(scopes))return null
        return when(mode){
            "search" -> "search_threads"
            "thread" -> "get_thread"
            else -> null
        }
    }
}
