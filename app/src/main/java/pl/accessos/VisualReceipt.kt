package pl.accessos

/** Main-thread, single-use local proof. No right to export a frame or repeat an action. */
internal class VisualReceipt(val frame:Photo60, val move:Move60, private val epoch:Int, private val sentAt:Long) {
    private enum class Phase { WAITING, COMPLETE, CHECKING, CLOSED }
    private var phase=Phase.WAITING

    fun complete(completed:Boolean,now:Long):Boolean {
        if(phase!=Phase.WAITING)return false
        if(!completed || now-sentAt !in 0L..TIMEOUT){
            close()
            return false
        }
        phase=Phase.COMPLETE
        return true
    }

    fun timeout():Boolean {
        if(phase!=Phase.WAITING)return false
        close()
        return true
    }

    fun begin():Boolean {
        if(phase!=Phase.COMPLETE)return false
        phase=Phase.CHECKING
        return true
    }

    fun matches(generation:Int,held:Photo60?,after:View60):Boolean {
        val before=frame.view
        return phase==Phase.CHECKING && epoch==generation && held===frame &&
            !after.dialog && before.pkg==after.pkg && before.window==after.window &&
            before.width==after.width && before.height==after.height && before.window162==after.window162 &&
            before.revision<=after.revision
    }

    fun close(){
        phase=Phase.CLOSED
        frame.jpeg.fill(0)
    }
    companion object { const val TIMEOUT=2000L }
}
