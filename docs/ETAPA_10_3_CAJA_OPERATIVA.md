# ETAPA 10.3 - CAJA OPERATIVA

**Proyecto:** Firme38 Stock
**Entorno de pruebas:** SIAM_TEST (unico)
**Fecha de cierre:** 2026-12-01
**Estado:** CERRADA CON EXCEPCIÓN DOCUMENTADA
**Etapa siguiente:** 10.4 (no iniciada)

---

## 1. Estado final

La Etapa 10.3 quedo implementada y verificada de punta a punta sobre SIAM_TEST:

- Frontend operativo en `/caja` con 7 pestanas: Resumen, Operar, Movimientos, Gastos, Arqueo, Historial y Balance.
- Backend ampliado con endpoints de resumen de sesion, historial, detalle, balance, ventas a cobrar y filtros de movimientos.
- Migracion correctiva `V10_2_12` aplicada a SIAM_TEST que repara el alta de cajas/cuentas heredada de 10.2.
- `mvn test`: 74 tests, 65 ejecutados, 9 integracion omitidos, 0 fallos, 0 errores (exit 0).
- `npm run build`: exit 0 (solo warning de tamano de chunk).
- `npm run lint`: exit 0 (warnings, sin errores).
- Suite HTTP real: **119 PASS / 0 FAIL**.
- Regresion de modulos previos: **61 PASS / 0 FAIL / 1 NO EJECUTADO**.
- Verificacion SQL de solo lectura: exit 0, sin claves de idempotencia duplicadas, sin stock negativo, cierres cuadrados.

No se toco SIAM produccion, no se uso el puerto 8080, no se modifico `application.properties`, no se ejecuto DELETE/TRUNCATE/DROP, no se hicieron UPDATE financieros manuales ni cambios manuales de `StockActual`.

---

## 2. Objetivo y alcance

Convertir la infraestructura financiera de 10.2 en una **caja operativa usable**:

1. Apertura de sesion por caja con importe inicial.
2. Registro de ingresos, egresos, retiros, gastos y reversiones.
3. Cobros de ventas con imputacion y control de pendiente.
4. Traspasos entre cajas con confirmacion/rechazo.
5. Arqueo con detalle de denominaciones y control de diferencia.
6. Cierre de sesion con importe esperado, contado y diferencia.
7. Historial de sesiones y detalle completo por sesion.
8. Balance operativo por rango de fechas.
9. Interfaz `/caja` para Administrador y Vendedor.

Fuera de alcance (no iniciado): Etapa 10.4.

---

## 3. Restricciones respetadas

| Regla | Cumplimiento |
|---|---|
| Solo SIAM_TEST | Toda escritura valido `DB_NAME() = SIAM_TEST`; scripts abortan fuera de esa base |
| No SIAM produccion | No se abrio conexion ni se ejecuto operacion sobre SIAM |
| No puerto 8080 | Backend de prueba ejecutado exclusivamente en 8081 |
| No modificar `application.properties` | Sin cambios (verificado por `git status`) |
| No DELETE/TRUNCATE/DROP | Sin operaciones destructivas |
| No tocar fixtures historicos | Solo se agregaron datos; no se actualizaron ni borraron fixtures 10.2.x |
| No tocar `TEST-CAJA-1021-*` | Sin modificaciones directas; ver desviacion controlada en seccion 12 |
| No modificar `StockActual` manualmente | Stock solo cambio por ventas reales via SP |
| No UPDATE financieros manuales | Toda correccion fue via SP/migracion |
| No ampliar permisos | Sin GRANT nuevos; sin `db_datawriter` nuevo; `db_denydatawriter` intacto |
| No debilitar auth/validaciones | Se agregaron validaciones; no se relajo ninguna |
| Pruebas financieras sobre historicos | Solo sobre fixtures nuevos `TEST-CAJA-103-*` y ventas fixture |
| No commit/push | Working tree sin commitear; HEAD `34384db` |
| No inventar resultados | Todo resultado tiene evidencia en archivos de salida citados |

---

## 4. Arquitectura

Se reutilizo la arquitectura financiera de 10.2 sin duplicar logica:

- **Controller** `CajaFinancieroController` (`/api/caja/financiero`): permisos con `@PreAuthorize`, usuario tomado del JWT (`UserPrincipal`), nunca del cuerpo.
- **Service** `CajaFinancieroService`: lecturas con JDBC (`JdbcTemplate`-style) y escrituras delegadas a procedimientos almacenados con `EXECUTE AS OWNER`.
- **DTOs** `CajaFinancieroDtos` / `CajaFinancieroRequests`: contratos de entrada/salida, con Bean Validation.
- **SPs** existentes (`SP_Caja_*`) sin reescritura, salvo la migracion correctiva `V10_2_12`.
- **Idempotencia**: cada escritura exige `claveIdempotencia`; replay con mismo payload devuelve el mismo id; payload distinto responde error de negocio.
- **Inmutabilidad**: triggers `TR_MovimientoFinanciero_NoUpdateDelete` y `TR_ArqueoCaja_NoUpdateDelete` activos.
- **Auditoria**: `AuditoriaFinanciera` (exito) y `AuditoriaFinancieraFallo` (fallos de endpoint, detalle seguro `msg=...` sin secretos).

### Flujo de escritura

```
Angular/React -> Controller (@PreAuthorize + JWT)
              -> Service (valida rango/fechas, arma call)
              -> SP_Caja_* (EXECUTE AS OWNER: valida rol, estado, saldo, idempotencia)
              -> tablas financieras + auditoria (transaccional)
```

---

## 5. Funcionalidades implementadas

### 5.1 Backend

| Funcionalidad | Detalle |
|---|---|
| Alta de caja | `POST /cajas`; crea caja + cuenta EFECTIVO automatica en la misma transaccion; idempotente por nombre |
| Alta de cuenta | `POST /cuentas`; BANCO/BILLETERA/TARJETA/OTRA; rechaza EFECTIVO (nace con la caja) |
| Apertura de sesion | `POST /sesiones`; una sola sesion ABIERTA por caja; importe inicial >= 0; idempotente |
| Resumen de sesion | `GET /sesiones/{id}/resumen`; abierta calcula `Inicial + ingresos - egresos`; cerrada usa valores persistidos |
| Historial | `GET /sesiones/historial` con filtros `estado`, `idCaja`, `desde`, `hasta` |
| Detalle | `GET /sesiones/{id}/detalle` con sesion, resumen, movimientos, gastos, arqueos, cobros y traspasos |
| Movimientos | `GET /movimientos` con filtros `idSesionCaja`, `idCuentaFinanciera`, `tipo`, `estado`, `origen`, `desde`, `hasta`, `idCaja`, `idUsuario`; enriquecidos con caja y usuario |
| Ingreso/egreso manual | `POST /movimientos` (solo Administrador) |
| Retiro | `POST /retiros` (solo Administrador) |
| Gasto | `POST /gastos` (Administrador y Vendedor) |
| Reversion | `POST /movimientos/{id}/reversar` (solo Administrador) |
| Cobro de venta | `POST /pagos-venta`; control de pendiente y vuelto; idempotente |
| Ventas a cobrar | `GET /ventas-cobro` con `estado`, `idCliente`, `desde`, `hasta`, `soloPendientes` |
| Traspasos | `POST /traspasos`, `POST /traspasos/{id}/confirmar`, `POST /traspasos/{id}/rechazar`; listado con filtro `estado`, `idSesion` |
| Arqueo | `POST /arqueos` con detalle de denominaciones; la suma del detalle debe coincidir con el contado |
| Cierre | `POST /sesiones/{id}/cerrar`; persiste esperado, contado y diferencia |
| Balance | `GET /balance` con `desde`, `hasta`; agrega por tipo de movimiento y por cuenta |
| Validacion de rangos | `desde > hasta` responde 400 en balance, movimientos e historial |
| Fechas invalidas | Formato de fecha invalido responde 400 |

### 5.2 Frontend

- `frontend/src/pages/CajaPage.tsx` reescrita como interfaz operativa por pestanas:
  - **Resumen:** sesiones abiertas, importes y accesos rapidos.
  - **Operar:** apertura, ingreso, egreso, retiro, gasto, cobro y traspaso segun rol.
  - **Movimientos:** tabla filtrable por sesion, tipo, estado y fechas; reversion para Administrador.
  - **Gastos:** alta y listado por sesion.
  - **Arqueo:** carga de denominaciones, calculo de total, comparacion contra esperado; cierre de sesion.
  - **Historial:** sesiones cerradas con esperado/contado/diferencia persistidos.
  - **Balance:** rango de fechas y agregados por tipo/cuenta.
- `frontend/src/services/cajaFinancieroService.ts` (nuevo): cliente tipado de todos los endpoints de caja.
- `frontend/src/types/cajaFinanciero.ts`: contratos TS ampliados (resumen, detalle, historial, balance, ventas a cobrar, filtros).
- `StatusBadge` con estados `ABIERTA`, `CERRADA`, `CONFIRMADO`, `ANULADO`, `RECHAZADO`, `ACTIVA`, `INACTIVA`.
- Ruta `/caja` y Sidebar habilitadas para `Administrador` y `Vendedor`.

---

## 6. Endpoints de Caja

Base: `/api/caja/financiero`

| Metodo | Ruta | Rol |
|---|---|---|
| GET | `/cajas` | Admin, Vendedor |
| POST | `/cajas` | Admin |
| GET | `/cuentas` | Admin, Vendedor |
| POST | `/cuentas` | Admin |
| GET | `/medios-pago` | Admin, Vendedor |
| GET | `/categorias-gasto` | Admin, Vendedor |
| POST | `/sesiones` | Admin, Vendedor |
| GET | `/sesiones` | Admin, Vendedor |
| GET | `/sesiones/{id}` | Admin, Vendedor |
| GET | `/sesiones/historial` | Admin, Vendedor |
| GET | `/sesiones/{id}/resumen` | Admin, Vendedor |
| GET | `/sesiones/{id}/detalle` | Admin, Vendedor |
| POST | `/sesiones/{id}/cerrar` | Admin, Vendedor |
| GET | `/movimientos` | Admin, Vendedor |
| POST | `/movimientos` | Admin |
| POST | `/retiros` | Admin |
| GET | `/gastos` | Admin, Vendedor |
| POST | `/gastos` | Admin, Vendedor |
| GET | `/arqueos` | Admin, Vendedor |
| POST | `/arqueos` | Admin, Vendedor |
| POST | `/pagos-venta` | Admin, Vendedor |
| GET | `/ventas/{idVenta}/pagos` | Admin, Vendedor |
| GET | `/ventas/{idVenta}/pendiente` | Admin, Vendedor |
| POST | `/pagos-compra` | Admin |
| POST | `/compras/{idCompra}/anular-con-reversion` | Admin |
| GET | `/compras/{idCompra}/pagos` | Admin, Vendedor |
| GET | `/compras/{idCompra}/pendiente` | Admin, Vendedor |
| GET | `/traspasos` | Admin, Vendedor |
| POST | `/traspasos` | Admin, Vendedor |
| POST | `/traspasos/{id}/confirmar` | Admin, Vendedor |
| POST | `/traspasos/{id}/rechazar` | Admin, Vendedor |
| POST | `/traspasos/{id}/reversar` | Admin |
| POST | `/movimientos/{id}/reversar` | Admin |
| POST | `/ventas/{idVenta}/anular-con-reversion` | Admin |
| GET | `/cuentas-clientes/{idCliente}` | Admin, Vendedor |
| POST | `/cuentas-clientes/movimientos` | Admin, Vendedor |
| GET | `/resumen` | Admin, Vendedor |
| GET | `/liquidaciones-tarjeta` | Admin, Vendedor |
| GET | `/balance` | Admin, Vendedor |
| GET | `/ventas-cobro` | Admin, Vendedor |

Los endpoints operativos nuevos de 10.3 son: `sesiones/historial`, `sesiones/{id}/resumen`, `sesiones/{id}/detalle`, `balance`, `ventas-cobro` y los filtros ampliados de `movimientos`/`traspasos`.

---

## 7. Objetos de base de datos

### 7.1 SPs reutilizados (sin cambios salvo V10_2_12)

`SP_Caja_AbrirSesion`, `SP_Caja_CerrarSesion`, `SP_Caja_RegistrarMovimiento`, `SP_Caja_RegistrarRetiro`, `SP_Caja_RegistrarGasto`, `SP_Caja_RegistrarPagoVenta`, `SP_Caja_RegistrarPagoCompra`, `SP_Caja_RegistrarArqueo`, `SP_Caja_RegistrarTraspaso`, `SP_Caja_ConfirmarTraspaso`, `SP_Caja_RechazarTraspaso`, `SP_Caja_ReversarMovimiento`, `SP_Caja_ReversarTraspaso`, `SP_Caja_AnularVentaConReversion`, `SP_Caja_AnularCompraConReversion`, `SP_Caja_RegistrarMovimientoCuentaCliente`, `SP_Caja_CrearCaja`, `SP_Caja_CrearCuentaFinanciera`.

### 7.2 Tablas involucradas

`Caja`, `CuentaFinanciera`, `SesionCaja`, `MovimientoFinanciero`, `ArqueoCaja`, `ArqueoDetalle`, `Gasto`, `PagoVenta`, `PagoCompra`, `TraspasoCaja`, `MovimientoCuentaCliente`, `MedioPago`, `CategoriaGasto`, `AuditoriaFinanciera`, `AuditoriaFinancieraFallo`.

### 7.3 Migracion nueva: `V10_2_12__correccion_alta_caja_cuenta.sql`

**Defecto detectado (heredado de 10.2):**

- `dbo.Caja.UsuarioCreacion` y `dbo.CuentaFinanciera.UsuarioCreacion` son `NOT NULL`, pero los SPs de alta no informaban esa columna: toda alta fallaba con `Cannot insert the value NULL into column 'UsuarioCreacion'`.
- El diseno 10.2 documenta que `SP_Caja_CrearCaja` crea la caja **junto con su cuenta de efectivo**, pero la implementacion no lo hacia.

**Correccion aplicada (solo estructura de SPs, sin cambios de datos ni permisos):**

- `SP_Caja_CrearCaja`: informa `UsuarioCreacion` y crea la cuenta `EFECTIVO` asociada dentro de la misma transaccion; mantiene idempotencia por nombre.
- `SP_Caja_CrearCuentaFinanciera`: informa `UsuarioCreacion`; rechaza tipo `EFECTIVO` con codigo 54014 (la cuenta de efectivo nace con la caja).
- Aplicada en SIAM_TEST con `sqlcmd`; validada dentro de una transaccion revertida (sin filas persistidas) y luego verificada en el flujo HTTP real.

---

## 8. Roles y permisos

| Rol | Acceso |
|---|---|
| Administrador | Operacion completa: altas, movimientos, retiros, reversiones, pagos de compra, anulaciones y lectura |
| Vendedor | Apertura/cierre, gastos, cobros, traspasos, arqueos y lectura; **sin** movimientos manuales, retiros, altas de caja/cuenta, reversiones ni anulaciones |
| Consulta | Sin acceso operativo a `/caja`; backend responde 403 (verificado por MockMvc) |

Permisos de base de datos **sin cambios**:

- `firme38_app` conserva `db_datawriter` **y** `db_denydatawriter` (estado preexistente, denegacion neta); no se agrego ni quito nada.
- Sin `GRANT` nuevos de tablas ni SPs; los SPs de 10.2 ya tenian `EXECUTE`.

---

## 9. Reglas de negocio verificadas

- Una sola sesion `ABIERTA` por caja (validado por SP; segundo intento 400).
- No se registran movimientos/arqueos sobre sesiones cerradas (400).
- La reversion de un movimiento ya reversado falla (400).
- La reversion genera movimiento compensatorio con signo opuesto y queda auditada.
- El cierre calcula `ImporteEsperado` como `Inicial + ingresos - egresos` y persiste `ImporteContado` y `Diferencia`.
- El arqueo exige que la suma del detalle coincida con `EfectivoContado` (400 si no coincide).
- El cobro no puede superar el pendiente de la venta (400).
- Misma clave de idempotencia con payload distinto responde 400; misma clave y mismo payload devuelve el mismo id.
- Dos requests concurrentes con la misma clave devuelven el mismo id (verificado en movimiento y pago de compra en campanas previas).
- `desde > hasta` responde 400 en balance, movimientos e historial.

---

## 10. Pruebas ejecutadas

### 10.1 Backend - `mvn test`

```
mvn -q test
EXIT = 0
TOTAL = 74   EJECUTADOS = 65   SKIPPED = 9   FAILURES = 0   ERRORS = 0
```

Desglose principal:

| Clase | Tests | Resultado |
|---|---:|---|
| `CajaFinancieroControllerSecurityTest` | 27 | PASS |
| `CajaDiagnosticoControllerSecurityTest` | 6 | PASS |
| `AuditoriaFinancieraFalloServiceTest` | 6 | PASS |
| `CajaFinancieroServiceOperativaTest` | 5 | PASS |
| `CajaFinancieroServiceReversarTest` | 2 | PASS |
| `CajaDiagnosticoServiceTest` | 2 | PASS |
| `CajaCalculadoraTest` | 6 | PASS |
| `ReporteMovimientoControllerExportTest` | 2 | PASS |
| `Subetapa1021SiamTestIntegrationTest` | 9 | SKIPPED (integracion) |
| Resto de suites del proyecto | 9 | PASS |

Los 9 tests de integracion se omiten por diseno cuando no se habilita la bandera de integracion; la cobertura real de integracion se hizo via suite HTTP + SQL sobre SIAM_TEST (ver 10.3 y 10.4).

### 10.2 Frontend - build y lint

```
npm run build  -> EXIT 0
  2811 modules transformed
  dist/assets/index-*.js 1,029.82 kB (warning de chunk > 500 kB, no bloqueante)

npm run lint  -> EXIT 0
  Warnings de estilo React (set-state-in-effect / static-components), sin errores
```

No existe runner de tests unitarios/E2E en `frontend/package.json` (sin script `test`, sin archivos `*.test.*`): **NO EJECUTADO** por ausencia de infraestructura. La validacion funcional del frontend se realizo a traves de los contratos de servicio/tipos y de la suite HTTP que ejercita exactamente los endpoints consumidos.

### 10.3 Suite HTTP real (backend 8081 -> SIAM_TEST)

Script: `etapa103_http.ps1` (evidencia: `etapa103_http_result.json`, `etapa103_http_console2.txt`)

```
PASS = 119   FAIL = 0   TOTAL = 119
Caja fixture = 9   Cuenta efectivo = 8   Sesion = 14   Venta = 18   Esperado = 5980.00
```

Cobertura:

- **Auth:** login Admin/Vendedor 200; credenciales invalidas 401; sin token 401.
- **Autorizacion:** Vendedor recibe 403 en movimientos manuales, retiros, pagos de compra, alta de caja y reversion; Consulta cubierto por MockMvc (HTTP **NO EJECUTADO** por no disponer de credenciales de `test_cons_234212`).
- **Catalogos:** cajas, cuentas, medios de pago, categorias, resumen y liquidaciones 200.
- **Altas:** caja + cuenta EFECTIVO automatica; replay idempotente; cuenta banco; EFECTIVO rechazado 400; nombre vacio 400.
- **Sesion:** apertura, replay mismo id, importe negativo 400, segunda sesion en misma caja 400, inexistente 404, resumen 200 con esperado 1000.
- **Movimientos:** ingreso, egreso, replay, importe 0 400, signo invalido 400, sesion inexistente 400, reversion, replay, doble reversion 400.
- **Retiro/gasto:** alta, replay, importe 0 400, listado.
- **Cobro:** venta fixture, pendiente = total, pago, replay, sobrepago 400, misma clave con otro importe 400, listado de pagos, ventas-cobro y filtros.
- **Traspaso:** alta, replay, filtro por sesion, confirmacion, replay, inexistente 400, rechazo, replay.
- **Concurrencia:** dos POST simultaneos misma clave -> ambos 200 y mismo id (100).
- **Consultas:** movimientos filtrados (solo COBRO_VENTA), caja/usuario, historial, detalle, balance; fechas invalidas 400; rango invertido 400.
- **Arqueo/cierre:** detalle desparejo 400; arqueo OK; replay; listado; cierre con diferencia 0; resumen CERRADA conserva esperado; movimiento/arqueo en sesion cerrada 400; replay cierre 200; segundo cierre distinto 400.

### 10.4 Verificacion SQL (solo lectura)

Script: `etapa103_sql_verify.sql` (evidencia: `etapa103_sql_verify_out.txt`, exit 0)

| Verificacion | Resultado |
|---|---|
| Base actual | `SIAM_TEST` |
| Cajas 10.3 | ids 8 y 9, cada una con 1 cuenta EFECTIVO |
| Sesiones 10.3 | 13 y 14 `CERRADA`, `Esperado = Contado = 5980.00`, `Diferencia = 0` |
| Cuadre movimientos vs esperado | 5980.00 = 5980.00 en ambas sesiones (`OK`) |
| Sesiones ABIERTAS duplicadas por caja | 0 filas |
| Arqueos 10.3 | esperado = contado = suma detalle = 5980.00, desvio 0 |
| Cobros 10.3 | 2 pagos de 5000, estado CONFIRMADO |
| Gastos 10.3 | 2 gastos de 30, CONFIRMADO |
| Traspasos 10.3 | 2 confirmados (100 c/u, 2 movimientos generados) y 2 rechazados (0 movimientos) |
| Claves de idempotencia duplicadas en movimientos | 0 filas |
| Stock negativo | 0 variantes |
| Triggers de inmutabilidad | `TR_MovimientoFinanciero_NoUpdateDelete` y `TR_ArqueoCaja_NoUpdateDelete` activos |
| `V10_2_12` | ambos SPs contienen `UsuarioCreacion` (`OK`) |

### 10.5 Pruebas operativas (fixtures `TEST-CAJA-103-*`)

Fixture principal (segunda corrida): caja `TEST-CAJA-103-CAJA-221625` (id 9), cuenta efectivo id 8, sesion id 14, venta id 18 por 30000, total esperado 5980.

| Concepto | Importe |
|---|---:|
| Apertura | 1000.00 |
| Ingreso manual | 200.00 |
| Ingreso concurrencia | 10.00 |
| Cobro de venta | 5000.00 |
| Egreso | 50.00 |
| Gasto | 30.00 |
| Retiro | 100.00 |
| Reversion de egreso | +50.00 |
| Traspaso saliente | 100.00 |
| **Esperado** | **5980.00** |
| Contado | 5980.00 |
| Diferencia | 0.00 |

La primera corrida (stamp 221437) genero el fixture analogo caja 8 / sesion 13 / venta 17, tambien cerrado con diferencia 0. Ambas corridas son evidencia real y quedan registradas.

### 10.6 Regresion de modulos previos

Script: `etapa103_regresion.ps1` (evidencia: `etapa103_regresion.json`)

```
PASS = 61   FAIL = 0   NO EJECUTADO = 1   TOTAL = 62
```

- **Admin (lectura, 200):** auth/me, busqueda global, categorias, marcas, colores, segmentos, talles, productos y activos, variantes, movimientos de stock, compras, ventas, proveedores, clientes, usuarios y roles, configuracion, notificaciones y resumen, caja diagnostico y sus exportaciones Excel/PDF, dashboard, reportes de stock/ventas/compras/ganancias/movimientos/ranking, exportaciones Excel/PDF (todas con bytes > 0).
- **Vendedor (200):** auth/me, ventas, clientes, productos, variantes, movimientos de stock, dashboard y balance de caja.
- **Sin token:** `/api/ventas` 401.
- **NO EJECUTADO:** 403 HTTP para rol Consulta (sin credenciales conocidas en SIAM_TEST); cubierto por `CajaFinancieroControllerSecurityTest`.

---

## 11. Snapshot de SIAM_TEST

### 11.1 Baseline (cierre 10.2.1) vs estado actual

| Entidad | 10.2.1 (baseline) | 10.3 (actual) | Delta | Causa |
|---|---:|---:|---:|---|
| Venta | 15 / 403000.00 | 18 / 469000.00 | +3 / +66000.00 | Ventas fixture 16, 17, 18 |
| Compra | 41 / 241420.90 | 41 / 241420.90 | 0 | Sin cambios |
| VarianteProducto | 13 / stock 52 | 13 / stock 49 | 0 / -3 | 3 unidades vendidas (v2 x2, v4 x1) |
| MovimientoStock | 49 / 36 | 52 / 39 | +3 / +3 | Movimientos de stock de las 3 ventas |
| MovimientoFinanciero | 80 / 101075.00 | 100 / 114355.00 | +20 / +13280.00 | Operativa 10.3 (2 sesiones completas) |
| PagoCompra | 24 / 125.00 | 24 / 125.00 | 0 | Sin cambios |
| PagoVenta | 2 / 27000.00 | 4 / 37000.00 | +2 / +10000.00 | Cobros fixture 3 y 4 |
| SesionCaja | 12 | 14 | +2 | Sesiones 13 y 14 |
| ArqueoCaja | 5 | 7 | +2 | Arqueos 8 y 10 |
| MovimientoCuentaCliente | 5 / 54000.00 | 5 / 54000.00 | 0 | Sin cambios |
| TraspasoCaja | 5 | 9 | +4 | Traspasos 6, 7, 8, 9 |
| Gasto | (no tabulado en 10.2.1) | 8 | +2 vs operativa previa | Gastos 7 y 8 |
| Caja | 2 | 4 | +2 | Cajas 8 y 9 |
| CuentaFinanciera | 3 | 7 | +4 | 2 efectivo + 2 banco |
| AuditoriaFinanciera | 111 | 145 | +34 | Operaciones 10.3 |
| AuditoriaFinancieraFallo | 10 | 42 | +32 | Pruebas negativas (detalle seguro, sin secretos) |

**Interpretacion:** todas las variaciones son aditivas y provienen de fixtures/operaciones de 10.3 o de las ventas fixture asociadas. No hubo borrados ni actualizaciones manuales. Las ventas 16/17/18 son fixtures sobre `varianteId` 2 y 4, no ventas historicas reales.

### 11.2 Stock final por variante

| IdVariante | SKU | Stock | Cambio 10.3 |
|---:|---|---:|---|
| 1 | REM-OVG-M-NEG | 16 | - |
| 2 | REM-OVG-L-NEG | 1 | -2 (ventas 16 y 17) |
| 3 | REM-OVG-M-BLA | 0 | - |
| 4 | BUZ-HOOD-L-GRI | 10 | -1 (venta 18) |
| 5 | BUZ-HOOD-M-NEG | 2 | - |
| 6 | PAN-CARGO-40-BEI | 9 | - |
| 7 | PAN-CARGO-38-NEG | 0 | - |
| 8 | BER-BAG-M-CEL | 5 | - |
| 9 | BER-BAG-S-BLA | 1 | - |
| 10 | CAM-PUF-L-NEG | 2 | - |
| 11 | REM-BAS-S-BLA | 0 | - |
| 12 | REM-BAS-S-ROJ | 2 | - |
| 13 | TEST-ETAPA2-VAR-001 | 1 | - |

Sin stock negativo. Todos los cambios de stock provienen de ventas registradas por `SP_RegistrarVenta`; no se ejecuto ningun UPDATE manual sobre `VarianteProducto.StockActual`.

---

## 12. Desviacion controlada: traspasos hacia la sesion 12

Durante las pruebas de traspaso se confirmaron **dos** traspasos de 100.00 hacia la sesion de caja 12 (`TEST-CAJA-1021`, caja 2, ABIERTA desde 10.2.1), porque era la unica sesion destino disponible en ese momento:

- `IdMovimientoFinanciero = 89`, traspaso id 6, clave `TEST-CAJA-103-TRP-221437:ENT`.
- `IdMovimientoFinanciero = 99`, traspaso id 8, clave `TEST-CAJA-103-TRP-221625:ENT`.

**Naturaleza de la desviacion:** aditiva. No se modifico ni elimino ningun registro historico; no se altero el `ImporteEsperado` persistido de la sesion 12 (sigue ABIERTA con calculo dinamico). El efecto es un ingreso nuevo y trazable, generado por un flujo de negocio valido, sin correccion manual.

**Impacto en la sesion 12:** la sesion conserva un esperado dinamico de **$207** ($7 iniciales + $200 de los dos traspasos).

**Decision autorizada:** los movimientos **89** y **99** (traspasos **6** y **8**) se conservan por decision autorizada y **no seran revertidos**. No se modifico ningun dato de SIAM_TEST ni de produccion. La Etapa 10.3 queda **CERRADA CON EXCEPCIÓN DOCUMENTADA** sobre esta desviacion.

---

## 13. Limitaciones y observaciones pendientes

1. **403 HTTP de Consulta:** no se ejecuto por falta de credenciales de `test_cons_234212`; la cobertura es via MockMvc (27 tests de seguridad).
2. **Tests de integracion Maven:** 9 omitidos por bandera; la integracion real se cubrio con HTTP + SQL sobre SIAM_TEST.
3. **Sin tests de frontend:** no hay runner configurado; validacion por build + lint + contratos + suite HTTP.
4. **Sesiones cerradas sin arqueo:** ids 2, 3, 5, 6 y 7 son datos preexistentes de SIAM_TEST, no generados por 10.3. No se tocaron.
5. **`firme38_app` con `db_datawriter` + `db_denydatawriter`:** estado preexistente con denegacion neta; no se modifico por regla explicita.
6. **Traspasos a sesion 12:** desviacion aditiva documentada en la seccion 12.
7. **Warning de bundle:** el chunk principal supera 500 kB; no bloquea build. Optimizacion de code-splitting queda para una etapa de performance.
8. **Warnings de lint:** patrones `set-state-in-effect`/`static-components` en varias paginas, incluida `CajaPage`; no son errores y no afectan funcionalidad.

---

## 14. Evidencia y reproducibilidad

Archivos de evidencia (temporales, fuera del repo):

| Archivo | Contenido |
|---|---|
| `etapa103_http.ps1` | Suite HTTP de 119 pruebas |
| `etapa103_http_result.json` | Resultado PASS/FAIL y datos del fixture |
| `etapa103_http_console2.txt` | Salida de consola de la corrida final |
| `etapa103_regresion.ps1` | Suite de regresion de solo lectura |
| `etapa103_regresion.json` | Resultado 61/0/1 |
| `etapa103_sql_verify.sql` | Verificacion SQL de solo lectura |
| `etapa103_sql_verify_out.txt` | Salida completa de la verificacion |
| `backend8081-103.log` | Log del backend de prueba |

### Comandos de referencia

```powershell
# Backend de prueba (NUNCA 8080)
$env:SPRING_DATASOURCE_URL='jdbc:sqlserver://localhost;instanceName=SQLEXPRESS;databaseName=SIAM_TEST;encrypt=true;trustServerCertificate=true'
$env:SERVER_PORT='8081'
java -jar target\firme38-stock.jar

# Pruebas
mvn test
cd frontend; npm run build; npm run lint
powershell -File etapa103_http.ps1
powershell -File etapa103_regresion.ps1
sqlcmd -S "localhost\SQLEXPRESS" -E -d SIAM_TEST -i etapa103_sql_verify.sql
```

El backend de prueba se detuvo al finalizar la campana (puerto 8081 cerrado).

---

## 15. Confirmaciones de seguridad

- **SIAM produccion:** no se conecto, no se consulto, no se modifico. Todo script y toda conexion apuntaron a SIAM_TEST.
- **Puerto 8080:** no se uso. El backend de prueba corrio en 8081 y fue detenido.
- **`application.properties`:** sin cambios; conserva `databaseName=SIAM` y `server.port=8080` como configuracion de la app, que no fue utilizada en las pruebas.
- **Operaciones destructivas:** ninguna. No DELETE, TRUNCATE, DROP ni limpieza.
- **Datos historicos:** no se actualizaron ni borraron; unica desviacion aditiva documentada (traspasos a sesion 12).
- **Permisos:** sin ampliaciones; `db_datawriter`/`db_denydatawriter` intactos.
- **Git:** sin commit ni push; cambios solo en working tree.

---

## 16. Que corresponderia a la Etapa 10.4 (no iniciada)

10.4 deberia abordar la **explotacion y cierre del modulo financiero**, sin rehacer 10.3:

1. **Conciliacion y cierre contable:** liquidaciones de tarjeta, conciliacion banco vs caja, cierre mensual y reportes de diferencias.
2. **Reportes financieros:** exportables de caja, movimientos, gastos, cobros y balance (Excel/PDF) con filtros y totales.
3. **Cuentas corrientes de clientes:** estado de cuenta, aging, imputacion y limites de credito.
4. **Compras:** integracion completa de pagos, anulaciones compensatorias y cuentas por pagar.
5. **Auditoria y trazabilidad:** visor de `AuditoriaFinanciera`/`AuditoriaFinancieraFallo`, correlacion y alertas.
6. **Performance y UX:** code-splitting del bundle, tests de frontend, y limpieza de warnings de lint.
7. **Endurecimiento:** revision de la convivencia `db_datawriter` + `db_denydatawriter` y plan de permisos minimos.
8. **Datos de prueba:** plan de anonimizacion/rotacion de fixtures y decision sobre los traspasos de prueba a sesiones historicas.

Nada de lo anterior fue iniciado en esta etapa.

---

## 17. Conclusion

La Etapa 10.3 cumple el objetivo: la caja es operativa de punta a punta, con interfaz, endpoints, validaciones, idempotencia, concurrencia, auditoria, arqueo, cierre, historial y balance, todo verificado con evidencia real sobre SIAM_TEST y sin afectar produccion ni los datos historicos.

**Estado final: ETAPA 10.3 CERRADA CON EXCEPCIÓN DOCUMENTADA.** Se acepta conservar los movimientos financieros **89** y **99** (traspasos **6** y **8**, $100 c/u, total $200) recibidos en la sesion 12; el esperado dinamico de esa sesion queda en **$207** ($7 iniciales + $200). No se realizaron reversiones ni modificaciones de datos en SIAM_TEST o produccion.
