# InvestTrack para iOS

Aplicación nativa en SwiftUI para iPhone y iPad con iOS 17 o posterior. Este repositorio reúne el código de iOS y Android. Las dos versiones comparten el ejercicio PEM Lab y los resultados esperados.

## Ejercicio reproducible sin Internet

1. Empieza con una instalación limpia o un simulador nuevo. Entra como invitado y activa el modo avión.
2. En **Mercado**, abre **Ejercicio sin Internet**. PEM Lab muestra la primera cotización ficticia de **200 USD**.
3. Compra **0,25** acciones con una nota. El importe es **50 USD** y el saldo queda en **950 USD**.
4. Simula la subida a **220 USD** en la ficha. Intenta vender **1** acción y después **0,000001**. Ambas solicitudes se rechazan.
5. Vende **0,10**. En **Cartera**, confirma **972 USD** de saldo, **0,15** acciones, **2 USD** realizados y **3 USD** no realizados.
6. Escribe o edita una nota de una operación. Cierra y abre de nuevo con el modo avión. Comprueba el historial, la nota y el precio de **220 USD**.

PEM-LAB tiene su propio símbolo y almacena dos precios ficticios fechados. La subida se conserva localmente. Para repetir el recorrido desde los 1.000 USD y el primer precio, usa otra instalación de pruebas. AAPL sigue disponible para la demostración del proveedor real. Consulta [EVIDENCIAS_PEM.md](../EVIDENCIAS_PEM.md) para probar la API, la ubicación y la accesibilidad.

## Abrir el proyecto

1. Clona el repositorio en un Mac y abre `ios/InvestTrack.xcodeproj` con Xcode.
2. Selecciona el esquema **InvestTrack**, elige un simulador de iPhone con iOS 17 o posterior y pulsa **Run** (⌘R).
3. Para ejecutarlo en un iPhone, conecta el dispositivo y selecciona tu equipo de desarrollo en **Signing & Capabilities**.
4. Ejecuta las pruebas desde **Product → Test** (⌘U).

## Recorrido por la aplicación

1. **Acceso.** Prueba el modo invitado o crea una cuenta local. Al registrarte, guarda el código de recuperación que se muestra una vez. Para restablecer la contraseña se usa ese código y el correo de la cuenta.
2. **Mercado.** Abre Apple para probar la demo. Para consultar más acciones estadounidenses, introduce tu clave de Twelve Data en **Mercado → Datos**. Prueba búsquedas por símbolo o nombre como `ASTS` y `SoFi Technologies`. Las fichas de activos del mercado solicitan una actualización aproximadamente cada minuto en primer plano, sujeta a la cuota y los datos del proveedor.
3. **Cartera.** Compra una fracción con el saldo ficticio de 1.000 USD. Comprueba el saldo restante, el historial y la edición de notas. Vende una parte y revisa el resultado realizado.
4. **Favoritos.** En una sesión registrada, añade una acción desde su ficha y comprueba su precio desde la pestaña **Favoritos**.
5. **Mapa.** Busca Las Palmas de Gran Canaria, mueve o acerca el mapa y pulsa **Buscar en esta zona**. Cambia entre **Todos**, **Cajeros**, **Cripto** y **Cambio**, y toca un marcador. MapKit dibuja el mapa base. Los puntos proceden de OpenStreetMap mediante Overpass. El permiso de ubicación se solicita al pulsar **Mi ubicación**.
6. **Sin conexión.** Abre primero una acción con precio disponible. Desactiva la conexión, comprueba el aviso y la última cotización guardada, y vuelve a conectarte para ver cómo se reanuda la consulta.
7. **Perfil.** Cambia el nombre, el teléfono, el avatar, el tema y el idioma. Puedes comprobar que otra cuenta local tiene una cartera y unos favoritos propios.

## Archivos principales

| Archivo | Responsabilidad |
|---|---|
| `InvestTrack/InvestTrackApp.swift` | Navegación, estilo, mercado, favoritos y cartera simulada |
| `InvestTrack/MarketData.swift` | Modelos SwiftData, catálogo bursátil, Twelve Data, caché y conectividad |
| `InvestTrack/NearbyView.swift` | MapKit, ubicación, búsqueda por ciudad y consulta de puntos a Overpass |
| `InvestTrack/ProfileView.swift` | Acceso, registro, recuperación y preferencias |
| `InvestTrack/TradeRules.swift` | Validación de saldo, número de acciones y redondeo de operaciones |

Las cuentas y los datos de cartera se guardan en iOS. La clave de Twelve Data se configura en el llavero del dispositivo. El proyecto incluye los directorios bursátiles iniciales de Android.

## Guía del código para la defensa

| Qué quieres enseñar | Dónde está en Xcode |
|---|---|
| Arranque, cinco pestañas y configuración general | [InvestTrackApp.swift](InvestTrack/InvestTrackApp.swift) → `InvestTrackApp` monta las vistas, aplica tema e idioma y abre el contenedor SwiftData. |
| Inicio de sesión, registro, invitado y recuperación | [ProfileView.swift](InvestTrack/ProfileView.swift) → `AccessView` y `AccountForm` muestran los formularios. `LocalSession` valida y guarda la cuenta. |
| Avatar, tema e idioma | [ProfileView.swift](InvestTrack/ProfileView.swift) → `EditProfile`, `Avatar` y `ProfileView`. Las traducciones viven en [Localizable.xcstrings](InvestTrack/Localizable.xcstrings) y las imágenes en `Assets.xcassets`. |
| Catálogo, búsqueda y ficha de una acción | [MarketData.swift](InvestTrack/MarketData.swift) → `StockCatalog` carga y busca en el catálogo. [InvestTrackApp.swift](InvestTrack/InvestTrackApp.swift) → `MarketView` muestra el listado y `MarketDetail` muestra precio, hora y acciones disponibles. |
| Twelve Data y modo sin conexión | [MarketData.swift](InvestTrack/MarketData.swift) → `QuoteService` consulta al proveedor, `MarketUpdates` controla la conexión y guarda las cotizaciones válidas y `LiveQuotes` actualiza las listas visibles. `MarketDetail` tiene su propio ciclo de actualización. |
| Compra, venta, cartera y notas | [TradeRules.swift](InvestTrack/TradeRules.swift) valida la cantidad y el saldo. `Ledger`, en [MarketData.swift](InvestTrack/MarketData.swift), calcula el saldo y las posiciones. `TradeForm`, `PortfolioView` y `NoteForm`, en [InvestTrackApp.swift](InvestTrack/InvestTrackApp.swift), guardan y muestran los movimientos. |
| Favoritos | [InvestTrackApp.swift](InvestTrack/InvestTrackApp.swift) → `MarketDetail.toggleFavorite()` añade o quita el favorito y `FavoritesView` muestra los de la cuenta activa. |
| Mapa y ubicación | [NearbyView.swift](InvestTrack/NearbyView.swift) → `NearbyView` muestra MapKit y los filtros, `NearbyPlaces` consulta Overpass, `MapBounds` valida el área y `DeviceLocation` gestiona el permiso de ubicación. |
| Pruebas | [InvestTrackTests.swift](InvestTrackTests/InvestTrackTests.swift) cubre reglas de cartera, ejercicio PEM Lab, búsqueda, validación de cotizaciones y procesamiento del mapa. |

## Dónde se guardan los datos

| Dato | Almacenamiento y duración |
|---|---|
| Compras, ventas y notas | `LocalTrade` en **SwiftData**. Las operaciones quedan en disco y se identifican por cuenta. El saldo inicial es de **1.000 USD ficticios**. El saldo, las posiciones y el resultado realizado se recalculan a partir de las operaciones. El modo invitado usa el historial local con propietario vacío. |
| Favoritos | `FavoriteStock` en **SwiftData**, asociado a la cuenta. Permanece al cerrar la app. Guardar favoritos requiere iniciar sesión. |
| Última cotización | `CachedQuote` en **SwiftData**. Es una caché persistente y compartida entre sesiones con el último precio válido y la hora por símbolo. Sigue disponible después de cerrar la app y cuando se pierde la conexión. |
| Perfil, contraseña y recuperación | **Llavero**, servicio `InvestTrack.Profiles`. La entrada se identifica por el correo y contiene el perfil y los hashes SHA‑256 de la contraseña y del código, calculados con el UUID de la cuenta como sal. El avatar es un índice que apunta a una imagen incluida en la app. |
| Clave de Twelve Data | **Llavero**, servicio `InvestTrack.TwelveData`, cuenta `apiKey`. Se configura en **Mercado → Datos** y se utiliza para las consultas de la instalación. |
| Sesión, tema, idioma y contador de consultas | **UserDefaults**. `activeProfile` recuerda el correo o el estado de invitado. `appearance` y `appLanguage` usan `@AppStorage`. `marketDay` y `marketCount` registran el consumo diario local. |
| Puntos del mapa | **Memoria RAM**. `NearbyPlaces.recent` conserva hasta doce áreas y reutiliza una respuesta si tiene menos de cinco minutos. Esta caché propia se pierde al terminar el proceso de la app. |
| Ubicación | **Memoria RAM**. `DeviceLocation` mantiene la última posición recibida durante el uso de esa vista. iOS gestiona el permiso de ubicación. |
| Catálogo inicial | Los archivos [nasdaqlisted.txt](Resources/nasdaqlisted.txt) y [otherlisted.txt](Resources/otherlisted.txt) se incluyen como recursos de solo lectura y se cargan en memoria. |

En el simulador, el almacén de SwiftData se encuentra en `Library/Application Support/default.store` dentro del contenedor privado de InvestTrack. SQLite puede crear los archivos auxiliares `default.store-wal` y `default.store-shm`. UserDefaults usa `Library/Preferences/com.investtrack.pem.plist`. Las cuentas y la clave pertenecen al llavero de esa instalación.

## Abrir la copia del pendrive

1. Copia el ZIP al Mac y descomprímelo.
2. Abre `InvestTrack-iOS/InvestTrack.xcodeproj` y selecciona el esquema compartido **InvestTrack**.
3. Elige un simulador de iPhone con iOS 17 o posterior y ejecuta la app con **⌘R**. Usa **⌘U** para ejecutar los tests.
4. Si estrenas simulador, puedes probar **AAPL** en modo demo. Para usar otros símbolos, configura tu clave en **Mercado → Datos**.

El ZIP contiene el proyecto, su código, los recursos, las pruebas y esta guía. Los datos de la instalación actual, incluidas las cuentas, las cotizaciones en caché y la clave de Twelve Data, se guardan fuera del proyecto.

Para automatizar la comprobación en un Mac, usa el esquema compartido y especifica un simulador iPhone instalado. Product → Test y el comando xcodebuild test ejecutan los mismos casos de XCTest. El resultado de ejecución de esta versión debe registrarse en el Mac.
