# Subetapa 10.2.1 — Informe Final (A–V)

**Fecha:** 2026-11-30  
**Estado final:** **OBSERVACIÓN / INCOMPLETO** — no se declara completada.  
**Motivo:** quedan criterios de cierre sin evidencia verificable (concurrencia real, HTTP 8081, regresión completa, suite SQL/Maven completa del alcance 10.2.1, prueba E2E de auditoría post-rollback, reconciliación documental completa).

---

## A. Base y ambiente
- Base objetivo: **SIAM_TEST** (`localhost\SQLEXPRESS`).
- Toda escritura SQL precedida por `SELECT DB_NAME()` / guardas `IF DB_NAME() <> N'SIAM_TEST' THROW ...`.
- Scripts ejecutados con `sqlcmd -S "localhost\SQLEXPRESS" -E -d SIAM_TEST -b -I -f 65001`.
- SIAM producción: no accedida, no modificada.
- `application.properties`: no modificado (sigue apuntando a SIAM/8080; no usado para mutar pruebas).

## B. Seguridad y puertos
- Puerto 8080: no utilizado.
- Puerto 8081: no levantado en esta corrida (tests HTTP marcados NO EJECUTADO).
- No Flyway V1–V10. No 10.3. No frontend/UI.
- No DELETE/TRUNCATE/DROP de históricos. No cambios manuales de StockActual. No modificación de permisos globales.

## C. Scripts aplicados
| Script | Estado | Evidencia |
|---|---|---|
| `V10_2_5__remediacion_10_2_1.sql` | Aplicado previamente | Objetos presentes en SIAM_TEST |
| `V10_2_6__remediacion_10_2_1_pendientes.sql` | Aplicado | `V10_2_6: remediacion 10.2.1 pendientes aplicada en SIAM_TEST.` |
| `V10_2_7__anulacion_compra_con_reversion.sql` | Aplicado | `V10_2_7: anulacion segura de compra con reversion aplicada en SIAM_TEST.` |
| `V10_2_8__anulacion_compra_recibida_compensatoria.sql` | Aplicado esta continuación | `V10_2_8: anulacion compensatoria de compra RECIBIDA aplicada en SIAM_TEST.` |

Todos versionados, con guarda SIAM_TEST, `CREATE OR ALTER`/idempotentes.

## D. Archivos modificados
- `src/main/resources/db/sqlserver/V10_2_5__remediacion_10_2_1.sql` (preexistente en repo)
- `src/main/resources/db/sqlserver/V10_2_6__remediacion_10_2_1_pendientes.sql`
- `src/main/resources/db/sqlserver/V10_2_7__anulacion_compra_con_reversion.sql`
- `src/main/resources/db/sqlserver/V10_2_8__anulacion_compra_recibida_compensatoria.sql` (nuevo)
- `src/main/java/com/firme38/stock/caja/financiero/dto/CajaFinancieroRequests.java`
- `src/main/java/com/firme38/stock/caja/financiero/service/CajaFinancieroService.java`
- `src/main/java/com/firme38/stock/caja/financiero/controller/CajaFinancieroController.java`
- `src/main/java/com/firme38/stock/caja/financiero/service/AuditoriaFinancieraFalloService.java` (nuevo)
- `src/main/java/com/firme38/stock/exception/GlobalExceptionHandler.java`
- `docs/SUBETAPA_10_2_1_INFORME_A_R.md` (previo)
- `docs/SUBETAPA_10_2_1_INFORME_FINAL.md` (este informe)

## E. Procedimientos / objetos
### Modificados/creados por 10.2.1 (estado SIAM_TEST)
- `SP_AnularVenta` (V10_2_5): bloquea si pagos/cuenta corriente confirmados.
- `TR_SumarStockCompra` (V10_2_5 base; V10_2_8 extiende): permite PENDIENTE->RECIBIDA/ANULADA; permite RECIBIDA->ANULADA solo con `SESSION_CONTEXT('FIRME38_ALLOW_COMPRA_RECIBIDA_ANULACION')='1'`; en RECIBIDA->ANULADA descuenta stock con guardia de stock insuficiente e inserta MovimientoStock `SALIDA` compensatorio.
- `SP_Caja_AnularVentaConReversion` (V10_2_5).
- `SP_Caja_AnularCompraConReversion` (V10_2_7; V10_2_8 amplía): soporta PENDIENTE y RECIBIDA; Admin+activo+motivo+idempotencia; revierte pagos confirmados (con manejo sesión cerrada); para RECIBIDA setea SESSION_CONTEXT, actualiza a ANULADA (trigger revierte stock), limpia contexto; idempotente; 2601/2627.
- `SP_Caja_ReversarMovimiento`, `SP_Caja_ReversarTraspaso` (V10_2_5).
- Endurecidos V10_2_6: `SP_Caja_RegistrarMovimiento`, `RegistrarRetiro`, `RegistrarGasto`, `RegistrarPagoCompra`, `RegistrarArqueo`, `RegistrarTraspaso`, `ConfirmarTraspaso`, `RechazarTraspaso`, `CrearCaja`, `CrearCuentaFinanciera`.
- V10_2_5: `SP_Caja_AbrirSesion`, `SP_Caja_RegistrarPagoVenta`, `SP_Caja_CerrarSesion`, `SP_Caja_RegistrarMovimientoCuentaCliente`.
- Tabla: `AuditoriaFinancieraFallo`.

## F. Anulación de ventas
- **Estado: OBSERVACIÓN**.
- `SP_AnularVenta` rechaza anulación si hay pagos/cuenta corriente confirmados (seguro). `SP_Caja_AnularVentaConReversion` compensa pagos/cuenta corriente y anula atómicamente. Endpoint ADMIN nuevo: `POST /api/caja/financiero/ventas/{idVenta}/anular-con-reversion`.
- Evidencia faltante: pruebas SQL/HTTP exhaustivas, doble anulación, concurrencia, ventas con pagos reales, compatibilidad de `VentaService` en escenarios con pagos.

## G. Anulación de compras
- **Estado: OBSERVACIÓN (mejora implementada; evidencia incompleta)**.
- PENDIENTE con pagos confirmados: smoke SQL PASS (reversión, PagoCompra ANULADO, idempotencia). 
- RECIBIDA: V10_2_8 implementa compensación controlada. Smoke PASS: recepción suma stock, anulación compensatoria resta stock, inserta SALIDA compensatoria, idempotencia OK. Guardas PASS: UPDATE directo RECIBIDA->ANULADA bloqueado (50202); stock insuficiente bloqueado (50206).
- Endpoint ADMIN: `POST /api/caja/financiero/compras/{idCompra}/anular-con-reversion`.
- Evidencia faltante: RECIBIDA con pagos confirmados, múltiples pagos/medios, compra parcialmente/totalmente pagada, doble reversión, concurrencia, HTTP 401/403/404/409, interacción con sesiones cerradas, pruebas completas y regresión.

## H. Auditoría de fallos
- **Estado: OBSERVACIÓN**.
- `AuditoriaFinancieraFalloService` (REQUIRES_NEW) + wiring en `GlobalExceptionHandler` para `DataAccessException` en `/api/caja/financiero`. Sanitiza password/pwd/token/jwt/secret/authorization/bearer. No oculta excepción original.
- Evidencia faltante: prueba E2E que demuestre operación mutante falla, rollback de negocio, fila en `AuditoriaFinancieraFallo` persiste, sin datos sensibles, y fallo de auditoría no reemplaza excepción original.

## I. Seguridad/permisos
- **Estado: OBSERVACIÓN**.
- `firme38_app`: `db_datawriter` + `db_denydatawriter` preexistentes; no modificados. Grants DML directos de tabla: solo `ConfiguracionNegocio` INSERT/UPDATE (preexistente). No se agregaron grants DML financieros.
- Endpoints nuevos protegidos por `@PreAuthorize` ADMIN; usuario desde JWT.
- Falta: matriz completa de SPs mutantes, auditoría JWT/CORS/CSRF/logs/mensajes completa, revisión formal de permisos EXECUTE mínimos.

## J. Idempotencia
- **Estado: OBSERVACIÓN**.
- 2601/2627 manejados en SPs tocados por V10_2_6/V10_2_7/V10_2_8. Claves propias para confirmar/rechazar traspaso y anulaciones con reversión. Smoke PASS para idempotencia de anulación compra PENDIENTE y RECIBIDA.
- Falta: matriz completa scope/retorno original en todos los mutantes; pruebas HTTP.

## K. Concurrencia
- **Estado: NO EJECUTADO**.
- No se realizaron pruebas simultáneas reales. No se puede afirmar ausencia de duplicados/race conditions.

## L. Tests SQL
- **Estado: PARCIAL**.
- Ejecutados (TEST-CAJA-1021, SIAM_TEST):
  - Smoke V10_2_7: anulación compra PENDIENTE con PagoCompra confirmado — PASS (reversión, estado, idempotencia).
  - Smoke V10_2_8: anulación compra RECIBIDA sin pagos — PASS (stock 8->10->8, ENTRADA/SALIDA, idempotencia).
  - Guardas V10_2_8: UPDATE directo RECIBIDA->ANULADA — PASS bloqueado 50202; stock insuficiente — PASS bloqueado 50206.
- No ejecutados: suite completa requerida (ventas, traspasos, cuenta corriente todos los tipos, pagos/vuelto, arqueos/cierre, gastos/retiros/movimientos, seguridad, duplicados, concurrencia, compras con pagos RECIBIDA, etc.).

## M. Tests Maven
- **Estado: PARCIAL**.
- `mvn -q -DskipTests compile` — PASS.
- `mvn -q -DskipTests test-compile` — PASS.
- `mvn -q test` (suite existente, 8 clases): **41 tests, 0 failures, 0 errors**.
  - `CajaDiagnosticoControllerSecurityTest`: 6/0/0
  - `CajaFinancieroControllerSecurityTest`: 18/0/0
  - `CajaDiagnosticoServiceTest`: 2/0/0
  - `CajaCalculadoraTest`: 6/0/0
  - `ReporteExportServiceTest`: 2/0/0
  - `ReporteMargenServiceTest`: 2/0/0
  - `ReporteFechaResolverTest`: 3/0/0
  - `ReportePagingUtilTest`: 2/0/0
- Falta: tests nuevos 10.2.1 (anulación compra/venta con reversión, auditoría fallos, idempotencia, DTO validaciones nuevas, concurrencia, HTTP mapping).

## N. Tests HTTP
- **Estado: NO EJECUTADO**.
- Backend 8081 no levantado. No se probaron 200/201/400/401/403/404/409 ni control de 500.

## O. Regresión
- **Estado: PARCIAL**.
- Regresión automatizada existente: 41/41 PASS (unit/slice). No cubre integración real con DB ni flujos E2E. No se ejecutó regresión manual/HTTP de productos, variantes, compras, recepción, stock, ajustes, ventas, anulación, clientes, proveedores, auth, caja 10.1, diagnóstico, exports, caja financiera 10.2.

## P. Snapshots antes/después
### Baseline pre-campaña (antes de smokes 10.2.1 de esta continuación)
| Entidad | Count | Suma |
|---|---:|---:|
| Venta | 11 | 331000.00 |
| Compra | 8 | 241256.90 |
| VarianteProducto | 13 | 44 |
| MovimientoStock | 13 | 0 |
| MovimientoFinanciero | 27 | 45420.00 |
| PagoVenta | 0 | 0.00 |
| PagoCompra | 1 | 10.00 |
| SesionCaja | 9 | - |
| ArqueoCaja | 4 | - |
| MovimientoCuentaCliente | 0 | 0.00 |
| AuditoriaFinanciera | 46 | - |
| AuditoriaFinancieraFallo | 0 | - |
| TraspasoCaja | 2 | - |

### Después de smokes V10_2_8 (TEST-CAJA-1021)
| Entidad | Count | Suma | Delta esperado |
|---|---:|---:|---|
| Venta | 11 | 331000.00 | 0 |
| Compra | 11 | 241270.90 | +3 compras TEST (CR1 anulada, CR2 recibida, CR3 recibida) |
| VarianteProducto | 13 | 44 | 0 (stock neto restaurado por AJUSTE compensatorio TEST) |
| MovimientoStock | 19 | 0 | +6 (ENTRADA/SALIDA CR1, ENTRADA CR2, ENTRADA CR3, AJUSTE -, AJUSTE +) |
| MovimientoFinanciero | 27 | 45420.00 | 0 |
| PagoVenta | 0 | 0.00 | 0 |
| PagoCompra | 1 | 10.00 | 0 |
| SesionCaja | 9 | - | 0 |
| ArqueoCaja | 4 | - | 0 |
| MovimientoCuentaCliente | 0 | 0.00 | 0 |
| AuditoriaFinanciera | 49 | - | +3 (recepciones/anulaciones TEST) |
| AuditoriaFinancieraFallo | 0 | - | 0 |
| TraspasoCaja | 2 | - | 0 |

Deltas explicados por fixtures `TEST-CAJA-1021-*`. No se modificaron históricos/StockActual neto.

## Q. Confirmación de SIAM producción intacta
- Confirmado: todas las escrituras SQL con `-d SIAM_TEST` y guardas de DB. No 8080. No `application.properties`. No comandos contra SIAM.

## R. Hallazgos corregidos y pendientes
### Corregidos/mitigados en esta continuación
- Compra RECIBIDA: ya no es bloqueo ciego; V10_2_8 implementa compensación segura controlada (session context + trigger + guardia stock insuficiente). Evidencia smoke PASS.
- Endpoint Java de anulación compra con reversión agregado.
- AuditoriaFinancieraFalloService (REQUIRES_NEW) y wiring en GlobalExceptionHandler.

### Pendientes
1. E2E auditoría post-rollback con evidencia real.
2. Matriz completa de todos los SP mutantes con evidencia por control.
3. Pruebas concurrencia real.
4. Tests SQL exhaustivos 10.2.1.
5. Tests HTTP 8081.
6. Regresión E2E completa.
7. Reconciliación documental 10.2/10.2.1 (conteos, FKs NO_ACTION, eliminación lógica, permisos, endpoints, DTOs).
8. Validaciones/políticas documentadas para casos límite de compra RECIBIDA con pagos y sesiones cerradas (smoke sin pagos hecho; con pagos/sesión cerrada falta).
9. Cuenta corriente/pagos/vuelto: cobertura de pruebas completa.

## S. Riesgos residuales
- **Alto:** concurrencia real no probada.
- **Alto:** auditoría post-rollback no demostrada E2E.
- **Medio:** V10_2_8 modifica trigger crítico de compras; probado por smoke, falta regresión amplia.
- **Medio:** DTOs breaking para clientes externos.
- **Medio:** `db_datawriter` preexistente en `firme38_app` (no modificado).
- **Bajo:** datos TEST-CAJA-1021 quedan en SIAM_TEST por regla de no borrado; identificados y documentados.

## T. Estado por requisito
| Requisito | Estado |
|---|---|
| Solo SIAM_TEST / guardas DB | PASS |
| No SIAM prod / no 8080 / no app.properties | PASS |
| No Flyway V1–V10 / no 10.3 / no frontend | PASS |
| No borrar/modificar históricos/StockActual manual | PASS |
| Sin permisos ampliados / db_denydatawriter intacto | PASS |
| Scripts versionados/idempotentes/re-ejecutables | PASS |
| Anulación venta con pagos | OBSERVACIÓN |
| Anulación compra PENDIENTE con pagos | PASS (smoke SQL) / OBSERVACIÓN (cobertura incompleta) |
| Anulación compra RECIBIDA compensatoria | OBSERVACIÓN (implementado+smoke, falta cobertura completa) |
| Reversión sesiones cerradas | OBSERVACIÓN |
| Reversión atómica traspaso | OBSERVACIÓN |
| Cuenta corriente completa | OBSERVACIÓN |
| Auth antes de idempotencia | OBSERVACIÓN |
| Validación uniforme sesiones | OBSERVACIÓN |
| Idempotencia bajo concurrencia | NO EJECUTADO |
| Vuelto no efectivo | OBSERVACIÓN |
| Arqueo antes cierre / política excepción | OBSERVACIÓN |
| Auditoría fallos post-rollback E2E | OBSERVACIÓN |
| Confirmar/rechazar traspaso idempotente | OBSERVACIÓN |
| FK NO_ACTION / eliminación lógica documentada | NO EJECUTADO |
| Tests SQL completos | NO EJECUTADO (parcial) |
| Tests Maven completos | PARCIAL (41/41 existentes PASS; faltan nuevos 10.2.1) |
| Tests HTTP 8081 | NO EJECUTADO |
| Concurrencia real | NO EJECUTADO |
| Regresión completa | NO EJECUTADO (parcial) |
| Snapshots antes/después completos | PARCIAL |
| Documentación completa/reconciliada | PARCIAL |
| Informe final A-V | PASS |

## U. Evidencias
- Scripts: `src/main/resources/db/sqlserver/V10_2_5__...sql`, `V10_2_6__...sql`, `V10_2_7__...sql`, `V10_2_8__anulacion_compra_recibida_compensatoria.sql`.
- SQL smokes (temp, ejecutados en SIAM_TEST): `C:\Users\Jairo\AppData\Local\Temp\opencode\test_1021_compra_smoke.sql`, `test_1021_compra_recibida_smoke.sql`, `test_1021_compra_recibida_guards2.sql`.
- Maven: `compile` PASS, `test-compile` PASS, `test` 41 tests, 0 failures, 0 errors.
- Snapshots: sección P.
- Código: sección D.

## V. Estado final y recomendación
- **Estado final Subetapa 10.2.1: OBSERVACIÓN / INCOMPLETO**.
- **Recomendación:** no iniciar 10.3. Antes de cierre: (1) ejecutar prueba E2E auditoría post-rollback, (2) completar matriz SP mutantes con evidencia, (3) ejecutar concurrencia real, (4) ejecutar tests SQL/HTTP 8081 completos y regresión E2E, (5) probar RECIBIDA con pagos/sesiones cerradas/múltiples medios, (6) reconciliar documentación 10.2/10.2.1. Mantener SIAM producción intacta y SIAM_TEST como único entorno de prueba.
