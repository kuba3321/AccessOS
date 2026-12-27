package pl.accessos

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.system.Os

/** One instance per task. Keep both operands of a space calculation on the same filesystem. */
internal class Measurements71(private val context: Context) {
    private val path by lazy { Environment.getDataDirectory() }
    // Each adapter snapshots size and unallocated blocks together. Never turn
    // File.freeSpace's I/O failure sentinel into evidence of a full filesystem.
    private val blocks by lazy {
        val fs=StatFs(path.path)
        Space71(fs.totalBytes,fs.freeBytes)
    }
    private val syscall by lazy {
        val fs=Os.statvfs(path.path)
        require(fs.f_frsize>0)
        Space71(Math.multiplyExact(fs.f_blocks,fs.f_frsize),Math.multiplyExact(fs.f_bfree,fs.f_frsize))
    }
    private var snapshot:Space71?=null
    private fun space(native:Boolean):Space71 = snapshot ?: (if(native) syscall else blocks).also { snapshot=it }
    private val clock = SystemClock::elapsedRealtime
    private val primary = EvidenceSource71("android.storage-or-battery","1",setOf(Use71.ARITHMETIC),30_000,clock) {
        listOfNotNull(read(it,false))
    }
    private val fallback = EvidenceSource71("android.statvfs-or-broadcast","1",setOf(Use71.ARITHMETIC),30_000,clock) {
        listOfNotNull(read(it,true))
    }
    private fun read(key:String,other:Boolean):Long? = when(key){
        "storage.used" -> space(true).used
        "storage.total" -> space(other).total
        "storage.free" -> space(other).free
        "battery.level" -> if(other) {
            val state=context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val scale=state?.getIntExtra(BatteryManager.EXTRA_SCALE,-1) ?: -1
            val level=state?.getIntExtra(BatteryManager.EXTRA_LEVEL,-1) ?: -1
            if(scale>0 && level in 0..scale) 100L*level/scale else null
        } else PhoneTools(context).read("battery").getLong("percent")
        "battery.capacity" -> 100L
        else -> null
    }
    fun measure(key:String,alternate:Boolean):Long? {
        val result=(if(alternate) fallback else primary).lookup(key)
        return result.forUse(Use71.ARITHMETIC,clock())
    }
}
