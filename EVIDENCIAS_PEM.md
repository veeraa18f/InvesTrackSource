# Evidencias y guion de defensa de InvestTrack

## Qué debe mostrar cada plataforma

| Prueba | Preparación y acción | Resultado esperado |
| --- | --- | --- |
| Consulta del mercado real | Con conexión, buscar Apple por nombre y AAPL por símbolo y abrir la ficha. | La ficha muestra precio, USD, fecha y estado de la consulta. Con cuenta local, el favorito permanece al reabrir. |
| Compra controlada | Con cartera nueva y modo avión, abrir Mercado → Ejercicio sin Internet y comprar 0,25 de PEM Lab a 200 USD. | Previsualización de 50,00 USD y saldo de 950,00 USD. Una compra que supera el saldo queda bloqueada. |
| Venta y regla límite | Simular la subida a 220 USD, probar una venta de 1 y otra de 0,000001, después vender 0,10. | Las dos primeras se rechazan. La venta válida ingresa 22,00 USD y deja 972,00 USD de saldo. |
| Resultado y persistencia | Abrir Cartera, editar o añadir una nota, cerrar y reabrir en modo avión. | 0,15 acciones, coste pendiente de 30,00 USD, posición valorada en 33,00 USD, resultado realizado de +2,00 USD, no realizado de +3,00 USD y patrimonio de 1.005,00 USD. El historial y la nota persisten. |
| Tiempo de respuesta y caché | Abrir primero una ficha de mercado con cotización válida. Cortar la conexión, reabrir y recuperarla. | Se conserva el precio fechado. Al recuperar el acceso se puede reintentar sin perder el dato anterior. |
| Permiso del dispositivo | Abrir Mapa, solicitar Mi ubicación y elegir denegar. Repetir con una ubicación simulada concedida. | El rechazo conserva la búsqueda manual. La ubicación concedida centra la vista cuando hay una posición disponible. |
| Usabilidad | Repetir búsqueda, operación y nota en dos tamaños por sistema, con texto ampliado y con TalkBack o VoiceOver. | Los controles tienen etiqueta, los formularios se pueden recorrer y los errores se distinguen mediante texto. |

Los dos precios de PEM Lab son ficticios y comparten el símbolo PEM-LAB en ambos proyectos. Visita AAPL para comprobar Twelve Data. Ante una cuota agotada o un problema en la red del aula, el ejercicio permite demostrar la cartera en modo avión. Se puede repetir desde cero en otro simulador o en una instalación nueva preparada para pruebas.

## Resultado de la revisión

- Android, compilado desde el código fuente con JDK 17 y SDK 34. Gradle completó assembleDebug y testDebugUnitTest con **58 pruebas correctas de 58** en 7 clases. La suite incluye la migración de Room, la recuperación con código y el caso de cartera compartido.
- Android, Pixel 7 emulado y Android 13. Recorrido PEM Lab completo en modo avión. Se comprobaron los importes, el rechazo de la venta redondeada a cero y la reapertura con la nota. Con la pantalla reducida y texto al 130 %, se verificaron la cartera y la entrada al ejercicio.
- Android, el servicio regional de Overpass devolvió 74 resultados en Las Palmas con el filtro Cajeros durante la comprobación en el emulador.
- iOS, según el informe de Xcode incorporado a la memoria, el 13/12/2026 se ejecutaron **10 pruebas XCTest y pasaron las 10** en un iPhone 18 Pro simulado con iOS 27.0. En iOS 27.2, la sesión de pruebas se cerró antes de conectar con Xcode.
- La memoria reúne las capturas de Android e iOS, incluidas las de PEM Lab, el permiso de ubicación y la reapertura sin conexión.

En cada comprobación pendiente apunta fecha, modelo y versión del dispositivo, idioma, resultado esperado, resultado observado y archivo de evidencia.

## Decisiones para explicar en la defensa

1. **Datos reproducibles.** PEM Lab reutiliza la ficha, el guardado y la cartera. El símbolo se excluye de las consultas al proveedor y sus precios locales permanecen separados de los símbolos del mercado.
2. **Recuperación local de Android.** Room conserva el identificador de las cuentas existentes y cambia el valor guardado a un hash con sal. El código de recuperación se muestra al registrarse o al generarlo con la sesión iniciada. Se verifica el código antes de cambiar la contraseña. Las cuentas migradas conservan el acceso con su contraseña y pueden generar el código desde Perfil.
3. **Regla de redondeo compartida.** Se rechaza una compra o una venta si el importe a céntimos es cero. El coste imputado de la venta parcial permite comprobar por separado el resultado realizado y el no realizado.

Esta revisión del código y del guion se hizo con asistencia de Codex. Las tres decisiones anteriores se pueden seguir desde el código hasta las pruebas. Completa la declaración de la memoria con las herramientas y comprobaciones del desarrollo anterior.

## Referencias

- Android Developers. Algoritmos disponibles para SecretKeyFactory. https://developer.android.com/reference/javax/crypto/SecretKeyFactory
- OWASP. Guía de almacenamiento de contraseñas. https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html
- Twelve Data. Contrato de la cotización. https://twelvedata.com/docs/market-data/quote
