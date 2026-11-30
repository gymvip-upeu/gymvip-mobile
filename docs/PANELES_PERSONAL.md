# Paneles operativos de sede

Implementación del 30 de noviembre de 2026. Rama `JorgeQuispe/paneles-personal`.

## Acceso y navegación

El mismo formulario de ingreso utiliza los roles y permisos devueltos por `/auth/me` después de autenticar, incluido el alias `primaryBranchId`. Las cuentas de personal no consultan el consentimiento exclusivo de socios. La vista CLIENTE conserva su navegación, catálogo, bitácora y biblioteca de ejercicios.

- RECEPCION: Inicio, Socios, Operación y Catálogo. Registro/actualización de socios, cotización y cobro presencial, QR dinámico, pedidos, solicitudes de membresía, incidencias, borradores y estado de áreas según permisos.
- GERENTE_SEDE: agrega Gestión con personal, inventario y reportes. Solo ofrece funciones delegables devueltas por el servidor; no permite crear administradores ni elevar el propio rol.
- El acceso a avisos y perfil continúa en la cabecera. La autorización efectiva y la sede se validan siempre en el backend.

## Archivos principales

- `features/staff/StaffApi.kt`: cliente autenticado; cabecera Idempotency-Key estable para reintentos de ventas.
- `StaffUi.kt`: componentes, estados de carga/error y resumen de sede.
- `StaffMembersScreen.kt`: búsqueda, ficha, formulario y flujo de cotización/confirmación de venta.
- `StaffOperationsScreen.kt`: asistencia, pedidos, solicitudes, incidencias, avisos y áreas.
- `StaffManagementScreen.kt`: personal, existencias y reportes.
- `ReportSaver.kt` y sus implementaciones: descarga de PDF/XLSX; Android guarda en Descargas/GYMVIP.
- `AccountCapabilities.kt`, `App.kt` y componentes de navegación: visibilidad por rol y permiso.

Una solicitud atendida no cobra ni activa una membresía: el cobro utiliza el contrato existente de cotización y venta. El QR conserva la caducidad y renovación del servidor. Los pagos mediante pasarela no muestran verificación manual. Los errores mantienen una opción de reintento y las mutaciones bloquean el doble toque mientras están en curso.

## Ejecución local

Abrir este proyecto con Gradle JVM 21 y el backend compatible en el puerto 8081. Para el emulador, configurar únicamente en `local.properties` `gymvip.backendUrl=http://10.0.2.2:8081`. El backend implementado está en la rama homónima del repositorio de servidor y requiere Flyway V54.

Las dos cuentas de prueba se aprovisionaron en la base local `gymvip_personal`, sede Central. Las contraseñas y los tokens no se guardan en Git. Clonar esta rama no clona los usuarios ni la base de datos.

## Verificación

`gradlew.bat assembleDebug testDebugUnitTest`: 167 pruebas aprobadas. Incluye navegación por rol, login/MFA de personal, resolución de sede/permisos, reintentos idempotentes y conservación del catálogo publicado y del catálogo empaquetado.

Verificación en Pixel 8 Pro: ingreso de las dos cuentas, ficha del socio de demostración, QR dinámico de recepción, gestión de personal, métricas de sede y descarga PDF a Descargas/GYMVIP. El backend validó venta ficticia idempotente, exportaciones PDF/XLSX y denegación de personal/reportes a recepción.

Solo Android fue compilado e instalado en esta revisión; las implementaciones de guardado de escritorio e iOS quedan pendientes de validación en sus plataformas.
