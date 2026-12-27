package pl.accessos

import java.net.URI
import java.net.URISyntaxException

/**
 * Local syntax check for a manually pinned, public manual directory. The caller
 * supplies the original absolute strings, before decoding or path resolution.
 * Matching a document grants no action. The loader must independently enforce
 * public addresses at connection time, no redirects and an HTML response.
 */
internal object PublicLink175 {
    private val label = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
    private val suffix = Regex("[a-z]{2,24}")
    private val special = setOf("localhost", "local", "internal", "home", "lan", "corp", "arpa",
        "onion", "alt", "test", "example", "invalid")
    private val part = Regex("[A-Za-z][A-Za-z0-9]*(?:[-_][A-Za-z0-9]+)*")
    private val identifier = Regex("[0-9]{6}|[A-Fa-f0-9]{12}")
    private val language = Regex("[a-z]{2}")

    fun target(current: String, proposed: String, root: String): String? {
        if (current == proposed) return null
        val directory = directory(root) ?: return null
        if (!matches(current, directory)) return null
        return proposed.takeIf { matches(it, directory) }
    }

    fun document(url: String, root: String): String? {
        val directory = directory(root) ?: return null
        return url.takeIf { matches(it, directory) }
    }

    private fun directory(root: String): String? {
        if (root.length !in 1..512) return null
        val uri = try { URI(root) } catch (_: URISyntaxException) { return null }
        val host = uri.host ?: return null
        val path = uri.rawPath ?: return null
        // Exact round trip excludes user info, even an empty port, query or fragment.
        if (uri.scheme != "https" || uri.rawAuthority != host || root != "https://$host$path" ||
            host.length > 253 || !path.startsWith('/')) return null
        val labels = host.split('.')
        if (labels.size < 2 || !suffix.matches(labels.last()) || labels.last() in special ||
            labels.any { !label.matches(it) || it.startsWith("xn--") }) return null
        val segments = path.removePrefix("/").removeSuffix("/").split('/')
        if (!segments.all(::plain)) return null
        return root.removeSuffix("/")
    }

    private fun plain(value: String) = value.length in 1..48 && part.matches(value) &&
        !identifier.containsMatchIn(value.replace("-", "").replace("_", ""))

    private fun matches(url: String, directory: String): Boolean {
        if (url.length !in 1..576) return false
        val file = url.substringAfterLast('/')
        // Reconstruct from the approved origin and one raw basename only.
        if (url != "$directory/$file" || !file.endsWith(".html")) return false
        val name = file.removeSuffix(".html").split('.')
        return (name.size == 1 || name.size == 2 && language.matches(name[1])) && plain(name[0])
    }
}
