package pl.accessos

import android.graphics.BitmapFactory
import kotlin.math.abs
import kotlin.math.roundToInt

/** Coordinates derived from the offered frame only. Never parsed from a provider response. */
internal data class Track63(val left:Int,val right:Int,val y:Int,val thumb:Int){
    fun aim(percent:Int)=left+((right-left)*percent/100.0).roundToInt()
    fun moved(after:Track63,percent:Int):Boolean{
        val span=right-left
        val error=maxOf(3,span/25)
        return percent in 1..99 && abs(left-after.left)<=3 && abs(right-after.right)<=3 &&
            abs(y-after.y)<=3 && abs(thumb-aim(percent))>error*2 &&
            abs(after.thumb-aim(percent))<=error && abs(after.thumb-thumb)>error
    }
}

/** Accept only isolated, contrastive shapes on a uniform background. A missing
 * measurement is an unknown, never permission to approximate a gesture. */
internal object Shape63 {
    private fun contrast(a:Int,b:Int)=maxOf(abs((a and 255)-(b and 255)),
        abs((a shr 8 and 255)-(b shr 8 and 255)),abs((a shr 16 and 255)-(b shr 16 and 255)))

    private fun map(w:Int,h:Int,p:IntArray):BooleanArray? {
        if(w !in 24..2048 || h !in 12..2048 || w*h!=p.size || p.size>800000)return null
        val bg=p.first()
        for(i in p.indices)if((i<w || i>=p.size-w || i%w==0 || i%w==w-1) && contrast(bg,p[i])>45)return null
        return BooleanArray(p.size){contrast(p[it],bg)>65}
    }

    private fun groups(n:Int,yes:(Int)->Boolean):List<IntRange>{
        val out=mutableListOf<IntRange>()
        var start=-1
        for(i in 0..n){
            if(i<n && yes(i)){if(start<0)start=i}
            else if(start>=0){out+=start until i;start=-1}
        }
        return out
    }

    fun track(w:Int,h:Int,p:IntArray):Track63?{
        if(w<3*h || w<64)return null
        val fg=map(w,h,p)?:return null
        val heights=IntArray(w)
        val rows=IntArray(h)
        for(i in fg.indices)if(fg[i]){heights[i%w]++;rows[i/w]++}
        val band=groups(h){rows[it]*100>=55*w}.singleOrNull()?:return null
        if(band.count()>h/3)return null
        val y=(band.first+band.last)/2
        val rail=groups(w){fg[y*w+it]}.singleOrNull()?:return null
        if(rail.count()*100<55*w || y !in h/4..3*h/4)return null
        val tall=groups(w){heights[it]>=maxOf(band.count()+3,h/4)}.singleOrNull()?:return null
        if(tall.first !in rail || tall.last !in rail || tall.count() !in 4..rail.count()/4)return null
        val thumb=(tall.first+tall.last)/2
        val vertical=groups(h){fg[it*w+thumb]}.singleOrNull()?:return null
        if(abs((vertical.first+vertical.last)/2-y)>maxOf(2,h/10) ||
            vertical.count() !in tall.count()/2..tall.count()*2)return null
        for(x in 0 until w){
            if(heights[x]==0)continue
            if(x !in (tall.first-1)..(tall.last+1) && heights[x]>band.count()+1)return null
            if(x !in rail || !fg[y*w+x] || groups(h){fg[it*w+x]}.size!=1)return null
        }
        return Track63(rail.first,rail.last,y,thumb)
    }

    fun bars(w:Int,h:Int,p:IntArray):List<Int>?{
        val fg=map(w,h,p)?:return null
        val columns=groups(w){x->(0 until h).any{fg[it*w+x]}}
        if(columns.size !in 2..12 || columns.minOf{it.count()}<4 ||
            columns.maxOf{it.count()}>columns.minOf{it.count()}*1.25)return null
        var baseline=-1
        return columns.map { bar->
            val row=groups(h){fg[it*w+(bar.first+bar.last)/2]}.singleOrNull()?:return null
            if(baseline<0)baseline=row.last
            if(abs(row.last-baseline)>1 || row.count()<5)return null
            for(x in bar){
                val band=groups(h){fg[it*w+x]}.singleOrNull()?:return null
                if(abs(band.first-row.first)>1 || abs(band.last-row.last)>1)return null
            }
            row.count()
        }.takeIf{it.max()*3>=h}
    }

    fun measure(proposal:Move60,photo:Photo60?):Move60 {
        if(proposal.op !in setOf("drag_slider","read_chart"))return proposal
        val move=proposal.copy(track=null,chart=null)
        require(photo!=null)
        val b=requireNotNull(move.box)
        val v=photo.view
        require(Pixel63.clear(photo,b) && !v.dialog && move.id.isEmpty() && Ground60.safeLabel(move.value) &&
            !Visual61.risky(move.value) && !Mask62.risk(move.value))
        val bmp=BitmapFactory.decodeByteArray(photo.jpeg,0,photo.jpeg.size)?:return move
        try{
            val crop=Ground60.crop(v,b,bmp.width,bmp.height)?:return move
            val w=crop.right-crop.left
            val h=crop.bottom-crop.top
            if(w !in 24..2048 || h !in 12..2048 || w*h>800000)return move
            val pixels=IntArray(w*h)
            try {
                bmp.getPixels(pixels,0,w,crop.left,crop.top,w,h)
                if(move.op=="read_chart"){
                    val heights=bars(w,h,pixels)?:return move
                    val values=heights.joinToString(", "){(it*100.0/heights.max()).roundToInt().toString()}
                    return move.copy(chart="Na obrazie rozpoznaję słupki. Przybliżone wysokości od lewej w procentach najwyższego to $values. Nie znam skali osi.")
                }
                val rail=track(w,h,pixels)?:return move
                fun x(local:Int)=((crop.left+local+0.5)*v.width/bmp.width).toInt()
                val y=((crop.top+rail.y+0.5)*v.height/bmp.height).toInt()
                return move.copy(track=Track63(x(rail.left),x(rail.right),y,x(rail.thumb)))
            }finally{pixels.fill(0)}
        }finally{bmp.recycle()}
    }

    fun question(v:View60,m:Move60):String? {
        val b=m.box?:return null
        val t=m.track?:return null
        val p=m.percent?:return null
        val margin=maxOf(2,minOf(v.width,v.height)/40)
        if(m.op!="drag_slider" || v.dialog || p !in 1..99 || !Ground60.unmapped(v,b) ||
            !Ground60.safeLabel(m.value) || Visual61.risky(m.value) || Mask62.risk(m.value) ||
            !HandsPolicy60.clear(b,Box60(margin,margin,v.width-margin,v.height-margin),emptyList()) ||
            t.left<=b.left || t.right>=b.right || t.right-t.left<v.width/8 || t.y !in b.top+1 until b.bottom ||
            t.thumb !in t.left..t.right || abs(t.aim(p)-t.thumb)<=2*maxOf(3,(t.right-t.left)/25) ||
            v.items.any { (it.text.isNotBlank() || it.ops.isNotEmpty() || it.slider!=null || it.editable || it.state.isNotBlank()) && it.box.let{x->x.left<b.right && x.right>b.left && x.top<b.bottom && x.bottom>b.top} })
            return null
        return "Rozpoznaję na obrazie suwak „${m.value}”. Mogę się mylić. Przesunąć uchwyt na $p procent długości od lewej?"
    }

    fun stroke(v:View60,m:Move60):Stroke61?{
        if(question(v,m)==null)return null
        val t=m.track?:return null
        return Stroke61(t.thumb,t.y,t.aim(m.percent?:return null),t.y)
    }
}
