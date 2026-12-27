package pl.accessos

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** Serial transactions. The memory revision is never exported to a provider. */
internal object Memory80 {
    private val worker=Executors.newSingleThreadExecutor()
    private val main=Handler(Looper.getMainLooper())
    private val generation=AtomicLong()
    val epoch get()=generation.get()
    private var empty=Snapshot80(Core80.fresh())
    @Volatile private var session = MemorySession94()

    /** Called on the main thread. +1 is reserved for ordinary commits in Continuity83. */
    fun invalidateSession() {
        session = MemorySession94()
        generation.addAndGet(2L)
    }

    private fun prune(s:Snapshot80):Snapshot80 {
        val now=System.currentTimeMillis()
        val live=Core80.prune(s,now)
        val paths=live.paths.mapValues { Paths82.prune(it.value,now) }
        val trimmed=paths.any{ (id,b)->!b.contentEquals(live.paths[id]) }
        val routines=if(trimmed)byteArrayOf() else Routine83.prune(live.routines,now)
        val cases=Cases83.prune(live.cases,now)
        val clean=if(trimmed || !cases.contentEquals(live.cases) || !routines.contentEquals(live.routines))
            live.copy(revision=Core80.fresh(),paths=paths,routines=routines,cases=cases) else live
        return clean
    }
    private fun read(disk:MemoryDisk80):Snapshot80 {
        // Check the application, case and routine payloads before converting the sole old copy.
        val s=disk.read { prune(it) } ?: return empty
        try {
            val clean=prune(s)
            if(clean!==s) save(disk,clean)
            return clean
        } catch (error: Exception) {
            s.clearBuffers()
            throw error
        }
    }
    private fun save(disk:MemoryDisk80,s:Snapshot80,authorize:()->Unit={}) {
        generation.incrementAndGet()
        disk.write(s,authorize)
    }
    private fun current(active:()->Boolean) {
        val task=FutureTask<Boolean> { active() }
        check(main.post(task))
        try { check(task.get(2,TimeUnit.SECONDS)) } finally { task.cancel(false) }
    }
    private fun run(context:Context,callback:(Result<Snapshot80>)->Unit,op:(MemoryDisk80,MemorySession94)->Snapshot80) {
        val app=context.applicationContext
        val owner=session
        worker.execute {
            val result=runCatching { op(MemoryDisk80(app) { owner===session },owner) }
            val rev=epoch
            main.post {
                callback(result.mapCatching {
                    try {
                        val now=System.currentTimeMillis()
                        check(owner===session && rev==epoch && app.dailyUnlocked() && it.entries.none { e->e.expiresAt in 1..now })
                        Core80.visible(it,now).copy(revision=owner.offer(it.revision))
                    } finally {
                        // Only the detached, consent-filtered copy may outlive this transaction.
                        it.clearBuffers()
                    }
                })
            }
        }
    }
    fun load(context:Context,callback:(Result<Snapshot80>)->Unit)=run(context,callback) { disk,_-> read(disk) }

    fun edit(context:Context,revision:String,action:Edit80,active:()->Boolean,
             proof:NativeApproval93.Proof?=null,callback:(Result<Snapshot80>)->Unit) {
        val authenticated=proof?.take(action,revision)==true
        run(context,callback) { disk,owner ->
            check(authenticated || !Policy93.fresh(action) || action is Edit80.Cases)
            if(action==Edit80.Wipe && revision.isEmpty()) {
                // An empty revision is allowed only for recovery after a failed read.
                check(runCatching { read(disk) }.isFailure)
            } else {
                val before=read(disk)
                check(owner.matches(before.revision,revision))
                if(action is Edit80.Cases && !authenticated)
                    check(Cases83.progressOnly(before.cases,action.data,System.currentTimeMillis()))
                if(action!=Edit80.Wipe) {
                    current(active)
                    val updated=Core80.apply(before,action,System.currentTimeMillis())
                    save(disk,updated) {
                        current(active)
                        check(Core80.prune(updated,System.currentTimeMillis())===updated)
                    }
                    return@run updated
                }
            }
            current(active)
            generation.incrementAndGet()
            empty=Snapshot80(Core80.fresh())
            disk.wipe { current(active) }
            empty
        }
    }
}
