package com.example.securedialer.contacts

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object QrCode {

    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val MAX_NUMBERS = 3 // keeps the code sparse enough to scan reliably

    // vCard text values: escape the structural characters and drop line breaks.
    private fun escape(s: String): String = buildString {
        for (ch in s) when (ch) {
            '\\' -> append("\\\\")
            ';' -> append("\\;")
            ',' -> append("\\,")
            '\n', '\r' -> append(' ')
            else -> append(ch)
        }
    }

    /** vCard 3.0. Numbers are only the strictly validated dialable ones (digits, +, *, #). */
    fun vCard(contact: Contact): String = buildString {
        append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
        append("FN:").append(escape(contact.name)).append("\r\n")
        append("N:;").append(escape(contact.name)).append(";;;\r\n")
        contact.phones.mapNotNull { it.dialable }.take(MAX_NUMBERS).forEach {
            append("TEL:").append(it).append("\r\n")
        }
        append("END:VCARD")
    }

    /** Black-on-white (scans reliably in dark mode too). Null if the content is too large to encode. */
    fun render(text: String, sizePx: Int = 720): Bitmap? = try {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
        )
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val offset = y * w
            for (x in 0 until w) pixels[offset + x] = if (matrix.get(x, y)) BLACK else WHITE
        }
        Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    } catch (e: WriterException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }
}
