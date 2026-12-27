package pl.accessos

internal data class Entry80(
    val id:String="", val version:Int=0, val kind:String="fact", val name:String,
    val detail:String="", val aliases:List<String> = emptyList(),
    val related:List<String> = emptyList(), val expiresAt:Long=0L, val changedAt:Long=0L
) {
    override fun toString()="Entry80(private)"
}

internal data class Snapshot80(
    val revision:String, val personal:Boolean=false, val learning:Boolean=false,
    val rate:Float=1f, val entries:List<Entry80> = emptyList(),
    val paths:Map<String,ByteArray> = emptyMap(), val cases:ByteArray=byteArrayOf(),
    val routines:ByteArray=byteArrayOf()
) {
    override fun toString()="Snapshot80(private)"
    override fun equals(other:Any?) = other is Snapshot80 && revision==other.revision &&
        personal==other.personal && learning==other.learning && rate.compareTo(other.rate)==0 &&
        entries==other.entries && cases.contentEquals(other.cases) && routines.contentEquals(other.routines) &&
        paths.size==other.paths.size && paths.all { (key,data) -> data.contentEquals(other.paths[key]) }
    override fun hashCode():Int {
        val scopes=paths.entries.sumOf { (key,data) -> key.hashCode() xor data.contentHashCode() }
        return listOf(revision,personal,learning,rate,entries,scopes,cases.contentHashCode(),routines.contentHashCode()).hashCode()
    }

    fun clearBuffers() {
        paths.values.forEach { it.fill(0) }
        cases.fill(0)
        routines.fill(0)
    }
}

internal sealed interface Edit80 {
    data class Personal(val enabled:Boolean):Edit80
    data class Learning(val enabled:Boolean):Edit80
    data class Allow(val scope:String,val enabled:Boolean):Edit80 { override fun toString()="Allow(private)" }
    // Take ownership of a bounded copy before asynchronous dispatch.
    sealed class Payload(data:ByteArray,limit:Int):Edit80 {
        init { require(data.size<=limit) }
        private val bytes=data.copyOf()
        val data get()=bytes.copyOf()
        final override fun toString()="Payload(private)"
    }
    class Paths(val scope:String,data:ByteArray):Payload(data,Core80.PATH_BYTES)
    class Cases(data:ByteArray):Payload(data,Core80.CASE_BYTES)
    class Routines(data:ByteArray):Payload(data,Core80.ROUTINE_BYTES)
    class Experience(changes:Map<String,ByteArray>,procedures:ByteArray?=null):Edit80 {
        init {
            require(changes.size in 1..Core80.MAX_APPS && changes.values.all { it.size<=Core80.PATH_BYTES })
            require(procedures==null || procedures.size<=Core80.ROUTINE_BYTES)
        }
        private val entries=changes.mapValues { it.value.copyOf() }
        private val bytes=procedures?.copyOf()
        val changes get()=entries.mapValues { it.value.copyOf() }
        val procedures get()=bytes?.copyOf()
        override fun toString()="Experience(private)"
    }
    data object ClearPaths:Edit80
    data object ClearCases:Edit80
    data class Rate(val value:Float):Edit80
    class Put(entry:Entry80):Edit80 {
        val entry = entry.copy(aliases = entry.aliases.toList(), related = entry.related.toList())
    }
    data class Remove(val id:String):Edit80 { override fun toString()="Remove(private)" }
    data object Wipe:Edit80
}

/** Session-only handles. No public revision survives re-pairing or a session boundary. */
internal class MemorySession94 {
    private var stored: String? = null
    private var offered: String? = null

    @Synchronized fun offer(revision: String): String {
        if (stored != revision) {
            stored = revision
            offered = Core80.fresh()
        }
        return checkNotNull(offered)
    }

    @Synchronized fun matches(revision: String, handle: String) = revision == stored && handle == offered
}
