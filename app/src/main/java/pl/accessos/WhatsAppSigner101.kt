package pl.accessos

import android.content.pm.PackageManager
import java.security.MessageDigest

internal object WhatsAppSigner101 {
    const val PACKAGE = "com.whatsapp"
    // Both appear in the android_app entry for com.whatsapp at
    // https://wa.me/.well-known/assetlinks.json and https://www.whatsapp.com/.well-known/assetlinks.json.
    private val published = setOf(
        "3987d043d10aefaf5a8710b3671418fe57e0e19b653c9df82558feb5ffce5d44",
        "fb920d381bee1b2093f27dc8f13d994da629dc91887d0529b35c9a2dc4f4a6c2"
    )

    fun approve(packageName: String, currentDigests: List<String>): String? =
        if (packageName == PACKAGE) currentDigests.singleOrNull()?.takeIf(published::contains) else null

    fun digest(signature: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(signature)
        .joinToString("") { "%02x".format(it) }

    @Suppress("DEPRECATION")
    fun current(manager: PackageManager, packageName: String): String? {
        if (packageName != PACKAGE) return null
        return runCatching {
            val info = manager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            // Only the signer of the installed APK counts. A historical pin does not authorize an unpublished key.
            val signers = info.signingInfo?.apkContentsSigners ?: return null
            approve(info.packageName, signers.map { digest(it.toByteArray()) })
        }.getOrNull()
    }
}
