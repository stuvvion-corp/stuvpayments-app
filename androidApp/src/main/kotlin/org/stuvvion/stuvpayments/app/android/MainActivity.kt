package org.stuvvion.stuvpayments.app.android

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.stuvvion.stuvpayments.app.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // En producción, ni capturas ni vista previa en el selector de apps: hay datos personales y cobros.
        if (BuildConfig.ENVIRONMENT == "prod") window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val container = (application as PaymentsApp).container(this)
        setContent { App(container) }
    }
}
