package pl.accessos

import android.annotation.TargetApi
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Process
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import java.io.DataInputStream
import java.security.MessageDigest
import kotlin.math.sqrt

// Tesseract 5.5.1 capi.h. The Java wrapper takes a filesystem path. Init5 loads
// the pinned language data directly from memory, even in an isolated service.
private interface Tess101 : Library {
    fun TessBaseAPICreate(): Pointer?
    fun TessBaseAPIInit5(api: Pointer, data: ByteArray, length: Int, language: String, mode: Int,
                         configs: Pointer?, count: Int, names: Pointer?, values: Pointer?,
                         vars: NativeLong, nonDebugOnly: Int): Int
    fun TessBaseAPISetVariable(api: Pointer, name: String, value: String): Int
    fun TessBaseAPISetImage(api: Pointer, pixels: ByteArray, w: Int, h: Int, channels: Int, stride: Int)
    fun TessBaseAPISetSourceResolution(api: Pointer, dpi: Int)
    fun TessBaseAPIRecognize(api: Pointer, monitor: Pointer?): Int
    fun TessBaseAPIMeanTextConf(api: Pointer): Int
    fun TessBaseAPIGetUTF8Text(api: Pointer): Pointer?
    fun TessDeleteText(text: Pointer)
    fun TessBaseAPIDelete(api: Pointer)
}

internal object PolishOcr101 {
    private const val LENGTH = 4_765_518
    private const val MODEL = "c4476cdbc0e33d898d32345122b7be1cbf85ace15f920f06c7714756e1ef79b2"

    fun raster(width: Int, height: Int): Pair<Int, Int>? {
        if (width !in 1..16_384 || height !in 1..16_384) return null
        val scale = minOf(2200.0 / maxOf(width, height), sqrt(2_500_000.0 / (width * height)))
        val w = (width * scale).toInt()
        val h = (height * scale).toInt()
        return if (minOf(w,h) >= 64 && w*h <= 2_500_000) w to h else null
    }

    fun accept(text: String, confidence: Int): String? =
        if (confidence in 70..100) PdfPage100.text(sequenceOf(text)) else null

    fun acceptScreen105(text:String, confidence:Int):String? =
        if (confidence in 88..100) accept(text,confidence)?.let(Ocr105::caption) else null

    fun validModel(model: ByteArray) = model.size == LENGTH &&
        MessageDigest.getInstance("SHA-256").digest(model).joinToString("") { "%02x".format(it) } == MODEL

    private fun loadModel(assets: AssetManager): ByteArray? {
        check(Process.isIsolated())
        val model = ByteArray(LENGTH)
        DataInputStream(assets.open("ocr101/pol.traineddata")).use {
            it.readFully(model)
            if (it.read() != -1 || !validModel(model)) return null
        }
        return model
    }

    fun recognizeScreen105(assets: AssetManager, pixels: ByteArray, w: Int, h: Int): String? {
        check(Process.isIsolated())
        if (!Ocr105.size(w,h) || pixels.size != w*h) return null
        val model = loadModel(assets) ?: return null
        return recognizePixels(model,pixels,w,h,200,singleLine=true)
    }

    @TargetApi(35)
    fun recognize(assets: AssetManager, page: PdfRenderer.Page): String? {
        check(Process.isIsolated())
        val (w,h) = raster(page.width, page.height) ?: return null
        val model = loadModel(assets) ?: return null
        val pixels = ByteArray(w*h)
        val bitmap = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            val row = IntArray(w)
            for (y in 0 until h) {
                bitmap.getPixels(row,0,w,0,y,w,1)
                for (x in row.indices) {
                    val c = row[x]
                    pixels[y*w+x] = ((77*Color.red(c)+150*Color.green(c)+29*Color.blue(c)) shr 8).toByte()
                }
            }
        } finally { bitmap.recycle() }
        return recognizePixels(model,pixels,w,h,(72*w/page.width).coerceIn(70,600),singleLine=false)
    }

    private fun recognizePixels(model: ByteArray, pixels: ByteArray, w: Int, h: Int, dpi: Int,
                                singleLine: Boolean): String? =
        withText(model,pixels,w,h,dpi,if (singleLine) "7" else null) { value,confidence ->
            if (singleLine) acceptScreen105(value,confidence) else accept(value,confidence)
        }

    // PSM_SPARSE_TEXT scans scattered labels, not just a single caption. Low
    // confidence never discards a privacy signal. Only the veto leaves this process.
    fun safeWindow157(assets: AssetManager, pixels: ByteArray, w: Int, h: Int, requireLegible173:Boolean=false): Boolean {
        check(Process.isIsolated())
        if (w !in 1..1536 || h !in 1..1536 || pixels.size != w*h) return false
        val model = loadModel(assets) ?: return false
        return withText(model,pixels,w,h,200,"11") { text,confidence ->
            privacyVerdict173(text,confidence,requireLegible173)
        } == true
    }

    internal fun privacyVerdict173(text:String,confidence:Int,gap:Boolean) =
        confidence in 0..100 && (!gap || confidence>=70 && text.any(Char::isLetter)) &&
            PrivacyText157.safe(text)

    private fun <T> withText(model: ByteArray, pixels: ByteArray, w: Int, h: Int, dpi: Int,
                             pageMode: String?, consume: (String,Int) -> T?): T? {
        val lib = Native.load("tesseract",Tess101::class.java)
        val api = lib.TessBaseAPICreate() ?: return null
        try {
            if (lib.TessBaseAPIInit5(api,model,LENGTH,"pol",1,null,0,null,null,NativeLong(0),0) != 0) return null
            if (lib.TessBaseAPISetVariable(api,"debug_file","/dev/null") == 0) return null
            if (pageMode != null && lib.TessBaseAPISetVariable(api,"tessedit_pageseg_mode",pageMode) == 0) return null
            lib.TessBaseAPISetImage(api,pixels,w,h,1,w)
            lib.TessBaseAPISetSourceResolution(api,dpi)
            if (lib.TessBaseAPIRecognize(api,null) != 0) return null
            val confidence = lib.TessBaseAPIMeanTextConf(api)
            val text = lib.TessBaseAPIGetUTF8Text(api) ?: return null
            return try {
                consume(text.getString(0,"UTF-8"),confidence)
            }
            finally { lib.TessDeleteText(text) }
        } finally {
            lib.TessBaseAPIDelete(api)
            pixels.fill(0)
        }
    }
}
