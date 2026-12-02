# Carrito sin conexión — APK 1.1.18 (20)

El APK conserva Azure como backend y el identificador `com.gymvip.mobile.demo`. El archivo de instalación se genera en Descargas como `GYM-VIP-1.1.18-Azure-Offline.apk`.

## Uso

1. Iniciar sesión con una cuenta de socio del servidor y abrir el catálogo con conexión para guardar sus productos e imágenes consultadas.
2. Sin conexión, agregar productos, cambiar cantidades o quitar productos desde el carrito. La selección se guarda en SQLite y se identifica como pendiente, con precios estimados.
3. Al recuperar conexión con la aplicación abierta, se reintenta la sincronización automáticamente. También se recuperan los pendientes al volver a abrir la aplicación. Se incluye un botón para reintentar manualmente.
4. El servidor confirma precios, cantidades y existencias de la sede. Un producto sin stock, oculto o fuera del ámbito permitido continúa pendiente con un mensaje para corregir la selección. Confirmar un pedido requiere conexión, carrito sincronizado y una acción explícita del usuario.

El carrito offline no reserva existencias ni registra pedidos o pagos automáticamente. La sincronización no ejecuta un checkout. No se promete ejecución en segundo plano después de que Android haya terminado el proceso.

## Implementación

- `OfflineCartRepository`: instantánea del carrito y cola durable de intenciones por cuenta y origen del backend.
- Antes de cada PUT se persiste la cantidad absoluta que se enviará. Si se pierde una respuesta, el siguiente GET reconcilia esa cantidad antes de repetir el cambio. Esto evita convertir un reintento en otra unidad añadida.
- Las intenciones nuevas no se borran al completar una petición anterior. Las respuestas se vinculan a la sesión mediante el `OrderSessionGuard` existente.
- Un cambio concurrente de cantidad en otro dispositivo después de una respuesta incierta requiere revisión y no se sobreescribe silenciosamente.
- `CatalogRepositoryImpl` conserva la información completa del producto y hasta 100 miniaturas de hasta 512 KiB por cuenta y servidor. No se reutiliza esa caché para otra cuenta o backend, ni para ocultar un 401/403.
- `CatalogViewModel` recupera los productos guardados ante un fallo de red o de disponibilidad del servidor. La interfaz muestra que son datos guardados y reintenta al cambiar la conectividad.
- `AndroidConnectionMonitor` observa redes validadas mediante ConnectivityManager, sin depender de Firebase. Las solicitudes HTTP siguen determinando el resultado real de la sincronización.
- La migración SQLDelight `3.sqm` añade las tablas locales y eleva el esquema a versión 4. Conserva perfiles, preferencias, bitácora e intentos de pago previos. No se modifican el backend, sus permisos, sus endpoints ni las migraciones Flyway.

## Comprobaciones

- Suite JVM: 211 pruebas, sin fallos, errores ni omisiones. Incluye persistencia, reintentos con respuesta perdida, sesión cancelada, modificaciones concurrentes, aislamiento por cuenta/servidor, rechazo por stock, precios recibidos del servidor, caché de imágenes y migración desde los esquemas locales anteriores.
- `OfflineCartDeviceTest` comprueba la persistencia y reconciliación sobre SQLite Android en una base de prueba aislada y una pasarela determinista; no crea compras reales.
- Resultado de AndroidJUnitRunner en Pixel 8 Pro API 37, imagen `sdk_gphone16k_x86_64`: `OK (1 test)`. Se instalaron el APK actualizado y su paquete de pruebas correctamente.
- APK verificado: versión 1.1.18, código 20, 46.333.924 bytes; firma v2/v3 válida y el mismo certificado de la entrega anterior. SHA-256: `B07F5F65DBE12B472E11B419CB1FB37F6FF99085A4DCDA532DF4EF16F98AF52F`.
- Las cuentas de Azure y sus asignaciones a empresa/sede siguen siendo requisito para operar contra el sistema desplegado. Las pruebas deterministas no sustituyen una compra real con esas cuentas ni confirman la disponibilidad de todos los servicios externos.

## Compilación

```powershell
./tools/build-online-apk.ps1
```

Pruebas JVM: `./gradlew.bat :composeApp:desktopTest`.

Prueba Android: compilar `:composeApp:assembleDebugAndroidTest` con el mismo identificador del APK, instalar ambos paquetes y ejecutar AndroidJUnitRunner con la clase `com.gymvip.mobile.OfflineCartDeviceTest`.
