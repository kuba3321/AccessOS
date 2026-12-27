package pl.accessos

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.DocumentsContract

/** The system picker grants read access to one local document. Never accept
 * an external launch, raw paths, a provider on the network or a directory. */
internal object Document100 {
    private val hosts=setOf(
        "com.android.externalstorage.documents",
        "com.android.providers.downloads.documents",
        "com.android.providers.media.documents"
    )
    fun accepts(scheme:String?, authority:String?, system:Boolean, grant:Boolean, document:Boolean)=
        scheme=="content" && authority in hosts && system && grant && document

    fun picker()=Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        type="application/pdf"
        addCategory(Intent.CATEGORY_OPENABLE)
        putExtra(Intent.EXTRA_LOCAL_ONLY,true)
        putExtra(Intent.EXTRA_ALLOW_MULTIPLE,false)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    @Suppress("DEPRECATION")
    fun valid(c:Context,uri:Uri):Boolean = runCatching {
        if(uri.encodedAuthority !in hosts || uri.query!=null || uri.fragment!=null ||
           uri.scheme!="content" || DocumentsContract.isTreeUri(uri))return false
        val provider=c.packageManager.resolveContentProvider(checkNotNull(uri.authority),0) ?: return false
        val system=provider.applicationInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)!=0
        val grant=c.checkUriPermission(uri,Process.myPid(),Process.myUid(),Intent.FLAG_GRANT_READ_URI_PERMISSION)
        accepts(uri.scheme,uri.authority,system,grant==PackageManager.PERMISSION_GRANTED,
            DocumentsContract.isDocumentUri(c,uri))
    }.getOrDefault(false)
}
