package org.stuvvion.stuvpayments.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Tarjetas en una columna, o en dos cuando hay al menos [twoFrom] de ancho; cada tarjeta va a la columna más corta. */
@Composable
fun CardColumns(modifier: Modifier = Modifier, twoFrom: Dp = 680.dp, gap: Dp = 12.dp, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val columns = if (constraints.maxWidth >= twoFrom.roundToPx()) 2 else 1
        val space = gap.roundToPx()
        val width = (constraints.maxWidth - space * (columns - 1)) / columns
        val heights = IntArray(columns)
        val placed = measurables.map { m ->
            val column = heights.indices.minBy { heights[it] }
            val p = m.measure(Constraints.fixedWidth(width))
            val y = heights[column]
            heights[column] = y + p.height + space
            Triple(p, column * (width + space), y)
        }
        layout(constraints.maxWidth, (heights.max() - space).coerceAtLeast(0)) { placed.forEach { (p, x, y) -> p.placeRelative(x, y) } }
    }
}
