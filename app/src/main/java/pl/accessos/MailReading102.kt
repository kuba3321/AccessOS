package pl.accessos

internal class ReaderFailure102:Exception()

/**
 * One immutable, spoken proposal for one displayed Gmail excerpt. The caller must
 * recheck the same Reader lease on the worker. Only a draft can enter the local editor.
 */
internal class MailReading102 private constructor(
    private val mode:String, private val question:String, private val body:String,
    private val source:String, private val offset:Int, private val current:()->Boolean, gmailDraft:Boolean,
    private val targets:Set<String>, document:Boolean
) {
    companion object {
        private val unsafe=Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}\p{Cs}]|@|(?i:https?://|www\.|sk-[a-z0-9_-]+|\b(?:secret|pesel|iban|blik)\b)|[a-zA-Z0-9_-]{32,}""")
        private fun safe(s:String)=!unsafe.containsMatchIn(s) && !VoicePrivacy96.secret(s)

        fun prepare(mode:String,question:String,body:String,source:String,offset:Int,current:()->Boolean,
                    gmailDraft:Boolean,targets:Set<String> = emptySet(),document:Boolean=false):MailReading102? {
            if((gmailDraft || document) && mode!="question")return null
            if(!current() || body.isBlank() || body.length>4000 || !safe(body) ||
                question.length>500 || !safe(question) || (question.isNotBlank() && milaStop(question)))return null
            val q=question.trim()
            when(mode) {
                "summary" -> if(q.isNotEmpty())return null
                "question" -> if(q.isEmpty())return null
                "draft" -> Unit
                else -> return null
            }
            if(!readingLabels103.keys.containsAll(targets))return null
            return MailReading102(mode,q,body,source,offset,current,gmailDraft,if(mode=="question")targets.toSet() else emptySet(),document)
        }
    }

    private val title=when(mode) {
        "summary" -> "Streszczenie"
        "draft" -> "Szkic odpowiedzi"
        else -> "Odpowiedź na pytanie"
    }
    val notice=buildString {
        append("$title. Tylko fikcyjne dane testowe. Sprawdź treść przed decyzją. ")
        if(document)append("$source Początek fragmentu PDF. $body Koniec fragmentu. ")
        else if(gmailDraft)append("Początek treści niewysłanego szkicu. $body Koniec treści szkicu. ")
        else append("Początek fragmentu wiadomości. $body Koniec fragmentu. ")
        if(question.isNotEmpty())append("Polecenie do modelu. $question Koniec polecenia. ")
        append("Dopiero po potwierdzeniu przekażę ten fragment i polecenie przez serwer Mili do OpenAI, region globalny. ")
        if(targets.isNotEmpty())append("Przekażę również nazwy dostępnych odczytów. Model może zaproponować dalsze sprawdzenie na telefonie. Wynik zostanie tutaj. ")
        append("Jedna płatna analiza w limicie testów. Wynik przeczytam na telefonie. Nie wyślę odpowiedzi do nikogo. ")
        append("Jeżeli są tu prawdziwe lub poufne dane, wybierz Anuluj.")
    }

    // Long local readback may take several minutes. The decision window opens
    // at its completion. A failed or duplicate callback cannot renew it.
    private var gate:Readback100<MailReading102>?=null
    private var used=false
    private val draft=java.util.concurrent.atomic.AtomicReference<String?>()
    fun takeReply(part:MailFragment101,session:Epoch90.Lease):MailReply102? {
        val answer=draft.getAndSet(null) ?: return null
        if(part.current!==current || part.location!=source)return null
        return MailReply102.start(part,session,answer)
    }
    @Synchronized fun played(ok:Boolean,now:Long):Boolean {
        if(used || gate!=null)return false
        val review=Readback100(this,now)
        gate=review
        return review.played(ok && current())
    }

    @Synchronized private fun consume(now:Long,approved:Boolean) {
        check(!used)
        used=true
        check(approved && gate?.consume(this,now)==true && current())
    }

    var proposal103:Pair<String,String>?=null
        private set
    fun stillOffered103(available:Set<String>)=available.containsAll(targets)

    fun run(now:Long,approved:Boolean,valid:()->Boolean,preflight:()->Boolean,
            send:(Map<String,String>)->String):String {
        consume(now,approved)
        fun checkLive()=check(current() && valid())
        checkLive()
        check(preflight())
        checkLive()
        val payload=mutableMapOf("consent" to "fictional102","mode" to mode,"question" to question,"fragment" to body)
        if(targets.isNotEmpty())payload["consumers103"]=targets.sorted().joinToString(",")
        val raw=send(payload)
        checkLive()
        val fields=WireObject100(raw).read()
        require(fields.keys==if(targets.isEmpty())setOf("answer","quotes") else setOf("answer","quotes","choice","anchor"))
        val answer=fields.string100("answer")
        require(answer.length in 1..2000 && answer.isNotBlank() && safe(answer.replace('\n',' ')))
        val quotes=fields.list100("quotes")
        require(quotes.size<=3 && (mode=="draft" || quotes.isNotEmpty()) && quotes.distinct().size==quotes.size)
        val local=buildString {
            append("$title z OpenAI. Model może się mylić. $answer")
            if(answer.trimEnd().last() !in ".?!…")append('.')
            append(" Koniec tekstu modelu. ")
            if(mode=="draft")append("Niczego nie zapisałam i nie wysłałam. ")
            append(source)
            for(quote in quotes) {
                require(quote is String && quote.length in 1..300 && quote.isNotBlank() && quote==quote.trim())
                val at=body.indexOf(quote)
                require(at>=0 && ReadingQuestion101.boundary(body,at,at+quote.length))
                append(" Znak "+(offset+at+1)+". Cytat. "+body.substring(at,at+quote.length)+" Koniec cytatu.")
            }
        }
        checkLive()
        if(targets.isNotEmpty()){
            val choice=fields.string100("choice")
            val anchor=fields.string100("anchor")
            if(choice=="none")require(anchor.isEmpty()) else {
                require(choice in targets && anchor.isNotBlank() && quotes.any{it is String && it.contains(anchor)} &&
                    body.indexOf(anchor)==body.lastIndexOf(anchor))
                proposal103=choice to anchor
            }
        }
        if(mode=="draft")draft.set(answer)
        return local
    }
}
