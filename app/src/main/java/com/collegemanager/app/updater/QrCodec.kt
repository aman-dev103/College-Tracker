package com.collegemanager.app.updater

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Offline timetable sharing payload: subjects + weekly slots are serialized to
 * JSON, GZIP-compressed and Base64-encoded so they fit inside a single QR code.
 */
object QrCodec {

    const val PREFIX = "CT1:"

    fun encodePayload(json: String): String {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(json.toByteArray(Charsets.UTF_8)) }
        return PREFIX + Base64.getUrlEncoder().withoutPadding()
            .encodeToString(bos.toByteArray())
    }

    /** Returns the decompressed JSON, or null when the payload isn't ours / is corrupt. */
    fun decodePayload(payload: String): String? {
        val raw = payload.trim()
        if (!raw.startsWith(PREFIX)) return null
        return runCatching {
            val bytes = Base64.getUrlDecoder().decode(raw.removePrefix(PREFIX))
            GZIPInputStream(ByteArrayInputStream(bytes)).use {
                it.readBytes().toString(Charsets.UTF_8)
            }
        }.getOrNull()
    }

    /** Renders [text] as a crisp black-on-white QR bitmap. */
    fun qrBitmap(text: String, sizePx: Int = 640): Bitmap {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
            }
        }
        return bmp
    }
}
