# Biblioteca, Bitácora y rutinas — iteración del 30 de noviembre de 2026

Rama de trabajo: `JorgeQuispe/mi-bitacora.ejercicios-v3`. Android 1.1.10, código 12.

## Cambios

- Biblioteca de 1,324 ejercicios: recuentos de Todos/Favoritos, resultados filtrados, controles de tarjetas/lista y medios ajustados sin recortar el movimiento.
- Bitácora: resumen y meta semanal conservados; calendario en ventana flotante central; logros mostrados al desbloquearse; selección múltiple de músculos y selector de rutina vinculada. Al guardar un registro se vuelve al calendario del mes correspondiente, con una verificación en cada día que tenga actividad guardada.
- Notas: edición en diálogo, vista previa compacta y lectura en diálogo. Hasta 100 palabras por nota nueva o modificada. Los textos anteriores se conservan sin truncarlos; es posible editar otros datos sin perderlos.
- Entreno: selector de ocho plantillas, con 32 bloques diarios y 150 entradas de ejercicios. Se mantienen las rutinas remotas de la cuenta en su propia sección plegable. Las plantillas son referencias, no asignaciones del entrenador.
- Plantillas locales identificadas por prefijos `template:` y `catalog:`. Al sincronizar se conserva el contrato REST: se envían identificadores nulos para referencias locales y nombres legibles. No se alteran las asignaciones del servidor.
- Las seis denominaciones sin imagen exacta en el dataset se indican expresamente: Face pull, Plancha abdominal, Zancadas con apoyo, Sentadilla sin peso, Bird dog y Rotación externa con banda. No se ilustra un movimiento con una imagen de otro.
- Las sesiones comienzan sin carga sugerida; pueden reutilizar una carga previamente registrada por esa cuenta. Los bloques por tiempo usan segundos y no generan volumen de carga.
- Calculadoras: ritmo/velocidad y estimación de duración con intervalos. IMC educativo de adultos, sin categorías ni metas de peso. El perfil físico continúa siendo opcional y conserva sus endpoints de guardado/eliminación.
- Mi semana: siete días editables, apertura de semanas guardadas, creación/actualización y serialización JSON segura de los textos. Se conservan objetivos, experiencia y preferencias existentes.

## Datos y conexiones

Bitácora permanece local, aislada por cuenta, con el mismo esquema SQLite y sin escribir sobre las sesiones de Entreno. Entreno conserva su cola y sincronización idempotente. Perfil y semanas usan los endpoints existentes. Si el servicio de semanas no responde, se conserva una copia local por cuenta, con aviso explícito. Al abrir una semana pendiente y guardarla de nuevo se reintenta contra el servidor; no se promete sincronización automática. Las copias con cambios pendientes no se sobrescriben con respuestas antiguas del servidor. No se cambió el backend en esta iteración.

Las plantillas se distribuyen como metadata en `training_templates.json`, a partir del documento facilitado por el usuario. Las imágenes siguen la configuración y atribuciones de la biblioteca existente. Validar su integridad con `node tools/validate_training_templates.mjs`.

Las calculadoras de actividad aplican relaciones matemáticas de distancia, tiempo, trabajo y descanso. La duración es estimada y no incluye desplazamientos ni pausas adicionales. El IMC de adultos se ofrece desde 20 años y no se aplica a adolescentes: [referencia CDC](https://www.cdc.gov/bmi/faq/). Las rutinas de cinco/seis días se identifican como opciones avanzadas para adultos; la adaptación de cargas, técnica y recuperación corresponde al entrenador. [Actividad física en niños y adolescentes — CDC](https://www.cdc.gov/physical-activity-basics/guidelines/children.html).

## Verificación

- `:composeApp:testDebugUnitTest :composeApp:assembleDebug`: 119 pruebas, cero fallos, errores u omisiones; compilación correcta. Los ajustes posteriores del filtro Equipo y de la ventana del calendario se compilaron y revisaron en el emulador.
- `node tools/validate_training_templates.mjs`: ocho sistemas, 32 bloques y 150 entradas, referencias válidas al catálogo.
- Instalación de Android 1.1.10/código 12 con `adb install -r`, conservando datos. Backend local configurado en `http://10.0.2.2:8081` y Firebase desactivado para esta compilación.
- Recorrido en Pixel 8 Pro: selector de sistemas/días, imágenes disponibles, biblioteca con tarjetas/lista sin filtro de Equipo, calendario en ventana central, selector muscular, diálogo de notas y selector de rutina vinculada. Cálculo de duración verificado en pantalla.
- El backend local no respondió al listado de semanas. Se añadió respaldo local por cuenta y pruebas de aislamiento, confirmación y conservación de cambios pendientes. No se acredita guardado remoto de semanas en este entorno.
- No se borraron registros del socio durante la revisión visual. Rama de entrega: `JorgeQuispe/mi-bitacora.ejercicios-v3`.
