package pl.accessos

import android.util.JsonReader
import android.util.JsonToken
import java.io.StringReader

internal class Linked71(val target:Int,val kind:String,val answer:String)

// Server serializes canonical fields. Unexpected order, extra keys, coercions and duplicate keys fail closed.
internal object FlowWire71 {
    private fun JsonReader.string():String {
        require(peek()==JsonToken.STRING)
        return nextString()
    }
    private fun JsonReader.strings(max:Int):List<String> {
        val strings=mutableListOf<String>()
        beginArray()
        while(hasNext()){ require(strings.size<max); strings+=string() }
        endArray()
        return strings
    }
    fun plan(raw:String,revision:Boolean=false):Plan71 = JsonReader(StringReader(raw)).use { r ->
        require(raw.length<=1024)
        val nodes=mutableListOf<Node71>()
        r.beginObject()
        require(r.nextName()=="nodes")
        r.beginArray()
        while(r.hasNext()){
            require(nodes.size<6)
            r.beginObject()
            require(r.nextName()=="id")
            val id=r.string()
            require(r.nextName()=="op")
            val op=r.string()
            require(r.nextName()=="args")
            nodes+=Node71(id,op,r.strings(2))
            r.endObject()
        }
        r.endArray()
        require(r.nextName()=="outputs")
        val plan=Plan71(nodes,r.strings(4))
        r.endObject()
        require(r.peek()==JsonToken.END_DOCUMENT && Flow71.valid(plan,revision))
        plan
    }
    fun link(raw:String):Linked71 = JsonReader(StringReader(raw)).use { r ->
        r.beginObject()
        require(r.nextName()=="target" && r.peek()==JsonToken.NUMBER)
        val index=r.nextInt()
        require(index in 0..5 && r.nextName()=="kind")
        val kind=r.string()
        require(r.nextName()=="answer")
        val answer=r.string()
        r.endObject()
        require(r.peek()==JsonToken.END_DOCUMENT && Guard71.safe(answer))
        Linked71(index,kind,answer)
    }
}
