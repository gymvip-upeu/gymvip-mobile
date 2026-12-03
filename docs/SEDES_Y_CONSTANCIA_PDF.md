# Sedes de la cuenta y constancia PDF — 1.1.19 (21)

Fecha: 2 de diciembre de 2026. Rama: `JorgeQuispe/apk-final-web-azure`.

## Cambiar sede desde Inicio

El botón de Inicio abría el directorio `/api/v1/public/gyms`: una sede registrada pero no publicada no aparecía allí. Ahora abre `BranchPickerScreen`, separado del explorador comercial. `BranchSelectionRepository` consulta `GET /api/v1/enterprise/branches` con la sesión activa. Muestra las sedes activas que autoriza el backend para esa cuenta; un socio normalmente recibe solo su sede asignada. No mezcla empresas ni amplía permisos.

La elección envía únicamente `preferredBranchId` a `PUT /api/v1/preferences`, sin sobrescribir las guías o el modo de experiencia. El nombre de Inicio cambia después de recibir la confirmación. Una preferencia no traslada la membresía ni cambia la sede operativa de los pedidos. Sin una elección guardada se muestra «Elige tu sede preferida», en lugar de una sede fija inventada.

La lista guardada se aísla por cuenta y servidor. Ante un fallo de red se puede consultar con aviso, pero no confirmar un cambio sin conexión. Un error 401/403 no se disfraza de lista vacía ni se evita con caché. Si el servidor realmente no devuelve sedes, se solicita revisar la asignación con recepción.

## Constancia descargable

El pedido consulta la misma ruta autenticada `GET /api/v1/member-app/orders/{id}/payment-receipt`. Se incorporan los campos que ya devuelve el backend `develop`: empresa, RUC, sede y dirección, socio, documento enmascarado, método, referencia, importes y retiro. No requiere migración ni redespliegue del backend.

`PaymentReceiptDialog` presenta esos datos con cierre en X, detalle por producto y descarga. `ReceiptPdf` genera un PDF A4 con texto seleccionable, importes, fecha en Lima, encabezado, tabla con continuación y numeración de páginas. Conserva las advertencias SANDBOX, devolución y revisión financiera. Es una **constancia interna**, no una boleta o factura SUNAT; no incluye JWT ni el token de retiro.

En Android 10 o superior se publica el archivo completo en `Descargas/GYMVIP` mediante MediaStore. Si falla la escritura, se elimina la entrada incompleta. En Android 7–9 se abre el selector de documentos del sistema, sin solicitar acceso general al almacenamiento. La descarga PDF se ofrece en Android; escritorio/iOS conservan la consulta y no presentan una descarga no implementada.

## APK e instalación

- Archivo en Descargas: `GYM-VIP-1.1.19-Azure.apk`.
- Aplicación: `com.gymvip.mobile.demo`; versión 1.1.19, código 21.
- Backend HTTPS de Azure conservado, igual que el catálogo y carrito sin conexión de 1.1.18.
- Mínimo Android 7 (API 24); APK universal con ARM de 32/64 bits y x86/x86_64.
- Misma firma de la entrega anterior. El script `tools/build-online-apk.ps1` valida firma y alineación antes de copiar el archivo, y obtiene la versión de los metadatos del APK.
- Tamaño final: 46.437.043 bytes. SHA-256: `9F97CE876660DA7826E9B3D7F11FB1769432B4D7FFB325E4FEF3581248FB61A1`.
- Probada actualización directa desde 1.1.18 sin desinstalar; un archivo de control privado de prueba sobrevivió y luego se eliminó.

## Verificación y límites

- 222 pruebas JVM: 0 fallos, errores u omisiones. Incluyen sedes no publicadas, errores de permisos, aislamiento, guardado confirmado y formato de la constancia.
- Pruebas Android sobre Pixel 8 Pro, imagen x86_64 de 16 KB: selector y confirmación de sede, botón de descarga, PDF de cuatro páginas con 35 productos, publicación completa del archivo y recuperación del carrito sin conexión.
- Revisión visual de ambas pantallas en tema oscuro y claro con escala de fuente 1,3; PDF revisado también con un segundo renderizador.
- Azure respondió HTTP 200 y `status: UP`.
- Las pruebas de sede y pago usan datos ficticios y un transporte controlado. No se hicieron cobros ni pedidos reales. La disponibilidad final de sedes y constancias depende de la cuenta y los registros reales del servidor.
- El teléfono físico no está conectado a ADB. El mensaje comunicado «La aplicación no se instaló» es genérico y no permite atribuir una causa concreta sin el diagnóstico del dispositivo. La instalación y la actualización verificadas corresponden al emulador, no sustituyen una prueba en ese teléfono.
- El flujo de selector de documentos de Android 7–9 está implementado, pero no se probó en un dispositivo de esas versiones.

Para reproducir con JDK 21 y Android SDK:

```powershell
./tools/build-online-apk.ps1
```
