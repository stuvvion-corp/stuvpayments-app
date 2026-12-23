import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":sharedUI"))
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.java.keyring)
    testImplementation(libs.kotlin.testJunit)
}

// Mismas propiedades que Android: -Pstuvvion.env=dev|qa|prod, -Pstuvvion.<env>.authBaseUrl y -Pstuvvion.<env>.apiBaseUrl.
// Quedan dentro del instalador; son URLs públicas, nunca secretos.
val appEnv = (findProperty("stuvvion.env") as String?) ?: "dev"
fun envUrl(name: String, dev: String): String = (findProperty("stuvvion.$appEnv.$name") as String?) ?: if (appEnv == "dev") dev else ""
val authUrl = envUrl("authBaseUrl", "http://localhost:8080")
val apiUrl = envUrl("apiBaseUrl", "http://localhost:8084")

// Touch ID: programa auxiliar en Swift. Solo se compila en un Mac y necesita las herramientas de línea de comandos de Xcode.
val touchIdHelper by tasks.registering(Exec::class) {
    val source = layout.projectDirectory.file("src/main/swift/stuvvion-touchid.swift")
    val output = layout.buildDirectory.file("appResources/macos/stuvvion-touchid")
    val onMac = System.getProperty("os.name").startsWith("Mac")
    onlyIf { onMac }
    inputs.file(source)
    outputs.file(output)
    commandLine("swiftc", "-O", source.asFile.path, "-o", output.get().asFile.path)
}
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(touchIdHelper) }

compose.desktop {
    application {
        mainClass = "org.stuvvion.stuvpayments.app.desktop.MainKt"
        jvmArgs("-Dstuvvion.environment=$appEnv", "-Dstuvvion.authBaseUrl=$authUrl", "-Dstuvvion.apiBaseUrl=$apiUrl")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            appResourcesRootDir.set(layout.buildDirectory.dir("appResources"))
            packageName = "STUVVION Payments"
            packageVersion = (findProperty("stuvvion.versionName") as String?) ?: "1.0.0"
            description = "STUVVION Payments"
            vendor = "STUVVION"
            // jdk.crypto.ec: TLS con curvas elípticas. Los demás que no usa la app directamente: Compose y la biblioteca del llavero
            // (se revisa con :desktopApp:suggestRuntimeModules).
            modules("java.instrument", "java.logging", "java.management", "java.naming", "java.sql", "jdk.crypto.ec", "jdk.security.auth", "jdk.unsupported")
            windows {
                iconFile.set(file("icons/icon.ico"))
                menuGroup = "STUVVION"
                shortcut = true
                dirChooser = true
                perUserInstall = true // no pide permisos de administrador
                upgradeUuid = "3f0d2c5e-6b1a-4c57-9a43-1d8f7f2b60c4" // no cambiar: así una versión nueva reemplaza a la anterior
            }
            macOS {
                iconFile.set(file("icons/icon.icns"))
                bundleID = "org.stuvvion.payments"
                // Firma y notarización: -Pcompose.desktop.mac.sign=true y -Pcompose.desktop.mac.signing.identity=…
            }
            linux { iconFile.set(file("icons/icon.png")) }
        }
    }
}
