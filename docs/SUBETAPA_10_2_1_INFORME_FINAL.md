# Subetapa 10.2.1 — Informe Final (A–V)

**Fecha de cierre:** 2026-12-01  
**Base:** `SIAM_TEST` (`localhost\SQLEXPRESS`, SQL Server 2025 Express)  
**Estado final:** **CERRADA** — las cuatro reservas de cierre quedaron resueltas con evidencia ejecutada (tests automatizados, idempotencia concurrente con replay, endpoints de reportes preexistentes corregidos y documentación reconciliada). Persiste una **limitación residual documentada** (no bloqueante) sobre la idempotencia de anulaciones entre entidades distintas; no corresponde a un flujo fallido.

> Regla respetada: no se declaró PASS sin evidencia real. Todo lo no ejecutado se marca **NO EJECUTADO** con motivo.

---

## A. Base y ambiente
- Base objetivo y única usada: **SIAM_TEST**.
- Toda escritura SQL precedida por `SELECT DB_NAME()` y guardas `IF DB_NAME() <> N'SIAM_TEST' THROW ...`.
- Scripts ejecutados con `sqlcmd -S "localhost\SQLEXPRESS" -E -d SIAM_TEST -b -I -f 65001`.
- Backend de pruebas levantado en **8081** con override de datasource a `databaseName=SIAM_TEST` (sin tocar `application.properties`).
- Conexiones efectivas del pool verificadas por `sys.dm_exec_sessions`: `login_name = firme38_app`, `DB_NAME(database_id) = SIAM_TEST`.
- SIAM producción: **no accedida, no modificada**.
- `application.properties`: **no modificado** (sigue apuntando a SIAM/8080; no se usó para mutar pruebas).

## B. Seguridad y puertos
- Puerto **8080**: no utilizado.
- Puerto **8081**: usado solo para pruebas backend contra SIAM_TEST; backend detenido y puerto cerrado al finalizar.
- No Flyway V1–V10. No 10.3. No frontend/UI.
- No `DELETE`/`TRUNCATE`/`DROP` de históricos ni de datos TEST. No cambios manuales de `StockActual`.
- Permisos globales **sin cambios**: `db_datawriter` / `db_denydatawriter` de `firme38_app` intactos; no se agregaron grants DML amplios de tabla.
- Permisos nuevos, todos acotados por objeto:
  - `GRANT EXECUTE` sobre `dbo.SP_AuditoriaFinancieraFallo_Registrar` (V10_2_9).
  - `GRANT EXECUTE` sobre los 4 SP de replay idempotente (V10_2_10).
  - `GRANT SELECT` sobre `dbo.vw_ReporteAlertasStock` (V10_2_11), apoyado en *ownership chaining*; la tabla base `dbo.AlertaStock` sigue denegada.

## C. Scripts aplicados (versionados)
| Script | Estado | Evidencia |
|---|---|---|
| `V10_2_5__remediacion_10_2_1.sql` | Aplicado (campaña previa) | Objetos presentes en SIAM_TEST |
| `V10_2_6__remediacion_10_2_1_pendientes.sql` | Aplicado (campaña previa) | `V10_2_6: ... aplicada en SIAM_TEST.` |
| `V10_2_7__anulacion_compra_con_reversion.sql` | Aplicado (campaña previa) | `V10_2_7: ... aplicada en SIAM_TEST.` |
| `V10_2_8__anulacion_compra_recibida_compensatoria.sql` | Aplicado (campaña previa) | `V10_2_8: ... aplicada en SIAM_TEST.` |
| `V10_2_9__auditoria_fallo_persistencia_segura.sql` | **Nuevo, aplicado** | SP + `GRANT EXECUTE` verificados; persistencia E2E |
| `V10_2_10__idempotencia_concurrente_replay.sql` | **Nuevo, aplicado** | 4 SP con `REPLAY_OK`; `EXECUTE` presentes; replay secuencial y concurrente PASS |
| `V10_2_11__reporte_alertas_stock_vista_segura.sql` | **Nuevo, aplicado** | Vista devuelve 11 filas; `firme38_app` con SELECT solo en la vista |

Todos con guarda SIAM_TEST, `CREATE OR ALTER`/idempotentes y re-ejecutables.

## D. Archivos modificados / nuevos
### Cambios de esta campaña (uncommitted)
- `src/main/resources/db/sqlserver/V10_2_9__auditoria_fallo_persistencia_segura.sql` (nuevo): SP `SP_AuditoriaFinancieraFallo_Registrar` con `EXECUTE AS OWNER` + `GRANT EXECUTE` acotado.
- `src/main/resources/db/sqlserver/V10_2_10__idempotencia_concurrente_replay.sql` (nuevo): replay idempotente para pago de compra, reversión, pago de venta y apertura de sesión.
- `src/main/resources/db/sqlserver/V10_2_11__reporte_alertas_stock_vista_segura.sql` (nuevo): vista `dbo.vw_ReporteAlertasStock` + `GRANT SELECT` acotado.
- `src/main/java/com/firme38/stock/caja/financiero/service/AuditoriaFinancieraFalloService.java`: persiste vía SP (ya no `INSERT` directo).
- `src/main/java/com/firme38/stock/caja/financiero/service/CajaFinancieroService.java`: `reversarMovimiento` usa `CallableStatement` explícito (OUTPUT en posición 5 + entrada 6).
- `src/main/java/com/firme38/stock/report/service/ReporteStockService.java`: consulta `dbo.vw_ReporteAlertasStock`.
- `src/main/java/com/firme38/stock/report/controller/ReporteMovimientoController.java`: filas de export con `Arrays.asList` (tolera columnas nulas).
- Tests nuevos:
  - `src/test/java/com/firme38/stock/caja/financiero/service/AuditoriaFinancieraFalloServiceTest.java` (6)
  - `src/test/java/com/firme38/stock/caja/financiero/service/CajaFinancieroServiceReversarTest.java` (2)
  - `src/test/java/com/firme38/stock/report/controller/ReporteMovimientoControllerExportTest.java` (2)
  - `src/test/java/com/firme38/stock/integration/Subetapa1021SiamTestIntegrationTest.java` (9, opt-in)
- Documentación: `docs/SUBETAPA_10_2_1_INFORME_FINAL.md`, `docs/SUBETAPA_10_2_1_INFORME_A_R.md`, `docs/SUBETAPA_10_2_CAJA_BALANCE.md`.

### Base ya presente en HEAD (no modificada en esta campaña)
- `V10_2_5`–`V10_2_8`, `CajaFinancieroRequests`, `CajaFinancieroController`, `GlobalExceptionHandler` (handler `DataAccessException → 400` + wiring de auditoría), tabla `AuditoriaFinancieraFallo`.

## E. Procedimientos / objetos (estado SIAM_TEST)
- `SP_AnularVenta` (V10_2_5): bloquea si hay pagos/cuenta corriente confirmados.
- `TR_SumarStockCompra` (V10_2_5 + V10_2_8): PENDIENTE→RECIBIDA/ANULADA; RECIBIDA→ANULADA solo con `SESSION_CONTEXT('FIRME38_ALLOW_COMPRA_RECIBIDA_ANULACION')='1'`; guardia de stock insuficiente; inserta `MovimientoStock` `SALIDA` compensatorio.
- `SP_Caja_AnularVentaConReversion` (V10_2_5).
- `SP_Caja_AnularCompraConReversion` (V10_2_7 + V10_2_8): soporta PENDIENTE y RECIBIDA; Admin + activo + motivo + clave; revierte pagos confirmados manejando sesión cerrada; para RECIBIDA setea/limpia SESSION_CONTEXT; idempotente; maneja 2601/2627.
- `SP_Caja_ReversarMovimiento`, `SP_Caja_ReversarTraspaso` (V10_2_5).
- Endurecidos V10_2_6: `RegistrarMovimiento`, `RegistrarRetiro`, `RegistrarGasto`, `RegistrarPagoCompra`, `RegistrarArqueo`, `RegistrarTraspaso`, `ConfirmarTraspaso`, `RechazarTraspaso`, `CrearCaja`, `CrearCuentaFinanciera`.
- V10_2_5: `AbrirSesion`, `RegistrarPagoVenta`, `CerrarSesion`, `RegistrarMovimientoCuentaCliente`.
- V10_2_9: `SP_AuditoriaFinancieraFallo_Registrar` (nuevo) + tabla `AuditoriaFinancieraFallo`.
- V10_2_10: SP de replay idempotente para `PagoCompra`, `ReversarMovimiento`, `PagoVenta` y `AbrirSesion` (misma clave + mismo payload → mismo id; payload distinto → error de negocio).
- V10_2_11: `dbo.vw_ReporteAlertasStock` (vista de solo lectura) + `GRANT SELECT` acotado.

## F. Anulación de ventas
- **Estado: PASS (SQL + HTTP).**
- `SP_AnularVenta` bloquea cuando existen pagos/cuenta corriente confirmados (código 50014) — evidencia SQL PASS.
- `SP_Caja_AnularVentaConReversion` compensa pagos/cuenta corriente y anula atómicamente — PASS.
- Endpoint ADMIN `POST /api/caja/financiero/ventas/{idVenta}/anular-con-reversion` — cubierto por suite de seguridad HTTP y por la suite de integración (venta + cobro → anulación revierte cobro y stock).
- Doble anulación: bloqueada con mensaje de negocio, estado consistente.
- Pago sobre venta anulada: bloqueado (52607).
- Restauración de stock por devolución: PASS (`MovimientoStock` `DEVOLUCION`).

## G. Anulación de compras (PENDIENTE y RECIBIDA)
- **Estado: PASS (SQL + HTTP + integración).**
- **PENDIENTE con pagos confirmados:** revierte pagos (movimientos `REVERSION`, `PagoCompra → ANULADO`), anula compra, idempotente — PASS.
- **RECIBIDA sin pagos y con pagos:** V10_2_8 compensa stock con `SALIDA`, revierte pagos, anula; idempotente — PASS.
- Casos ejecutados (TEST-CAJA-1021): C4 sin pago; C5 un pago; C6 dos pagos parciales; C7 mixto EFECTIVO+BANCO; C8 pago con sesión cerrada (bloqueo 53410, luego OK con sesión de reversión); C9 sesión de reversión inválida (53411); C13 reversión previa (53409); C14/C15 vía HTTP.
- Guardas: 53402 (no existe), 53403 (motivo), 53404 (autorización), 53405 (clave), 53409 (reversión previa), 53410 (sesión cerrada), 53411 (sesión de reversión inválida) — PASS.
- `TR_SumarStockCompra`: UPDATE directo RECIBIDA→ANULADA sin contexto → bloqueado **50202**; stock insuficiente → **50206**; transición autorizada → `SALIDA` compensatoria — PASS.
- Doble anulación misma/diferente clave → `YA_ANULADA` / bloqueo consistente; stock no se altera dos veces — PASS.
- **Concurrencia same-key (compra 23, 2 POST paralelos):** ambos 200, **un solo efecto**: `ANULADA`, exactamente 1 `ENTRADA` + 1 `SALIDA` (neto 0) — PASS.
- Integración: compra RECIBIDA → stock +1; anulación → stock vuelve al inicial, estado `ANULADA`, exactamente 1 `SALIDA` compensatoria — PASS.

## H. Auditoría de fallos (E2E post-rollback)
- **Estado: PASS (E2E real persistido, 10 filas).**
- Defecto detectado y corregido: `firme38_app` no tenía `INSERT` directo sobre `AuditoriaFinancieraFallo` (error 229); la auditoría nunca se persistía. Fix: `SP_AuditoriaFinancieraFallo_Registrar` (`EXECUTE AS OWNER`) + `GRANT EXECUTE` acotado; el servicio ahora invoca el SP (sin DML directo, roles intactos).
- E2E: `POST /compras/19/anular-con-reversion` → **400** por reversión previa; la compra 19 permanece `RECIBIDA`, sin nuevo pago anulado, y se persiste fila de auditoría.
- Filas persistidas (10), todas saneadas y sin secretos:
  | Id | Operación | Código | Detalle |
  |---:|---|---:|---|
  | 1 | `POST /compras/19/anular-con-reversion` | 53409 | reversión previa detectada |
  | 2 | `POST /pagos-compra` | 52707 | compra totalmente pagada |
  | 3 | `POST /movimientos/58/reversar` | 53007 | movimiento ya reversado |
  | 4 | `POST /sesiones` | 52006 | caja ya tiene sesión abierta |
  | 5 | `POST /traspasos` | 52910 | usuario saliente no titular |
  | 6 | `POST /traspasos` | 52903 | saliente y entrante iguales |
  | 7 | `POST /traspasos/5/confirmar` | 52926 | traspaso no pendiente |
  | 8 | `IT_AUDITORIA_FALLO` (integración) | 52718 | persistencia vía SP (token TEST verificado con `sqlcmd -E`) |
  | 9 | `POST /pagos-compra` (HTTP) | 52718 | payload distinto sobre clave reusada |
  | 10 | `POST /movimientos/80/reversar` (HTTP) | 53012 | clave reusada para otro movimiento |
- Escaneo de secretos (`Bearer`, `password`, `token`, `eyJ`, `Retiro1098`): **0 coincidencias**.
- `REQUIRES_NEW` cumple: la auditoría sobrevive al rollback de la operación principal (filas 9–10 son errores de negocio HTTP cuyo rollback no impidió la persistencia) y no enmascara la excepción original.

## I. Seguridad / permisos
- **Estado: PASS.**
- Endpoints ADMIN protegidos por `@PreAuthorize`; usuario operador desde JWT (nunca del cuerpo).
- HTTP verificado: 401 sin token, 401 credenciales inválidas, 403 vendedor en endpoint ADMIN, 400 validación, 404 sesión inexistente, 405 método, 409 duplicado.
- `firme38_app`: `db_datawriter`+`db_denydatawriter` preexistentes **sin cambios**; sin grants DML financieros nuevos.
- Grants `EXECUTE` por objeto; V10_2_9/V10_2_10 agregan solo `EXECUTE` de sus SP.
- V10_2_11: `firme38_app` tiene `SELECT` sobre `dbo.vw_ReporteAlertasStock` y **no** sobre `dbo.AlertaStock` (acceso directo sigue denegado con error 229, verificado por prueba de integración).

## J. Idempotencia
- **Estado: PASS (secuencial y concurrente).**
- Claves propias en confirmar/rechazar traspaso, movimientos, gastos, retiros, pagos, arqueos y anulaciones con reversión.
- **Replay real (V10_2_10)** para las 4 operaciones financieras críticas:
  - Secuencial (integración): `PagoCompra` replay devuelve el mismo id 11; payload distinto → **52718**. `Reversar` replay devuelve el mismo id 63; otro movimiento → **53012**. `AbrirSesion` replay devuelve la sesión 12; otro importe → **52008**.
  - HTTP: `PagoCompra` replay 200 id 24; payload distinto → **400**. `Reversar` replay 200 id 80; otro movimiento → **400**.
- Bajo **carrera real** (2 solicitudes simultáneas, misma clave): ambas reciben **200 con el mismo id** (pago 24; reversión 80); un solo efecto en base. Ya no hay perdedor con 400.
- Payload distinto sobre clave reusada se rechaza con códigos de negocio 52718/52619/53012/52008 y se audita.
- `2601/2627` manejados en SPs de V10_2_6/7/8/10.

## K. Concurrencia real (HTTP paralelo, backend 8081 → SIAM_TEST)
Ejecutada con `HttpClient` y tareas HTTP calientes lanzadas simultáneamente; además, concurrencia JDBC en la suite de integración.

| # | Escenario | Resultado HTTP | Invariante DB | Veredicto |
|---|---|---|---|---|
| A | Mismo pago compra, misma clave ×2 (HTTP) | **2×200**, mismo id **24** | `PagoCompra` 24 = 1 fila/5.00; 1 movimiento `PAGO_COMPRA` | PASS (replay + un solo efecto) |
| B | Misma reversión movimiento 77, misma clave ×2 (HTTP) | **2×200**, mismo id **80** | Exactamente 1 `REVERSION` de 77; movimiento 80 es `REVERSION` de 77 | PASS |
| C | Pago compra concurrente (integración JDBC) | misma id en ambas | 1 `PagoCompra`, 1 movimiento | PASS |
| D | Reversión concurrente (integración JDBC) | misma id en ambas | 1 sola reversión | PASS |
| E | Misma anulación compra 23, misma clave ×2 | 2×200 | Compra `ANULADA`; 1 ENTRADA + 1 SALIDA (neto 0) | PASS (un solo efecto) |
| F | Abrir sesión caja 2, misma clave ×2 | replay 200 (sesión 12) | 1 sola sesión nueva (12 ABIERTA) | PASS |
| G | Confirmar vs rechazar traspaso 5 en paralelo | rechazar 200; confirmar 400 (52926) | Traspaso 5 `RECHAZADO`; 0 créditos a destino | PASS (un solo estado terminal) |

- Los 400 restantes (G, payload distinto) son fallas de negocio auditadas, no errores 500 ni corrupción.
- **NO EJECUTADO:** prueba de múltiples instancias del backend (solo una instancia 8081); no aplica al alcance actual.

## L. Tests SQL (campaña SIAM_TEST)
**Estado: PASS (alcance 10.2.1).** Cubiertos y verificados:
- Compras PENDIENTE/RECIBIDA: C4–C15 (sin pago, 1 pago, 2 parciales, mixto efectivo+banco, sesión cerrada + reversión, sesión inválida, reversión previa, same/different key, pre-reversión).
- Replay idempotente (V10_2_10): pago compra, reversión, apertura de sesión y pago venta; match → mismo id; mismatch → código de negocio.
- Gastos (52506/52514), Retiros (52407/52404), Movimientos manuales (idempotencia + reversión).
- Traspasos: crear/confirmar/doble-confirmar/reversar/doble-reversar/no-admin (53304)/rechazar/doble-rechazar/confirmar rechazado (52926) + carrera confirmar-vs-rechazar.
- Cuenta corriente: DEUDA/PAGO/DEVOLUCION/CANCELACION y negativos 53112/53111/53108/53110/53109.
- Ventas: pago/vuelto (52618/52609), `SP_AnularVenta` (50014), anulación segura, doble anulación, pago sobre anulada (52607), restauración de stock.
- Arqueo/cierre: 52108/52807/52809/52105/52806 + arqueo/cierre válido + cierre idempotente.
- **NO EJECUTADO:** pruebas de carga/estrés sostenido y failover (fuera del alcance 10.2.1).

### L.1 Matriz de SP mutantes (guardas)
> Convención: PASS = evidencia ejecutada; NO EJECUTADO = no se forzó ese mutante; NO APLICA = el SP no tiene ese control.

| SP | Mutante / condición | Guarda observada | Veredicto |
|---|---|---|---|
| `SP_Caja_AnularCompraConReversion` | no Admin / inactivo | 53404 | PASS |
| ídem | sin motivo | 53403 | PASS |
| ídem | sin clave idempotencia | 53405 | PASS |
| ídem | compra inexistente | 53402 | PASS |
| ídem | reversión previa de pago | 53409 | PASS |
| ídem | pago en sesión cerrada | 53410 (con reversión compensatoria) | PASS |
| ídem | sesión de reversión inválida | 53411 | PASS |
| ídem | doble anulación | `YA_ANULADA` / idempotente | PASS |
| ídem | concurrencia misma clave | 1 solo efecto | PASS |
| `TR_SumarStockCompra` | RECIBIDA→ANULADA sin contexto | 50202 | PASS |
| ídem | stock insuficiente | 50206 | PASS |
| ídem | transición autorizada | `SALIDA` compensatoria | PASS |
| `SP_Caja_RegistrarPagoCompra` | compra ya pagada | 52707 | PASS |
| ídem | concurrencia misma clave | 1 pago + replay mismo id | PASS |
| ídem | payload distinto misma clave | 52718 | PASS |
| ídem | pago con sesión cerrada | 53410 (vía anulación) | PASS |
| `SP_Caja_ReversarMovimiento` | movimiento ya reversado | 53007 | PASS |
| ídem | doble reversión secuencial | mismo id | PASS |
| ídem | doble reversión concurrente | 1 reversión + mismo id | PASS |
| ídem | misma clave para otro movimiento | 53012 | PASS |
| `SP_Caja_AbrirSesion` | caja ya abierta | 52006 | PASS |
| ídem | replay misma clave | misma sesión (12) | PASS |
| ídem | misma clave, otro importe | 52008 | PASS |
| `SP_Caja_RegistrarGasto` | categoría/medio inválido, duplicado | 52506/52514 | PASS |
| `SP_Caja_RegistrarRetiro` | sesión inválida / duplicado | 52407/52404 | PASS |
| `SP_Caja_CrearTraspaso` | no titular / mismo usuario | 52910/52903 | PASS |
| `SP_Caja_ConfirmarTraspaso` | no pendiente | 52926 | PASS |
| `SP_Caja_RechazarTraspaso` | doble rechazo | idempotente/bloqueo | PASS |
| `SP_Caja_ReversarTraspaso` | fuera de estado / no Admin | 53304 / bloqueo | PASS |
| `SP_Caja_RegistrarMovimientoCuentaCliente` | tipo/signo/importe/estado inválidos | 53112/53111/53108/53110/53109 | PASS |
| `SP_RegistrarPagoVenta` | vuelto sobre no efectivo | 52618 | PASS |
| `SP_AnularVenta` | pagos/CC confirmados | 50014 | PASS |
| `SP_Caja_AnularVentaConReversion` | pago sobre venta anulada | 52607 | PASS |
| `SP_Caja_RegistrarArqueo` | arqueo inválido / doble | 52108/52807 | PASS |
| `SP_Caja_CerrarSesion` | cierre inválido / doble | 52809/52105/52806 | PASS |
| `SP_AuditoriaFinancieraFallo_Registrar` | persistencia con `EXECUTE AS OWNER` | filas 1–10 | PASS |
| `dbo.vw_ReporteAlertasStock` | lectura por `firme38_app` | 11 filas; tabla base denegada 229 | PASS |

## M. Tests Maven
- **Estado: PASS.**
- `mvn test`: **51 tests, 0 failures, 0 errors, 0 skipped — BUILD SUCCESS (exit 0)**.
  - `CajaDiagnosticoControllerSecurityTest`: 6
  - `CajaFinancieroControllerSecurityTest`: 18
  - `CajaDiagnosticoServiceTest`: 2
  - `CajaCalculadoraTest`: 6
  - `ReporteExportServiceTest`: 2
  - `ReporteMargenServiceTest`: 2
  - `ReporteFechaResolverTest`: 3
  - `ReportePagingUtilTest`: 2
  - `AuditoriaFinancieraFalloServiceTest`: **6** (nuevo)
  - `CajaFinancieroServiceReversarTest`: **2** (nuevo)
  - `ReporteMovimientoControllerExportTest`: **2** (nuevo)
- **Suite de integración opt-in** `Subetapa1021SiamTestIntegrationTest`: **9 tests, 0 failures, 0 errors, 0 skipped** con `SIAM_TEST_INTEGRATION=true` y `SIAM_TEST_DB_PASSWORD`.
  - Cobertura: replay+mismatch de `PagoCompra`, `ReversarMovimiento` y `AbrirSesion`; concurrencia de pago y reversión; anulación compra RECIBIDA con compensación de stock; anulación venta + reversión de cobro; vista de alertas legible sin permiso sobre tabla base (229); persistencia de auditoría vía SP.
  - Guardas de la suite: verifica `DB_NAME() = SIAM_TEST` antes de escribir; datos con prefijo `TEST-CAJA-1021`; no borra datos; escrituras solo vía SP.
- `mvn -DskipTests compile` / `test-compile`: PASS (exit 0).

## N. Tests HTTP (8081)
- **Estado: PASS (alcance 10.2.1).**
- Login admin 200; credenciales malas 401; sin token 401; vendedor en ADMIN 403; validación 400; sesión inexistente 404; método 405; JSON malformado 400; cliente duplicado 409; cliente nuevo 201.
- **Reserva 3 (reportes preexistentes):**
  - `GET /api/reportes/stock/alertas` → **200** (vista segura).
  - `GET /api/reportes/movimientos/export/excel` → **200** (6433 bytes).
  - `GET /api/reportes/movimientos/export/pdf` → **200** (4091 bytes).
- **Reserva 2 (idempotencia concurrente):**
  - `POST /pagos-compra` ×2 concurrente → **2×200**, id 24; replay → 200 id 24; payload distinto → 400.
  - `POST /movimientos/{id}/reversar` ×2 concurrente → **2×200**, id 80; replay → 200 id 80; otro movimiento → 400.
- Reads financieros: cuentas, medios de pago, categorías, sesiones, movimientos, gastos, arqueos, traspasos, resumen, liquidaciones, cuenta cliente, pendiente/pagos de compra — todos 200.
- Backend detenido al finalizar la campaña (puerto 8081 cerrado).

## O. Regresión
- **Estado: PASS.**
- GET 200: productos, variantes, movimientos-stock, compras, ventas, proveedores, clientes, marcas, colores, segmentos, talles, usuarios, caja/diagnóstico, diagnóstico export excel, reportes dashboard, stock/resumen, stock/detalle, ventas/resumen, ventas/detalle, compras/resumen, compras/detalle, compras/productos, movimientos, ganancias/resumen, ganancias/detalle, productos-mas-vendidos.
- **Fallas preexistentes detectadas y corregidas (Reserva 3):**
  1. `GET /api/reportes/stock/alertas` fallaba 400 porque `firme38_app` no tenía `SELECT` sobre `dbo.AlertaStock`. **Corregido** con vista `dbo.vw_ReporteAlertasStock` + `GRANT SELECT` acotado (V10_2_11), sin otorgar acceso a la tabla base.
  2. `GET /api/reportes/movimientos/export/excel|pdf` fallaba 500 por `List.of(...)` con columnas nulas. **Corregido** con `Arrays.asList` null-safe en el controller.
- No quedan errores preexistentes abiertos dentro del alcance verificado.

## P. Snapshots y reconciliación
### Snapshot final (SIAM_TEST)
| Entidad | Count | Suma |
|---|---:|---:|
| Venta | 15 | 403000 |
| Compra | 41 | 241420 |
| VarianteProducto | 13 | 52 (stock total) |
| MovimientoStock | 49 | 36 |
| MovimientoFinanciero | 80 | 101075 |
| PagoCompra | 24 | 125 |
| PagoVenta | 2 | 27000 |
| SesionCaja | 12 | — |
| ArqueoCaja | 5 | — |
| MovimientoCuentaCliente | 5 | 54000 |
| TraspasoCaja | 5 | — |
| AuditoriaFinancieraFallo | 10 | — |
| AuditoriaFinanciera | 111 | — |

### Deltas respecto del corte previo (integración + re-verificación HTTP)
- Venta +1 (14→15), Compra +18 (23→41), MovimientoStock +4 (45→49), MovimientoFinanciero +20 (60→80), PagoCompra +14 (10→24), PagoVenta +1 (1→2), AuditoriaFinancieraFallo +3 (7→10). SesionCaja, ArqueoCaja, MovimientoCuentaCliente, TraspasoCaja y stock total por variante sin cambio.
- Todos los registros nuevos son fixtures `TEST-CAJA-1021-*` o movimientos compensatorios generados por los flujos probados. No se borró ningún dato (regla respetada).

### Stock final por variante (13)
| IdVariante | SKU | StockActual | StockMinimo |
|---:|---|---:|---:|
| 1 | REM-OVG-M-NEG | 16 | 5 |
| 2 | REM-OVG-L-NEG | 3 | 5 |
| 3 | REM-OVG-M-BLA | 0 | 5 |
| 4 | BUZ-HOOD-L-GRI | 11 | 4 |
| 5 | BUZ-HOOD-M-NEG | 2 | 4 |
| 6 | PAN-CARGO-40-BEI | 9 | 3 |
| 7 | PAN-CARGO-38-NEG | 0 | 3 |
| 8 | BER-BAG-M-CEL | 5 | 3 |
| 9 | BER-BAG-S-BLA | 1 | 3 |
| 10 | CAM-PUF-L-NEG | 2 | 2 |
| 11 | REM-BAS-S-BLA | 0 | 5 |
| 12 | REM-BAS-S-ROJ | 2 | 5 |
| 13 | TEST-ETAPA2-VAR-001 | 1 | 2 |

- Ninguna variante quedó con stock negativo.
- Fixtures TEST remanentes (no se borran por regla): compras y ventas TEST, pagos, sesiones 10 (ABIERTA) / 11 (CERRADA) / 12 (ABIERTA), traspasos, clientes TEST, usuarios 8/9.

## Q. Confirmación de SIAM producción intacta
- Confirmado: todas las conexiones de escritura fueron a **SIAM_TEST**; guardas de DB en todos los scripts; backend 8081 con `databaseName=SIAM_TEST`.
- No se usó 8080. No se modificó `application.properties`. No se ejecutó nada contra SIAM producción.
- No `DELETE`/`TRUNCATE`/`DROP` de históricos. No cambios manuales de `StockActual`. Permisos globales sin cambios.

## R. Hallazgos corregidos y pendientes
### Corregidos en esta campaña
1. **Auditoría de fallos no persistía** (error 229): resuelto con V10_2_9 (SP `EXECUTE AS OWNER` + `GRANT EXECUTE` acotado) y servicio vía SP. E2E PASS (10 filas saneadas, 0 secretos).
2. **`reversarMovimiento` HTTP 400** por parámetro OUTPUT en posición 5: resuelto con `CallableStatement` explícito. Verificado 200 + idempotente (id 80).
3. **Idempotencia concurrente no era replay**: resuelto con V10_2_10; 2 solicitudes simultáneas reciben 2×200 con el mismo id y un solo efecto.
4. **Reportes preexistentes**: `stock/alertas` resuelto con vista segura (V10_2_11); export de movimientos resuelto con `Arrays.asList` null-safe.
5. **Cobertura automatizada**: 10 tests unitarios nuevos (51 totales) + 9 de integración opt-in.

### Reservas de cierre (todas resueltas)
| Reserva | Resolución | Evidencia |
|---|---|---|
| 1. Tests automatizados | Unitarios + integración opt-in | 51/51 y 9/9 PASS |
| 2. Idempotencia concurrente | V10_2_10 replay por payload | 2×200 mismo id; mismatch 52718/53012/52008 |
| 3. Endpoints de reportes preexistentes | V10_2_11 + `Arrays.asList` | alertas 200; excel 200 (6433 B); pdf 200 (4091 B) |
| 4. Reconciliación documental | Informe final + balance + A_R | Este documento y docs reconciliados |

### Limitación residual documentada (no bloqueante)
- Los SP de **anulación** (`SP_Caja_AnularVentaConReversion`, `SP_Caja_AnularCompraConReversion`) son **idempotentes por estado**: repetir la clave devuelve el mismo resultado mientras la entidad ya esté anulada. No están *payload-bound* entre entidades distintas, es decir, reutilizar la misma clave para **otra** venta/compra no se detecta como conflicto de payload (sí se detecta en los 4 flujos cubiertos por V10_2_10: pago compra, reversión, pago venta, apertura de sesión).
- No corresponde a un flujo fallido de 10.2.1; se documenta para endurecimiento futuro. No se agregó una migración tardía para no ampliar el alcance ya validado.

## S. Riesgos residuales
- **Bajo:** V10_2_8 modifica `TR_SumarStockCompra` (trigger crítico); validado con campaña SQL amplia, pero sensible a cambios futuros. Cubierto por la suite de integración (compra RECIBIDA).
- **Bajo:** la idempotencia de anulaciones es state-idempotente y no payload-bound entre entidades distintas (limitación documentada).
- **Bajo:** datos `TEST-CAJA-1021-*` permanecen en SIAM_TEST por regla de no borrado; identificados y documentados.
- **Bajo:** `db_datawriter` preexistente en `firme38_app` (no modificado).
- **Sin riesgo abierto:** los dos endpoints de reportes preexistentes quedaron corregidos con permisos acotados (sin exponer tablas base).

## T. Estado por requisito
| Requisito | Estado |
|---|---|
| Solo SIAM_TEST / guardas DB | PASS |
| No SIAM prod / no 8080 / no app.properties | PASS |
| No Flyway V1–V10 / no 10.3 / no frontend | PASS |
| No borrar/modificar históricos / no StockActual manual | PASS |
| Sin permisos ampliados / `db_denydatawriter` intacto | PASS |
| Scripts versionados/idempotentes/re-ejecutables | PASS |
| Anulación venta con pagos | PASS |
| Anulación compra PENDIENTE con pagos | PASS |
| Anulación compra RECIBIDA compensatoria | PASS |
| Reversión sesiones cerradas | PASS |
| Reversión atómica traspaso | PASS |
| Cuenta corriente completa | PASS |
| Auth antes de idempotencia | PASS |
| Validación uniforme sesiones | PASS |
| Idempotencia misma clave (secuencial) | PASS |
| Idempotencia bajo concurrencia (replay) | PASS |
| Vuelto no efectivo | PASS |
| Arqueo antes de cierre / política | PASS |
| Auditoría fallos post-rollback E2E | PASS (10 filas, 0 secretos) |
| Confirmar/rechazar traspaso idempotente | PASS |
| Matriz SP mutantes | PASS |
| Tests SQL completos 10.2.1 | PASS |
| Tests Maven | PASS (51/51) |
| Tests integración SIAM_TEST | PASS (9/9, opt-in) |
| Tests HTTP 8081 | PASS |
| Concurrencia real | PASS (replay mismo id) |
| Regresión | PASS |
| Snapshots + reconciliación | PASS (13 variantes) |
| Documentación A–V | PASS (este informe) |
| Reservas 1–4 de cierre | RESUELTAS |

## U. Evidencias
- **SQL scripts:** `src/main/resources/db/sqlserver/V10_2_5__...sql` … `V10_2_11__reporte_alertas_stock_vista_segura.sql`.
- **SQL campaña (temp, ejecutados en SIAM_TEST):** `test_1021_campaign.sql`, `test_1021_campaign_a.sql`, `test_1021_campaign_b.sql`, `test_1021_c1_gasto_retiro.sql`, `test_1021_c2_traspasos.sql`, `test_1021_c3_cc_venta.sql`, `test_1021_c3b_cc_neg.sql`, `test_1021_c4_arqueo_cierre.sql`, `prep_http_compra.sql`, `prep_http_compra2.sql`, `prep_concurrency.sql`, `prep_http_concurrency2.sql`, `fix_test_admin_pwd.sql`, `create_test_vend.sql`, `r2_replay_seq.sql`, `snapshot_final_1021.sql`.
- **HTTP:** `http_verify_1021b.ps1` (replay + concurrencia + reportes), `http_suite_1021.ps1`, `concurrency_1021.ps1`, `concurrency_traspaso.ps1`; log `backend8081.out.log`.
- **Maven:** `mvn test` → `Tests run: 51, Failures: 0, Errors: 0`, `BUILD SUCCESS`; integración → `Tests run: 9, Failures: 0, Errors: 0`.
- **Auditoría:** token `target/test-evidence/auditoria-fallo-token.txt`; fila 8 verificada con `sqlcmd -E` (`SIAM_TEST`).
- **Código:** `AuditoriaFinancieraFalloService.java`, `CajaFinancieroService.java`, `ReporteStockService.java`, `ReporteMovimientoController.java`, `GlobalExceptionHandler.java`.
- **Tests:** `AuditoriaFinancieraFalloServiceTest`, `CajaFinancieroServiceReversarTest`, `ReporteMovimientoControllerExportTest`, `Subetapa1021SiamTestIntegrationTest`.
- **Snapshots:** sección P.

## V. Estado final y recomendación
- **Estado final Subetapa 10.2.1: CERRADA.**
- **Justificación:** el alcance funcional, de seguridad, de auditoría, de concurrencia, de snapshots y de documentación quedó verificado con evidencia real. Las cuatro reservas que mantenían el cierre en observación fueron resueltas:
  1. tests automatizados nuevos (51 unitarios + 9 integración, todos PASS);
  2. idempotencia concurrente con replay real (V10_2_10; mismo id bajo carrera, mismatch con código de negocio);
  3. endpoints de reportes preexistentes corregidos (V10_2_11 + export null-safe; 200/200/200);
  4. documentación A–V reconciliada (este informe + balance 10.2 + A_R marcado superseded).
- **Limitación residual documentada:** las anulaciones son idempotentes por estado pero no *payload-bound* entre entidades distintas; no afecta los flujos validados y se deja como recomendación de endurecimiento futuro.
- **Recomendación:** 10.2.1 puede considerarse cerrada. **10.3 no fue iniciada.** Mantener SIAM producción intacta y SIAM_TEST como único entorno de prueba.
