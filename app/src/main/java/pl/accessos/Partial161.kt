package pl.accessos

/** A missing descendant can only qualify for local inspection of the full
 * image. No labels or operations are offered from an incomplete tree. */
internal object Partial161 {
    // Both traversals use the final window-local coordinates. Parent is the
    // one-based traversal ordinal. The missing child counts towards visited.
    data class Pass(val view:View60,val gap:Box60,val parent:Int,val index:Int,val visited:Int)

    class Proof private constructor(private val known:Pass,private val projected:View60) {
        fun matches(view:View60)=view.proof173===this && projected==view.copy(proof173=null)
        override fun equals(other:Any?)=other is Proof && known==other.known && projected==other.projected
        override fun hashCode()=31*known.hashCode()+projected.hashCode()

        companion object {
            fun confirm(first:Pass,second:Pass):View60? {
                if(first.view===second.view || first!=second || second.visited !in 3..512 ||
                    second.parent !in 2 until second.visited || second.index !in 0..255 ||
                    second.parent+second.index>=second.visited || second.view.items.size>=second.visited) return null
                val projected=Partial161.project(second.view,listOf(second.gap)) ?: return null
                val known=second.copy(view=second.view.copy(items=second.view.items.toList()))
                return projected.copy(proof173=Proof(known,projected))
            }
        }
    }

    fun confirm173(first:Pass,second:Pass)=Proof.confirm(first,second)
    fun verified173(view:View60)=view.proof173?.matches(view)==true

    fun project(view:View60,gaps:List<Box60>):View60? {
        if (gaps.size!=1 || view.dialog || view.localOcrVeto || view.omitted161.isNotEmpty() ||
            view.proof173!=null || !Window162.valid(view) || !Mask62.whole171(view) ||
            !ImageGate104.public149(view,true) || view.items.any {
                it.ops.isNotEmpty() || it.pager105 || it.browse106!=null || it.role.endsWith("WebView",true) ||
                    Controller106.visualControl149(it) ||
                    !PublicNumbers149.plainState(it.state) || PublicNumbers149.sensitiveContext(it) ||
                    HandsPolicy60.authorization171(it.text)
            }) return null
        val area=Box60(0,0,view.width,view.height)
        val padding=maxOf(8,minOf(view.width,view.height)/50)
        val gap=gaps.single()
        if (!HandsPolicy60.clear(gap,area,emptyList())) return null
        val zone=Box60(maxOf(0,gap.left-padding),maxOf(0,gap.top-padding),
            minOf(view.width,gap.right+padding),minOf(view.height,gap.bottom+padding))
        // Only a localised gap, never a missing page. The zone forbids action,
        // it does not license obscuring any pixels before the privacy scan.
        if ((zone.right-zone.left).toLong()*(zone.bottom-zone.top)*4>view.width.toLong()*view.height) return null
        return view.copy(items=emptyList(),localOcrVeto=true,omitted161=listOf(zone))
    }
}
