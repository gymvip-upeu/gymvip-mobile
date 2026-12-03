# APK móvil y web sobre Azure

> Ficha histórica de la verificación 1.1.17. La versión actual es 1.1.19 (21), con [selector de sedes y constancia PDF](SEDES_Y_CONSTANCIA_PDF.md), además del [carrito y catálogo sin conexión](CARRITO_OFFLINE.md). El script genera `GYM-VIP-1.1.19-Azure.apk`.

Fecha: 2 de diciembre de 2026. Rama: `JorgeQuispe/apk-final-web-azure`.

## Paquete

- Versión Android 1.1.17, código 19, aplicación `com.gymvip.mobile.demo`.
- Instalación directa con la firma debug de esta computadora; no es un paquete de publicación en Play Store.
- Backend: `https://gymvip-api-pilot.salmonwave-b60d55e2.westus.azurecontainerapps.io`.
- Web comprobada: `https://gymvip-frontend.vercel.app` usa ese mismo backend en su bundle desplegado.
- Base móvil: `76ccd04`, conserva pantallas personales, bitácora, biblioteca de ejercicios, rutinas y personal.
- Compatibilidad de pedidos incorporada desde `develop` móvil `5857b65`; contratos comparados con backend `fa1e505`.

## Catálogo y pedidos

El móvil consulta `GET /api/v1/catalog/products` con páginas de 50. Esa ruta calcula disponibilidad según existencias, publicación y sede, y devuelve los precios promocionales que resuelve el backend. Solo una respuesta 404 permite recurrir a las rutas antiguas de suplementos/promociones; un 401 o 403 nunca activa ese fallback.

El carrito utiliza GET/PUT/DELETE `/api/v1/member-app/cart`. Confirmar crea un pedido mediante `/api/v1/member-app/orders/checkout` o `/checkout-digital`. La bandeja web consulta `/api/v1/admin/orders`. Las operaciones se identifican por cuenta y origen del servidor, y los intentos digitales conservan su identificador para evitar duplicarlos tras un reinicio. Los pagos continúan pendientes hasta confirmación del servidor.

Quitar un producto del carrito cambia la selección privada del socio. No elimina el producto del catálogo ni genera un pedido. Cancelar un pedido confirmado modifica su estado; la web puede consultarlo al actualizar su bandeja o historial. No existe una promesa de actualización instantánea por WebSocket. El aislamiento por empresa y sede se conserva.

## Condición de acceso comprobada

Azure respondió `UP`. La cuenta administrativa antigua usada en la web autentica, pero `auth/me` devuelve empresa y sede nulas. Las rutas de miembros, pedidos y catálogo responden 403 para esa cuenta. Se requiere una cuenta administrativa vinculada a la empresa y una cuenta de socio activada y perteneciente al mismo ámbito. La cuenta local de socio utilizada anteriormente no autenticó en Azure.

No se cambian roles, contraseñas ni asignaciones del servidor como parte del empaquetado. No se copiaron bases locales a Azure ni se ejecutaron cobros o pedidos reales para llenar la bandeja. La verificación completa teléfono → pedido → bandeja web queda pendiente de cuentas válidas del mismo gimnasio.

## Ejercicios y datos personales

Se conserva el catálogo incluido de 1.324 ejercicios y las ocho plantillas de rutinas. Los medios de ejercicios se cargan desde el origen HTTPS ya configurado; necesitan Internet. Los registros privados de bitácora del emulador no se transfieren automáticamente a otro dispositivo. Las funciones push requieren configuración Firebase del equipo; esta compilación no incorpora credenciales nuevas.

## Reproducir

Con JDK 21 y Android SDK disponibles:

```powershell
./tools/build-online-apk.ps1
```

El script genera `GYM-VIP-1.1.17-Azure.apk` en Descargas. Para desarrollar contra otro servidor se usa la propiedad Gradle `gymvip.backendUrl`, sin alterar la dirección del paquete ya generado.

## Evidencia de esta revisión

- Suite móvil JVM: 193 pruebas, 0 fallos, 0 errores y 0 omitidas. Incluye aislamiento de sesión, contratos de pedidos, recuperación de intentos digitales y catálogo canónico con disponibilidad del servidor.
- `git diff --check`: correcto.
- Muestras del origen de medios: imagen HTTP 200 (`image/jpeg`) y GIF HTTP 200 (`image/gif`). Son muestras, no una comprobación individual de los 1.324 medios.
- La opción de servidor en preferencias identifica Azure; el APK incorpora su URL de forma explícita. Se etiqueta `GYM VIP Azure` para distinguirlo de instalaciones locales anteriores.
- Empaquetado Android completado. Firma APK v2 y v3 verificadas. Metadatos del archivo: `com.gymvip.mobile.demo`, versión `1.1.17`, código `19`, mínimo Android API 24.
- Dentro del APK se verificaron la URL de Azure, los 1.324 ejercicios y las ocho plantillas de rutinas.
- Archivo en Descargas: 46.279.626 bytes; SHA-256 `5C3A39C5C5504A03141800FB369A2B72172C0E8413BB4FE956478E63AD63D43C`.
- Instalación `adb install -r`: `Success` en Pixel 8 Pro, imagen `sdk_gphone16k_x86_64`. La actividad `com.gymvip.mobile.demo/com.gymvip.mobile.MainActivity` quedó en primer plano y no se registró un cierre de esa aplicación en el buffer de errores. No se verificó todavía en un teléfono físico ni se completó un pedido con cuentas válidas de Azure.
