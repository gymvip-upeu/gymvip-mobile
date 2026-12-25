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
| Entrenamiento | Consultar rutinas y ejercicios previamente guardados para la cuenta y API actuales y registrar una sesión localmente. La sesión se encola por cuenta y origen de API para sincronizarla al reconectar con esa misma cuenta y API. Reservar clases requiere conexión. |
| Afiliación | Elegir ubicación desde el catálogo INEI incluido. Consultar RUC y enviar la solicitud requieren conexión. Si el servicio fiscal falla, una solicitud válida aún puede enviarse con los datos declarados. |
| Asistencia | Registrar asistencia requiere verificar en el servidor el QR de recepción y la cobertura de la membresía. |

La caché de rutinas y ejercicios se conserva ante fallos de red o del servidor. Un rechazo de acceso HTTP 401/403 invalida únicamente la copia afectada de la cuenta y API actuales; una respuesta tardía de una sesión reemplazada no modifica la caché vigente. El diario usa la misma copia de rutinas. Los favoritos de ejercicios, pesos y registros locales se conservan por cuenta. Las copias antiguas sin origen identificado requieren una consulta online antes de volver a usarse sin conexión.

La cola de sesiones usa SQLite y conserva `clientSyncId` en cada reintento. Captura cuenta, token y origen antes de enviar; una respuesta posterior a su reemplazo no confirma ni elimina la sesión local. El siguiente intento con la cuenta y API correctas reutiliza el mismo identificador para que el servidor reconcilie un envío que pudo aceptar antes de perder la respuesta. Los fallos conservan la cola y una confirmación elimina únicamente su propia entrada, sin reemplazar sesiones añadidas durante el envío. El progreso remoto aplica las mismas comprobaciones de sesión.

Las colas anteriores a este aislamiento (`pending_workout_sync_json`) permanecen intactas y cuentan como pendientes, pero no se envían automáticamente: carecen de un origen verificable. La pantalla de progreso distingue estos registros de la cola sincronizable y reserva «Sincronizar ahora» para las entradas con origen conocido. Para recuperarlas, conserva los datos de la aplicación en el dispositivo y solicita asistencia. Con autorización del titular, soporte debe confirmar la API original mediante evidencia de la instalación, contrastar cada `clientSyncId` con el historial de esa cuenta en esa API y reconciliar únicamente las entradas comprobadas. Esta versión no ofrece migración ni exportación automática. No borrar almacenamiento ni reinstalar antes de recuperar esos registros; los favoritos, pesos y el historial local anteriores siguen conservados.

## Compilar y probar

Requiere JDK 21, Gradle Wrapper 8.11.1 y Android SDK 34. Android admite API mínima 24.

```powershell
.\gradlew.bat :composeApp:testDebugUnitTest :composeApp:testReleaseUnitTest :composeApp:desktopTest
.\gradlew.bat :composeApp:assembleDebug
```

Debug admite configurar la API con `gymvip.backendUrl`. Release fija la API HTTPS compilada mediante `gymvip.releaseBackendUrl`. `assembleRelease` requiere la configuración Firebase y el almacén de firma privado del equipo. Para distribuir una release verifica el código de versión, la URL compilada, la firma con `apksigner`, el tamaño, el certificado y el SHA-256. La APK pública vigente es **1.1.18, build 20**. Esta rama prepara **1.1.19, build 21** con los cambios V7 integrados. El candidato firmado y su publicación se acreditan por separado con CI, fuente, firma y SHA-256; cambiar el número de versión no actualiza el manifiesto público. [Releases publicadas](https://github.com/gymvip-upeu/gymvip-mobile/releases)

Android y escritorio tienen suites de host. El framework compartido de iOS se compila y verifica sin firma en CI macOS; la aplicación iOS firmada y la ejecución en un iPhone siguen pendientes. La cámara nativa, el registro push y el almacenamiento de sesión requieren trabajo y pruebas en dispositivo. Los medios externos de ejercicios requieren licencia verificable.

## Integración continua

El workflow corre en Ubuntu con Temurin 21. El job ejecuta `testDebugUnitTest`, `testReleaseUnitTest`, `desktopTest` y `assembleDebug` como pasos independientes. Usa un trabajador por paso, 3 GiB para el daemon Kotlin y un límite total de 20 minutos. Las pruebas Android son unitarias en host. El paso de compilación genera un paquete debug para verificación del job. [.github/workflows/ci.yml](.github/workflows/ci.yml)

El [workflow iOS](.github/workflows/ios-compile.yml) compila el framework Kotlin para simulador ARM64 en un runner macOS estándar, solo mientras el repositorio sea público. No sube artefactos ni utiliza cachés persistentes. Este control no firma una aplicación ni acredita funcionamiento en un iPhone. La carpeta Swift contiene el punto de entrada, pero aún carece de proyecto Xcode, y siguen pendientes Keychain, cámara y APNs. El resultado debe comprobarse en CI del mismo commit antes de dar por válida la compilación.

El corte de portabilidad conecta explícitamente iosMain a ambos targets y conserva jvmTest solo en compilaciones de host Android/escritorio. El verificador Gradle comprueba esa configuración real. Los accesos Koin, matemáticas y cierre de cliente HTTP usan APIs multiplataforma. La racha de asistencia distingue días consecutivos, duplicados y saltos de calendario; el precio del escáner usa el formateador monetario compartido. La suite local de este corte aprobó 242 pruebas de escritorio. La compilación del framework iOS se acredita por su propio CI; no por estas pruebas JVM.

## Ecosistema y ramas

| Componente | Repositorio |
| --- | --- |
| API REST | [gymvip-backend](https://github.com/gymvip-upeu/gymvip-backend/tree/develop) |
| Portal | [gymvip-frontend](https://github.com/gymvip-upeu/gymvip-frontend/tree/develop) |
| App móvil | [gymvip-mobile](https://github.com/gymvip-upeu/gymvip-mobile/tree/develop) |
| Comunicaciones | [gymvip-ms-comunicaciones](https://github.com/gymvip-upeu/gymvip-ms-comunicaciones/tree/develop) |
| Web pública | [gymvip-publico](https://github.com/gymvip-upeu/gymvip-Landing-Page/tree/develop) |

Este README corresponde a `Desarrollo-de-gym-multiempresa`. Los cambios se revisan por PR hacia `develop`. Para una entrega, consulta CI del mismo SHA y evidencia del entorno. En el espacio de trabajo integrado, `../documentos/` contiene las reglas, API, arquitectura, pruebas e historial.

## Fase 2 · Reservas y espera en implementación

El corte local muestra posición/cantidad en espera, espacio de clase y confirmación antes de reservar o cancelar. Usa identificador de intento y reserva concreta, valida el estado recibido sin asumir éxito y exige actualizar después de un resultado incierto. Las peticiones capturan cuenta/token/origen y rechazan una sesión reemplazada; no se encolan reservas offline. Un fallo conserva la última consulta identificada como tal y bloquea cambios hasta actualizar.

Requiere el contrato de reservas V71. Pruebas, compilaciones, revisión y CI están NO EJECUTADOS por instrucción del propietario de dejarlos al final. No hay APK nueva de este corte: APK20 y sus evidencias anteriores corresponden al código publicado. No se activan cobros reales ni se crean recursos cloud.

## Entrega de fase 0

Versión Android 1.1.18, build 20. La compilación release local aprobó y fija el origen Azure del piloto; Firebase está habilitado. La firma se comprueba con apksigner (v2/v3), y la publicación debe registrar tamaño, SHA-256, certificado y origen del artefacto. No contiene medios de ejercicios de terceros sin licencia ni activa cobros reales.

El código base f666af8 aprobó 242 pruebas locales de escritorio y CI Android/escritorio 47818686592; el framework iOS aprobó 47818686846. Este último es un framework de simulador, no una aplicación iOS firmada: siguen pendientes proyecto Xcode, Keychain, cámara/APNs y dispositivo. El PR #16 conserva la revisión y el CI del corte de entrega por separado. El build Android no acredita entrega push ni pruebas físicas de reconexión.

## Fase 5 · Modalidades y sesiones propias (local)

Membresía añade consulta propia de planes individuales, familiares/beneficiario, estudiantiles y por sesiones. El servidor decide la elegibilidad; la app muestra saldo y fechas exclusivas sin asignar cobertura a terceros. El titular ve número de plazas, sin nombres/evidencias de familiares.

Clean/MVVM: OwnMembershipAccess y puerto/caso de uso en domain; DTO, mapper, Ktor y repositorio SQLDelight en data; AppContainer compone; MembershipViewModel y tarjeta Material3 presentan carga/error/actualización separados. La instantánea cacheada se vincula a cuenta/origen/sede/fecha, se identifica sin conexión y no autoriza ingreso o consumo. 401/403 no se ocultan con cache; se comprueba sesión/token/origen antes/después de red y almacenamiento.

Código NO VALIDADO en Desarrollo-de-gym-multiempresa. Pruebas Android/escritorio/iOS, UI, build/firma/APK/CI y publicación al final; no se generó otra APK en este corte. Sin dependencias nuevas o secretos persistidos en cache. iOS firmado y recorrido físico requieren su entorno/credenciales; Windows no los acredita.

## Fidelización propia · Clean/MVVM local

Membresía incorpora OwnLoyaltyPanel/ViewModel: puntos/nivel/historial e inscripción/retiro voluntarios, separados del marketing y sin borrar saldo. Domain modelo/puerto/casos de uso; data API/DTO/mapper/repositorio; DI existente y UI Material3. Socio exclusivo, sin ajustar puntos ni convertirlos en dinero.

SQLDelight conserva snapshot cuenta/origen/sede/fecha visible de inmediato solo lectura;401/403 sin fallback. Comando con conexión/confirmación/revisión/UUID y expectativas cliente/empresa/sede contra pantallas anteriores a traslado. Intento incierto conserva cuerpo original y bloquea otro; recuperación no cambia ámbito. Tokens en SecureTokenStore, fuera de caché. NO VALIDADO, requiere V79/API propia; JVM/cache/contratos/nativo/build/firma/CI al cierre. Sin APK/enlace nuevos. iOS firmado requiere Mac/Xcode/cuenta. Plan: ../documentos/GYM-VIP-V7/PLAN_CRM_FIDELIZACION_MOVIL.md.

## Progreso y novedades consentidas · código local

Fidelización muestra tramo a Oro500/BlackVIP2000 sobre acumulado histórico, separado de saldo, con texto/barra accesibles y advertencia de discrepancia; no premios o descuentos inventados. Novedades de sede IN_APP con consentimiento propio defaultfalse, separado de puntos/correo/WhatsApp/push. Aceptar/retirar requiere red/confirmación/contexto/revisión; un intento incierto conserva identidad/cuerpo y bloquea otro cambio del panel.

Clean/MVVM y DTO/mapper/repositorio existentes ampliados; caché por cuenta/origen/sede/fecha solo lectura, campañas caducadas filtradas y contenido guardado identificado. No confirma revocaciones remotas sin conexión. Política de consentimiento por sede: traslado no la arrastra. Requiere V80/API; NO VALIDADO, JVM/nativo/build/firma/CI al cierre y sin APK nueva. Plan: ../documentos/GYM-VIP-V7/PLAN_CAMPANAS_PROGRESO.md.

## Personalización y beneficios · Clean/MVVM local

Membresía incorpora OwnBenefitsPanel/ViewModel, modelos/puerto/casos de uso, API/DTO/mapper/repositorio y composición existente. Preferencias guardadas por sede (categorías, orden y filtro de canjeables), sin duplicar tema/guías/sede o consentimientos. Catálogo20 e historial30 con páginas independientes; condiciones, cupos, puntos, estado y sede original visibles.

Solicitar requiere red/confirmación/inscripción/saldo/nivel/cupo; reserva puntos, no acredita servicio. Cancelar pendiente reintegra una vez, sin aumentar acumulado/nivel. Cumplimiento lo declara personal autorizado en la web. Caché de cuenta/origen/sede/fecha solo lectura, sin tokens o nombres personales;401/403 sin fallback. Pendiente conserva cuerpo/contexto y admite recuperación conocida tras traslado dentro de empresa; no comparte puntos interempresa. No dinero, inventario/CPE/agenda/envíos automáticos. V81/código NO VALIDADO, pruebas/nativo/build/firma/CI al cierre y sin APK nueva. Plan: ../documentos/GYM-VIP-V7/PLAN_BENEFICIOS_PERSONALIZACION.md.

### Citas propias y agenda asignada · local, NO VALIDADO

Clean/MVVM: BenefitAgenda modelos/DTO/mapper/repositorio/caso de uso/ViewModel/Compose. Socio ve cita/responsable/horario Lima/estado en historial propio de beneficios, conservado en snapshot V81 identificado y compatible con snapshots anteriores. Personal operativo/entrenador autorizado consulta solo sus citas asignadas en Entrenamiento con conexión, sin caché persistente ni poderes nuevos de puntos. Ktor captura cuenta/token/origen/roles y descarta respuesta de otra sesión; API verifica rol y sede actuales. Bandeja existente agrega avisos internos y su contador autorizado supera el límite de vista previa. No evidencia nueva de FCM o entrega externa. Pruebas/build/CI/firma/APK y migración V82 pendientes de cierre; distribución instalada anterior no contiene estos cambios. Plan central: documentos/GYM-VIP-V7/PLAN_AVISOS_AGENDA_BENEFICIOS.md.

### Agenda con clases y turnos · incremento local NO VALIDADO

Reservas de clases y promoción de espera usan los controles comunes de disponibilidad del backend: turno real del entrenador y ausencia de cruces con citas/reservas confirmadas. No contrato de reserva paralelo en móvil. El panel de agenda asignada aclara este control; snapshots propios conservan aviso de solo lectura y no acreditan disponibilidad presente. No nuevas dependencias, permisos de móvil o envíos externos. Sin pruebas/Ktor/Compose/build/firma/APK/publicación nueva; requiere backend V83 y campaña final en documentos/GYM-VIP-V7/PLAN_INTEGRACION_HORARIOS.md.


### Compatibilidad con cambios de horario V84 · pendiente de validar

El backend local reprograma clase conservando reservas/espera y registra avisos versionados en la bandeja existente; cancela/edita turnos sin desplazar citas. Móvil mantiene contratos de lectura/reserva/agenda, consulta fecha vigente por red y distingue snapshot informativo offline. No se añadieron acciones nativas de reprogramación o administración de turnos, ni se compiló/distribuyó una APK nueva. Compatibilidad Ktor/Compose, avisos/caché y builds se verificarán al cierre con V84; NO EJECUTADO. Plan central documentos/GYM-VIP-V7/PLAN_CAMBIOS_HORARIOS.md. Sin proveedores/cobros reales/recursos nuevos.


### Avisos de cambios de horario · Clean/MVVM local NO VALIDADO

Bandeja incorpora categoría/icono Cambio de horario y filtro Solo horarios combinado con Todos/Sin leer/Archivados. Detalle conserva mensaje histórico y consulta por red ventanas anterior/anunciada/actual, sede y estado de reserva/turno; advierte nueva revisión/cancelación y espera sin cupo. Abrir no marca leído ni acepta cambio/asistencia. Carga/error/reintento de detalle independientes; cerrar/otro aviso/salir de Bandeja cancelan consulta y vacían estado.

Dominio ScheduleNoticeDetail/Window/Repository/GetScheduleNoticeUseCase, data DTO/mapper/MemberApi/ScheduleNoticeRepositoryImpl, presentación ViewModel/Compose y composición AppContainer. Captura cuenta/token/roles/origen y verifica identidad/revisiones/ventanas; detalle vigente no se persiste ni usa fallback401/403. Cache SQLDelight previa conserva mensaje/categoría histórica, sin migración nueva. Depende de backend V84/API de detalle; compatibilidad API anterior404 conserva lectura histórica. No nuevas alertas nativas o entrega FCM acreditada. Pruebas/Ktor/Compose/build/firma/CI/publicación/APK NO EJECUTADOS, al cierre. Plan central documentos/GYM-VIP-V7/PLAN_AVISOS_HORARIOS_MOVIL.md; rama Desarrollo-de-gym-multiempresa y sin cobros reales/recursos nuevos.


### Push de cambios de horario Android · local NO VALIDADO

SchedulePushPolicy + MemberApi validan data-only GYMVIP_SCHEDULE antes de display/tap, fijados a cuenta/token/roles/origen y consulta no-store de elegibilidad. Registro propio de personal reconoce alias operativos sin ampliar permisos; socios conservan consentimiento/registro existentes. Sincroniza login/roles/origen, red y permiso nativo, limpia binding en logout/rotación. Preferencias antiguas sin origen deben registrar de nuevo. SCHEDULE_INBOX abre el aviso exacto y detalle horario anterior/actual sin autolectura o aceptación.

Alerta genérica en canal operativo con permiso/sonido del sistema; ledger separado de hasta500 claves25h, sin vaciar vigentes para aceptar más. Sin red/API compatible para verificar, no se muestra/abre desde señal push; bandeja manual/histórica conservada. Persistir dedupe antes de notify puede dejar una alerta sin mostrarse ante fallo nativo, sin borrar el aviso duradero; no entrega exactamente una vez. iOS/APNs/firma y FCM real sin evidencia nueva. Depende de backend V85, no permisos/librerías nuevas. Pruebas/Ktor/Android/build/CI/firma/publicación/APK NO EJECUTADOS, al cierre. Plan central documentos/GYM-VIP-V7/PLAN_PUSH_HORARIOS_MOVIL.md; Desarrollo-de-gym-multiempresa, sin recursos/cobros reales nuevos.


### Apertura puntual desde push · Clean/MVVM local NO VALIDADO

SCHEDULE_INBOX llega tipado a InboxViewModel y carga el aviso propio por ID mediante puerto/caso de uso/MemberApi/mapper/repositorio, aunque quede fuera de los100 recientes. Cuenta/aviso/categoría y sesión/origen/roles se validan; no se autoriza por caché ni se persiste el puntual o añade fila al listado. Estado/carga/error/reintento separados de vista previa/contador y detalle horario; cerrar/cambiar target descarta respuesta tardía. Read/archive usan cuenta esperada y ACK, errores por aviso y sin doble clic de lectura; archivar descarta el puntual, abrir no marca leído. Refresh coalescido no repite a escondidas una apertura fallida. API anterior404 mantiene error recuperable. Pruebas/Ktor/Compose/Android/build/CI/firma/publicación/APK/FCM real NO EJECUTADOS al cierre. Plan central documentos/GYM-VIP-V7/PLAN_PUSH_HORARIOS_MOVIL.md; no infraestructura o cobros reales nuevos.


## Estado V7 · 08/12/2026

Kotlin Multiplatform/Compose, Clean+MVVM, JWT seguro y caché local. Inbox captura cuenta/token/roles/origen y revalida tras cuerpo/ACK antes de SQLite.255 pruebas JVM aprobadas; Android Debug/Release en ejecución, iOS/dispositivo/FCM real pendientes. APK publicada1.1.18 build20 conserva código anterior, firma v2/v3 y origen Azure verificados; no contiene cambios locales V7.

Trabajo en `Desarrollo-de-gym-multiempresa`; aceptación/publicación por incrementos y CI del SHA exacto. Sin cobros reales ni nuevos recursos cloud; piloto con límiteUS$25/mes. Véanse los documentos centralizados `../documentos/GYMVIP_V7_ESTADO_INICIAL.md` y `../documentos/GYM-VIP-V7/PLAN_VALIDACION_CIERRE_V7.md` para evidencias y pendientes. No se modificó main o develop en este corte.


Actualización V7: Android Debug y Release APROBADOS,255 pruebas/66 suites por variante,0 fallos/errores/omitidas y salida Gradle0. Misma campaña por variante; no APK nueva, iOS, dispositivo o entrega FCM. Integración SQL sigue BLOQUEADA por revisión automática de arranque PostgreSQL; excepción explícita solicitada, sin reintento o cluster iniciado.


## V7 · validación local y publicación por PR

La campaña completa del backend terminó el 08/12/2026 a las 17:05:36 (Lima): 1.235 pruebas, 0 fallos, 0 errores, 1 omisión de enlace simbólico Windows. PostgreSQL 18.7 temporal solo en loopback, esquema sintético recreado, Flyway hasta V85; apagado confirmado. No valida despliegue, pagos reales, emisión fiscal ni entrega FCM.

Corregidos el conflicto entre cancelación Orders y retención de revisión, el contrato DTO de candidatos, permisos de escrituras operativas y fixtures de integración (actores explícitos, caja sandbox, turnos compatibles, preservación de recibos inmutables). UNKNOWN nunca se convierte en pago. Las revisiones independientes cubren áreas específicas; no equivalen a auditoría exhaustiva de todas las funciones acumuladas.

Web: 356 casos, 355 aprobados y 1 omisión Windows, lint/build/arquitectura y 18 escenarios de permisos 390/1440 aprobados. Móvil: 255 pruebas en escritorio y en cada variante Android Debug/Release, sin fallos; no son 765 casos únicos. Comunicaciones: 13 pruebas simuladas aprobadas, sin envío real. La APK pública continúa siendo 1.1.18 build 20, anterior a estos cambios V7; no se publica una APK nueva en este corte.

Los cambios se preparan en Desarrollo-de-gym-multiempresa hacia develop mediante PR borrador. No se fusiona ni despliega este incremento sin CI del HEAD exacto y autorización correspondiente. Cobros reales desactivados, sin recursos/SKU/escala nuevos; límite US$25/mes conservado sin certificación nueva del gasto real. Fases V7 abiertas según la matriz de aceptación, no se asigna porcentaje inventado.

### V7: contratos de fidelización y campañas

La app rechaza respuestas o cachés que afirmen consentimiento de campañas activado con revisión cero. El consentimiento desactivado por defecto sigue siendo válido. Las cachés anteriores sin progreso/campañas continúan siendo legibles como datos guardados, sin inventar niveles o consentimiento.

Doce pruebas comunes cubren identidad/ámbito, saldo frente a acumulado, progreso incoherente, nivel histórico discordante, límites del feed, compatibilidad de caché y umbrales0/499/500/1999/2000/Int.MAX. El fallo original del consentimiento se reprodujo en escritorio antes del ajuste. La suite completa local y CI Android/escritorio deben aprobarse antes de integrar; su evidencia se conserva en el PR.

El cambio se limita al mapper existente, sin modificar almacenamiento, fórmulas, permisos, dependencias o versión de APK. No acredita todo el recorrido offline, revocaciones remotas, entrega de push o una nueva publicación firmada. Sin despliegues o cobros reales nuevos; límiteUS$25/mes conservado.

Validación local del incremento: desktopTest267/267,68suites,0fallos/errores/omitidas, incluida la regresión original y los otros11 casos nuevos. Revisión estática independiente sin P1/P2. Android y CI del HEAD publicado se recogerán en el PR; esto todavía no representa una APK de producción nueva.

## V7 · aislamiento de fidelización por sesión

La consulta propia de fidelización exige cuenta, token, origen y roles resueltos exclusivamente de socio (`CLIENTE`). La ausencia de roles bloquea consultas, caché y recuperación de intentos; no concede acceso por omisión. Las comprobaciones se repiten después de recibir la respuesta para impedir que una sesión que perdió sus roles reemplace el snapshot anterior.

Los rechazos 401/403 eliminan solo el snapshot afectado de la cuenta/API. Ante 5xx puede consultarse la copia validada de solo lectura; no permite inscripciones. Los intentos inciertos de inscripción y consentimiento de campañas se conservan durante la pérdida de roles. Al recuperar la misma sesión autorizada, se reutilizan ruta, identificador y cuerpo exactos; otra operación permanece bloqueada hasta resolver la anterior.

La prueba reproducible `OwnLoyaltyRepositoryTest` usa Ktor MockEngine y SQLite en memoria, sin servicios externos ni datos reales. Su aceptación y los límites físicos, de firma y proveedores se registran en `documentos/GYM-VIP-V7/PLAN_VALIDACION_CIERRE_V7.md` del espacio de trabajo. Esta corrección no publica una APK nueva ni activa cobros reales.

## V7 · aceptación de pantallas y candidato 21

`OwnLoyaltyViewModelTest` cubre ocho casos: errores parciales, caché de lectura, consentimiento/cancelación, envío único, recuperación del intento correcto, cambio de cuenta y cargas concurrentes. `OwnLoyaltyPanelTest` ejecuta seis casos sobre el composable real a 390/1440 px, comprueba botones y diálogos y guarda capturas en `composeApp/build/qa-loyalty/`. Los 14 casos dirigidos están aprobados; la suite completa y CI del commit de entrega se registran aparte.

Los tests de pantalla usan `compose.desktop.uiTestJUnit4` de Compose 1.6.11 solo en `desktopTest`. No es dependencia del APK ni requiere cuentas, red o proveedores. La primera ejecución tuvo dos expectativas de texto incorrectas por omitir el prefijo de AppError.Sync; se corrigieron en el test, sin modificar la pantalla. La aceptación de Compose en escritorio no sustituye pruebas Android/iOS físicas, accesibilidad exhaustiva o entrega de push.

El PR19 fue integrado con CI aprobado y autorización expresa. La build21 conserva Firebase, la firma del equipo y la API Azure del release; los medios de referencia sin licencia siguen desactivados. No activa cobros reales. El manifiesto público y la landing conservan la build20 hasta una publicación verificada. Los resultados y límites vigentes se centralizan en `documentos/GYM-VIP-V7/PLAN_VALIDACION_CIERRE_V7.md` del espacio de trabajo.

Suite local final: **288/288 en 71 suites**, cero fallos, errores u omitidas. Incluye la comprobación reforzada de cancelación tras la revisión independiente, que quedó sin hallazgos importantes pendientes. CI del nuevo commit, firma del candidato y prueba física se acreditan por sus evidencias propias.

## V7 · lectura propia de cobertura corporativa
El modelo y mapper aceptan CORPORATE1–200, conservan la elegibilidad del servidor y rechazan campos de sesiones o nóminas ajenas. Pagar no habilita ingreso: el pagador debe estar nominado. La pantalla distingue cobertura nominada y período financiero, mantiene errores parciales y advertencia offline. Caché solo informativa, no credencial QR. No cambia la firma, versión ni APK21 publicada: este código necesita validar y empaquetar una entrega posterior. Pruebas automatizadas se cierran en el PR; dispositivos Android/iOS reales al final. Sin nuevas dependencias, cobros o recursos cloud. Documento común: documentos/GYM-VIP-V7/PLAN_FASE_2_CORPORATIVOS_HTTP_QR.md.

## APK22 candidata verificada · 09/12/2026
Android1.1.20/build22 preparada y publicada como candidata con autorización expresa: https://github.com/gymvip-upeu/gymvip-mobile/releases/tag/v1.1.20-build22 . Descarga directa: https://github.com/gymvip-upeu/gymvip-mobile/releases/download/v1.1.20-build22/GYM_VIP_1.1.20_build22.apk . Fuente exacta bf3dbff0250eae17efe22efa9a886a047f3f1a8f, firma v2/v3 y certificado anterior, no debug, API Azure y proyección corporativa comprobadas en DEX, VCS embebido y tests excluidos.37.033.729bytes; SHA-256 4f4028ecc6d7fba3b2af909215c57e00e7a6cab39fc896fc18ac82a417902816. CI Android/KMP e iOS-framework de esa fuente aprobados y descarga anónima íntegra verificada. Instalar como actualización sin borrar datos. Conserva estable/latest y manifiesto público; dispositivo físico y app iOS firmada no acreditados. Este README posterior no modifica el APK publicado. API/portal corporativos ya publicados en Azure; el límite de infraestructura sigue25USD/mes, sin pagos reales.

## APK Android para QA local

Usa un checkout de la rama de QA y un backend de prueba con datos sintéticos. El endpoint debe escuchar en un puerto local de la computadora, por ejemplo `8081`. Escoge `127.0.0.1` para un dispositivo conectado mediante ADB reverse o `10.0.2.2` para un emulador Android autorizado. El modo QA requiere indicar el endpoint de forma explícita.

```powershell
$qaPort = 8081
$qaHost = '127.0.0.1'
.\gradlew.bat --offline --no-daemon --max-workers=1 `
  '-Pandroid.builder.sdkDownload=false' '-Pgymvip.localQa=true' '-Pgymvip.firebase=false' `
  "-Pgymvip.backendUrl=http://${qaHost}:$qaPort" :composeApp:assembleDebug
```

La salida es `composeApp/build/outputs/apk/debug/composeApp-debug.apk`. El identificador es `com.gymvip.mobile.localqa` y la etiqueta visible es **GYM VIP QA local**. Este modo separa la instalación y el almacenamiento de la app habitual. El cliente de la API acepta solo el origen local indicado en el build y tiene desactivadas las redirecciones HTTP. Firebase, los medios de referencia externos y el empaquetado Release quedan fuera del modo QA.

### Instalación en un dispositivo autorizado

```powershell
adb devices -l
$serial = 'identificador-del-dispositivo-de-prueba'
adb -s $serial reverse tcp:8081 tcp:8081
adb -s $serial install -r .\composeApp\build\outputs\apk\debug\composeApp-debug.apk
adb -s $serial shell am start -n com.gymvip.mobile.localqa/com.gymvip.mobile.MainActivity
```

Con emulador y `10.0.2.2`, omite `adb reverse`. Valida inicio y cierre de sesión con cuentas sintéticas. Comprueba que cambiar de cuenta no restaure datos de la anterior. Para probar una interrupción, detén solo el backend de prueba, verifica el estado de conexión y vuelve a levantarlo. Los pagos y enlaces a proveedores externos requieren sus propias pruebas controladas.

Al terminar, ejecuta `adb -s $serial reverse --remove tcp:8081` si configuraste ese puerto. Para comprobar el artefacto sin instalarlo, ejecuta `apksigner verify --verbose <apk>` y `aapt dump badging <apk>` desde el SDK existente. Windows permite las pruebas de escritorio y el empaquetado Android. La compilación y la instalación de iOS requieren macOS y Xcode.
