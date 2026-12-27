package pl.accessos

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.UUID

/** Private data validation. Formats 80 and 83 remain strict migration inputs. */
internal object Core80 {
    private const val MAX_BYTES = 256 * 1024
    const val MAX_APPS = 12
    const val PATH_BYTES = 8192
    const val CASE_BYTES = 16384
    const val ROUTINE_BYTES = 8192
    private val scope = Regex("[0-9a-f]{64}")
    private val id = Regex("[0-9a-f]{32}")
    private val kinds = setOf("fact","place","device","person")
    private val unsafe = Regex("""(?i)(?:[^\p{L}\p{M}0-9 ,.'’()?!–\-]|www\.|(?:[0-9][^0-9]*){4}|\S{32,}|api[ -]?key|secret|klucz[ -]?api|bearer|[a-z0-9]{20,}[0-9])""")
    fun fresh() = UUID.randomUUID().toString().replace("-","")
    fun allowed(text:String) = text.isNotBlank() && text.trim()==text && !unsafe.containsMatchIn(text) && Guard71.safe(text,true)

    fun checked(s:Snapshot80):Snapshot80 {
        require(s.revision.matches(id) && s.rate.isFinite() && s.rate in 0.8f..1.2f)
        require(s.paths.size<=MAX_APPS && s.paths.all { (key,data) -> scope.matches(key) && data.size<=PATH_BYTES })
        require(s.cases.size<=CASE_BYTES && s.routines.size<=ROUTINE_BYTES)
        require(s.routines.isEmpty() || s.paths.isNotEmpty())
        MemoryRows94.checkBudget(s.entries)
        val byId=s.entries.associateBy { it.id }
        require(byId.size==s.entries.size)
        for(e in s.entries) {
            require(e.kind in kinds && id.matches(e.id) && e.version>0 && e.changedAt>0L && e.expiresAt>=0)
            require(e.name.length in 1..48 && e.detail.length<=96 && (e.kind!="fact" || e.detail.isNotBlank()))
            require(e.aliases.all { it.length in 1..36 })
            val names=e.aliases+e.name
            require(names.distinctBy { it.lowercase() }.size==names.size)
            val fields=if(e.detail.isEmpty()) names else names+e.detail
            require(fields.all(::allowed) && allowed(fields.joinToString(" ")))
            require(e.related.distinct()==e.related)
            require(e.related.all { target -> target!=e.id && byId[target]?.let { it.kind!="fact" }==true })
        }
        return s
    }

    private fun remove(s:Snapshot80,gone:Set<String>,now:Long):Snapshot80 {
        if(gone.isEmpty()) return s
        return s.copy(revision=fresh(),entries=s.entries.filterNot { it.id in gone }.map { e ->
            val keep=e.related.filterNot { it in gone }
            if(keep==e.related) e else e.copy(related=keep,changedAt=now,version=e.version+1)
        })
    }

    fun prune(s:Snapshot80,now:Long):Snapshot80 {
        check(s.entries.none { it.changedAt>now })
        return remove(s,s.entries.filter { it.expiresAt in 1..now }.map { it.id }.toSet(),now)
    }
    fun visible(s:Snapshot80,now:Long):Snapshot80 {
        val view=if(s.personal) prune(s,now) else s.copy(entries=emptyList(),rate=1f)
        return view.copy(
            paths=if(s.learning) s.paths.mapValues { it.value.copyOf() } else emptyMap(),
            cases=if(s.personal) s.cases.copyOf() else byteArrayOf(),
            routines=if(s.learning && s.paths.isNotEmpty()) s.routines.copyOf() else byteArrayOf()
        )
    }
    fun apply(s:Snapshot80,op:Edit80,now:Long):Snapshot80 {
        if(op==Edit80.Wipe) return Snapshot80(fresh())
        require(prune(s,now)===s)
        val next=when(op) {
            is Edit80.Personal -> s.copy(personal=op.enabled)
            is Edit80.Learning -> s.copy(learning=op.enabled)
            is Edit80.Allow -> {
                require(scope.matches(op.scope))
                if(op.enabled) {
                    require(s.learning)
                    s.copy(paths=s.paths+(op.scope to (s.paths[op.scope] ?: byteArrayOf())))
                } else s.copy(paths=s.paths-op.scope,routines=byteArrayOf())
            }
            is Edit80.Paths -> {
                require(s.learning && op.scope in s.paths)
                s.copy(paths=s.paths+(op.scope to op.data))
            }
            is Edit80.Cases -> { require(s.personal); s.copy(cases=op.data) }
            is Edit80.Routines -> {
                require(s.learning && s.paths.isNotEmpty())
                s.copy(routines=op.data)
            }
            is Edit80.Experience -> {
                require(s.learning)
                val changes=op.changes
                require(s.paths.keys.containsAll(changes.keys))
                s.copy(paths=s.paths+changes,routines=op.procedures ?: s.routines)
            }
            Edit80.ClearPaths -> s.copy(paths=emptyMap(),routines=byteArrayOf())
            Edit80.ClearCases -> s.copy(cases=byteArrayOf())
            is Edit80.Rate -> { require(s.personal); s.copy(rate=op.value) }
            is Edit80.Remove -> {
                require(s.personal && s.entries.any { it.id==op.id })
                remove(s,setOf(op.id),now)
            }
            is Edit80.Put -> {
                require(s.personal)
                val entry=op.entry
                require(entry.expiresAt==0L || entry.expiresAt in (now+1)..(now+366L*86400000))
                val previous=s.entries.singleOrNull { it.id==entry.id }
                if(previous==null) require(entry.id.isEmpty() && entry.version==0)
                else require(previous.version==entry.version && entry.kind==previous.kind)
                val value=entry.copy(id=previous?.id ?: fresh(),version=entry.version+1,changedAt=now)
                s.copy(entries=if(previous==null) s.entries+value else s.entries.map { if(it==previous) value else it })
            }
            Edit80.Wipe -> error("wipe")
        }
        return checked(next.copy(revision=fresh()))
    }

    fun encode(s:Snapshot80):ByteArray {
        checked(s)
        // These byte-sized counts exist only in the legacy format.
        require(s.entries.size<=64 && s.entries.all { it.aliases.size<=4 && it.related.size<=4 })
        val bytes=ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            val extended=s.paths.isNotEmpty() || s.cases.isNotEmpty() || s.routines.isNotEmpty()
            out.writeInt(if(extended) 83 else 80)
            out.writeUTF(s.revision)
            out.writeBoolean(s.personal)
            out.writeBoolean(s.learning)
            out.writeFloat(s.rate)
            out.writeByte(s.entries.size)
            for(e in s.entries) {
                out.writeUTF(e.id)
                out.writeInt(e.version)
                out.writeUTF(e.kind)
                out.writeUTF(e.name)
                out.writeUTF(e.detail)
                for(group in listOf(e.aliases,e.related)) {
                    out.writeByte(group.size)
                    group.forEach(out::writeUTF)
                }
                out.writeLong(e.expiresAt)
                out.writeLong(e.changedAt)
            }
            if(extended) {
                fun blob(data:ByteArray) {
                    out.writeShort(data.size)
                    out.write(data)
                }
                out.writeByte(s.paths.size)
                for((key,data) in s.paths) {
                    out.writeUTF(key)
                    blob(data)
                }
                blob(s.cases)
                blob(s.routines)
            }
        }
        require(bytes.size()<=MAX_BYTES)
        return bytes.toByteArray()
    }
    fun decode(bytes:ByteArray):Snapshot80 {
        require(bytes.size in 1..MAX_BYTES)
        return DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val version=input.readInt()
            require(version==80 || version==83)
            fun group()=List(input.readUnsignedByte().also { require(it<=4) }) { input.readUTF() }
            val s=Snapshot80(input.readUTF(),input.readBoolean(),input.readBoolean(),input.readFloat(),
                List(input.readUnsignedByte().also { require(it<=64) }) {
                    Entry80(input.readUTF(),input.readInt(),input.readUTF(),input.readUTF(),input.readUTF(),
                        group(),group(),input.readLong(),input.readLong())
                })
            val result=if(version==80) s else {
                fun blob(limit:Int):ByteArray {
                    val size=input.readUnsignedShort()
                    require(size<=limit && size<=input.available())
                    return ByteArray(size).also { input.readFully(it) }
                }
                val paths=mutableMapOf<String,ByteArray>()
                repeat(input.readUnsignedByte().also { require(it<=MAX_APPS) }) {
                    val key=input.readUTF()
                    require(scope.matches(key) && key !in paths)
                    paths[key]=blob(PATH_BYTES)
                }
                s.copy(paths=paths,cases=blob(CASE_BYTES),routines=blob(ROUTINE_BYTES))
            }
            require(input.available()==0)
            checked(result)
        }
    }
}
