package org.stuvvion.stuvpayments.app.platform

import androidx.compose.runtime.Composable

/** Un archivo elegido por la persona. */
class PickedFile(val name: String, val bytes: ByteArray)

/** Selector de archivos del sistema. [extensions] sin punto; vacío = cualquiera. Al cancelar no se llama a [onPicked]. La función devuelta abre el selector. */
@Composable
expect fun rememberFilePicker(extensions: List<String>, onPicked: (PickedFile) -> Unit): () -> Unit

/** Pregunta dónde guardar un archivo. Devuelve el mensaje de error, o null si se guardó o la persona canceló. */
@Composable
expect fun rememberFileSaver(): suspend (name: String, bytes: ByteArray) -> String?

/** Comprobante para imprimir. [signature]: PNG. */
class Receipt(val title: String, val total: String, val rows: List<Pair<String, String>>, val note: String?, val signature: ByteArray? = null, val signedBy: String? = null, val qr: ByteArray? = null)

/**
 * Imprime con el cuadro de diálogo del sistema, así que sirve cualquier impresora que el sistema operativo tenga instalada: de oficina, térmica de recibos o PDF.
 * El contenido se ajusta al ancho del papel. Devuelve el mensaje de error, o null si se envió o la persona canceló.
 */
@Composable
expect fun rememberPrinter(): suspend (Receipt) -> String?

/** Trazos de la firma, en coordenadas del recuadro, a PNG negro sobre blanco. */
expect fun signaturePng(strokes: List<List<Pair<Float, Float>>>, width: Int, height: Int): ByteArray

/** Código QR de [text] como PNG cuadrado, negro sobre blanco. */
expect fun qrPng(text: String): ByteArray
