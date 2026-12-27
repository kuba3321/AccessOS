package pl.accessos

import org.json.JSONObject

class Fresh177Test {
    fun replayBarrier() {
        val id="a".repeat(32)
        val app="x12345678_example"
        fun packet(seq:Int)=JSONObject().put("task",JSONObject().put("id",id).put("seq",seq))
            .put("screen",JSONObject().put("app",app).put("image","/9j/2Q=="))
        fun first()=OwnerProtocol106.HybridSession().apply { complete(claim(packet(1),100)) }
        val down=Move60("down","n02")
        first().apply {
            check(!afterScroll177(id,app,2,200,Move60("click","n02")))
            check(!afterScroll177(id,app,2,200,down.copy(value="changed")))
            check(!afterScroll177(id,app,3,200,down))
            check(afterScroll177(id,app,2,200,down))
            complete(claim(packet(2),201))
            check(!afterScroll177(id,app,3,300,down))
            check(!permitResume169(id,app,3,300))
            check(runCatching { claim(packet(3),301) }.isFailure)
            close()
        }
        first().apply {
            check(!afterRead177(id,app,2,200,"first","first"))
            check(afterRead177(id,app,2,200,"first","second"))
            check(runCatching { claim(packet(2),199) }.isFailure)
            check(runCatching { claim(packet(2),201) }.isFailure)
            close()
        }
        first().apply {
            check(afterRead177(id,app,2,200,"first","second"))
            complete(claim(packet(2),201))
            check(!afterRead177(id,app,3,300,"second","third"))
            close()
        }
    }
}
