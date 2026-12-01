# Subetapa 10.2 — Informe final A–R

Fecha de cierre: 2026-11-30
Base de datos: `SIAM_TEST`
Backend de prueba: `http://localhost:8081`
Alcance: infraestructura financiera de Caja y Balance (10.2)

---

## A. Base de datos y guardas

- `SELECT DB_NAME()` devolvió **SIAM_TEST** en todas las ejecuciones.
- No se modificó la base `SIAM`.
- DDL ejecutado con Windows Auth: `sqlcmd -S "localhost\SQLEXPRESS" -E -d SIAM_TEST`.
- La aplicación se ejecutó con overrides de entorno:
  - `SPRING_DATASOURCE_URL=...databaseName=SIAM_TEST...`
  - `SERVER_PORT=8081`
- `application.properties` no fue alterado: sigue apuntando a `SIAM` y puerto `8080`.
- No se habilitó Flyway ni se ejecutaron migraciones antiguas.

## B. Objetos creados

15 tablas nuevas en `dbo`:

`Caja`, `CuentaFinanciera`, `MedioPago`, `SesionCaja`, `MovimientoFinanciero`,
`PagoVenta`, `PagoCompra`, `CategoriaGasto`, `Gasto`, `ArqueoCaja`,
`ArqueoDetalle`, `MovimientoCuentaCliente`, `LiquidacionTarjeta`,
`AuditoriaFinanciera`, `TraspasoCaja`.

Conteo actual de datos sintéticos:

| Tabla | Filas |
|---|---:|
| Caja | 2 |
| CuentaFinanciera | 3 |
| SesionCaja | 9 (0 abiertas / 9 cerradas) |
| MovimientoFinanciero | 25 (25 confirmados) |
| PagoVenta | 0 |
| PagoCompra | 0 |
| Gasto | 5 |
| ArqueoCaja | 4 |
| ArqueoDetalle | 8 |
| TraspasoCaja | 2 |
| AuditoriaFinanciera | 45 |

## C. Catálogos iniciales

- **6 medios de pago**: efectivo, débito, crédito, transferencia, billetera, cuenta corriente.
- **10 categorías de gasto** activas/base.
- No se duplican `Usuario`, `Cliente`, `Proveedor`, `Venta` ni `Compra`.

## D. Procedimientos almacenados

15 procedimientos `SP_Caja_*`, todos con `WITH EXECUTE AS OWNER`:

1. `SP_Caja_CrearCaja`
2. `SP_Caja_CrearCuentaFinanciera`
3. `SP_Caja_AbrirSesion`
4. `SP_Caja_CerrarSesion`
5. `SP_Caja_RegistrarMovimiento`
6. `SP_Caja_RegistrarRetiro`
7. `SP_Caja_RegistrarGasto`
8. `SP_Caja_RegistrarPagoVenta`
9. `SP_Caja_RegistrarPagoCompra`
10. `SP_Caja_RegistrarArqueo`
11. `SP_Caja_RegistrarTraspaso`
12. `SP_Caja_ConfirmarTraspaso`
13. `SP_Caja_RechazarTraspaso`
14. `SP_Caja_ReversarMovimiento`
15. `SP_Caja_RegistrarMovimientoCuentaCliente`

Cada uno usa transacción, `TRY/CATCH`, rollback controlado, validaciones y locks
`UPDLOCK, HOLDLOCK` en los puntos críticos.

## E. Reglas financieras implementadas

- Una sola sesión `ABIERTA` por caja física (índice único filtrado).
- Cierre solo por el titular de la sesión o un Administrador.
- Retiros, movimientos manuales, pagos de compra y reversiones: solo Administrador.
- Cobros de venta, gastos, arqueos y traspasos: Administrador o Vendedor.
- Cobros parciales/mixtos con vuelto; el cobro no supera el pendiente.
- Venta anulada no se puede cobrar.
- Compra anulada no se puede pagar; el pago no supera el pendiente.
- Pagar una compra **no** vuelve a registrar el costo como gasto.
- Fiado separado en `MovimientoCuentaCliente`; cobrar deuda no exige otra venta.
- Tarjetas cobradas quedan en `TARJETA_PENDIENTE`, no en banco disponible.
- Traspaso entre cajas exige ambos usuarios y no es ingreso ni gasto.
- Arqueo con detalle por denominación; la suma debe coincidir con el efectivo contado.
- Saldos insuficientes, cuentas inactivas y medios incompatibles se rechazan.

## F. Idempotencia

- Toda operación financiera exige `ClaveIdempotencia` (máx. 80 caracteres).
- Repetir la misma clave devuelve el mismo ID sin duplicar movimientos.
- Validado en vivo para apertura, movimiento, arqueo y cierre.
- Índices únicos filtrados respaldan la idempotencia a nivel de base.

## G. Inmutabilidad y reversión

Triggers activos (`is_disabled = 0`):

- `TR_MovimientoFinanciero_NoUpdateDelete` → THROW `51200`.
- `TR_ArqueoCaja_NoUpdateDelete` → THROW `51201`.
- `TR_AuditoriaFinanciera_NoUpdateDelete` → THROW `51202`.

Prueba directa: `UPDATE`/`DELETE` sobre un movimiento confirmado devolvió
`51200 Los movimientos financieros confirmados son inmutables...`.

Las correcciones se hacen con un movimiento `REVERSION` compensatorio. Reversión
validada en vivo (200) y bloqueo de doble reversión en el SP.

## H. Permisos y seguridad de base

Verificación final para `firme38_app`:

| Control | Resultado |
|---|---:|
| GRANT SELECT en tablas nuevas | 15 |
| GRANT EXECUTE en SP nuevos | 15 |
| GRANT INSERT/UPDATE/DELETE en tablas nuevas | **0** |
| SELECT directo probado | OK |
| INSERT directo probado | **DENEGADO (Msg 229)** |
| Miembro de `db_datawriter` | 1 (preexistente, no otorgado por 10.2) |
| Miembro de `db_denydatawriter` | 1 (DENY prevalece) |

No se otorgó `db_datawriter` ni se alteró `db_denydatawriter`. No se tocaron
permisos de objetos históricos.

## I. Backend agregado

Paquete `com.firme38.stock.caja.financiero`:

- Controller: `CajaFinancieroController`
- Service: `CajaFinancieroService`
- Requests: `CajaFinancieroRequests`
- Responses: `CajaFinancieroDtos`
- Excepción: `CajaFinancieroNotFoundException`
- `GlobalExceptionHandler`: nueva ruta a HTTP 404.

Arquitectura preservada: Spring Boot 3.3.4, Java 17, JdbcTemplate, JWT,
`@PreAuthorize` y errores centralizados.

## J. Endpoints y matriz de roles

Base: `/api/caja/financiero`.

| Grupo | Admin | Vendedor | Consulta / Stock |
|---|---|---|---|
| Catálogos y lecturas | 200 | 200 | 403 |
| Abrir/cerrar sesión | 200 | 200 (reglas SP) | 403 |
| Movimiento manual / retiro | 200 | **403** | 403 |
| Gasto / arqueo | 200 | 200 | 403 |
| Cobro de venta | 200 | 200 | 403 |
| Pago de compra | 200 | **403** | 403 |
| Traspaso / confirmar / rechazar | 200 | 200 | 403 |
| Reversión | 200 | **403** | 403 |
| Resumen / liquidaciones | 200 | 200 | 403 |

Sin token: **401**. El operador sale del JWT, no del cuerpo.

El endpoint 10.1 `GET /api/caja/diagnostico` sigue respondiendo **200** y la
pantalla `/caja` no fue modificada.

## K. Contratos frontend

Archivo nuevo: `frontend/src/types/cajaFinanciero.ts`.

- Solo tipos/interfaces; no se construyó UI definitiva.
- `npm run build` finalizó correctamente (2811 módulos, sin errores de TypeScript).
- Se mantiene la advertencia preexistente de chunk > 500 kB; no es un fallo.

## L. Pruebas unitarias y de seguridad

Comando: `mvn -q test`

Resultado: **41 tests, 0 fallos, 0 errores**.

- 18 tests nuevos de `CajaFinancieroControllerSecurityTest`.
- 23 tests preexistentes de 10.1 y reportes siguen pasando.

Los tests nuevos cubren: 401 sin token, 403 por rol, 200 autorizado, validación
400, 404, separación Admin/Vendedor y regresión del diagnóstico.

## M. Smoke SQL

Script: `V10_2_4__smoke_financiero.sql`
Corrida: `TEST-CAJA-102-SMOKE-2026-11-30 215915.36`

Resultados concretos:

- Sesiones creadas: **4 y 5**.
- Cierre caja 1: esperado **12.000,00**, diferencia **0,00**.
- Cierre caja 2: esperado **2.000,00**, diferencia **0,00**.
- Doble apertura: **denegada** (`52006`).
- Retiro por Vendedor: **denegado** (`52404`).
- Cobro de venta anulada: **denegado** (`52607`).
- Cobro superior al pendiente: **denegado** (`52609`).
- Pago de compra superior al pendiente: **denegado** (`52708`).
- Idempotencia de arqueo: **mismo ID**.
- Inmutabilidad: `UPDATE`/`DELETE` **bloqueados** con `51200`.

## N. Prueba viva en 8081

Corrida final: `TEST-CAJA-102-LIVE-20261130220956`
Sesión usada: **9**.

**RESULT PASS=35 FAIL=0**

Incluye:

- A1–A8: 401, 403 por rol y 200 autorizado; regresión 10.1.
- B1–B3: catálogos, Venta 8 (total **18.000,00**) y Compra 2 (total **75.000,00**).
- C1–C3: apertura, idempotencia y rechazo de doble apertura.
- D1–D8: movimiento, idempotencia, reversión, gasto, arqueo e idempotencia.
- E1–E5: cierre con diferencia **0,00**, idempotencia y estado `CERRADA`.
- F1–F5: rechazos de negocio y 404.
- G1–G2: sin sesiones abiertas al final.

## O. Integridad de datos históricos

Comparación final contra la línea base:

| Control | Valor final |
|---|---:|
| Ventas | 11 / **331.000,00** |
| Ventas confirmadas | 7 / **238.000,00** |
| Ventas anuladas | 4 / **93.000,00** |
| Compras | 7 / **241.246,90** |
| Compras recibidas | 4 / **76.246,90** |
| Compras pendientes | 1 / **75.000,00** |
| Compras anuladas | 2 / **90.000,00** |
| Variantes con stock | 13 / suma **44** |
| Movimientos de stock | 13 / suma **-2** |
| Venta 8 | `CONFIRMADA` / **18.000,00** |
| Compra 2 | `PENDIENTE` / **75.000,00** |

Todos los valores coinciden con la línea base: **no hubo cambios históricos**.

## P. Datos sintéticos y limpieza

- Cajas: `TEST-CAJA-102 Caja Principal`, `TEST-CAJA-102 Caja Secundaria`.
- Cuenta: `TEST-CAJA-102 Banco`.
- Claves: `TEST-CAJA-102-SMOKE-*`, `TEST-CAJA-102-LIVE-*`, `TEST-CAJA-102-DEBUG-*`.
- Sesiones fuera del prefijo `TEST-CAJA-102`: **0**.
- Todos los registros sintéticos están en tablas nuevas.
- Guía de limpieza incluida en `docs/SUBETAPA_10_2_CAJA_BALANCE.md`.

## Q. Limitaciones y bloqueos

- 10.3+, POS avanzado, cuentas corrientes completas, cálculo real de ganancia y
  UI definitiva de Caja: **bloqueados** hasta autorización expresa.
- No se ejecutaron pagos exitosos sobre ventas/compras históricas para no
  alterar datos reales. Se cubren rechazos, validaciones e idempotencia.
- La prueba de éxito de `PagoVenta`/`PagoCompra` requiere datos sintéticos de
  venta/compra, fuera del alcance autorizado de 10.2.
- `ConfiguracionNegocio` sigue sin filas y con DENY preexistente; 10.1 mantiene
  el valor por defecto `Firme38`.
- La liquidación de tarjetas queda como infraestructura; no se implementó la
  conciliación bancaria completa.

## R. Estado final

- Modelo financiero: **creado y verificado** en `SIAM_TEST`.
- Procedimientos: **15/15 compilados y probados**.
- Permisos: **mínimos, sin DML directo**.
- Backend: **compilado, 41 tests OK**.
- Frontend: **build OK, sin UI nueva**.
- Prueba viva: **35/35 OK**.
- Datos históricos: **intactos**.
- Base `SIAM`: **no modificada**.

La Subetapa 10.2 queda cerrada técnicamente y lista para revisión. No se inicia
10.3 ni ningún trabajo posterior sin autorización.
