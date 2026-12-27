package pl.accessos

internal object Window162 {
    fun valid(view:View60):Boolean {
        val window=view.window162 ?: return true
        return !view.dialog && HandsPolicy60.clear(window,Box60(0,0,16384,16384),emptyList()) &&
            window.right-window.left==view.width && window.bottom-window.top==view.height
    }

    /** Android bounds are display coordinates. Reject unproven crops and scaling. */
    fun box(view:View60,screen:Box60):Box60? {
        val origin=view.window162 ?: Box60(0,0,view.width,view.height)
        if (!valid(view) || !HandsPolicy60.clear(screen,origin,emptyList())) return null
        return Box60(screen.left-origin.left,screen.top-origin.top,screen.right-origin.left,screen.bottom-origin.top)
    }

    /** The source bitmap already starts at the window origin. Never upscale it. */
    fun jpegSize(view:View60,limit:Int):Pair<Int,Int>? {
        if (!valid(view) || limit<=0 || view.width !in 1..16384 || view.height !in 1..16384) return null
        val longest=maxOf(view.width,view.height)
        val edge=minOf(longest,limit)
        fun side(size:Int)=(size*edge+longest/2)/longest
        val w=side(view.width)
        val h=side(view.height)
        return if (w>0 && h>0) w to h else null
    }

    // Read regions are half-open. Cover all touched pixels on both axes, including
    // the final partial pixel. This enclosing rectangle is not a gesture target.
    private fun cover(box:Box60,w:Int,h:Int,dw:Int,dh:Int):Box60? {
        if (dw<=0 || dh<=0 || !HandsPolicy60.clear(box,Box60(0,0,w,h),emptyList())) return null
        return Box60((box.left.toLong()*dw/w).toInt(),(box.top.toLong()*dh/h).toInt(),
            ((box.right.toLong()*dw+w-1)/w).toInt(),((box.bottom.toLong()*dh+h-1)/h).toInt())
    }

    fun toUnit(view:View60,local:Box60):Box60? = scaled(view,local,1000,1000)

    fun fromUnit(view:View60,unit:Box60):Box60? =
        if (valid(view)) cover(unit,1000,1000,view.width,view.height) else null

    fun scaled(view:View60,local:Box60,width:Int,height:Int):Box60? =
        if (valid(view)) cover(local,view.width,view.height,width,height) else null

    fun local(view:View60,bounds:Box60):View60? {
        val display=Box60(0,0,view.width,view.height)
        if (view.dialog || view.window162!=null || !HandsPolicy60.clear(bounds,display,emptyList())) return null
        if (bounds==display) return view
        val target=view.copy(width=bounds.right-bounds.left,height=bounds.bottom-bounds.top,window162=bounds)
        if (!valid(target)) return null
        val items=view.items.map {
            it.copy(box=box(target,it.box) ?: return null,
                linkedLabel138=it.linkedLabel138?.let { label -> box(target,label) ?: return null })
        }
        val omitted=view.omitted161.map { box(target,it) ?: return null }
        return target.copy(items=items,omitted161=omitted)
    }
}
