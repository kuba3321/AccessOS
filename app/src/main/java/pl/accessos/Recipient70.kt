package pl.accessos

import java.util.Base64

/** The signed-in server controls the short name and region. No URLs, contact
 * details, executable fields or credentials are accepted in this disclosure. */
internal class Recipient70 private constructor(val wire:String,val name:String,val region:String) {
    val display get() = "$name, region usługi $region"
    val openai101 get() = wire=="c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk"
    val readerReceiver get() = legacy || openai101
    val legacy get() = wire=="qwen-sg"
    fun store(base:String) = if (legacy) base else base+"_"+wire.substringBefore('.')
    fun route(path:String):String {
        if (legacy) return path
        require(path!="/v1/turn")
        // A rolled back server cannot silently send the question to the previous processor.
        return if(path=="/v2/turn") "/v2/agent" else path
    }

    companion object {
        val standard=Recipient70("qwen-sg","Qwen","Singapur")
        private val id=Regex("[a-f0-9]{64}")
        private val label=Regex("""[\p{L}\p{N}][\p{L}\p{N} .-]{0,47}""")
        fun parse(wire:String):Recipient70 {
            if(wire==standard.wire) return standard
            require(wire.length in 70..580)
            val fields=wire.split('.')
            require(fields.size==3 && id.matches(fields[0]))
            fun read(value:String):String {
                val text=String(Base64.getUrlDecoder().decode(value),Charsets.UTF_8)
                require(label.matches(text) && text==text.trim() &&
                    Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray())==value)
                return text
            }
            return Recipient70(wire,read(fields[1]),read(fields[2]))
        }
    }
}

internal class NewRecipient70(val recipient: Recipient70) : Exception()
