package pl.accessos

import java.nio.ByteBuffer
import java.util.Base64

// RFC 2047, encoded words in display headers only. Never decode a search expression.
private val encodedWord = Regex("""(?<!\S)=\?([A-Za-z0-9._-]{1,40})\?([bBqQ])\?([^?\s]+)\?=(?!\S)""")
private val hidden = Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]""")

internal fun mail50Header(value: String): String = try {
    val unfolded = value.replace(Regex("""\r?\n[ \t]+"""), " ").replace('\t', ' ')
    val decoded = buildString {
        var offset = 0
        for (match in encodedWord.findAll(unfolded)) {
            val before = unfolded.substring(offset, match.range.first)
            require("=?" !in before)
            if (offset == 0 || before.isNotBlank()) append(before)
            val (charsetName, encoding, data) = match.destructured
            val bytes = if (encoding.equals("B", true)) Base64.getDecoder().decode(data) else quotedBytes(data)
            append(charset(charsetName).newDecoder().decode(ByteBuffer.wrap(bytes)))
            offset = match.range.last + 1
        }
        val tail = unfolded.substring(offset)
        require("=?" !in tail)
        append(tail)
    }
    require(!hidden.containsMatchIn(decoded))
    decoded.trim()
} catch (_: Exception) {
    throw Mail48Failure("Nie udało się odczytać kodowania nagłówka. Otwórz wiadomość w Gmailu.")
}

private fun quotedBytes(text: String): ByteArray {
    val bytes = ByteArray(text.length)
    var i = 0
    var size = 0
    while (i < text.length) {
        val char = text[i++]
        require(char in '!'..'~')
        bytes[size++] = when (char) {
            '_' -> ' '.code
            '=' -> text[i++].digitToInt(16) * 16 + text[i++].digitToInt(16)
            else -> char.code
        }.toByte()
    }
    return bytes.copyOf(size)
}
