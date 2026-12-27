package pl.accessos

import okhttp3.Call
import java.util.concurrent.atomic.AtomicReference

/** One page in RAM, independent of the inbox, Mail48 and all conversational tools. */
internal class GmailDraft102(
    private val lease:GoogleLease100, private val reader:()->Boolean,
    approve:(WorkspaceApproval100)->Int?={null},client:Call.Factory=WorkspaceTransport100.http
) {
    class View(val text:String,val positions:List<Int>,val more:Boolean,val fragment:MailFragment101?,
        val current:()->Boolean,val canFilter:Boolean) {
        val count get()=positions.size
    }
    private class Draft(val subject:String,val body:String)
    private class Page(val rows:List<Draft>,val token:String?,val seen:Set<String>) {
        // A missing next token only means end of this page chain. Never
        // infer uniqueness from an incomplete snapshot or a later page.
        val canFilter get()=rows.isNotEmpty() && token==null && seen.isEmpty()
        fun positions(subject:String?):List<Int> {
            if(subject==null)return (1..rows.size).toList()
            val phrase=subject.trim(' ').trimEnd('.','?','!')
            if(subject.length>160 || !Regex("""[\p{L}\p{N}][\p{L}\p{M}\p{N}]*(?:[ -][\p{L}\p{N}][\p{L}\p{M}\p{N}]*)*""")
                    .matches(phrase))return emptyList()
            val literal=Regex(Regex.escape(phrase),RegexOption.IGNORE_CASE)
            return rows.mapIndexedNotNull { i,draft ->
                (i+1).takeIf { literal.findAll(draft.subject).any { hit ->
                    ReadingQuestion101.boundary(draft.subject,hit.range.first,hit.range.last+1)
                } }
            }
        }
    }
    private class State(val page:Page?=null)
    private val state=AtomicReference<State?>(State())
    private val transport=WorkspaceTransport100(lease,approve,{lease.revoke()},client)
    private val close:()->Unit={cancel()}

    init { lease.onRevoke(close) }

    fun cancel(){
        state.set(null)
        transport.cancel()
        lease.forget(close)
    }

    private fun invalid():Nothing=throw Mail48Failure.invalidResponse()

    private fun page(token:String?,seen:Set<String>):Page {
        val result=transport.drafts(token)
        if("omittedContent" in result)throw Mail48Failure("Google pominął część szkiców ze względu na ochronę danych. Nie podam niepełnej listy.")
        if(result.keys.any { it!="drafts" && it!="nextPageToken" })invalid()
        val drafts=if("drafts" in result)result.list100("drafts") else emptyList<Any?>()
        if(drafts.size>5)invalid()
        val next=if("nextPageToken" in result)result.string100("nextPageToken") else null
        if(next!=null && (next.isBlank() || next.length>4096 || next in seen))invalid()
        val ids=mutableSetOf<String>()
        val rows=drafts.map { raw ->
            val item=raw as? WorkspaceFields100 ?: invalid()
            val id=item.string100("id")
            if(!mail48Id.matches(id) || !ids.add(id) || "omittedContent" in item ||
                "truncated" in item && item["truncated"]!=false)invalid()
            if("labelIds" in item && item.list100("labelIds").any { it !is String || it in setOf("SPAM","TRASH","SENT","INBOX") })invalid()
            val subject=mail50Header(item.string100("subject").takeIf{it.length<=2048} ?: invalid())
            if(!mail48Subject(subject))invalid()
            if("plaintextBody" !in item)throw Mail48Failure("Google nie udostępnił pełnej treści tekstowej szkicu.")
            val body=item.string100("plaintextBody").replace(Regex("""[\p{Cc}\p{Cf}\s]+""")," ").trim()
            if(body.isBlank())invalid()
            Draft(subject,body)
        }
        return Page(rows,next,if(next==null)seen else seen+next)
    }

    // Only the explicit list or next-page action goes to Gmail. Verify Reader
    // again when opening a local snapshot or returning to its list.
    @Synchronized fun read(index:Int=0,more:Boolean=false,subject:String?=null):View {
        val before=state.get() ?: invalid()
        if(subject!=null && (more || index!=0 || before.page?.canFilter!=true))invalid()
        transport.checkAccess()
        if(!reader())throw Mail48Failure("Dostęp do odczytu wygasł. Połącz Gmail ponownie.")
        transport.checkAccess()
        val page=when {
            more -> {
                if(index!=0)invalid()
                val old=before.page ?: invalid()
                if(old.seen.size>=4)throw Mail48Failure("Osiągnęłam limit czterech stron szkiców.")
                page(old.token ?: invalid(),old.seen)
            }
            before.page!=null -> before.page
            index==0 -> page(null,emptySet())
            else -> invalid()
        }
        val positions=page.positions(subject)
        val selected=if(subject==null)index else positions.singleOrNull() ?: 0
        val row=if(selected==0)null else page.rows.getOrNull(selected-1) ?: invalid()
        val active=State(page)
        if(!state.compareAndSet(before,active))invalid()
        fun current()=state.get()===active && lease.valid()
        val title="Niewysłany szkic z pozycji $selected. Temat. "+row?.subject+". Koniec tematu."
        val fragment=row?.let { MailFragment101(title,it.body,0,atEnd=true,gmailDraft=true,current=::current) }
        val text=if(row!=null)"$title Początek treści. "+row.body+" Koniec szkicu. Niczego nie wysłałam."
        else buildString {
            append("Niewysłane szkice z tematem AccessOS. ")
            if(subject!=null)append(if(positions.isEmpty())"Brak dokładnego dopasowania. " else "Pasuje kilka tematów. ")
            if(page.rows.isEmpty())append("Brak szkiców na tej stronie. ")
            for(i in positions)append("Pozycja $i. Temat. "+page.rows[i-1].subject+". Koniec tematu. ")
            if(!page.canFilter && page.rows.isNotEmpty())append("To część listy. Wybierz szkic po numerze. ")
            if(page.token!=null)append(if(page.seen.size>=4)"Osiągnęłam limit czterech stron." else "Są kolejne wyniki.")
        }
        val spoken=LocalResult100(Origin100.MAIL,text,::current).forLocalReading()
        return View(spoken,positions,page.token!=null && page.seen.size<4,fragment,::current,page.canFilter)
    }
}
