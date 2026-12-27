package pl.accessos

/** Main-thread binding. The pre-roll must belong to one physical window.
 * Once local inspection finishes, every byte and the transcript also
 * require the actual inspected view. Never carry the pin into another turn. */
internal class SpeechWindow178 {
    companion object {
        // Only the identical object cleared by the local OCR service. Recheck
        // raw pixels and encoded bytes against an independent live capture.
        fun sameFrame(held:Photo60,cleared:Photo60?,fresh:Photo60,now:Long):Boolean =
            held===cleared && held.view.omitted161.isEmpty() && fresh!==held &&
                Pixel63.matches149(held,fresh){now}
    }

    private var window:View60?=null
    private var grant:Grant61?=null
    private var epoch=-1
    private var approved=false
    private var invalid=false

    fun reset() {
        window=null
        grant=null
        epoch=-1
        approved=false
        invalid=false
    }

    fun sample(view:View60,scope:Grant61,generation:Int):Boolean {
        val first=window
        if(invalid || view.pkg!=scope.pkg || first!=null &&
            (generation!=epoch || scope!=grant || first.window!=view.window ||
                first.width!=view.width || first.height!=view.height ||
                first.window162!=view.window162 || approved && view!=first)) {
            invalid=true
            window=null
            return false
        }
        grant=scope
        epoch=generation
        window=view
        return true
    }

    fun approve(view:View60,scope:Grant61,generation:Int):Boolean {
        if(!sample(view,scope,generation))return false
        approved=true
        return true
    }

    fun current(view:View60,scope:Grant61,generation:Int)=
        !invalid && approved && generation==epoch && scope==grant && view==window
}
