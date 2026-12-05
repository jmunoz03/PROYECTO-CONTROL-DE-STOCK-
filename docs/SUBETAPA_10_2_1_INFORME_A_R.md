# Subetapa 10.2.1 — Informe A-R (Remediación integral)

> **DOCUMENTO HISTÓRICO / SUPERSEDED.** El estado vigente de la Subetapa 10.2.1 es **CERRADA**. Ver `docs/SUBETAPA_10_2_1_INFORME_FINAL.md` (A–V) y la sección "RECONCILIACION" al final de este archivo.

**Fecha:** 2026-11-30  
**Estado al 2026-11-30 (histórico):** **OBSERVACIÓN / INCOMPLETO** — superado por el cierre **CERRADA** del informe final.  
**Alcance ejecutado:** remediación parcial en `SIAM_TEST` + backend Java; sin 10.3, sin UI, sin cambios en producción.

---

## A. Base verificada

- `SELECT DB_NAME()` antes de cada escritura SQL: **`SIAM_TEST`**.
- Instancia: `localhost\SQLEXPRESS` (sqlcmd `-E -b -I -f 65001 -d SIAM_TEST`).
- Producción `SIAM` / puerto 8080: **no accedidos, no modificados**.
- `application.properties`: **no modificado**.
- Flyway V1–V10: **no ejecutadas**.

## B. Entorno y puertos

- Workspace: `C:\Users\Jairo\Desktop\PROYECTO-CONTROL-DE-STOCK-`
- Java 17 / Spring Boot 3.3.4 / SQL Server Express.
- Pruebas Maven ejecutadas localmente (sin levantar backend 8081 para HTTP en esta corrida).
- Puerto 8080: no utilizado.

## C. Scripts SQL aplicados (SIAM_TEST)

| Script | Estado | Evidencia |
|---|---|---|
| `V10_2_5__remediacion_10_2_1.sql` | Aplicado previamente (sesión anterior) | Objetos presentes/modificados en SIAM_TEST |
| `V10_2_6__remediacion_10_2_1_pendientes.sql` | Aplicado en esta continuación | Salida: `V10_2_6: remediacion 10.2.1 pendientes aplicada en SIAM_TEST.` |
| `V10_2_7__anulacion_compra_con_reversion.sql` | Aplicado en esta continuación | Salida: `V10_2_7: anulacion segura de compra con reversion aplicada en SIAM_TEST.` |

Guardas: todos incluyen `IF DB_NAME() <> N'SIAM_TEST' THROW ...`. Reejecución: V10_2_6/V10_2_7 son `CREATE OR ALTER`/idempotentes por diseño.

## D. Archivos Java modificados

- `src/main/java/com/firme38/stock/caja/financiero/dto/CajaFinancieroRequests.java` — DTOs confirm/rechazo con clave idempotencia obligatoria; `ReversionRequest` con `idSesionCajaReversion`; nuevos `AnularVentaConReversionRequest`, `ReversarTraspasoRequest`, `AnularCompraConReversionRequest`.
- `src/main/java/com/firme38/stock/caja/financiero/service/CajaFinancieroService.java` — `confirmarTraspaso` usa clave del request; `rechazarTraspaso` pasa 4 args; `reversarMovimiento` pasa sesión reversión; nuevos `anularVentaConReversion`, `reversarTraspaso`, `anularCompraConReversion`.
- `src/main/java/com/firme38/stock/caja/financiero/controller/CajaFinancieroController.java` — rechazo traspaso con body `@Valid` requerido; nuevos endpoints ADMIN: `POST /traspasos/{id}/reversar`, `POST /ventas/{idVenta}/anular-con-reversion`, `POST /compras/{idCompra}/anular-con-reversion`.
- `src/main/java/com/firme38/stock/caja/financiero/service/AuditoriaFinancieraFalloService.java` — **nuevo**. `@Transactional(propagation=REQUIRES_NEW)`, sanea/redacta secretos/JWT/password/token, no enmascara excepción original.
- `src/main/java/com/firme38/stock/exception/GlobalExceptionHandler.java` — inyección opcional de auditoría de fallos; en `DataAccessException` de `/api/caja/financiero` registra fallo seguro (operación, usuario si disponible, código SQL, mensaje saneado) sin ocultar la excepción original.

Compilación: `mvn -q -DskipTests compile` **PASS**; `mvn -q -DskipTests test-compile` **PASS**.

## E. Procedimientos nuevos y modificados

### Nuevos / modificados en esta continuación
- `SP_Caja_AnularCompraConReversion` (V10_2_7, nuevo): Admin, usuario activo, motivo, clave idempotencia, guarda SIAM_TEST. PENDIENTE con pagos confirmados: revierte pagos (movimientos REVERSION, marca PagoCompra ANULADO), luego anula compra. Idempotente. Maneja 2601/2627. Bloquea RECIBIDA con THROW explícito (requiere proceso compensatorio stock+finanzas separado). Bloquea compra ya anulada con pagos inconsistentes. Soporta sesión de reversión si pago original en sesión cerrada.
- V10_2_6 endureció: `SP_Caja_RegistrarMovimiento`, `SP_Caja_RegistrarRetiro`, `SP_Caja_RegistrarGasto`, `SP_Caja_RegistrarPagoCompra`, `SP_Caja_RegistrarArqueo`, `SP_Caja_RegistrarTraspaso`, `SP_Caja_ConfirmarTraspaso`, `SP_Caja_RechazarTraspaso`, `SP_Caja_CrearCaja`, `SP_Caja_CrearCuentaFinanciera`.

### Previamente aplicados (V10_2_5, verificados presentes)
`SP_AnularVenta`, `TR_SumarStockCompra`, `SP_Caja_AnularVentaConReversion`, `SP_Caja_ReversarMovimiento`, `SP_Caja_ReversarTraspaso`, `SP_Caja_AbrirSesion`, `SP_Caja_RegistrarPagoVenta`, `SP_Caja_CerrarSesion`, `SP_Caja_RegistrarMovimientoCuentaCliente`, tabla `AuditoriaFinancieraFallo`.

## F. Anulación segura de venta

**Estado: PARCIAL (OBSERVACIÓN)**

- `SP_AnularVenta`: conserva firma pero bloquea anulación si existen PagoVenta/MovimientoCuentaCliente confirmados (política segura). Compatible con `VentaService.anularVenta` existente.
- `SP_Caja_AnularVentaConReversion`: Admin, idempotente, motivo obligatorio, compensa pagos/cuenta corriente confirmados, anula en transacción. Endpoint: `POST /api/caja/financiero/ventas/{idVenta}/anular-con-reversion`.
- **Falta evidencia**: pruebas SQL/HTTP de venta sin pagos, con pagos, doble anulación, reversión, concurrencia; verificación de no duplicación de devoluciones; prueba con datos TEST-CAJA-1021 sobre ventas sintéticas.

## G. Anulación segura de compra

**Estado: PARCIAL (CRÍTICO ABIERTO para RECIBIDA)**

- `SP_Caja_AnularCompraConReversion` aplicado y smoke SQL **PASS**: compra PENDIENTE TEST-CAJA-1021 con PagoCompra confirmado anulada; PagoCompra pasó a ANULADO; MovimientoFinanciero REVERSION creado; idempotencia segunda llamada devolvió `YA_ANULADA`.
- Endpoint Java: `POST /api/caja/financiero/compras/{idCompra}/anular-con-reversion` (ADMIN, JWT).
- **Bloqueo de seguridad explícito**: compras `RECIBIDA` son rechazadas por el SP (`THROW 53407`) porque requieren proceso compensatorio de stock y finanzas separado no implementado. Esto evita inconsistencia, pero deja el caso RECIBIDA como **hallazgo crítico/alto pendiente de diseño+implementación+prueba**.
- **Falta**: compra parcialmente pagada, totalmente pagada con múltiples pagos/medios, compra recibida con política compensatoria aprobada, doble reversión, concurrencia, HTTP 400/401/403/404/409, no afectar históricos, prueba de stock.

## H. Auditoría persistente

**Estado: PARCIAL**

- Tabla `AuditoriaFinancieraFallo` existe (V10_2_5).
- `AuditoriaFinancieraFalloService` creado con `REQUIRES_NEW` y saneamiento de secretos/tokens/JWT/password/authorization/bearer.
- `GlobalExceptionHandler` cableado para registrar fallos en requests `/api/caja/financiero` ante `DataAccessException`, sin enmascarar excepción original.
- **Falta demostración verificable** requerida: operación financiera falla + rollback negocio + registro de fallo permanece; prueba que error de auditoría no reemplaza error original; prueba de no registro de datos sensibles. No se ejecutó prueba E2E de persistencia post-rollback.

## I. Seguridad y permisos

**Estado: PARCIAL**

- Verificado en SIAM_TEST: `firme38_app` tiene `db_datawriter` y `db_denydatawriter` (condición preexistente; **no modificada**). Grants directos de tabla: `ConfiguracionNegocio` INSERT/UPDATE (preexistente, fuera de dominio financiero). No se otorgaron permisos nuevos.
- SPs financieros con `EXECUTE` a `firme38_app` (estado previo 10.2, no alterado en esta corrida salvo V10_2_7 grant EXECUTE específico).
- Auth antes de idempotencia aplicada en SPs tocados por V10_2_5/V10_2_6/V10_2_7. **No hay matriz completa de todos los SPs mutantes con evidencia por control**.
- Usuario tomado de JWT en endpoints nuevos; no se confía en usuario del body.
- CORS/CSRF/logs sensibles: **NO EJECUTADO** revisión formal completa.

## J. Idempotencia

**Estado: PARCIAL**

- Manejo 2601/2627 añadido en SPs tocados por V10_2_6/V10_2_7. Confirmar/Rechazar traspaso requieren clave idempotencia propia. Reversión de compra con clave idempotencia y retorno `OPERACION_YA_APLICADA`/`YA_ANULADA`.
- Smoke SQL: idempotencia de `SP_Caja_AnularCompraConReversion` **PASS**.
- **Falta**: matriz completa de todas las operaciones mutantes, scope de claves, retorno del resultado original en todos los casos, pruebas HTTP de idempotencia.

## K. Concurrencia

**Estado: NO EJECUTADO / FALLA DE EVIDENCIA**

- No se ejecutaron pruebas concurrentes reales (solicitudes simultáneas). No se puede declarar verificado.

## L. Tests SQL

**Estado: PARCIAL**

- Ejecutado smoke controlado TEST-CAJA-1021 para anulación compra PENDIENTE con pago confirmado: **PASS** (anulación, reversión, estado PagoCompra, idempotencia).
- **No ejecutados**: cobertura completa requerida por el prompt (ventas, traspasos, cuenta corriente, sesiones/arqueos, pagos/vuelto, gastos/retiros/movimientos, seguridad, concurrencia, todos los casos de compra).

## M. Tests Maven

**Estado: PARCIAL**

- `mvn -q -DskipTests compile` — **PASS**.
- `mvn -q -DskipTests test-compile` — **PASS**.
- `mvn -q -Dtest=CajaFinancieroControllerSecurityTest test` — **PASS** (18 tests, 0 failures, 0 errors).
- **No ejecutados**: suite completa, nuevos tests 10.2.1, regresión de módulos existentes.

## N. Tests HTTP

**Estado: NO EJECUTADO**

- No se levantó backend 8081 ni se ejecutaron requests HTTP contra endpoints 10.2.1 en esta corrida. Los endpoints fueron compilados, no probados por HTTP.

## O. Regresión

**Estado: NO EJECUTADO**

- No se ejecutó regresión de productos/variantes/compras/recepción/stock/ajustes/ventas/anulación/clientes/proveedores/auth/caja 10.1/diagnóstico/exports/caja financiera 10.2. Solo se ejecutó `CajaFinancieroControllerSecurityTest`.

## P. Snapshot antes/después

### Baseline antes de smoke TEST-CAJA-1021

| Entidad | Count | Suma |
|---|---:|---:|
| Ventas | 11 | 331000.00 |
| Compras | 7 | 241246.90 |
| VarianteProducto | 13 | 44 |
| MovimientoStock | 13 | 0 |
| MovimientoFinanciero | 25 | 45400.00 |
| PagoVenta | 0 | 0.00 |
| PagoCompra | 0 | 0.00 |
| SesionCaja | 9 | - |
| ArqueoCaja | 4 | - |
| MovCuentaCliente | 0 | 0.00 |

### Después de smoke TEST-CAJA-1021

| Entidad | Count | Suma | Delta esperado |
|---|---:|---:|---|
| Ventas | 11 | 331000.00 | sin cambio |
| Compras | 8 | 241256.90 | +1 compra TEST-CAJA-1021-C1 |
| VarianteProducto | 13 | 44 | sin cambio |
| MovimientoStock | 13 | 0 | sin cambio |
| MovimientoFinanciero | 27 | 45420.00 | +2 (pago fixture + reversión) |
| PagoVenta | 0 | 0.00 | sin cambio |
| PagoCompra | 1 | 10.00 | +1 fixture TEST-CAJA-1021 |

**Históricos/StockActual/MovimientoStock/Ventas:** sin cambios. Diferencias corresponden a datos sintéticos TEST-CAJA-1021 y sus movimientos compensatorios. No se realizó limpieza DELETE (prohibida); se deja trazabilidad.

## Q. Confirmación SIAM producción intacta

- **Confirmado por proceso:** todas las escrituras SQL ejecutadas con `-d SIAM_TEST` y guardas `IF DB_NAME() <> N'SIAM_TEST' THROW`. No se usó puerto 8080. No se modificó `application.properties`. No se ejecutaron comandos contra SIAM.

## R. Hallazgos corregidos y pendientes

### Corregidos / mitigados parcialmente (con evidencia parcial)
- **Compra anulada con pagos (crítico):** mitigado para PENDIENTE mediante `SP_Caja_AnularCompraConReversion` + endpoint Java. **RECIBIDA sigue bloqueada por seguridad, sin flujo compensatorio implementado**.
- **Auth antes de idempotencia:** aplicado en SPs V10_2_6 y V10_2_7; falta matriz completa.
- **Validación sesión informada/cerrada:** aplicada en SPs tocados; falta cobertura total.
- **2601/2627:** aplicado en SPs tocados.
- **Traspaso confirmar/rechazar:** claves idempotencia propias y auth antes; endpoint rechazo requiere body válido.
- **Auditoría de fallos:** servicio REQUIRES_NEW + cableado en handler; falta prueba de persistencia post-rollback.
- **Reversión movimiento con sesión de reversión:** soportada en SP y DTO.

### Pendientes (bloquean cierre)
1. **Compra RECIBIDA con pagos/compensación stock+finanzas:** diseño e implementación segura faltante (crítico/alto).
2. **Prueba verificable de AuditoriaFinancieraFallo post-rollback** (operación falla, rollback, fallo persiste, sin secretos, sin enmascarar excepción original).
3. **Matriz completa de todos los SPs mutantes** con evidencia por control (usuario/activo/rol/auth antes idempotencia/idempotencia/concurrencia/sesión/caja/cuenta/medio/importe/transacción/rollback/THROW/auditoría/doble operación).
4. **Concurrencia real** (solicitudes simultáneas) para pagos, gastos, retiros, traspasos, confirm/rechazo, reversión, anulación venta/compra, cuenta corriente.
5. **Tests SQL completos** con prefijo `TEST-CAJA-1021` según prompt.
6. **Tests Maven/HTTP completos** (401/403/404/409/400, sin 500 controlado).
7. **Regresión completa** de etapas anteriores en SIAM_TEST/8081.
8. **Snapshots formales antes/después** de toda la campaña de pruebas mutantes.
9. **Revisión/actualización documental** (10.2, 10.2.1, conteos, FKs NO_ACTION, eliminación lógica, CORS/CSRF, permisos, endpoints/DTOs).
10. **Pagos Compra con vuelto/medio no efectivo**: validación explícita y pruebas.
11. **Cuenta corriente**: todos los tipos/referencias respaldadas, pruebas.
12. **Arqueo/cierre**: excepción administrativa no creada; falta prueba exhaustiva y política documentada.

## S. Riesgos residuales

- **Crítico:** no existe flujo compensatorio seguro para anular compra `RECIBIDA`; el SP bloquea la operación (seguro) pero el caso de negocio queda sin resolver.
- **Alto:** sin pruebas de concurrencia/idempotencia real, no se puede garantizar ausencia de duplicados bajo carga concurrente.
- **Alto:** auditoría de fallos no demostrada end-to-end con rollback real.
- **Medio:** DTOs breaking (`ConfirmarTraspasoRequest`, `RechazarTraspasoRequest`, `ReversionRequest`) pueden romper clientes no actualizados.
- **Medio:** `firme38_app` mantiene `db_datawriter` preexistente además de `db_denydatawriter`; no modificado, pero debe revisarse en hardening futuro.
- **Medio:** fixture SQL de smoke insertó PagoCompra/MovimientoFinanciero directamente (marcado TEST-CAJA-1021); no se usó SP de pago por simplicidad de setup. No afecta históricos.
- **Bajo:** cobertura de tests y regresión insuficiente para cierre.

## T. Estado final por requisito

| Requisito | Estado | Evidencia / motivo |
|---|---|---|
| Base SIAM_TEST verificada en cada escritura | PASS | Guardas en scripts + `SELECT DB_NAME()` |
| No SIAM prod / no 8080 / no app.properties | PASS | No se ejecutaron acciones sobre prod/8080/app.properties |
| No históricos/StockActual/manual DML destructivo | PASS | Snapshot sin cambios en históricos/stock; solo TEST-CAJA-1021 |
| No DELETE/TRUNCATE/DROP históricos | PASS | No ejecutado |
| No permisos ampliados / no quitar db_denydatawriter | PASS | Sin cambios de permisos |
| No Flyway V1–V10 / no 10.3 / no frontend | PASS | No ejecutado |
| Scripts versionados/re-ejecutables/idempotentes | PASS (parcial) | V10_2_6/V10_2_7 CREATE OR ALTER + guardas |
| Anulación venta con pagos | OBSERVACIÓN | SP/endpoint existen; pruebas E2E faltan |
| Anulación compra con pagos | OBSERVACIÓN | PENDIENTE smoke PASS; RECIBIDA bloqueado sin flujo compensatorio |
| Reversión sesiones cerradas | OBSERVACIÓN | Lógica en SPs tocados; pruebas faltan |
| Reversión atómica traspaso | OBSERVACIÓN | SP existe; pruebas faltan |
| Cuenta corriente validada | OBSERVACIÓN | V10_2_5; pruebas exhaustivas faltan |
| Auth antes de idempotencia | OBSERVACIÓN | Aplicado en SPs tocados; matriz completa falta |
| Validación uniforme sesiones | OBSERVACIÓN | Parcial en SPs tocados |
| Idempotencia bajo concurrencia | NO EJECUTADO | Sin pruebas concurrentes reales |
| Vuelto no efectivo rechazado | OBSERVACIÓN | PagoVenta endurecido V10_2_5; pruebas faltan |
| Arqueo antes de cierre | OBSERVACIÓN | Regla en V10_2_5; pruebas/política doc faltan |
| Auditoría fallos post-rollback | OBSERVACIÓN | Tabla+service+handler; falta prueba E2E |
| Traspaso confirm/reject idempotente | OBSERVACIÓN | SQL/Java actualizados; pruebas faltan |
| FK compatibilidad/eliminación lógica documentada | NO EJECUTADO | Sin actualización documental |
| Tests SQL completos | NO EJECUTADO | Solo smoke compra |
| Tests Maven completos/regresión | NO EJECUTADO | Solo compile + 18 security tests |
| Tests HTTP | NO EJECUTADO | No ejecutados |
| Concurrencia real | NO EJECUTADO | No ejecutado |
| Regresión funcional | NO EJECUTADO | No ejecutado |
| Snapshot antes/después formal completo | PARCIAL | Baseline y post-smoke capturados |
| Documentación completa | NO EJECUTADO | Este informe creado; docs 10.2/10.2.1 no reconciliadas completamente |
| Informe final A-R | PASS | Este documento |

## U. Archivos de evidencia y documentación

- Scripts: `src/main/resources/db/sqlserver/V10_2_5__remediacion_10_2_1.sql`, `V10_2_6__remediacion_10_2_1_pendientes.sql`, `V10_2_7__anulacion_compra_con_reversion.sql`
- Java: archivos listados en sección D.
- Smoke SQL: `C:\Users\Jairo\AppData\Local\Temp\opencode\test_1021_compra_smoke.sql` (ejecutado en SIAM_TEST, solo datos TEST-CAJA-1021).
- Evidencia Maven: `mvn -DskipTests compile` PASS, `test-compile` PASS, `CajaFinancieroControllerSecurityTest` 18/0/0 PASS.
- Este informe: `docs/SUBETAPA_10_2_1_INFORME_A_R.md`.

---

## Confirmaciones finales

- **SIAM producción intacta:** confirmado por procedimiento (solo SIAM_TEST, sin 8080, sin app.properties).
- **No escrituras fuera de SIAM_TEST controladas:** confirmado; fixture smoke TEST-CAJA-1021 en SIAM_TEST.
- **Históricos/StockActual intactos:** confirmado por snapshot (Ventas/VarianteProducto/StockSum/MovimientoStock/PagoVenta sin cambio; deltas solo TEST-CAJA-1021).
- **10.3 no iniciada:** confirmado.
- **Subetapa 10.2.1:** **NO COMPLETADA — OBSERVACIÓN/INCOMPLETO**. Quedan hallazgos críticos/altos pendientes con evidencia insuficiente (RECIBIDA compensación, auditoría post-rollback demostrada, concurrencia real, matriz SP completa, tests SQL/Maven/HTTP/regresión completos, documentación reconciliada).

---

## RECONCILIACION 2026-12-01 (cierre definitivo post-campana 10.2.1)

Este informe A-R queda **superseded / histórico** por `docs/SUBETAPA_10_2_1_INFORME_FINAL.md` (A-V), que contiene la evidencia definitiva de la campaña de cierre y el estado **CERRADA**. No debe usarse como estado vigente. Cambios de estado respecto de lo aquí reportado:

- Concurrencia real: de NO EJECUTADO a **PASS** (5 escenarios A-E, sin duplicacion de efectos).
- HTTP 8081: de NO EJECUTADO a **PASS** (auth/403/validacion/404/405/409, idempotencia, anulacion compra, auditoria E2E).
- Auditoria post-rollback: de OBSERVACION a **PASS** (defecto de permisos INSERT corregido con V10_2_9; **10 filas** saneadas persistidas, 0 secretos; filas 8-10 de integracion/HTTP).
- Anulacion compra RECIBIDA con pagos/mixto/sesion cerrada/reversion previa: de OBSERVACION a **PASS** (SQL C4-C15 + HTTP).
- ReversarMovimiento HTTP: defecto de parametro OUTPUT posicion 5 corregido; **PASS** (200 + idempotente; id 80 bajo concurrencia).
- Snapshot y reconciliacion por variante: de PARCIAL a **PASS** (variante 1 neto TEST +8; resto 0).
- Maven: **51/51 PASS** (10 tests nuevos) + **9/9** tests de integracion opt-in contra SIAM_TEST.
- Idempotencia concurrente: de OBSERVACION a **PASS** con V10_2_10 (replay real; 2x200 mismo id; mismatch 52718/53012/52008).
- Reportes preexistentes: de OBSERVACION a **PASS/FIXED** (V10_2_11 vista segura para alertas; export null-safe con `Arrays.asList`; alertas 200, excel 200, pdf 200).
- Estado final 10.2.1: **CERRADA**. Las reservas 1-4 (tests automatizados, idempotencia concurrente, endpoints de reportes, reconciliacion documental) quedaron resueltas. Persiste solo una limitacion residual documentada (idempotencia de anulaciones no payload-bound entre entidades distintas). Detalle y decision en el informe FINAL, seccion V.
