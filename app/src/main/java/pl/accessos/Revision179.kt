package pl.accessos

/** One public voice session. Never retain the image, its nodes or the user's words here. */
internal object Revision179 {
    // Controller/main thread. The consent response is separate from the
    // single status/cancel slot granted on a submitted replacement image.
    class FinalRead {
        var spent=false
            private set
        fun accepts(asking:Boolean,submitted:Boolean)=!spent && (asking || submitted)
        fun permits(op:String,asking:Boolean)=when {
            asking -> !spent && op in setOf("confirm","cancel","reject")
            else -> spent && op in setOf("status","cancel")
        }
        fun consume():Boolean {
            if(spent)return false
            spent=true
            return true
        }
    }

    class Window(source:View60) {
        private val pkg=source.pkg
        private val id=source.window
        private val box=source.window162
        private val width=source.width
        private val height=source.height
        fun matches(current:View60)=current.pkg==pkg && current.window==id &&
            current.width==width && current.height==height && current.window162==box && !current.dialog
    }

    fun offer(turn:Voice61Turn, negotiated:Boolean, submitted:Boolean, paused:Boolean)=
        negotiated && submitted && !turn.overlap && turn.pending==null && turn.paused==paused &&
            turn.text.isNotBlank() && turn.text.length<=135
}
