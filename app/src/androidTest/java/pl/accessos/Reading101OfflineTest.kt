package pl.accessos

import android.app.Instrumentation
import android.content.ContentValues
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Synthetic owned PDF and the same local voice used by DailyActivity. Never
 * enumerate files, contact Google, query the calendar or open a microphone. */
internal object Reading101OfflineTest {
    fun run(host:Instrumentation,report:Bundle) {
        val ctx=host.targetContext
        check(BuildConfig.DEBUG && Build.HARDWARE in setOf("goldfish","ranchu") && ctx.dailyUnlocked())
        val resolver=ctx.contentResolver
        val voice=(ctx.applicationContext as AccessApp).voice
        val reader=PdfRead100(ctx)
        val uri=checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME,"accessos-reading-101.pdf")
            put(MediaStore.Downloads.MIME_TYPE,"application/pdf")
            put(MediaStore.Downloads.IS_PENDING,1)
        }))
        val count=36
        var live=true
        try {
            val pdf=PdfDocument()
            try {
                for (n in 1..count) {
                    val page=pdf.startPage(PdfDocument.PageInfo.Builder(800,640,n).create())
                    val text=when(n) {
                        1 -> "Witam. Wracam do przerwanego czytania pierwszej strony."
                        34 -> ""
                        35 -> "Bilet 11.02.2028."
                        else -> "Dokument testowy."
                    }
                    if(text.isNotEmpty())page.canvas.drawText(text,40f,110f,Paint().apply {textSize=22f})
                    pdf.finishPage(page)
                }
                checkNotNull(resolver.openOutputStream(uri)).use { pdf.writeTo(it) }
            } finally { pdf.close() }

            fun page(number:Int):String {
                val event=CountDownLatch(1)
                var text:String?=null
                host.runOnMainSync {
                    reader.read(uri,number) { raw,total ->
                        if(total==count)text=raw
                        event.countDown()
                    }
                }
                check(event.await(12,TimeUnit.SECONDS)) { "page timeout" }
                return checkNotNull(text) { "page unavailable" }
            }
            val parts=privateChunks(page(1))
            check(parts.size==2) { "first page fragments" }
            val position=DailyPlayback101(parts)
            val interrupted=CountDownLatch(1)
            val finished=CountDownLatch(1)
            val starts=mutableListOf<String>()
            val probe=object:Voice {
                override fun say(text:String,speed:Float,started:()->Unit,done:(Boolean)->Unit) {
                    voice.say(text,speed,{
                        started()
                        starts+=text
                        if(starts.size==2)interrupted.countDown()
                    },done)
                }
                override fun stop()=voice.stop()
            }
            var run=1
            fun play(stamp:Int)=position.play(probe,{live && run==stamp}) {
                if(it=="Koniec odczytu")finished.countDown()
            }
            host.runOnMainSync { play(1) }
            check(interrupted.await(35,TimeUnit.SECONDS)) { "second clip start" }
            host.runOnMainSync { run++;voice.interruptClip() }

            fun search(first:Int):PdfSearch101.Batch {
                val event=CountDownLatch(1)
                var batch:PdfSearch101.Batch?=null
                host.runOnMainSync {
                    PdfSearch101.search("bilet",first,count,{live},{ n,reply ->
                        reader.read(uri,n,done=reply)
                    }) { result -> batch=result;event.countDown() }
                }
                check(event.await(55,TimeUnit.SECONDS)) { "search timeout" }
                return checkNotNull(batch)
            }
            val before=search(27)
            check(!before.failed && before.matches.isEmpty() && before.next==32)
            val found=search(checkNotNull(before.next))
            check(!found.failed && found.next==null && found.empty==listOf(34))
            val hit=found.matches.single()
            check(hit.page==35 && hit.quote.contains("35 z 36") && hit.quote.contains("11.02.2028"))
            val source=MailFragment101.page(hit.page,count,page(hit.page),false){live}
            check(source.hits("bilet").single().context()==hit.quote)
            report.putString("isolatedPdfSearch101","PASS pages 27-36, blank page, source and quote")
            val zone=ZoneId.of("Europe/Warsaw")
            val plan=checkNotNull(source.prepare(0,"09:00","10:00",zone,0))
            check(!plan.notice.contains("Bilet") && plan.consume(zone,10,true)==null)
            report.putString("pdfDateNoApproval101","PASS no readback, no calendar request")

            val cited=CountDownLatch(1)
            host.runOnMainSync {
                sayInfo50(voice,hit.quote,{live}) { if(it)cited.countDown() }
            }
            check(cited.await(60,TimeUnit.SECONDS)) { "citation playback" }
            host.runOnMainSync { play(2) }
            check(finished.await(30,TimeUnit.SECONDS)) { "resume playback" }
            check(starts==parts+parts.last()) { "wrong resumed position" }
            report.putString("pdfVoiceResume101","PASS interrupted second clip, citation, resumed second clip")
        } finally {
            host.runOnMainSync { live=false;reader.cancel();voice.stop() }
            check(resolver.delete(uri,null,null)==1)
        }
    }
}
