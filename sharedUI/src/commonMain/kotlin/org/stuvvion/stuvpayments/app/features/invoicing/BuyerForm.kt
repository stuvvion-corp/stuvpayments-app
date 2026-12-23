package org.stuvvion.stuvpayments.app.features.invoicing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import org.stuvvion.stuvpayments.app.features.payments.Buyer
import org.stuvvion.stuvpayments.app.ui.Field

/** Datos de quien recibe la factura. El dígito verificador lo comprueba el servidor. */
@Stable
class BuyerState(initial: Buyer?, name: String = "") {
    var type by mutableStateOf(initial?.idType ?: "CEDULA")
    var number by mutableStateOf(initial?.idNumber.orEmpty())
    var name by mutableStateOf(initial?.name ?: name)
    var address by mutableStateOf(initial?.address.orEmpty())

    val numberOk get() = number.trim().let { n ->
        when (type) { "CEDULA" -> n.length == 10 && n.all { it.isDigit() }; "RUC" -> n.length == 13 && n.all { it.isDigit() }; else -> n.length in 3..20 }
    }
    /** null si falta algo. */
    val value get() = if (numberOk && name.isNotBlank()) Buyer(type, number.trim(), name.trim(), address.trim().ifEmpty { null }) else null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuyerFields(s: BuyerState) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((type, label) in listOf("CEDULA" to "Cédula", "RUC" to "RUC", "PASSPORT" to "Pasaporte", "FOREIGN" to "Del exterior")) FilterChip(s.type == type, { s.type = type }, { Text(label) })
    }
    Field("Número de identificación", s.number, { s.number = it }, error = if (s.numberOk) null else when (s.type) { "CEDULA" -> "Son 10 dígitos"; "RUC" -> "Son 13 dígitos"; else -> "De 3 a 20 letras o números" })
    Field("Nombre o razón social", s.name, { s.name = it })
    Field("Dirección (opcional)", s.address, { s.address = it })
}
