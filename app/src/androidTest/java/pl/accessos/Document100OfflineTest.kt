package pl.accessos

import android.app.Instrumentation
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.provider.MediaStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Offline debug target only. Create one synthetic owned item, never enumerate downloads. */
internal object Document100OfflineTest {
    fun run(host: Instrumentation, report: Bundle) {
        val ctx = host.targetContext
        check(ctx.dailyUnlocked())
        val resolver = ctx.contentResolver
        val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "accessos-offline-100.pdf")
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }))
        val reader = PdfRead100(ctx)
        try {
            val pdf = PdfDocument()
            try {
                for (n in 1..2) {
                    val page = pdf.startPage(PdfDocument.PageInfo.Builder(480, 640, n).create())
                    page.canvas.drawText(if(n == 1) "First" else "Second", 50f, 90f, Paint().apply { textSize=30f })
                    pdf.finishPage(page)
                }
                // Image only, no PDF text to fall back to.
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(480, 640, 3).create())
                val scan = Bitmap.createBitmap(960,1280,Bitmap.Config.ARGB_8888)
                scan.eraseColor(Color.WHITE)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=56f }
                val canvas = Canvas(scan)
                canvas.drawText("Próba odczytu dokumentu",60f,160f,paint)
                canvas.drawText("Spotkanie w Warszawie",60f,250f,paint)
                canvas.drawText("Biblioteka miejska",60f,340f,paint)
                page.canvas.scale(0.5f,0.5f)
                page.canvas.drawBitmap(scan,0f,0f,null)
                pdf.finishPage(page)
                checkNotNull(resolver.openOutputStream(uri)).use { pdf.writeTo(it) }
            } finally { pdf.close() }
            val late = AtomicBoolean()
            val passed = AtomicBoolean()
            val read = CountDownLatch(1)
            host.runOnMainSync {
                reader.read(uri, 1) { _, _ -> late.set(true) }
                reader.cancel()
                reader.read(uri, 2) { result, total ->
                    passed.set(total == 3 && result?.trim() == "Second")
                    read.countDown()
                }
            }
            check(read.await(12, TimeUnit.SECONDS)) { "timeout" }
            host.waitForIdleSync()
            check(passed.get()) { "isolated PDF page" }
            check(!late.get()) { "cancelled callback" }
            report.putString("isolatedPdfAndCancel","PASS")
            fun verifyImage(ocr:Boolean) {
                val event = CountDownLatch(1)
                val valid = AtomicBoolean()
                host.runOnMainSync {
                    reader.read(uri,3,ocr) { result,total ->
                        valid.set(total == 3 && if (ocr) result?.contains("Spotkanie w Warszawie")==true else result=="")
                        event.countDown()
                    }
                }
                check(event.await(12,TimeUnit.SECONDS) && valid.get()) {
                    if (ocr) "isolated Polish OCR" else "image only without OCR request"
                }
            }
            verifyImage(false)
            verifyImage(true)
            report.putString("isolatedPolishOcr","PASS")
        } finally {
            host.runOnMainSync { reader.cancel() }
            check(resolver.delete(uri,null,null) == 1)
        }
    }
}
