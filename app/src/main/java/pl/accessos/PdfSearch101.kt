package pl.accessos

/** Main thread. One explicit batch, one isolated page at a time. Keep only the
 * first citation per page. Opening a match rechecks the pinned PDF revision. */
internal object PdfSearch101 {
    class Match(val page:Int,val quote:String)
    class Batch(val matches:List<Match>,val empty:List<Int>,val next:Int?,val failed:Boolean) {
        fun speech(first:Int,count:Int):String {
            if(failed)return "Nie udało się potwierdzić dokumentu. Wybierz plik ponownie."
            val last=next?.minus(1) ?: count
            return buildString {
                append("PDF. Strony od $first do $last z $count. ")
                if(empty.isNotEmpty())append("Bez dostępnego tekstu na stronach "+empty.joinToString()+". Nie rozpoznawałam skanów. ")
                if(matches.isEmpty())append("Nie znalazłam frazy w dostępnym tekście. ")
                else append(matches.joinToString(" ","Pierwsze trafienie z każdej pasującej strony. "," "){it.quote})
                if(next!=null)append("Możesz szukać dalej od strony $next.")
            }
        }
    }

    fun search(query:String,first:Int,count:Int,current:()->Boolean,
               read:(Int,(String?,Int)->Unit)->Unit,done:(Batch)->Unit) {
        require(MailFragment101.validPhrase(query) && first in 1..count && count<=500)
        val matches=mutableListOf<Match>()
        val empty=mutableListOf<Int>()
        val last=minOf(count,first+4)
        fun step(page:Int) {
            if(!current())return
            var answered=false
            read(page) reply@{ raw,total ->
                if(answered || !current())return@reply
                answered=true
                if(total!=count || raw==null || raw.length>12000)
                    return@reply done(Batch(emptyList(),emptyList(),null,true))
                if(raw.isBlank())empty+=page
                else MailFragment101.page(page,count,raw,false,current).hits(query).firstOrNull()?.let {
                    matches+=Match(page,it.quote)
                }
                if(page<last)step(page+1)
                else done(Batch(matches,empty,(last+1).takeIf { it<=count },false))
            }
        }
        step(first)
    }
}
