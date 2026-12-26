import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

// Mismas propiedades que el escritorio: -Pstuvvion.env=dev|qa|prod, -Pstuvvion.<env>.authBaseUrl y -Pstuvvion.<env>.apiBaseUrl.
// Quedan escritas en index.html; son direcciones públicas, nunca secretos. La web vive en su propio dominio y llama a las dos por CORS.
val appEnv = (findProperty("stuvvion.env") as String?) ?: "dev"
fun envUrl(name: String, dev: String): String = (findProperty("stuvvion.$appEnv.$name") as String?) ?: if (appEnv == "dev") dev else ""
val settings = mapOf("environment" to appEnv, "authBaseUrl" to envUrl("authBaseUrl", "http://localhost:8080"), "apiBaseUrl" to envUrl("apiBaseUrl", "http://localhost:8084"))

tasks.withType<Copy>().matching { it.name == "wasmJsProcessResources" }.configureEach {
    // Copia local: la caché de configuración no admite que la acción apunte al script.
    val values = HashMap(settings)
    inputs.properties(values)
    filesMatching("index.html") { expand(values) }
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "stuvpayments"
        browser {
            commonWebpackConfig {
                outputFileName = "stuvpayments.js"
                devServer = (devServer ?: org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig.DevServer()).apply { port = 3000 }
            }
        }
        binaries.executable()
    }
    sourceSets {
        wasmJsMain.dependencies {
            implementation(project(":sharedUI"))
            implementation(libs.compose.ui)
            implementation(libs.kotlinx.browser)
        }
    }
}
