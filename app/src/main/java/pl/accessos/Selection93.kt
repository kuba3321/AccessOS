package pl.accessos

import java.util.concurrent.atomic.AtomicBoolean

// Only wire may leave the device. Entry ID resolves locally under the original snapshot.
internal class Selection93 private constructor(val wire:String, private val localId:String?,
                                             private val created:Long, private val expires:Long) {
    private val posted=AtomicBoolean()
    val style get() = localId==null
    fun current(now:Long,wall:Long)=now-created in 0L until 120000L && (expires==0L || wall<expires)
    fun send(now:Long)=current(now,System.currentTimeMillis()) && posted.compareAndSet(false,true)
    fun selected(value:String):Request81 {
        require(posted.get() && !style && value=="selected|$wire||")
        return Request81.forLocalEntry(wire,checkNotNull(localId))
    }
    companion object {
        fun entry(record:Entry80,now:Long):Selection93 {
            require(record.kind in setOf("person","place","device","fact") && record.id.isNotBlank())
            return Selection93(record.kind,record.id,now,record.expiresAt)
        }
        fun rate(value:Float,now:Long)=Selection93(when(value) {
            .85f->"slow"
            1f->"normal"
            1.15f->"fast"
            else->error("Unsupported rate")
        },null,now,0)
    }
}
