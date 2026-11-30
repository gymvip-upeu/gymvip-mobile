# APK de demostración online

El APK de pruebas usa `https://gymvip-backend.onrender.com`, por HTTPS, sin depender de la IP del PC o del Wi-Fi. Este servidor es un destino de despliegue; una rama Git no es una dirección de red. Su identificación exacta con la rama develop debe confirmarse en la configuración de despliegue del equipo.

Con Java 21 y Android SDK configurados, ejecutar `./tools/build-online-apk.ps1`. Se genera `Descargas/GYM-VIP-demo-online.apk`, firmado con la clave debug local para instalación directa, sin publicación en Play Store. El identificador `com.gymvip.mobile.demo` permite mantener la app local y la demostración separadas, sin mezclar sesiones ni registros. `local.properties` permanece apuntando al entorno del emulador.

El catálogo de 1.324 ejercicios está incluido. Sus imágenes y GIF se descargan del origen configurado por la aplicación; necesitan Internet y no se redistribuye un paquete de medios dentro del APK. Los registros publicados por el servidor se añaden según su disponibilidad. Las entradas personales de la bitácora y las preferencias de este teléfono no se copian automáticamente desde otro dispositivo.

## Comprobación del servidor al preparar el APK

30 de noviembre de 2026: health, autenticación de administrador, auth/me, RBAC, métricas, socios, catálogo y ejercicios publicados responden correctamente. Las cuentas locales colaborador.prueba@gymvip.local y responsable.prueba@gymvip.local fueron rechazadas con 401; se requieren cuentas registradas en la base remota.

El backend remoto devuelve 404 en membership-plan-requests, member-app/plan-requests/current y attendance/terminals/{id}/challenge-qr. Son extensiones de nuestra rama de backend `JorgeQuispe/paneles-personal`, que no están en develop. Para disponer de todas ellas, el equipo debe integrar y desplegar ese soporte (incluida la migración V54). No se modificó la base remota ni se publicaron cambios en ramas compartidas al generar este APK.

La configuración de red no sustituye esos cambios de servidor. Este APK conserva las pantallas de la rama móvil; no representa una validación completa de las funciones que el servidor remoto aún no implementa. Firebase continúa desactivado igual que en la compilación local; los avisos consultados por la app no equivalen a notificaciones push de Firebase.

Se verificó la firma v2/v3, la instalación del APK y el ingreso de administrador desde la app al servidor remoto. Tamaño aproximado: 43,9 MiB. La versión de prueba se ejecuta en el emulador API 37 mediante el modo de compatibilidad de páginas de 16 KB: Android informa bibliotecas x86_64 antiguas de escaneo/cámara/gráficos. La compatibilidad nativa de 16 KB requiere una actualización posterior de esas dependencias; no se certificó esta revisión para todos los modelos de teléfono.

## Actualización 1.1.13 (versionCode 15)

El APK de Descargas fue reemplazado por la versión 1.1.13, conservando la URL HTTPS y el identificador separado de demostración. CameraX pasó de 1.3.4 a 1.4.2. Se comprobaron las ocho bibliotecas ELF de arm64-v8a/x86_64 del paquete final: ningún segmento LOAD quedó por debajo de 16 KB. Se instalaron y abrieron la app y el escáner en el emulador, sin cierres por bibliotecas nativas. Se aprobaron las 169 pruebas móviles. No se ha probado todavía en el teléfono físico del usuario.

Las dos cuentas de prueba se crearon también mediante la API del servidor público, asignadas a Central; ambos ingresos se comprobaron desde este APK. Se cargaron los cuatro planes de referencia, identificados como demostración académica, sin registrar ventas ni activar membresías. El soporte nuevo del backend se tramita mediante https://github.com/gymvip-upeu/gymvip-backend/pull/25. La disponibilidad remota de las rutas nuevas depende de desplegar esa integración; el APK no puede suplir rutas ausentes del servidor.
