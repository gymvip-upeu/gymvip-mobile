# GYM VIP · Aplicación móvil

Cliente Kotlin Multiplatform para socios y personal autorizado. Usa Compose Multiplatform, Ktor, SQLDelight y repositorios separados de la UI.

- **Socio.** Cuenta, membresía, pagos, QR de asistencia, directorio y sede preferida. La preferencia se confirma por identificador y no cambia la cobertura de la membresía.
- **Tienda.** Catálogo cacheado, carrito, checkout en línea, pedidos y ticket de retiro. La compra necesita validar precios, disponibilidad y pago en servidor. La app conserva referencias de checkout para reconciliación.
- **Entrenamiento.** Clases, rutinas, ejercicios, favoritos, caché y cola para entrenamientos registrados sin conexión. Los permisos y las funciones online dependen del rol y la sede.
- **Empresa y personal.** Solicitud B2B con consulta de RUC al completar el dato válido, catálogo de UBIGEO disponible sin conexión, seguimiento y revisión autorizada. El acceso de cada perfil usa los permisos del API.
- **Identidad y avisos.** JWT, desafío MFA, protección de sesión en Android, bandeja de avisos y push según configuración y permiso del dispositivo.

## Organización

`composeApp/src/commonMain/` contiene UI compartida, dominio, repositorios y contratos HTTP. `androidMain`, `desktopMain` e `iosMain` contienen adaptaciones por plataforma. `commonTest` y `jvmTest` cubren comportamiento compartido. Las dependencias están en `gradle/libs.versions.toml`.

## Compilar y probar

Requiere JDK compatible con el proyecto, Gradle Wrapper y Android SDK 34. Android admite API mínima 24 según `composeApp/build.gradle.kts`.

```powershell
.\gradlew.bat :composeApp:desktopTest :composeApp:testDebugUnitTest
.\gradlew.bat :composeApp:assembleDebug
```

Configura el API oficial en la configuración del cliente según el entorno. Las claves de firma se mantienen en almacenamiento privado. Para una release confirma el código de versión, la URL compilada, `apksigner`, tamaño, certificado y SHA-256. Consulta [las releases](https://github.com/gymvip-upeu/gymvip-mobile/releases). La APK publicada **1.1.17, build 19** corresponde a un corte anterior a estos cambios.

Android y escritorio tienen suites de host. La existencia del target iOS requiere completar macOS/Xcode, permisos, almacenamiento de sesión, cámara, APNs, firma y prueba en un dispositivo antes de distribuir. Los medios externos de ejercicios requieren licencia verificable.

## Ecosistema y ramas

| Componente | Repositorio |
| --- | --- |
| API REST | [gymvip-backend](https://github.com/gymvip-upeu/gymvip-backend/tree/develop) |
| Portal | [gymvip-frontend](https://github.com/gymvip-upeu/gymvip-frontend/tree/develop) |
| App móvil | [gymvip-mobile](https://github.com/gymvip-upeu/gymvip-mobile/tree/develop) |
| Comunicaciones | [gymvip-ms-comunicaciones](https://github.com/gymvip-upeu/gymvip-ms-comunicaciones/tree/develop) |
| Web pública | [gymvip-publico](https://github.com/gymvip-upeu/gymvip-Landing-Page/tree/develop) |

Este README corresponde a `Desarrollo-de-gym-multiempresa`. Los cambios se revisan por PR hacia `develop`. Para una entrega, consulta CI del mismo SHA y evidencia del entorno. En el espacio de trabajo integrado, `../documentos/` contiene las reglas, API, arquitectura, pruebas e historial.
