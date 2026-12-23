// Pide la huella con Touch ID. Sin argumentos solo comprueba si está disponible. Termina en 0 si la respuesta es sí.
import Foundation
import LocalAuthentication

let context = LAContext()
context.localizedFallbackTitle = "" // la alternativa es la contraseña de STUVVION, no la del Mac
var error: NSError?
guard context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &error) else { exit(1) }
guard CommandLine.arguments.count > 1 else { exit(0) }
context.evaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, localizedReason: CommandLine.arguments[1]) { verified, _ in exit(verified ? 0 : 1) }
dispatchMain()
