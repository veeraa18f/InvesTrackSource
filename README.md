# InvestTrack

Simulador educativo de inversión con una cartera ficticia de 1.000 USD. Los casos principales son buscar y consultar una acción, simular una compra o venta y revisar la cartera y sus notas.

## Android

Abre esta carpeta en Android Studio, con JDK 17 y el SDK de Android 34. Selecciona la configuración `app` y un dispositivo con Android 7.0 o posterior. Desde la raíz también puedes compilar y ejecutar las pruebas con:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Inicia la aplicación desde el dispositivo. Para demostrar favoritos y conservar las operaciones en un perfil, registra una cuenta local con un correo de prueba del dominio `example.com`. Los formularios de Mercado, detalle y Cartera usan Kotlin y Jetpack Compose. La navegación, el mapa y otras pantallas conservan componentes Java/XML. Room guarda la cartera y los datos de cada perfil en este dispositivo.

## iOS

Copia el proyecto a un Mac y abre `ios/InvestTrack.xcodeproj` con Xcode compatible con iOS 17 o posterior. Selecciona el esquema **InvestTrack**, un simulador iPhone y pulsa **Run**. Usa **Product → Test** para ejecutar las pruebas de `InvestTrackTests`. La compilación, ejecución y validación de iOS requieren Xcode y quedan pendientes desde el equipo Windows.

La app de iOS usa SwiftUI, SwiftData, URLSession, Keychain, Core Location y MapKit. La cartera se guarda en el dispositivo y se abre directamente en un perfil local.

## Datos de demostración

1. En **Mercado**, abre **Apple (AAPL)** con conexión. La clave pública de demostración de Twelve Data está limitada a Apple. Comprueba el precio, la moneda y la fecha.
2. Prueba a comprar 0,25 acciones con una nota. Confirma la cantidad, el importe y el saldo. Intenta también comprar por encima del saldo y vender más de lo que posees.
3. En **Cartera**, revisa las posiciones, la valoración y el historial. Edita una nota y vuelve a abrir la app. Prueba la consulta y la edición del historial sin conexión.
4. En **Mapa**, pulsa **Mi ubicación**. Verifica la concesión del permiso con una ubicación simulada y la alternativa de mover el mapa o buscar manualmente cuando se deniega.
5. En Android, desactiva Internet en la ficha de una acción y comprueba el aviso y la fecha del último precio guardado. Vuelve a activar Internet para verificar que se reanudan las consultas. Si Twelve Data falla con Internet disponible, usa **Reintentar cotizaciones**. Una acción sin precio disponible mantiene deshabilitada la operación.

## Contrato de cotizaciones

Ambas plataformas usan `GET https://api.twelvedata.com/quote` con `symbol`, `interval=1min` y `country=United States`. La autenticación se envía en `Authorization: apikey …`. El modelo de precio utiliza `symbol`, `currency`, `close` y `timestamp`. Se acepta una cotización en USD para el símbolo solicitado y se conserva la última guardada si falla una actualización. La clave personal se introduce en **Mercado → Datos** y se guarda en Android Keystore o Keychain.

Los recursos del directorio de acciones proceden de Nasdaq Trader. Android añade Leaflet y datos de OpenStreetMap mediante Overpass. iOS usa la búsqueda de MapKit. El perfil TLS opcional de `.local/` es exclusivo del emulador de desarrollo configurado en Windows y se ignora en el repositorio.
