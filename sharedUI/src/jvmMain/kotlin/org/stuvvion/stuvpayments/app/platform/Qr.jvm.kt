package org.stuvvion.stuvpayments.app.platform

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

private const val SIDE = 600

actual fun qrPng(text: String): ByteArray {
    val bits = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, SIDE, SIDE, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 4))
    val image = BufferedImage(bits.width, bits.height, BufferedImage.TYPE_BYTE_BINARY)
    for (y in 0 until bits.height) for (x in 0 until bits.width) image.setRGB(x, y, if (bits[x, y]) 0x000000 else 0xFFFFFF)
    return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
}
