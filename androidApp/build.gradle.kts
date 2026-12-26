plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

// Mismas propiedades que el escritorio: -Pstuvvion.env=dev|qa|prod, -Pstuvvion.<env>.authBaseUrl y -Pstuvvion.<env>.apiBaseUrl.
val appEnv = (findProperty("stuvvion.env") as String?) ?: "dev"
// 10.0.2.2 es el equipo anfitrión visto desde el emulador.
fun envUrl(name: String, dev: String): String = (findProperty("stuvvion.$appEnv.$name") as String?) ?: if (appEnv == "dev") dev else ""

android {
    namespace = "org.stuvvion.stuvpayments.app.android"
    compileSdk = 37
    defaultConfig {
        applicationId = "org.stuvvion.payments"
        minSdk = 29
        targetSdk = 36
        versionName = (findProperty("stuvvion.versionName") as String?) ?: "1.0.0"
        versionCode = ((findProperty("stuvvion.versionCode") as String?) ?: "1").toInt()
        buildConfigField("String", "ENVIRONMENT", "\"$appEnv\"")
        buildConfigField("String", "AUTH_BASE_URL", "\"${envUrl("authBaseUrl", "http://10.0.2.2:8080")}\"")
        buildConfigField("String", "API_BASE_URL", "\"${envUrl("apiBaseUrl", "http://10.0.2.2:8084")}\"")
    }
    buildFeatures { buildConfig = true }
    // La firma de publicación sale de variables de entorno; sin ellas el paquete de publicación queda sin firmar.
    val keystore = System.getenv("ANDROID_KEYSTORE_FILE")
    if (!keystore.isNullOrBlank()) {
        signingConfigs.create("release") {
            storeFile = file(keystore)
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS")
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (!keystore.isNullOrBlank()) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":sharedUI"))
    implementation(libs.androidx.activity.compose)
}
