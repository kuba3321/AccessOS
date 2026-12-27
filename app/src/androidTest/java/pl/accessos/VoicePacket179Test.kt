package pl.accessos

/** Local transcript + controller contracts only. No real STT or model. */
class VoicePacket179Test {
    fun verify() {
        val grant=Grant61("org.example.guide","test",1,"Katalog",Access61.NAV)
        val app=grant.alias
        val task=Task50("Odczytaj opis", listOf("app_"+app,"control61")).apply {
            supports70=true
            supports71=true
            acceptControl101(0L)
        }
        val scope=Scope61.parse(app,task,mapOf(app to grant))
        val key=checkNotNull(scope.correctionKey179(app))
        val local=Corrections179()
        val gate=Voice61Gate()
        val run=Runtime60(12,control101=scope.control101,owner106=true) { 0L }
        var seq=0
        fun hear(text:String,op:String,paused:Boolean) {
            val input=checkNotNull(gate.arm(null,paused))
            check(gate.detect(input))
            val turn=checkNotNull(gate.finish(input,text))
            check(Revision179.offer(turn,true,true,paused))
            check(local.safeBeforeOperator(key,text))
            val packet=turn.packet(task.id,++seq)
            OwnerProtocol106.checkScreen(packet,false,null)
            check(packet.getJSONObject("screen").getBoolean("paused")==paused)
            check(packet.getJSONArray("history").length()==0)
            check(!packet.toString().contains(key))
            check(gate.resolve(turn,op)==op)
            check(gate.resolve(turn,"confirm")==null)
            if(op=="correct")check(scope.correctHybrid169(text,app) && local.record(key,text))
        }
        hear("Podaj nagłówek.","correct",false)
        hear("Podaj podpis pod rysunkiem.","correct",true)
        hear("Kontynuuj.","resume",true)
        val final=scope.phase(local.current(key),run).getJSONArray("context")
        check(final.length()==1 && final.getString(0)==Scope61.CORRECTION169+"Podaj podpis pod rysunkiem.")
        val pending=checkNotNull(gate.arm("fresh",false))
        check(gate.detect(pending))
        gate.close()
        check(gate.finish(pending,"Potwierdzam.")==null)
        local.clear()
        check(local.current(key).isEmpty())
    }
}
