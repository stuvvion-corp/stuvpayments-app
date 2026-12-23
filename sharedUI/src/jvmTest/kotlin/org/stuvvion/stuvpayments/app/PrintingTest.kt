package org.stuvvion.stuvpayments.app

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.stuvvion.stuvpayments.app.platform.Receipt
import org.stuvvion.stuvpayments.app.platform.ReceiptPage
import org.stuvvion.stuvpayments.app.platform.signaturePng

class PrintingTest {
    private val signature = signaturePng(listOf(List(50) { it * 8f to 90f + (it % 7) * 5f }), 400, 180)
    private val receipt = Receipt("Comprobante de pago", "$115.00", listOf("Cliente" to "María Fernanda de los Ángeles Villavicencio", "Concepto" to "Pensión de enero, matrícula y materiales del segundo quimestre", "Transacción" to "CI-1234567890"),
        "Este documento no es una factura.", signature, "Luz Paz · 0912345678")

    /** Dibuja en un papel con margen de sobra a la derecha para detectar texto cortado. */
    private fun ink(width: Int): Pair<Int, Float> {
        val image = BufferedImage(width + 200, 1200, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics(); g.color = Color.WHITE; g.fillRect(0, 0, image.width, image.height)
        val height = ReceiptPage(receipt).draw(g, width.toFloat())
        val right = (image.width - 1 downTo 0).first { x -> (0 until image.height).any { y -> image.getRGB(x, y) and 0xFF < 128 } }
        System.getenv("RECEIPT_DIR")?.let { ImageIO.write(image, "png", java.io.File(it, "recibo-$width.png")) }
        return right to height
    }

    @Test fun fitsRollsAndSheets() {
        val heights = listOf(136, 204, 523).associateWith { width -> // 58 mm, 80 mm y A4, en puntos imprimibles
            val (right, height) = ink(width)
            assertTrue(right <= width, "se corta en $width: $right")
            height
        }
        assertTrue(heights.values.all { it in 150f..800f }, heights.toString())
    }

    @Test fun signatureIsAReadablePng() {
        val image = ImageIO.read(ByteArrayInputStream(signature))
        assertEquals(400 to 180, image.width to image.height)
        assertTrue((0 until 400).any { x -> image.getRGB(x, 95) and 0xFF < 100 })
        assertTrue(signature.size < 200 * 1024)
    }
}
