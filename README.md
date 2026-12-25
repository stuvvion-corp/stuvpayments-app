# stuvpayments-app

App de escritorio de STUVVION PAYMENTS en Kotlin Multiplatform con Compose. Usa la API de [stuvpayments-api](https://github.com/stuvvion-corp/stuvpayments-api). Hoy se compila para escritorio (macOS, Windows y Linux).

| Módulo | Contenido |
|---|---|
| `sharedLogic` | Sesión, API y modelos |
| `sharedUI` | Pantallas, firma e impresión |
| `desktopApp` | Ventana, almacenamiento cifrado e instaladores |

## Ejecutar

```
./gradlew :desktopApp:run                       # Management en :8080 y stuvpayments en :8084
./gradlew :sharedLogic:jvmTest :sharedUI:jvmTest :desktopApp:test
```

## Crear los instaladores

El job `apps` de GitHub Actions los crea en cada PR y en `main` (o a mano: Actions › apps › Run workflow). Quedan como archivos de la ejecución. A mano, en cada sistema:

Cada uno se crea en su sistema; no se puede generar el de Windows desde un Mac. Se necesita un JDK 21 completo. Sin `-Pstuvvion.env=prod` la app apunta a `localhost`.

```
./gradlew :desktopApp:packageDmg -Pstuvvion.env=prod      # en un Mac
gradlew.bat :desktopApp:packageMsi -Pstuvvion.env=prod    # en Windows
```

El resultado queda en `desktopApp/build/compose/binaries/main/`. Para una versión nueva: `-Pstuvvion.versionName=1.0.1`.

Para repartirlos hay que firmarlos: macOS bloquea las apps descargadas sin firma y notarización de Apple (cuenta de desarrollador), y Windows muestra una advertencia si falta un certificado de firma de código. [Documentación](https://kotlinlang.org/docs/multiplatform/compose-native-distribution.html).

### Firma en GitHub Actions

Para que el instalador de macOS salga firmado y notarizado, crea estos secretos del repositorio (Settings › Secrets and variables › Actions):

| Secreto | Qué es |
|---|---|
| `MAC_CERT_P12` | El certificado "Developer ID Application" exportado como .p12, en base64 |
| `MAC_CERT_PASSWORD` | La contraseña del .p12 |
| `MAC_SIGN_IDENTITY` | El nombre del certificado |
| `APPLE_ID` | El correo de la cuenta de desarrollador |
| `APPLE_APP_PASSWORD` | Una contraseña específica de app |
| `APPLE_TEAM_ID` | El identificador del equipo |

Sin ellos sale sin firmar. Todavía no se ha probado con un certificado real. El de Windows sigue sin firmar: el paso se añade según el servicio de firma que se contrate, porque los certificados actuales ya no suelen entregarse como archivo.

## Entrar con huella

Se activa en Ajustes, es opcional y vale para ese equipo. La comprueba el sistema (Touch ID o Windows Hello, que también admite rostro o PIN); la app solo recibe sí o no. Bloquea al abrir y tras 10 minutos sin uso, y siempre se puede entrar con la contraseña.

- **macOS:** un programa auxiliar en Swift (`desktopApp/src/main/swift`) que se compila al crear el `.dmg`. Necesita las herramientas de Xcode (`xcode-select --install`). Con `:desktopApp:run` también funciona en un Mac.
- **Windows:** la API de Windows Hello a través de PowerShell.

## Impresión

Se usa el diálogo de impresión del sistema: aparece cualquier impresora instalada en el equipo, y el comprobante se adapta al ancho del papel (térmico de 58 y 80 mm, u hoja). Una impresora sin controlador para ese sistema no aparece.

## Permisos

El propietario de la organización ve todo. Un operador crea cobros, pero solo registra pagos en caja si el propietario se lo permite en Accesos. Quien está en solo consulta no cambia nada. Facturación automática, conexiones, alertas, plazo de reclamos y eliminación de datos personales son solo del propietario. El servidor comprueba cada permiso; la app solo oculta lo que no corresponde.
