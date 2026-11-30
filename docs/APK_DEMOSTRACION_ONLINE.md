# APK de demostración online

## Compilación preparada

- Versión 1.1.13, versionCode 15; identificador `com.gymvip.mobile.demo`.
- Servidor: `https://gymvip-backend.onrender.com`, mediante HTTPS. No depende de la IP del PC ni de estar en el mismo Wi-Fi.
- Archivo: `Descargas/GYM-VIP-demo-online.apk`, aproximadamente 44,0 MiB.
- SHA-256: `6ADB07C2BF861403660A0B4E5FA9403239516CACBB313A616D48C8B0FD62A354`.
- Firma debug local verificada con los esquemas v2/v3, para instalación directa. No se publica en Play Store.

Con Java 21 y Android SDK configurados, ejecutar `./tools/build-online-apk.ps1` para reproducir el paquete. `local.properties` conserva la dirección del backend local para el desarrollo habitual. El identificador de demostración permite mantener ambas instalaciones y sus datos separados; ambas muestran el icono GYM VIP.

## Contenido y datos

El catálogo de 1.324 ejercicios está incluido en el APK. Los ejercicios publicados por el servidor se añaden según su disponibilidad: en la comprobación remota resultaron 1.332 movimientos. Las imágenes y GIF se descargan del origen configurado; necesitan Internet y no se redistribuye un paquete de medios dentro del APK. Se verificó la respuesta del origen para una imagen y una animación de referencia, sin atribuir esa muestra a la validación individual de todos los medios.

El servidor público tiene sus propios datos. Las entradas personales de la bitácora y preferencias del emulador no se copian automáticamente al teléfono. Tampoco se trasladó la base de datos local al servidor público.

Las dos cuentas de prueba de personal se crearon mediante la API pública y quedaron asignadas a Central. Se comprobó el ingreso de colaborador y responsable desde `com.gymvip.mobile.demo`, verificando el paquete en primer plano para distinguirlo de la instalación local. Las credenciales se entregan al usuario fuera del repositorio. El acceso de un socio debe existir y estar activado en ese servidor mediante el flujo normal del proyecto; una cuenta exclusivamente local no da acceso online.

Se cargaron cuatro planes de referencia identificados como demostración académica, sin registrar ventas ni activar membresías. Firebase continúa desactivado igual que en la compilación local; los avisos consultados por la app no equivalen a notificaciones push de Firebase.

## Validación

- 169 pruebas móviles aprobadas, sin fallos ni omisiones.
- CameraX actualizado de 1.3.4 a 1.4.2. Comprobadas las ocho bibliotecas ELF de arm64-v8a/x86_64: ningún segmento LOAD quedó por debajo de 16 KB.
- APK instalado y abierto en el emulador API 37. El escáner abrió sin cierres por bibliotecas nativas. No se ha probado todavía en el teléfono físico del usuario.
- Backend: 599 casos registrados aprobados y CI de GitHub completada correctamente.
- Comprobación remota de lectura de ambos roles: autenticación, RBAC, métricas, socios, planes, medios de pago, asistencia, pedidos, incidencias, borradores, áreas y existencias. Recepción recibe 403 en personal y reportes; responsable tiene acceso. Estas comprobaciones no crean operaciones financieras ni publican comunicaciones.

## Despliegue del soporte nuevo

La [PR 25 del backend](https://github.com/gymvip-upeu/gymvip-backend/pull/25) se integró en `develop`, commit `9f493bdd049623b7002fde24dfbab14e58afa951`. Incorpora la migración aditiva V54, solicitudes de planes, QR de recepción y correcciones de aislamiento de pedidos. La atención de una solicitud no activa ni cobra una membresía.

30 de noviembre de 2026, 14:47–14:49 (America/Lima): el redeploy quedó verificado desde la URL pública. Las rutas de solicitudes y challenge-qr respondieron 200. Se completaron 34/34 comprobaciones HTTP de lectura y permisos entre ambos roles. Desde el APK se mostró el QR dinámico y se abrió la lista de solicitudes sin el 404 de la versión anterior. No había solicitudes pendientes en Central; no se inventaron ventas ni membresías para llenar esa vista.

Comprobaciones realizadas con la sesión del responsable:

1. `GET /api/v1/membership-plan-requests`: 200 y lista de solicitudes.
2. `GET /api/v1/attendance/terminals/{id}/challenge-qr`: 200 para un terminal de su sede, con matriz QR y vencimiento.
3. Los endpoints anteriores y sus restricciones de permisos deben seguir funcionando.

La matriz remota recibida tenía 45 filas y 45 columnas, con refresco de 15 segundos y fecha de vencimiento. Se comprobó su formato y su representación visual en el APK. La decodificación del formato del desafío forma parte de la regresión HTTP automatizada del backend; no se registró una asistencia ficticia en el servidor público.

No es necesario recompilar el APK por este despliegue: conserva la misma URL. El APK online quedó abierto con el responsable en el emulador de Android Studio, y el contenedor local también quedó activo con el JAR final.
