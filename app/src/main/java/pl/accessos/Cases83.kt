package pl.accessos

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

private const val WEEK83 = 604_800_000L

/** Historical summary. The only text is a separately confirmed, locally supplied description. */
internal data class Case83(
    val id: String,
    val title: String,
    val created: Long,
    val scopes: List<String>,
    val dependencies: List<Int>,
    val completed: Int = 0,
    val uncertain: Boolean = true
) {
    val expires: Long get() = Math.addExact(created, WEEK83)
    override fun toString() = "Case83(private)"
}

/** The owner must verify the live snapshot revision and grants before committing or using these bytes.
 * No operation, controller handle, result, consent, session lifetime or budget survives here. */
internal object Cases83 {
    private const val VERSION = 83
    const val LIMIT = 32
    private const val MAX_BYTES = 16_384
    private val identity = Regex("[0-9a-f]{32}")
    private val scope = Regex("[0-9a-f]{64}")

    fun validTitle(title: String): Boolean =
        title.length in 1..64 && title.any(Char::isLetter) && Core80.allowed(title) && !Mask62.forbidden(title)

    private fun validate(item: Case83, written: Long) = with(item) {
        require(identity.matches(id) && validTitle(title))
        require(created in 1..(Long.MAX_VALUE-WEEK83) && written in created until expires)
        require(scopes.size in 1..6 && scopes.all(scope::matches) && dependencies.size == scopes.size)
        require(completed in 0 until (1 shl scopes.size))
        dependencies.forEachIndexed { index, mask ->
            require(mask in 0 until (1 shl index))
            if (completed and (1 shl index) != 0) require(completed and mask == mask)
        }
    }

    private fun encode(items: List<Case83>, now: Long): ByteArray {
        if (items.isEmpty()) return byteArrayOf()
        require(items.size <= LIMIT)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { output ->
            output.writeInt(VERSION)
            output.writeLong(now)
            output.writeByte(items.size)
            for (item in items) {
                validate(item,now)
                output.writeUTF(item.id)
                output.writeUTF(item.title)
                output.writeLong(item.created)
                output.writeByte(item.scopes.size)
                item.scopes.forEach(output::writeUTF)
                item.dependencies.forEach(output::writeByte)
                output.writeByte(item.completed)
                output.writeBoolean(item.uncertain)
            }
        }
        require(bytes.size() <= MAX_BYTES)
        return bytes.toByteArray()
    }

    // Decode the entire frame before exposing any record. A clock rollback past a write invalidates it.
    private fun decode(data: ByteArray, now: Long): List<Case83>? {
        if (data.isEmpty()) return emptyList()
        if (data.size > MAX_BYTES) return null
        return try {
            DataInputStream(ByteArrayInputStream(data)).use { input ->
                if (input.readInt() != VERSION) return null
                val written = input.readLong()
                if (written > now) return null
                val size = input.readUnsignedByte()
                if (size !in 1..LIMIT) return null
                val items = List(size) {
                    val id = input.readUTF()
                    val title = input.readUTF()
                    val created = input.readLong()
                    val count = input.readUnsignedByte()
                    if (count !in 1..6) return null
                    val scopes = List(count) { input.readUTF() }
                    val dependencies = List(count) { input.readUnsignedByte() }
                    val completed = input.readUnsignedByte()
                    val flag = input.readUnsignedByte()
                    if (flag !in 0..1) return null
                    Case83(id,title,created,scopes,dependencies,completed,flag == 1).also { validate(it,written) }
                }
                if (input.available() != 0 || items.distinctBy { it.id }.size != size) return null
                items
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun read(data: ByteArray, now: Long): List<Case83> =
        decode(data,now).orEmpty().filter { now < it.expires }

    fun put(data: ByteArray, item: Case83, now: Long): ByteArray {
        validate(item,now)
        val items = requireNotNull(decode(data,now))
        val prior = items.singleOrNull { it.id == item.id }
        if (prior != null) {
            // Neither the goal nor its prerequisites can change under an existing identifier.
            require(prior.copy(completed=item.completed, uncertain=item.uncertain) == item)
            require(item.completed and prior.completed == prior.completed)
            require(!prior.uncertain || item.uncertain || item.completed != prior.completed)
        }
        return encode(items.filter { now < it.expires && it.id != item.id } + item,now)
    }

    // A routine progress checkpoint may not delete, retitle, rescope or
    // extend an existing case. Never treat a failed decode as an empty list.
    fun progressOnly(before:ByteArray,after:ByteArray,now:Long):Boolean {
        val old=decode(before,now)?:return false
        val current=decode(after,now)?.associateBy { it.id }?:return false
        return old.all { original->
            val next=current[original.id]
            original.expires<=now || next!=null &&
                original.copy(completed=next.completed,uncertain=next.uncertain)==next
        }
    }

    fun remove(data: ByteArray, id: String, now: Long): ByteArray {
        require(identity.matches(id))
        return encode(requireNotNull(decode(data,now)).filter { now < it.expires && it.id != id },now)
    }

    fun prune(data: ByteArray, now: Long): ByteArray {
        val items = decode(data,now) ?: return byteArrayOf()
        if (items.none { now >= it.expires }) return data
        return encode(items.filter { now < it.expires },now)
    }
}
