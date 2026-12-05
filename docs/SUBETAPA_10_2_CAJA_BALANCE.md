# Subetapa 10.2 — Infraestructura financiera de Caja y Balance

Estado: implementada exclusivamente sobre `SIAM_TEST`. No se modificó `SIAM`.

## 1. Alcance

Esta subetapa entrega la base financiera real sobre la que se construirá la Caja
definitiva (10.3+):

- Modelo de datos financiero (15 tablas nuevas).
- Procedimientos almacenados transaccionales, idempotentes y auditados.
- Permisos mínimos para `firme38_app` (SELECT + EXECUTE, sin DML directo).
- Backend Spring Boot con endpoints acotados y seguros.
- Contratos TypeScript de solo tipos (sin UI definitiva).
- Pruebas unitarias, de seguridad y smoke test vivo contra el puerto `8081`.

Quedan fuera de alcance y bloqueados hasta autorización expresa: 10.3+, POS
avanzado, cuentas corrientes completas, cálculo real de ganancia y UI definitiva
de Caja.

## 2. Guardas de seguridad aplicadas

Todos los scripts SQL nuevos comienzan con:

```sql
IF DB_NAME() <> N'SIAM_TEST'
    THROW 51000, 'ABORTADO: este script solo puede ejecutarse sobre SIAM_TEST.', 1;
```

- DDL ejecutado con `sqlcmd -S "localhost\SQLEXPRESS" -E -d SIAM_TEST` (Windows Auth).
- La aplicación se conectó a `SIAM_TEST` mediante overrides en tiempo de ejecución:
  - `SPRING_DATASOURCE_URL=...databaseName=SIAM_TEST...`
  - `SERVER_PORT=8081`
- `application.properties` no se modificó: la URL de producción sigue apuntando a `SIAM` y el puerto a `8080`.
- No se ejecutaron migraciones viejas ni se habilitó Flyway.

## 3. Scripts SQL (orden de ejecución)

Ubicación: `src/main/resources/db/sqlserver/`

| Orden | Script | Contenido |
|---|---|---|
| 1 | `V10_2_1__crear_modelo_financiero.sql` | 15 tablas, PK/FK/UQ/CHECK, índices filtrados, columnas calculadas, triggers de inmutabilidad y catálogos base |
| 2 | `V10_2_2__crear_sp_financieros.sql` | 15 procedimientos `SP_Caja_*` con transacción, TRY/CATCH, locks e idempotencia |
| 3 | `V10_2_3__permisos_financieros.sql` | GRANT SELECT y GRANT EXECUTE mínimos a `firme38_app` |
| 4 | `V10_2_4__smoke_financiero.sql` | Smoke test controlado con claves `TEST-CAJA-102-*` |

Ejecución:

```powershell
sqlcmd -S "localhost\SQLEXPRESS" -E -d SIAM_TEST -b -I -f 65001 -i "src\main\resources\db\sqlserver\V10_2_1__crear_modelo_financiero.sql"
sqlcmd -S "localhost\SQLEXPRESS" -E -d SIAM_TEST -b -I -f 65001 -i "src\main\resources\db\sqlserver\V10_2_2__crear_sp_financieros.sql"
sqlcmd -S "localhost\SQLEXPRESS" -E -d SIAM_TEST -b -I -f 65001 -i "src\main\resources\db\sqlserver\V10_2_3__permisos_financieros.sql"
sqlcmd -S "localhost\SQLEXPRESS" -E -d SIAM_TEST -b -I -f 65001 -i "src\main\resources\db\sqlserver\V10_2_4__smoke_financiero.sql"
```

Los scripts son idempotentes: pueden re-ejecutarse sin duplicar objetos ni datos.

### 3.1 Scripts de remediación 10.2.1 (aplicados)

| Orden | Script | Contenido |
|---|---|---|
| 5 | `V10_2_5__remediacion_10_2_1.sql` | Anulación segura de venta/compra con reversión, triggers y endurecimiento de SP |
| 6 | `V10_2_6__remediacion_10_2_1_pendientes.sql` | Endurecimiento de SP pendientes (auth antes de idempotencia, locks, 2601/2627) |
| 7 | `V10_2_7__anulacion_compra_con_reversion.sql` | Anulación de compra PENDIENTE con reversión de pagos |
| 8 | `V10_2_8__anulacion_compra_recibida_compensatoria.sql` | Anulación de compra RECIBIDA con compensación de stock |
| 9 | `V10_2_9__auditoria_fallo_persistencia_segura.sql` | Persistencia de auditoría de fallos vía SP `EXECUTE AS OWNER` |
| 10 | `V10_2_10__idempotencia_concurrente_replay.sql` | Replay idempotente bajo concurrencia (pago compra, reversión, pago venta, apertura de sesión) |
| 11 | `V10_2_11__reporte_alertas_stock_vista_segura.sql` | Vista `vw_ReporteAlertasStock` + `GRANT SELECT` acotado |

Todos con guarda `IF DB_NAME() <> N'SIAM_TEST' THROW ...`, `CREATE OR ALTER`/idempotentes y re-ejecutables.

## 4. Modelo de datos

Tablas nuevas en `dbo`:

- `Caja`
- `CuentaFinanciera`
- `MedioPago`
- `SesionCaja`
- `MovimientoFinanciero`
- `PagoVenta`
- `PagoCompra`
- `CategoriaGasto`
- `Gasto`
- `ArqueoCaja`
- `ArqueoDetalle`
- `MovimientoCuentaCliente`
- `LiquidacionTarjeta`
- `AuditoriaFinanciera`
- `TraspasoCaja`

Decisiones clave:

- No se duplican `Usuario`, `Cliente`, `Proveedor`, `Venta` ni `Compra`.
- Las PK nuevas son `IDENTITY`.
- `PagoVenta` representa dinero efectivamente recibido; el fiado se registra en `MovimientoCuentaCliente`.
- Las tarjetas cobradas acreditan primero en `TARJETA_PENDIENTE`; el dinero no está disponible en banco hasta la liquidación.
- `MovimientoFinanciero` confirmado es inmutable: los triggers `51200`–`51202` bloquean UPDATE/DELETE. Las correcciones se hacen con un movimiento `REVERSION` compensatorio.
- `SesionCaja` tiene un índice único filtrado que impide más de una sesión `ABIERTA` por caja física.
- `PagoVenta.ImporteRecibido = ImporteAplicado + Vuelto`.
- `PagoVenta`/`PagoCompra` no pueden superar el pendiente real de la venta/compra.
- Pagar una compra no vuelve a registrar el costo de mercadería como gasto.

Catálogos iniciales: 6 medios de pago (efectivo, débito, crédito, transferencia, billetera, cuenta corriente) y categorías de gasto base.

## 5. Procedimientos almacenados

Todos usan `WITH EXECUTE AS OWNER`, transacción explícita, `TRY/CATCH`, rollback
controlado y bloqueos `UPDLOCK, HOLDLOCK` donde corresponde.

| Procedimiento | Operación | Roles permitidos |
|---|---|---|
| `SP_Caja_CrearCaja` | Alta de caja + cuenta de efectivo | Administrador |
| `SP_Caja_CrearCuentaFinanciera` | Alta de banco/billetera/tarjeta | Administrador |
| `SP_Caja_AbrirSesion` | Apertura de sesión | Administrador, Vendedor |
| `SP_Caja_CerrarSesion` | Cierre y ajuste por diferencia | Dueño de la sesión o Administrador |
| `SP_Caja_RegistrarMovimiento` | Ingreso/egreso/ajuste manual | Administrador |
| `SP_Caja_RegistrarRetiro` | Retiro de efectivo | Administrador |
| `SP_Caja_RegistrarGasto` | Gasto operativo | Administrador, Vendedor |
| `SP_Caja_RegistrarPagoVenta` | Cobro total/parcial/mixto con vuelto | Administrador, Vendedor |
| `SP_Caja_RegistrarPagoCompra` | Pago de compra | Administrador |
| `SP_Caja_RegistrarArqueo` | Arqueo con detalle por denominación | Administrador, Vendedor |
| `SP_Caja_RegistrarTraspaso` | Traspaso saliente (queda PENDIENTE) | Administrador, Vendedor |
| `SP_Caja_ConfirmarTraspaso` | Confirmación entrante | Usuario entrante |
| `SP_Caja_RechazarTraspaso` | Rechazo | Usuario entrante |
| `SP_Caja_ReversarMovimiento` | Reversión compensatoria | Administrador |
| `SP_Caja_RegistrarMovimientoCuentaCliente` | Deuda/pago/devolución de fiado | Administrador, Vendedor |

Idempotencia: toda operación financiera exige `ClaveIdempotencia`. Repetir la
misma clave devuelve el mismo ID y no duplica movimientos ni comprobantes.

## 6. Permisos

`V10_2_3__permisos_financieros.sql` concede únicamente:

- `SELECT` sobre las 15 tablas nuevas.
- `EXECUTE` sobre los 15 procedimientos nuevos.

Verificado que `firme38_app`:

- Puede leer `MedioPago` (SELECT OK).
- No puede insertar directamente (`Msg 229: INSERT permission denied`).
- No recibió `db_datawriter` ni se alteró `db_denydatawriter`.
- No se tocaron permisos de tablas históricas.

### 6.1 Permisos agregados por la remediación 10.2.1

Todos son grants por objeto, sin DML amplio ni cambios a roles de base:

- `V10_2_9`: `GRANT EXECUTE` sobre `dbo.SP_AuditoriaFinancieraFallo_Registrar`.
- `V10_2_10`: `GRANT EXECUTE` sobre los 4 SP de replay idempotente.
- `V10_2_11`: `GRANT SELECT` sobre `dbo.vw_ReporteAlertasStock`; la tabla base `dbo.AlertaStock` sigue denegada (error 229 verificado).

`db_datawriter` / `db_denydatawriter` de `firme38_app` permanecen intactos. No se otorgaron permisos DML de tabla para el dominio financiero.

## 7. Backend

Paquete: `com.firme38.stock.caja.financiero`

- `controller/CajaFinancieroController.java`
- `service/CajaFinancieroService.java`
- `dto/CajaFinancieroRequests.java`
- `dto/CajaFinancieroDtos.java`
- `CajaFinancieroNotFoundException.java`
- `GlobalExceptionHandler` mapea la excepción a HTTP 404.

Base URL: `/api/caja/financiero`

### Endpoints principales

| Método | Ruta | Rol |
|---|---|---|
| GET | `/cajas` | Admin, Vendedor |
| POST | `/cajas` | Admin |
| GET | `/cuentas?tipo=` | Admin, Vendedor |
| POST | `/cuentas` | Admin |
| GET | `/medios-pago` | Admin, Vendedor |
| GET | `/categorias-gasto` | Admin, Vendedor |
| POST | `/sesiones` | Admin, Vendedor |
| GET | `/sesiones?estado=&idCaja=` | Admin, Vendedor |
| GET | `/sesiones/{id}` | Admin, Vendedor |
| POST | `/sesiones/{id}/cerrar` | Admin, Vendedor (reglas del SP) |
| GET | `/movimientos?idSesionCaja=&idCuentaFinanciera=` | Admin, Vendedor |
| POST | `/movimientos` | Admin |
| POST | `/retiros` | Admin |
| GET | `/gastos?idSesionCaja=` | Admin, Vendedor |
| POST | `/gastos` | Admin, Vendedor |
| GET | `/arqueos?idSesionCaja=` | Admin, Vendedor |
| POST | `/arqueos` | Admin, Vendedor |
| POST | `/pagos-venta` | Admin, Vendedor |
| GET | `/ventas/{id}/pagos` | Admin, Vendedor |
| GET | `/ventas/{id}/pendiente` | Admin, Vendedor |
| POST | `/pagos-compra` | Admin |
| GET | `/compras/{id}/pagos` | Admin, Vendedor |
| GET | `/compras/{id}/pendiente` | Admin, Vendedor |
| GET | `/traspasos?estado=` | Admin, Vendedor |
| POST | `/traspasos` | Admin, Vendedor |
| POST | `/traspasos/{id}/confirmar` | Admin, Vendedor |
| POST | `/traspasos/{id}/rechazar` | Admin, Vendedor |
| POST | `/movimientos/{id}/reversar` | Admin |
| GET | `/cuentas-clientes/{idCliente}` | Admin, Vendedor |
| POST | `/cuentas-clientes/movimientos` | Admin, Vendedor |
| GET | `/resumen` | Admin, Vendedor |
| GET | `/liquidaciones-tarjeta?estado=` | Admin, Vendedor |

El usuario operador se obtiene del JWT (`@AuthenticationPrincipal`), nunca del cuerpo.
El endpoint 10.1 `GET /api/caja/diagnostico` y la pantalla `/caja` se mantienen intactos.

## 8. Frontend

Archivo agregado: `frontend/src/types/cajaFinanciero.ts`.

- Solo contiene contratos TypeScript (interfaces y uniones de tipos).
- No se agregó UI de Caja nueva.
- `npm run build` continúa pasando y la ruta `/caja` no se modificó.

## 9. Pruebas

### Unitarias y de seguridad (Maven)

```powershell
mvn -q test
```

Resultado original de 10.2: **41 tests, 0 fallos**. Tras la remediación 10.2.1: **51 tests unitarios, 0 fallos** (10 nuevos: 6 de auditoría de fallos, 2 de reversión, 2 de export null-safe).

- 18 tests en `CajaFinancieroControllerSecurityTest` (401/403/200, validación 400, 404, separación de roles).
- 51 tests unitarios en total, incluidos los preexistentes de 10.1 y reportes.

Además, suite de integración **opt-in** contra `SIAM_TEST` (requiere `SIAM_TEST_INTEGRATION=true` y `SIAM_TEST_DB_PASSWORD`): **9 tests, 0 fallos**. Cubre replay/mismatch, concurrencia, anulación de compra RECIBIDA, anulación de venta, vista de alertas y persistencia de auditoría.

### Smoke SQL

`V10_2_4__smoke_financiero.sql` verifica:

- Apertura de dos cajas, movimiento manual, gasto, arqueo con detalle, traspaso, cierre.
- Idempotencia de arqueo.
- Rechazo de retiro por Vendedor.
- Rechazo de cobro sobre venta anulada.
- Rechazo de cobro/pago por encima del pendiente.
- Rechazo de doble apertura.
- Inmutabilidad de `MovimientoFinanciero` (`51200`).

### Prueba viva en 8081

Ejecutada contra `SIAM_TEST` con backend en `http://localhost:8081`.
Resultado esperado: **29 checks PASS, 0 FAIL** (ver reporte final A–R para el
detalle de la última corrida).

Cubre: 401 sin token, 403 por rol, 200 autorizado, apertura/cierre, idempotencia,
reversión, gasto, arqueo, validaciones 400, 404 y regresión 10.1.

## 10. Datos sintéticos

Todos los registros de prueba usan prefijo `TEST-CAJA-102`:

- Cajas: `TEST-CAJA-102 Caja Principal`, `TEST-CAJA-102 Caja Secundaria`.
- Cuenta bancaria: `TEST-CAJA-102 Banco`.
- Claves de idempotencia: `TEST-CAJA-102-SMOKE-*`, `TEST-CAJA-102-LIVE-*`, `TEST-CAJA-102-DEBUG-*`.

Ningún registro histórico (`Venta 8`, `Compra 2`, detalles, movimientos de stock
ni `StockActual`) fue modificado.

## 11. Limitaciones conocidas

- No hay UI definitiva de Caja (10.3+).
- Liquidación de tarjetas y cuentas corrientes quedan como infraestructura; no se
  implementó el flujo completo de cobranza ni conciliación bancaria.
- Los pagos exitosos sobre ventas/compras **históricas** no se ejecutaron para no
  alterar datos reales. La Subetapa 10.2.1 sí creó datos sintéticos
  `TEST-CAJA-1021-*` en `SIAM_TEST` y cubrió los caminos de éxito (pago,
  reversión, anulación de venta y de compra PENDIENTE/RECIBIDA) sin tocar
  históricos ni producción.
- La idempotencia de anulaciones es idempotente por estado, no *payload-bound*
  entre entidades distintas (limitación residual documentada en el informe final).
- `ConfiguracionNegocio` sigue sin filas y con DENY preexistente; el diagnóstico
  10.1 mantiene su valor por defecto `Firme38`.

## 12. Reversión / limpieza

> **No ejecutado en la campaña 10.2.1.** Las reglas de la campaña prohíben
> `DELETE`/`TRUNCATE`/`DROP`; los datos `TEST-CAJA-1021-*` se dejan documentados.
> El bloque siguiente es referencial y solo podría ejecutarse en `SIAM_TEST` con
> autorización explícita y revisión previa (los triggers de inmutabilidad pueden
> bloquear movimientos confirmados).

Para eliminar solo datos sintéticos (nunca históricos):

```sql
-- Ejecutar únicamente en SIAM_TEST y con revisión previa.
DELETE FROM dbo.MovimientoCuentaCliente WHERE ClaveIdempotencia LIKE 'TEST-CAJA-102%';
DELETE FROM dbo.ArqueoDetalle WHERE IdArqueo IN (SELECT IdArqueo FROM dbo.ArqueoCaja WHERE ClaveIdempotencia LIKE 'TEST-CAJA-102%');
DELETE FROM dbo.ArqueoCaja WHERE ClaveIdempotencia LIKE 'TEST-CAJA-102%';
DELETE FROM dbo.Gasto WHERE ClaveIdempotencia LIKE 'TEST-CAJA-102%';
DELETE FROM dbo.PagoVenta WHERE ClaveIdempotencia LIKE 'TEST-CAJA-102%';
DELETE FROM dbo.PagoCompra WHERE ClaveIdempotencia LIKE 'TEST-CAJA-102%';
DELETE FROM dbo.LiquidacionTarjeta WHERE ClaveIdempotencia LIKE 'TEST-CAJA-102%';
DELETE FROM dbo.TraspasoCaja WHERE ClaveIdempotencia LIKE 'TEST-CAJA-102%';
DELETE FROM dbo.MovimientoFinanciero WHERE ClaveIdempotencia LIKE 'TEST-CAJA-102%';
DELETE FROM dbo.SesionCaja WHERE ClaveIdempotencia LIKE 'TEST-CAJA-102%';
DELETE FROM dbo.AuditoriaFinanciera WHERE ClaveIdempotencia LIKE 'TEST-CAJA-102%';
DELETE FROM dbo.CuentaFinanciera WHERE Nombre LIKE 'TEST-CAJA-102%';
DELETE FROM dbo.Caja WHERE Nombre LIKE 'TEST-CAJA-102%';
```

Los triggers de inmutabilidad impiden borrar movimientos confirmados; para una
limpieza completa debe hacerse con un usuario privilegiado y deshabilitando el
trigger de forma controlada, o dejando los registros sintéticos documentados.
