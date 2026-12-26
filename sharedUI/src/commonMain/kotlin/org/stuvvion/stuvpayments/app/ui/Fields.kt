package org.stuvvion.stuvpayments.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation

/** Campo de una línea. [error] solo se muestra cuando ya hay algo escrito. */
@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, error: String? = null, hint: String? = null, secret: Boolean = false) {
    val problem = error?.takeIf { value.isNotEmpty() }
    // En la web, lo tecleado justo después del tabulador aún llega al campo anterior: se descarta para que una contraseña no quede a la vista.
    var focused by remember { mutableStateOf(false) }
    OutlinedTextField(
        value, { if (focused) onChange(it) }, modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus }, label = { Text(label) }, singleLine = true, isError = problem != null,
        supportingText = (problem ?: hint)?.let { { Text(it) } }, visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
    )
}
