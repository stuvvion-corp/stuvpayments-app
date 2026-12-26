# stuvpayments-app

App de STUVVION PAYMENTS en Kotlin Multiplatform con Compose. Usa la API de [stuvpayments-api](https://github.com/stuvvion-corp/stuvpayments-api). Se compila para escritorio (macOS, Windows y Linux), Android, iOS y web.

| Módulo | Contenido |
|---|---|
| `sharedLogic` | Sesión, API y modelos |
| `sharedUI` | Pantallas, firma e impresión |
| `desktopApp` | Ventana, almacenamiento cifrado e instaladores |
| `webApp` | La app en el navegador (Kotlin/Wasm) |
| `iosApp` | Proyecto de Xcode para iPhone y iPad |
| `androidApp` | Actividad, almacenamiento cifrado y huella en Android |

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

## Android

Requiere Android 10 o superior y el SDK de Android (plataforma 37).

```
./gradlew :androidApp:assembleDebug -Pstuvvion.env=prod      # .apk para instalar a mano
./gradlew :androidApp:bundleRelease -Pstuvvion.env=prod      # .aab para Google Play
```

En GitHub Actions el job `android` deja los dos como archivos de la ejecución. Para que el `.aab` salga firmado crea los secretos `ANDROID_KEYSTORE` (el archivo .jks en base64), `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` y `ANDROID_KEY_PASSWORD`. Guarda la clave en un lugar seguro: sin ella no se puede actualizar la app publicada.

La sesión se cifra con el almacén de claves del teléfono, la impresión usa el servicio de Android y en producción no se permiten capturas de pantalla. Todavía no se ha probado en un teléfono.

## iOS

Requiere un Mac con Xcode y [XcodeGen](https://github.com/yonaskolb/XcodeGen). iOS 15 o superior.

```
cd iosApp && xcodegen && open iosApp.xcodeproj
```

La sesión se guarda en el Llavero, el bloqueo usa Face ID o Touch ID y la impresión usa AirPrint. El job `ios` de Actions solo comprueba que compila para el simulador. Instalarla en un iPhone o publicarla necesita la cuenta de desarrollador de Apple. Todavía no se ha probado en un equipo.

## Web

Vive en su propio dominio (`cobros.stuvvion.com`) y en su propio contenedor, como StuvGraph Studio. Llama a Management y a la API desde el navegador, así que los dos deben admitir ese origen en CORS.

```
./gradlew :webApp:wasmJsBrowserDevelopmentRun                     # http://localhost:3000 (Management en :8080 y la API en :8084, con CORS a :3000)
./gradlew :webApp:wasmJsBrowserDistribution -Pstuvvion.env=prod   # archivos en webApp/build/dist/wasmJs/productionExecutable
```

Una etiqueta `vX.Y.Z` la publica (`.github/workflows/deploy.yml`): imagen `stuvvion/stuvpayments-web` en ECR y `deploy.sh stuvpayments-web`. Sin Actions: `ops/release.sh stuvpayments-web X.Y.Z` en stuvvion-infra.

La sesión dura lo que la pestaña y no hay entrada con huella. Se necesita un navegador reciente (Chrome o Edge 119, Firefox 120, Safari 18.2).

## Entrar con huella

Se activa en Ajustes, es opcional y vale para ese equipo. La comprueba el sistema (Touch ID o Windows Hello, que también admite rostro o PIN); la app solo recibe sí o no. Bloquea al abrir y tras 10 minutos sin uso, y siempre se puede entrar con la contraseña.

- **macOS:** un programa auxiliar en Swift (`desktopApp/src/main/swift`) que se compila al crear el `.dmg`. Necesita las herramientas de Xcode (`xcode-select --install`). Con `:desktopApp:run` también funciona en un Mac.
- **Windows:** la API de Windows Hello a través de PowerShell.

## Impresión

Se usa el diálogo de impresión del sistema: aparece cualquier impresora instalada en el equipo, y el comprobante se adapta al ancho del papel (térmico de 58 y 80 mm, u hoja). Una impresora sin controlador para ese sistema no aparece.

## Permisos

El propietario de la organización ve todo. Un operador crea cobros, pero solo registra pagos en caja si el propietario se lo permite en Accesos. Quien está en solo consulta no cambia nada. Facturación automática, conexiones, alertas, plazo de reclamos y eliminación de datos personales son solo del propietario. El servidor comprueba cada permiso; la app solo oculta lo que no corresponde.
