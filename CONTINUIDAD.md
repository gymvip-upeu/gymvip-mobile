# Continuidad · GYMVIP · móvil

**Corte documental:** 28 de diciembre de 2026. **Estado general:** Avanzado, con aceptación Android bloqueada.

Cliente móvil Kotlin Multiplatform/Compose. Usa el backend GYMVIP para autenticación y operación móvil.

## Punto de partida

- **Carpeta principal.** `codex/gymvip-mobile-session-28d` en `72812bd`, con salida Graphify y logs preexistentes locales.
- **Base con el avance citado.** `codex-worktrees/gymvip-mobile-phase2` → `codex/gymvip-mobile-phase3-qa` en `87be9c7`, con cambios sin commit en `App.kt`, `AuthRepositoryImpl.kt` y `MfaLoginRepositoryTest.kt`.
- Las referencias Git son las observadas localmente al preparar esta entrega. Las pruebas corresponden al commit y al ambiente indicados en los informes.

## Estado por frente

| Estado | Frente | Trabajo realizado y evidencia |
| --- | --- | --- |
| Completado en QA | APK y configuración de sesión de Fase III | `87be9c7` aísla sesiones y endpoint Android de QA, con 10/10 Desktop y APK QA firmado. Se conservaron las huellas de los APK QA y Fase II. |
| En desarrollo | Ajuste de sesión después de Fase III | El worktree conserva tres cambios sin commit. El backlog GYM-M01 a M04 aún exige revisar expiración, cambio de cuenta, errores, navegación, API QA y compilación del siguiente candidato. |
| Bloqueado | Instalación y aceptación física | ADB estaba vacío en el corte. Falta Android autorizado o emulador adecuado. La entrega iOS firmada sigue pendiente. |

## Roadmap para retomar

1. **P0.** Revisar y conservar el diff de los tres archivos del worktree. Probar sesión, MFA, cambio de cuenta, logout y restauración antes de guardar o empaquetar el ajuste.
2. **P0.** Verificar el APK de QA histórico contra su SHA-256, instalarlo en un Android autorizado y validar arranque, login, cambio de cuenta, QR y recorridos de socios. Registrar modelo, versión y resultado.
3. **P1.** Probar estados offline, permisos, agenda, avisos push y módulos restantes con la API QA. Firmar un candidato nuevo únicamente después de aprobar su revisión.

## Verificación y referencias

Informe de Fase IV y evidencias en `codex-worktrees/evidence/gymvip/`. APK QA SHA-256 `E2F3D402DB07AA3E246D27B208764B302741775EB204CD283263F6E6881D666E`. Consultar la [matriz V7](../documentos/GYM-VIP-V7/MATRIZ_CONTINUIDAD_ROADMAP.md).

- [Dossier de entrega del 27 de diciembre](../../../AcostaDev-Auditoria/2026-12-23/ACOSTADEV_HANDOVER_2026-12-27/04_GYMVIP.md)
- [Fase V de Codex](../../codex-worktrees/RESULTADO_CODEX_FASE_V_DESARROLLO_FUNCIONAL_28D.md) · [Backlog con criterios de aceptación](../../codex-worktrees/CODEX_BACKLOG_VIVO.md) · [Índice de continuidad](../../CONTINUIDAD_PROYECTOS.md)

**Escala.** No iniciado = trabajo pendiente sin implementación registrada. En inicio = análisis, diseño o prototipo. En desarrollo = implementación parcial. Desarrollo avanzado = funciones principales implementadas con pruebas focalizadas. En validación / candidato de entrega = revisión identificada con evidencia y aceptación pendiente. Completado = alcance descrito con criterio de cierre aprobado. Bloqueado señala una dependencia concreta.
