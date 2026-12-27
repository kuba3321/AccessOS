package pl.accessos

/** Everything through planning is window-local. Only the final Path uses
 * display coordinates. Reject changes to the captured window, even a shift. */
internal class GestureWindow174 private constructor(private val origin:Box60,val area:Box60,
                                                    val inner:Box60,val blocked:List<Box60>) {
    fun screen(stroke:Stroke61,proposal:Box60):Stroke61? {
        if(!HandsPolicy60.clear(proposal,area,blocked,inner))return null
        fun inside(x:Int,y:Int)=x in proposal.left until proposal.right && y in proposal.top until proposal.bottom
        if(!inside(stroke.x,stroke.y) || !inside(stroke.endX,stroke.endY))return null
        return Stroke61(stroke.x+origin.left,stroke.y+origin.top,stroke.endX+origin.left,stroke.endY+origin.top)
    }

    companion object {
        fun holdMillis(timeout:Int):Long?=(timeout.toLong()+200L).takeIf {
            timeout>0 && it<=VisualReceipt.TIMEOUT-500L
        }

        fun local(view:View60,target:Box60,display:Box60,inner:Box60,blocked:List<Box60>):GestureWindow174? {
            val area=Box60(0,0,view.width,view.height)
            if(!Window162.valid(view) || target!=(view.window162 ?: area) ||
                !HandsPolicy60.clear(target,display,emptyList()) || !HandsPolicy60.clear(inner,display,emptyList()) ||
                blocked.any { it.left>=it.right || it.top>=it.bottom })return null
            fun clip(box:Box60):Box60? {
                val part=Box60(maxOf(target.left,box.left),maxOf(target.top,box.top),
                    minOf(target.right,box.right),minOf(target.bottom,box.bottom))
                return Window162.box(view,part)
            }
            return GestureWindow174(target,area,clip(inner) ?: return null,blocked.mapNotNull(::clip))
        }
    }
}
