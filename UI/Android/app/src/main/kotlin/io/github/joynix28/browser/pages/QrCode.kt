// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** A text as a square of light and dark fields, which any phone can read from the screen. */
class QrCode private constructor(val size: Int, private val fields: BooleanArray) {
    fun isDark(x: Int, y: Int): Boolean = fields[y * size + x]

    companion object {
        /** Returns null if the text is too long for it. */
        fun of(text: String): QrCode? = encode(text, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.CHARACTER_SET to "UTF-8"))

        /** Returns null if this is too much for it. NB: Each byte is a character here, which is how the library takes them. */
        fun of(content: ByteArray): QrCode? = encode(content.toString(Charsets.ISO_8859_1), mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L))

        private fun encode(text: String, hints: Map<EncodeHintType, Any>): QrCode? = try {
            val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints + (EncodeHintType.MARGIN to 0))
            QrCode(matrix.width, BooleanArray(matrix.width * matrix.height) { matrix[it % matrix.width, it / matrix.width] })
        } catch (_: WriterException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
