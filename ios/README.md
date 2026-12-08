# InvestTrack para iOS

Aplicación nativa en SwiftUI para iPhone y iPad con iOS 17 o posterior. El código de Android del ZIP sirve de referencia para las funciones, la navegación y los recursos visuales.

## Abrir el proyecto

1. Descomprime el ZIP en un Mac y abre `InvestTrack.xcodeproj` con Xcode.
2. Selecciona el esquema **InvestTrack**, elige un simulador de iPhone con iOS 17 o posterior y pulsa **Run** (⌘R).
3. Para ejecutarlo en un iPhone, conecta el dispositivo y selecciona tu equipo de desarrollo en **Signing & Capabilities**.
4. Ejecuta las pruebas desde **Product → Test** (⌘U).

## Recorrido por la aplicación

1. **Acceso.** Prueba el modo invitado o crea una cuenta local. Al registrarte, guarda el código de recuperación que se muestra una vez. Para restablecer la contraseña se usa ese código y el correo de la cuenta.
2. **Mercado.** Abre Apple para probar la demo. Para consultar más acciones estadounidenses, introduce tu clave de Twelve Data en **Mercado → Datos**. Prueba búsquedas por símbolo o nombre como `ASTS` y `SoFi Technologies`. Las fichas solicitan una actualización aproximadamente cada minuto en primer plano, sujeta a la cuota y los datos del proveedor.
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
