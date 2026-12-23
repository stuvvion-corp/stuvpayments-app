package org.stuvvion.stuvpayments.app.desktop

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.stuvvion.stuvpayments.app.core.lock.Biometrics
import org.stuvvion.stuvpayments.app.core.lock.NoBiometrics

/** Touch ID en macOS y Windows Hello en Windows (que también admite rostro o PIN). */
fun desktopBiometrics(): Biometrics {
    val os = System.getProperty("os.name").lowercase()
    if (os.startsWith("windows")) return CommandBiometrics("Windows Hello", powershell(windowsCheck())) { powershell(windowsVerify(it)) }
    val helper = System.getProperty("compose.application.resources.dir")?.let { Path.of(it, "stuvvion-touchid") }
    if (!os.startsWith("mac") || helper == null || !Files.isExecutable(helper)) return NoBiometrics
    return CommandBiometrics("Touch ID", listOf(helper.toString())) { listOf(helper.toString(), it) }
}

/** Pregunta al sistema con un programa auxiliar: termina en 0 solo si la persona se identificó. Cualquier otro resultado, error o espera excesiva es un no. */
internal class CommandBiometrics(override val name: String, private val check: List<String>, private val request: (String) -> List<String>) : Biometrics {
    override suspend fun available() = run(check, 20)
    override suspend fun verify(reason: String) = run(request(reason), 120)

    private suspend fun run(command: List<String>, seconds: Long): Boolean = runInterruptible(Dispatchers.IO) {
        val process = try {
            ProcessBuilder(command).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        } catch (_: IOException) {
            return@runInterruptible false
        }
        try { process.waitFor(seconds, TimeUnit.SECONDS) && process.exitValue() == 0 } finally { process.destroyForcibly() }
    }
}

/** Con la ruta completa: un programa llamado igual en otra carpeta no puede ocupar su lugar. */
private fun powershell(script: String): List<String> = listOf(
    (System.getenv("SystemRoot") ?: """C:\Windows""") + """\System32\WindowsPowerShell\v1.0\powershell.exe""", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
    "-EncodedCommand", Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE)),
)

/** API de Windows: https://learn.microsoft.com/uwp/api/windows.security.credentials.ui.userconsentverifier */
private fun windowsScript(resultType: String, call: String, yes: String): String = """
    @ErrorActionPreference = 'Stop'
    Add-Type -AssemblyName System.Runtime.WindowsRuntime
    @verifier = [Windows.Security.Credentials.UI.UserConsentVerifier, Windows.Security.Credentials.UI, ContentType = WindowsRuntime]
    @type = [Windows.Security.Credentials.UI.$resultType, Windows.Security.Credentials.UI, ContentType = WindowsRuntime]
    foreach (@m in [System.WindowsRuntimeSystemExtensions].GetMethods()) {
        if (@m.Name -eq 'AsTask' -and @m.GetParameters().Count -eq 1 -and @m.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1') { @asTask = @m }
    }
    @task = @asTask.MakeGenericMethod(@type).Invoke(@null, (, @verifier::$call))
    @task.Wait()
    if (@task.Result -eq '$yes') { exit 0 } else { exit 1 }
""".replace('@', '$')

internal fun windowsCheck() = windowsScript("UserConsentVerifierAvailability", "CheckAvailabilityAsync()", "Available")
internal fun windowsVerify(reason: String) = windowsScript("UserConsentVerificationResult", "RequestVerificationAsync('${reason.replace("'", "''")}')", "Verified")
