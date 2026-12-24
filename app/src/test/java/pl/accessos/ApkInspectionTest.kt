package pl.accessos

import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.InputStream
import java.util.zip.ZipFile

// Run main against the assembled application APK on the host. The test APK
// intentionally contains these patterns and synthetic examples.
class ApkInspectionTest {
    @Test fun markersInTextAndSplitBinaryResourcesAreDetectedWithoutPrintingThem() {
        inspect("Google Gemini, vosk-android-speech-recognition".byteInputStream())
        for (marker in listOf("GEMINI_API_KEY", "api.openai.com", "QWEN_API_KEY", "DASHSCOPE_API_KEY",
            "ap-southeast-1.maas.qwencloudapi.com", "dashscope-intl.aliyuncs.com",
            "AIza" + "a".repeat(35), "sk-" + "x".repeat(40))) {
            val split = ByteArray(CHUNK - 2) + marker.toByteArray(Charsets.UTF_16LE)
            assertThrows(IllegalStateException::class.java) { inspect(split.inputStream()) }
            assertThrows(IllegalStateException::class.java) { inspect(marker.byteInputStream()) }
        }
    }

    companion object {
        private const val CHUNK = 64 * 1024
        private val marker = Regex(
            """(?:GEMINI|GOOGLE|OPENAI|DASHSCOPE|QWEN)_API_KEY|generativelanguage\.googleapis\.com|api\.openai\.com|""" +
                """qwencloudapi\.com|dashscope(?:-intl)?\.aliyuncs\.com|""" +
                """AIza[0-9A-Za-z_-]{35}|(?<![A-Za-z])sk-[0-9A-Za-z_-]{20,}"""
        )

        private fun inspect(input: InputStream) {
            val buffer = ByteArray(CHUNK)
            var tail = ""
            while (true) {
                val count = input.read(buffer)
                if (count < 0) return
                // Include resource strings stored as UTF-16 and markers split across chunks.
                val text = tail + String(buffer, 0, count, Charsets.ISO_8859_1).replace("\u0000", "")
                if ("_API_KEY" in text || "googleapis.com" in text || "api.openai" in text ||
                    "qwencloudapi" in text || "dashscope" in text || "AIza" in text || "sk-" in text) {
                    check(!marker.containsMatchIn(text)) { "Provider credential or endpoint marker in APK" }
                }
                tail = text.takeLast(64)
            }
        }

        @JvmStatic fun main(args: Array<String>) {
            ZipFile(args.single()).use { apk ->
                require(apk.getEntry("classes.dex") != null && apk.getEntry("AndroidManifest.xml") != null)
                for (entry in apk.entries()) {
                    if (!entry.isDirectory) apk.getInputStream(entry).use(::inspect)
                }
                println("Inspected " + apk.size() + " APK entries. No known provider credential or endpoint markers.")
            }
        }
    }
}
