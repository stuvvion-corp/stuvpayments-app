@file:OptIn(ExperimentalWasmJsInterop::class)

package org.stuvvion.stuvpayments.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlin.io.encoding.Base64
import kotlinx.browser.document
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import qrcode.raw.QRCodeProcessor

/** Abre el selector del navegador y entrega el nombre y el contenido en base64. */
private fun pickFile(accept: String, done: (String, String) -> Unit): Unit = js(
    """{
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = accept;
    input.onchange = () => {
        const file = input.files[0];
        if (!file) return;
        const reader = new FileReader();
        reader.onload = () => done(file.name, reader.result.substring(reader.result.indexOf(',') + 1));
        reader.readAsDataURL(file);
    };
    input.click();
    }""",
)

private fun download(name: String, base64: String): Unit = js(
    """{
    const bytes = Uint8Array.from(atob(base64), c => c.charCodeAt(0));
    const url = URL.createObjectURL(new Blob([bytes], { type: 'application/octet-stream' }));
    const link = document.createElement('a');
    link.href = url;
    link.download = name;
    document.body.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 10000);
    }""",
)

/** Imprime desde un marco oculto, sin ventanas emergentes. */
private fun printHtml(html: String): Unit = js(
    """{
    const frame = document.createElement('iframe');
    frame.style.cssText = 'position:fixed;width:0;height:0;border:0';
    frame.onload = () => {
        frame.contentWindow.onafterprint = () => frame.remove();
        frame.contentWindow.focus();
        frame.contentWindow.print();
    };
    frame.srcdoc = html;
    document.body.appendChild(frame);
    }""",
)

@Composable
actual fun rememberFilePicker(extensions: List<String>, onPicked: (PickedFile) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onPicked)
    return { pickFile(extensions.joinToString(",") { ".$it" }) { name, content -> current(PickedFile(name, Base64.Default.decode(content))) } }
}

@Composable
actual fun rememberFileSaver(): suspend (name: String, bytes: ByteArray) -> String? = { name, bytes ->
    download(name, Base64.Default.encode(bytes))
    null
}

private fun String.html() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
private fun ByteArray.image(width: String) = """<img src="data:image/png;base64,${Base64.Default.encode(this)}" style="width:$width">"""

private fun Receipt.document(): String = buildString {
    append("""<!doctype html><html><head><meta charset="utf-8"><title>${title.html()}</title></head><body style="font:11pt sans-serif;max-width:420px">""")
    append("<h3>${title.html()}</h3><h2>${total.html()}</h2>")
    for ((label, value) in rows) append("<p>${label.html()}<br><b>${value.html()}</b></p>")
    qr?.let { append("""<p style="text-align:center">${it.image("70%")}</p>""") }
    signature?.let { append("<p>${it.image("60%")}<br>${signedBy.orEmpty().html()}</p>") }
    note?.let { append("""<p style="font-size:9pt">${it.html()}</p>""") }
    append("</body></html>")
}

@Composable
actual fun rememberPrinter(): suspend (Receipt) -> String? = { receipt ->
    printHtml(receipt.document())
    null
}

private fun Surface.png(): ByteArray = makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)?.bytes ?: ByteArray(0)

actual fun signaturePng(strokes: List<List<Pair<Float, Float>>>, width: Int, height: Int): ByteArray {
    val scale = (600f / width).coerceAtMost(1f)
    val surface = Surface.makeRasterN32Premul((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
    surface.canvas.clear(0xFFFFFFFF.toInt())
    val pen = Paint().apply {
        color = 0xFF000000.toInt()
        mode = PaintMode.STROKE
        strokeWidth = 2.5f
        strokeCap = PaintStrokeCap.ROUND
        strokeJoin = PaintStrokeJoin.ROUND
        isAntiAlias = true
    }
    for (stroke in strokes) {
        val path = PathBuilder()
        stroke.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x * scale, y * scale) else path.lineTo(x * scale, y * scale) }
        surface.canvas.drawPath(path.detach(), pen)
    }
    return surface.png()
}

actual fun qrPng(text: String): ByteArray {
    val squares = QRCodeProcessor(text).encode()
    val module = 12
    val margin = 4 * module
    val side = squares.size * module + margin * 2
    val surface = Surface.makeRasterN32Premul(side, side)
    surface.canvas.clear(0xFFFFFFFF.toInt())
    val black = Paint().apply { color = 0xFF000000.toInt() }
    squares.forEachIndexed { row, line ->
        line.forEachIndexed { column, square ->
            if (square.dark) surface.canvas.drawRect(Rect.makeXYWH((margin + column * module).toFloat(), (margin + row * module).toFloat(), module.toFloat(), module.toFloat()), black)
        }
    }
    return surface.png()
}
