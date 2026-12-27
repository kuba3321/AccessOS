package pl.accessos

/** Optional capabilities of one OWNER request, independent of application
 * grants. A server without these extensions can still answer normally. */
internal class OwnerTools172(val broad:Boolean,val name:Boolean) {
    companion object {
        const val BROAD="X-AccessOS-Broad"
        const val NAME="X-AccessOS-Name"
        const val STATUS="broad_status172"
        const val REVOKE="broad_revoke172"
        const val ASK="app_name167"
    }

    @Volatile private var acknowledged:Set<String>?=null
    @Synchronized fun echo(access:String?,catalog:String?) {
        check(acknowledged==null)
        require(access==null || broad && access=="172")
        require(catalog==null || name && catalog=="167")
        acknowledged=buildSet {
            if(access!=null) { add(STATUS); add(REVOKE) }
            if(catalog!=null)add(ASK)
        }
    }

    fun accepts(frame:MilaFrame)=frame.value.isEmpty() && frame.type in acknowledged.orEmpty()
}

/** One spoken request, one application offer and one catalog. A failed
 * validation closes this turn even if a later request gets new permissions. */
internal class OwnerVoice106(private val task:Task50, available:List<String>, tools172:OwnerTools172?=null,
                            private val valid:()->Boolean) {
    val turn=Turn71(tools172=tools172)
    val voices=available.toList()
    @Volatile private var stopped=false

    init {
        require(tools172?.name!=true || task.offered.isEmpty())
        require(OwnerProtocol106.start(task.offered,turn) &&
            Owner105.complete(task.offered.filterNot { it=="control61" },task.applications95.keys))
        require(OwnerProtocol106.voices(voices,true) && voices.all { it in supported })
    }

    fun current():Boolean {
        if(!stopped && !OwnerProtocol106.active(valid))stop()
        return !stopped
    }
    fun stop() { stopped=true }

    // Repeat the wire guard after dispatch to the main looper. The cue can
    // finish later still, so launch checks the same grant and budget again.
    private fun negotiated()=task.supports70 && task.supports71 && task.controlStarted101!=null
    fun accepts(frame:MilaFrame)=current() && negotiated() &&
        OwnerProtocol106.frame(frame,task.offered,voices,task.planning104,turn.tools172)

    fun launch(app:String,scope:Scope61,now:Long):Boolean {
        val budget=scope.control101 ?:return false
        val started=task.controlStarted101 ?:return false
        val plan=scope.planner
        return current() && negotiated() && task.planning104==(plan!=null) &&
            budget.remainingTime(started,now)>0 && app in scope.grants &&
            (plan==null || plan.current?.app==app) && scope.grants.keys.all { "app_"+it in task.offered }
    }

    fun output(id:String,measurement:Boolean)=id in voices && (!measurement || id=="local") && current()

    companion object {
        private val supported=setOf("local","elara","hekate","lira")

        fun settings172(type:String,enabled:()->Boolean,revoke:()->Boolean):String {
            require(type==OwnerTools172.STATUS || type==OwnerTools172.REVOKE)
            return runCatching {
                when {
                    !enabled() -> "Szeroki dostęp do aplikacji jest wyłączony. Osobne zgody pozostają bez zmian."
                    type==OwnerTools172.STATUS -> "Szeroki dostęp do aplikacji jest włączony. Możesz poprosić mnie o jego wyłączenie."
                    revoke() && !enabled() -> "Wyłączyłam szeroki dostęp do aplikacji. Osobne zgody pozostają bez zmian."
                    else -> "Nie potwierdziłam wyłączenia szerokiego dostępu. Sprawdź ustawienia Mili."
                }
            }.getOrDefault("Nie potwierdziłam stanu szerokiego dostępu. Sprawdź ustawienia Mili.")
        }

        // A catalog from a previous connection cannot enable a remote voice.
        fun catalog(external:Boolean,confirmed:List<String>,installed:List<String>):List<String> =
            if(!external || !OwnerProtocol106.voices(confirmed,true))listOf("local")
            else listOf("local")+installed.filter { it!="local" && it in supported && it in confirmed }.distinct()
    }
}
