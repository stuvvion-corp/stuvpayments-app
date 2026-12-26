@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package org.stuvvion.stuvpayments.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlin.coroutines.resume
import kotlin.io.encoding.Base64
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.CoreGraphics.CGAffineTransformMakeScale
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreGraphics.CGContextSetInterpolationQuality
import platform.CoreGraphics.kCGInterpolationNone
import platform.CoreImage.CIFilter
import platform.CoreImage.filterWithName
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.setValue
import platform.Foundation.writeToURL
import platform.UIKit.UIApplication
import platform.UIKit.UIBezierPath
import platform.UIKit.UIColor
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetCurrentContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImagePNGRepresentation
import platform.UIKit.UIMarkupTextPrintFormatter
import platform.UIKit.UIPrintInfo
import platform.UIKit.UIPrintInfoOutputType
import platform.UIKit.UIPrintInteractionController
import platform.UIKit.UIRectFill
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject
import platform.posix.memcpy

/** La pantalla que está encima, desde donde se abren los diálogos del sistema. */
private fun topController(): UIViewController? {
    var controller = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (controller?.presentedViewController != null) controller = controller.presentedViewController
    return controller
}

private fun NSData.toByteArray(): ByteArray {
    val result = ByteArray(length.toInt())
    if (result.isNotEmpty()) result.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return result
}

private fun ByteArray.data(): NSData = if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

private class PickerDelegate(private val done: (NSURL?) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) = done(didPickDocumentsAtURLs.firstOrNull() as? NSURL)
    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = done(null)
}

@Composable
actual fun rememberFilePicker(extensions: List<String>, onPicked: (PickedFile) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onPicked)
    // El sistema guarda el delegado sin retenerlo: se conserva aquí.
    val delegate = remember {
        PickerDelegate { url ->
            val data = url?.let { NSData.dataWithContentsOfURL(it) }
            if (url != null && data != null) current(PickedFile(url.lastPathComponent ?: "archivo", data.toByteArray()))
        }
    }
    return {
        val types = extensions.mapNotNull { UTType.typeWithFilenameExtension(it) }.ifEmpty { listOf(UTTypeItem) }
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = types, asCopy = true)
        picker.delegate = delegate
        topController()?.presentViewController(picker, true, null)
    }
}

@Composable
actual fun rememberFileSaver(): suspend (name: String, bytes: ByteArray) -> String? {
    val delegates = remember { mutableListOf<PickerDelegate>() }
    return { name, bytes ->
        val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + name.replace('/', '_'))
        val controller = topController()
        if (controller == null || !bytes.data().writeToURL(url, true)) "No se pudo guardar el archivo" else {
            suspendCancellableCoroutine { result ->
                val delegate = PickerDelegate { delegates.clear(); if (result.isActive) result.resume(Unit) }
                delegates += delegate
                val picker = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
                picker.delegate = delegate
                controller.presentViewController(picker, true, null)
            }
            null
        }
    }
}

private fun String.html() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
private fun ByteArray.image(width: String) = """<img src="data:image/png;base64,${Base64.Default.encode(this)}" style="width:$width">"""

private fun Receipt.document(): String = buildString {
    append("""<html><body style="font:11pt -apple-system,sans-serif;max-width:420px">""")
    append("<h3>${title.html()}</h3><h2>${total.html()}</h2>")
    for ((label, value) in rows) append("<p>${label.html()}<br><b>${value.html()}</b></p>")
    qr?.let { append("<p style=\"text-align:center\">${it.image("70%")}</p>") }
    signature?.let { append("<p>${it.image("60%")}<br>${signedBy.orEmpty().html()}</p>") }
    note?.let { append("<p style=\"font-size:9pt\">${it.html()}</p>") }
    append("</body></html>")
}

/** AirPrint o PDF, con el diálogo del sistema. */
@Composable
actual fun rememberPrinter(): suspend (Receipt) -> String? = { receipt ->
    if (!UIPrintInteractionController.isPrintingAvailable()) "Este equipo no permite imprimir" else {
        val info = UIPrintInfo.printInfo()
        info.jobName = receipt.title
        info.outputType = UIPrintInfoOutputType.UIPrintInfoOutputGrayscale
        val controller = UIPrintInteractionController.sharedPrintController
        controller.printInfo = info
        controller.printFormatter = UIMarkupTextPrintFormatter(markupText = receipt.document())
        controller.presentAnimated(true, completionHandler = null)
        null
    }
}

private fun currentImage(draw: () -> Unit, width: Double, height: Double): ByteArray {
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(width, height), true, 1.0)
    UIColor.whiteColor.setFill()
    UIRectFill(CGRectMake(0.0, 0.0, width, height))
    draw()
    val image = UIGraphicsGetImageFromCurrentImageContext()
    UIGraphicsEndImageContext()
    return image?.let { UIImagePNGRepresentation(it) }?.toByteArray() ?: ByteArray(0)
}

actual fun signaturePng(strokes: List<List<Pair<Float, Float>>>, width: Int, height: Int): ByteArray {
    val scale = (600.0 / width).coerceAtMost(1.0)
    return currentImage({
        UIColor.blackColor.setStroke()
        for (stroke in strokes) {
            val path = UIBezierPath()
            path.lineWidth = 2.5
            stroke.forEachIndexed { i, (x, y) -> CGPointMake(x * scale, y * scale).let { if (i == 0) path.moveToPoint(it) else path.addLineToPoint(it) } }
            path.stroke()
        }
    }, (width * scale).coerceAtLeast(1.0), (height * scale).coerceAtLeast(1.0))
}

actual fun qrPng(text: String): ByteArray {
    val filter = CIFilter.filterWithName("CIQRCodeGenerator") ?: return ByteArray(0)
    filter.setValue((text as NSString).dataUsingEncoding(NSUTF8StringEncoding), forKey = "inputMessage")
    filter.setValue("M", forKey = "inputCorrectionLevel")
    val small = filter.outputImage ?: return ByteArray(0)
    val image = UIImage.imageWithCIImage(small.imageByApplyingTransform(CGAffineTransformMakeScale(12.0, 12.0)))
    val (w, h) = image.size.useContents { width to height }
    val margin = 48.0 // cuatro módulos en blanco alrededor
    return currentImage({
        CGContextSetInterpolationQuality(UIGraphicsGetCurrentContext(), kCGInterpolationNone)
        image.drawInRect(CGRectMake(margin, margin, w, h))
    }, w + margin * 2, h + margin * 2)
}
