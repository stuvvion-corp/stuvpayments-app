package org.stuvvion.stuvpayments.app.platform

import androidx.compose.runtime.Composable
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.font.LineBreakMeasurer
import java.awt.font.TextAttribute
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.awt.print.PageFormat
import java.awt.print.Printable
import java.awt.print.PrinterException
import java.awt.print.PrinterJob
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.text.AttributedString
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
actual fun rememberPrinter(): suspend (Receipt) -> String? = ::print

private suspend fun print(receipt: Receipt): String? {
    val job = PrinterJob.getPrinterJob()
    if (PrinterJob.lookupPrintServices().isEmpty()) return "No hay impresoras instaladas en este equipo"
    job.jobName = receipt.title
    job.setPrintable(ReceiptPage(receipt))
    if (!job.printDialog()) return null
    return withContext(Dispatchers.IO) { try { job.print(); null } catch (e: PrinterException) { "No se pudo imprimir: ${e.message ?: "revisa la impresora"}" } }
}

/** Una sola página que se adapta al ancho imprimible: en un rollo de 58 mm la letra se reduce y los datos van en líneas separadas. */
internal class ReceiptPage(private val receipt: Receipt) : Printable {
    override fun print(graphics: Graphics, format: PageFormat, pageIndex: Int): Int {
        if (pageIndex > 0) return Printable.NO_SUCH_PAGE
        val g = graphics as Graphics2D
        g.translate(format.imageableX, format.imageableY)
        draw(g, format.imageableWidth.toFloat())
        return Printable.PAGE_EXISTS
    }

    /** Devuelve la altura usada, en puntos. */
    fun draw(g: Graphics2D, available: Float): Float {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color.BLACK
        val width = available.coerceAtMost(MAX_WIDTH)
        val narrow = width < NARROW
        val size = if (narrow) 8f else 11f
        var y = 0f
        fun text(value: String, font: Font, x: Float = 0f, w: Float = width) {
            if (value.isBlank()) return
            val it = AttributedString(value, mapOf(TextAttribute.FONT to font)).iterator
            val measurer = LineBreakMeasurer(it, g.fontRenderContext)
            while (measurer.position < it.endIndex) {
                val line = measurer.nextLayout(w)
                y += line.ascent
                line.draw(g, x, y)
                y += line.descent + line.leading
            }
        }
        val plain = Font(Font.SANS_SERIF, Font.PLAIN, 1).deriveFont(size)
        val bold = plain.deriveFont(Font.BOLD)
        text(receipt.title, bold.deriveFont(size * 1.2f)); y += size * .4f
        text(receipt.total, bold.deriveFont(size * 1.8f)); y += size * .6f
        for ((label, value) in receipt.rows) {
            if (narrow) { text(label, plain.deriveFont(size * .85f)); text(value, bold) } else {
                val top = y
                text(label, plain, w = width * .32f)
                val end = y
                y = top
                text(value, bold, x = width * .35f, w = width * .65f)
                y = maxOf(y, end)
            }
            y += size * .3f
        }
        receipt.qr?.let { png ->
            val image = ImageIO.read(ByteArrayInputStream(png)) ?: return@let
            val side = (width * .8f).toInt()
            y += size
            g.drawImage(image, ((width - side) / 2).toInt(), y.toInt(), side, side, null)
            y += side
        }
        receipt.signature?.let { png ->
            val image = ImageIO.read(ByteArrayInputStream(png)) ?: return@let
            val w = (width * .7f).toInt()
            val h = w * image.height / image.width
            y += size
            g.drawImage(image, 0, y.toInt(), w, h, null)
            y += h
            g.drawLine(0, y.toInt(), w, y.toInt())
            y += 2
            text(receipt.signedBy.orEmpty(), plain)
        }
        receipt.note?.let { y += size * .8f; text(it, plain.deriveFont(size * .85f)) }
        return y
    }

    private companion object {
        const val MAX_WIDTH = 420f
        const val NARROW = 240f // 80 mm son unos 226 puntos
    }
}

actual fun signaturePng(strokes: List<List<Pair<Float, Float>>>, width: Int, height: Int): ByteArray {
    val scale = (600f / width).coerceAtMost(1f)
    val image = BufferedImage((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1), BufferedImage.TYPE_BYTE_GRAY)
    val g = image.createGraphics()
    g.color = Color.WHITE; g.fillRect(0, 0, image.width, image.height)
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.color = Color.BLACK; g.stroke = BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
    for (stroke in strokes) {
        val path = Path2D.Float()
        stroke.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x * scale, y * scale) else path.lineTo(x * scale, y * scale) }
        g.draw(path)
    }
    g.dispose()
    return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
}
