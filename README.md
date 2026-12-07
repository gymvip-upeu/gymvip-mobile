# GYM VIP · Aplicación móvil

Cliente Kotlin Multiplatform para socios y personal autorizado. Usa Compose Multiplatform, Ktor, SQLDelight y repositorios separados de la UI.

- **Socio.** Cuenta, membresía, pagos, QR de asistencia, directorio y sede preferida. La preferencia se confirma por identificador y no cambia la cobertura de la membresía.
- **Tienda.** Catálogo, carrito, pedidos y ticket de retiro. La compra valida precios, disponibilidad y pago en el servidor.
- **Entrenamiento.** Clases, rutinas, ejercicios, favoritos, caché y cola para entrenamientos registrados sin conexión. Los permisos y las funciones online dependen del rol y la sede.
- **Empresa y personal.** Solicitud B2B con consulta de RUC al completar el dato válido, catálogo de UBIGEO disponible sin conexión, seguimiento y revisión autorizada. El acceso de cada perfil usa los permisos del API.
- **Identidad y avisos.** Sesión JWT, verificación del desafío MFA, protección de sesión en Android y bandeja de avisos. El push de Android usa Firebase Cloud Messaging (FCM) con configuración del equipo y permiso del dispositivo. Correo y WhatsApp los gestiona el backend con el servicio de comunicaciones.

## Organización

`composeApp/src/commonMain/` organiza la aplicación con capas de Clean Architecture y pantallas Compose con ViewModels (MVVM). `domain` define modelos, contratos de repositorio y casos de uso. `data` implementa repositorios, API Ktor y persistencia SQLDelight. `presentation` contiene navegación y UI compartida. `features` agrupa flujos verticales como afiliación, entrenamiento y directorio. Koin compone las dependencias en `di`.

`androidMain`, `desktopMain` e `iosMain` contienen adaptaciones por plataforma. `commonTest` y `jvmTest` cubren el comportamiento compartido con pruebas Kotlin, MockEngine y, en JVM, SQLite. Las versiones de dependencias están en [el catálogo Gradle](gradle/libs.versions.toml).

## Uso sin conexión

| Función | Qué se puede hacer sin conexión |
| --- | --- |
| Catálogo y carrito | Consultar productos previamente cacheados en SQLite. El carrito y el checkout necesitan la API. El dispositivo conserva la identidad de una operación de checkout pendiente para reconciliarla cuando vuelva la conexión. |
| Entrenamiento | Consultar rutinas y ejercicios previamente guardados para la cuenta y API actuales y registrar una sesión localmente. La sesión se encola por cuenta para sincronizarla al reconectar. Reservar clases requiere conexión. |
| Afiliación | Elegir ubicación desde el catálogo INEI incluido. Consultar RUC y enviar la solicitud requieren conexión. Si el servicio fiscal falla, una solicitud válida aún puede enviarse con los datos declarados. |
| Asistencia | Registrar asistencia requiere verificar en el servidor el QR de recepción y la cobertura de la membresía. |

La caché de rutinas y ejercicios se conserva ante fallos de red o del servidor. Un rechazo de acceso HTTP 401/403 invalida únicamente la copia afectada de la cuenta y API actuales; una respuesta tardía de una sesión reemplazada no modifica la caché vigente. El diario usa la misma copia de rutinas. Los favoritos de ejercicios, pesos y registros locales se conservan por cuenta. Las copias antiguas sin origen identificado requieren una consulta online antes de volver a usarse sin conexión.

## Compilar y probar

Requiere JDK 21, Gradle Wrapper 8.11.1 y Android SDK 34. Android admite API mínima 24.

```powershell
.\gradlew.bat :composeApp:testDebugUnitTest :composeApp:testReleaseUnitTest :composeApp:desktopTest
.\gradlew.bat :composeApp:assembleDebug
```

Debug admite configurar la API con `gymvip.backendUrl`. Release fija la API HTTPS compilada mediante `gymvip.releaseBackendUrl`. `assembleRelease` requiere la configuración Firebase y el almacén de firma privado del equipo. Para distribuir una release verifica el código de versión, la URL compilada, la firma con `apksigner`, el tamaño, el certificado y el SHA-256. La APK **1.1.17, build 19** corresponde al corte anterior a los cambios de afiliación y sede de esta rama. [Releases publicadas](https://github.com/gymvip-upeu/gymvip-mobile/releases)

Android y escritorio tienen suites de host. iOS tiene código compartido y targets Kotlin, pero la compilación y distribución iOS siguen pendientes de validación en macOS/Xcode. La cámara nativa, el registro push y el almacenamiento de sesión requieren trabajo y pruebas en dispositivo. Los medios externos de ejercicios requieren licencia verificable.

## Integración continua

El workflow corre en Ubuntu con Temurin 21. El job ejecuta `testDebugUnitTest`, `testReleaseUnitTest`, `desktopTest` y `assembleDebug` como pasos independientes. Usa un trabajador por paso, 3 GiB para el daemon Kotlin y un límite total de 20 minutos. Las pruebas Android son unitarias en host. El paso de compilación genera un paquete debug para verificación del job. [.github/workflows/ci.yml](.github/workflows/ci.yml)

## Ecosistema y ramas

| Componente | Repositorio |
| --- | --- |
| API REST | [gymvip-backend](https://github.com/gymvip-upeu/gymvip-backend/tree/develop) |
| Portal | [gymvip-frontend](https://github.com/gymvip-upeu/gymvip-frontend/tree/develop) |
| App móvil | [gymvip-mobile](https://github.com/gymvip-upeu/gymvip-mobile/tree/develop) |
| Comunicaciones | [gymvip-ms-comunicaciones](https://github.com/gymvip-upeu/gymvip-ms-comunicaciones/tree/develop) |
| Web pública | [gymvip-publico](https://github.com/gymvip-upeu/gymvip-Landing-Page/tree/develop) |

Este README corresponde a `Desarrollo-de-gym-multiempresa`. Los cambios se revisan por PR hacia `develop`. Para una entrega, consulta CI del mismo SHA y evidencia del entorno. En el espacio de trabajo integrado, `../documentos/` contiene las reglas, API, arquitectura, pruebas e historial.
