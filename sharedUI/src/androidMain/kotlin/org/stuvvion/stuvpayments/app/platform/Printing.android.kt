package org.stuvvion.stuvpayments.app.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.io.IOException

/** Usa el servicio de impresión de Android: cualquier impresora que el teléfono tenga configurada, o PDF. */
@Composable
actual fun rememberPrinter(): suspend (Receipt) -> String? {
    val context = LocalContext.current // la actividad: PrintManager no admite el contexto de la aplicación
    return { receipt ->
        val manager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (manager == null) "Este equipo no permite imprimir" else {
            manager.print(receipt.title, ReceiptAdapter(context, receipt), null)
            null
        }
    }
}

private class ReceiptAdapter(private val context: Context, private val receipt: Receipt) : PrintDocumentAdapter() {
    private var attributes: PrintAttributes? = null

    override fun onLayout(old: PrintAttributes?, new: PrintAttributes, cancel: CancellationSignal, callback: LayoutResultCallback, extras: Bundle?) {
        if (cancel.isCanceled) return callback.onLayoutCancelled()
        attributes = new
        callback.onLayoutFinished(PrintDocumentInfo.Builder("comprobante.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(1).build(), old != new)
    }

    override fun onWrite(pages: Array<out PageRange>, destination: ParcelFileDescriptor, cancel: CancellationSignal, callback: WriteResultCallback) {
        val chosen = attributes ?: return callback.onWriteFailed("Sin formato de papel")
        val document = PrintedPdfDocument(context, chosen)
        try {
            val page: PdfDocument.Page = document.startPage(0)
            val area = page.info.contentRect
            page.canvas.translate(area.left.toFloat(), area.top.toFloat())
            draw(page.canvas, area.width().toFloat())
            document.finishPage(page)
            FileOutputStream(destination.fileDescriptor).use { document.writeTo(it) }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: IOException) {
            callback.onWriteFailed("No se pudo generar el comprobante")
        } finally {
            document.close()
        }
    }

    /** Una sola página que se adapta al ancho imprimible, igual que en escritorio. */
    private fun draw(canvas: Canvas, available: Float) {
        val width = available.coerceAtMost(420f)
        val narrow = width < 240f
        val size = if (narrow) 8f else 11f
        var y = 0f
        fun text(value: String, textSize: Float, bold: Boolean = false, x: Float = 0f, w: Float = width) {
            if (value.isBlank()) return
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                this.textSize = textSize
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            val layout = StaticLayout.Builder.obtain(value, 0, value.length, paint, w.toInt().coerceAtLeast(1)).build()
            canvas.save(); canvas.translate(x, y); layout.draw(canvas); canvas.restore()
            y += layout.height
        }
        fun image(png: ByteArray, w: Float, x: Float) {
            val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size) ?: return
            val h = w * bitmap.height / bitmap.width
            canvas.drawBitmap(bitmap, null, RectF(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
            y += h
        }
        text(receipt.title, size * 1.2f, bold = true); y += size * .4f
        text(receipt.total, size * 1.8f, bold = true); y += size * .6f
        for ((label, value) in receipt.rows) {
            if (narrow) { text(label, size * .85f); text(value, size, bold = true) } else {
                val top = y
                text(label, size, w = width * .32f)
                val end = y
                y = top
                text(value, size, bold = true, x = width * .35f, w = width * .65f)
                y = maxOf(y, end)
            }
            y += size * .3f
        }
        receipt.qr?.let { y += size; image(it, width * .8f, width * .1f) }
        receipt.signature?.let {
            y += size
            image(it, width * .7f, 0f)
            canvas.drawLine(0f, y, width * .7f, y, Paint().apply { color = Color.BLACK })
            y += 2
            text(receipt.signedBy.orEmpty(), size)
        }
        receipt.note?.let { y += size * .8f; text(it, size * .85f) }
    }
}

private fun Bitmap.png(): ByteArray = ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

actual fun signaturePng(strokes: List<List<Pair<Float, Float>>>, width: Int, height: Int): ByteArray {
    val scale = (600f / width).coerceAtMost(1f)
    val bitmap = Bitmap.createBitmap((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap).apply { drawColor(Color.WHITE) }
    val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    for (stroke in strokes) {
        val path = Path()
        stroke.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x * scale, y * scale) else path.lineTo(x * scale, y * scale) }
        canvas.drawPath(path, pen)
    }
    return bitmap.png()
}
