package pl.accessos

import android.content.Context
import android.os.Build
import java.io.File

// Optional one-use input on an emulator. This substitutes only input after Live opt-in,
// role, permission, gesture and pairing checks. No choice of app, result, tool or node.
internal fun labInput(context: Context): String? {
    if (Build.HARDWARE !in listOf("ranchu", "goldfish")) return null
    val file = File(context.filesDir, "live.transcript")
    if (!file.isFile) return null
    return try {
        if (file.length() in 1..1200) file.readText().trim().takeIf { it.isNotBlank() } else null
    } finally { file.delete() }
}

internal fun labAudio(context: Context): ShortArray? {
    if (Build.HARDWARE !in listOf("ranchu", "goldfish")) return null
    val file = File(context.filesDir, "live.pcm")
    if (!file.isFile) return null
    return try {
        require(file.length() in 1280L..240000L && file.length() % 2 == 0L)
        val samples = java.nio.ByteBuffer.wrap(file.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        ShortArray(samples.remaining()).also { samples.get(it) }
    } finally { file.delete() }
}
