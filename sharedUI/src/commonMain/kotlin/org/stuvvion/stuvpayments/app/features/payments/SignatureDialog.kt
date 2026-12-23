package org.stuvvion.stuvpayments.app.features.payments

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.io.encoding.Base64
import org.stuvvion.stuvpayments.app.platform.signaturePng
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.FormDialog
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader

/** Firma con ratón, panel táctil, lápiz o pantalla táctil. El texto lo da el servidor y se guarda junto a la firma. */
@Composable
fun SignatureDialog(api: PaymentsApi, obligationId: String, onClose: (saved: Boolean) -> Unit) {
    val statement = rememberLoader(obligationId) { api.statement(obligationId) }
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var name by remember { mutableStateOf("") }
    var document by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val drawn = strokes.sumOf { it.size } >= 10
    FormDialog("Firma del cliente", "Guardar firma", statement.data != null && drawn && name.trim().length >= 3 && document.trim().length >= 5, { onClose(saved) }, submit = {
        val png = signaturePng(strokes.map { s -> s.map { it.x to it.y } }, size.width, size.height)
        api.sign(obligationId, SignatureRequest(name.trim(), document.trim(), statement.data!!.statement, Base64.Default.encode(png))).errorOrNull().also { saved = it == null }
    }) {
        StateBox(statement.loading, statement.error, onRetry = { statement.reload() }) { Text(statement.data?.statement.orEmpty()) }
        Field("Nombre de quien firma", name, { name = it })
        Field("Cédula, RUC o pasaporte", document, { document = it })
        Text("Firma aquí", style = MaterialTheme.typography.bodySmall)
        Canvas(
            Modifier.fillMaxWidth().height(180.dp).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outline).testTag("signature").onSizeChanged { size = it }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        strokes.add(listOf(down.position))
                        drag(down.id) { change -> change.consume(); strokes[strokes.lastIndex] = strokes.last() + change.position }
                    }
                },
        ) {
            for (s in strokes) {
                val path = Path().apply { s.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
                drawPath(path, Color.Black, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        TextButton(enabled = strokes.isNotEmpty(), onClick = { strokes.clear() }) { Text("Borrar trazo") }
    }
}
