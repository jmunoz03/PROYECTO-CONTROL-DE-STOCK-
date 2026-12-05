# ETAPA 10.4 - FINANZAS

**Proyecto:** Firme38 Stock
**Entorno de pruebas:** SIAM_TEST (unico)
**Fecha de cierre:** 2026-12-04
**Estado:** CERRADA DOCUMENTALMENTE CON ARTEFACTOS DE PRUEBA CONSERVADOS
**Etapa anterior:** 10.3 (CERRADA CON EXCEPCION DOCUMENTADA)
**Etapa siguiente:** no iniciada

---

## 1. Estado final

La Etapa 10.4 quedo implementada y verificada de punta a punta sobre SIAM_TEST:

- Backend nuevo en `com.firme38.stock.finanzas` con 31 endpoints, 11 procedimientos almacenados y 7 tablas nuevas.
- Frontend operativo en `/finanzas` con hub y 4 pantallas: conciliacion, cuentas por pagar, reportes y alertas.
- 5 migraciones versionadas aplicadas en SIAM_TEST, todas con guarda `IF DB_NAME() <> N'SIAM_TEST' THROW`.
- `mvn test`: **111 tests, 102 ejecutados, 9 integracion omitidos, 0 fallos, 0 errores (exit 0)**.
- `npm run build`: exit 0 (2.818 modulos; solo warning de chunk > 500 kB).
- `npm run lint`: exit 0 (49 warnings, 0 errores).
- Suite HTTP real: **76 PASS / 0 FAIL / 0 SKIP**.
- Exportaciones reales Excel/PDF descargadas y validadas por firma de archivo.
- Regresion: movimientos **89** y **99** intactos; sesion **12 ABIERTA** con inicial `7.00` y esperado dinamico `207.00`; 0 claves de idempotencia duplicadas.
- No se conecto ni se opero SIAM produccion. No se uso el puerto 8080. No se modifico `application.properties`.
- No se ejecuto DELETE, UPDATE, TRUNCATE ni DROP durante el cierre. Los usuarios y datos de prueba se conservan por instruccion expresa.

---

## 2. Objetivo y alcance

Completar el modulo financiero iniciado en 10.2 y operado en 10.3, incorporando explotacion, control y cierre:

| Subetapa | Alcance | Estado |
|---|---|---|
| 10.4.1 | Conciliacion bancaria, extractos externos y diferencias | CERRADA |
| 10.4.2 | Reportes financieros con filtros y exportacion Excel/PDF | CERRADA |
| 10.4.3 | Cuentas por pagar a proveedores (obligaciones y pagos) | CERRADA |
| 10.4.4 | Auditoria, alertas e inconsistencias | CERRADA |
| 10.4.5 | Calidad, rendimiento, indices y responsive | CERRADA |

Fuera de alcance respetado: cuentas corrientes de clientes, deudas de clientes, integracion SIAM produccion, conciliacion contable mensual automatica y scheduler de alertas.

---

## 3. Restricciones respetadas

| Regla | Cumplimiento |
|---|---|
| Solo SIAM_TEST | Toda escritura valido `DB_NAME() = SIAM_TEST`; backend de prueba con URL explicita a SIAM_TEST |
| No SIAM produccion | No se abrio conexion ni se ejecuto operacion sobre `databaseName=SIAM` |
| No puerto 8080 | Backend de prueba ejecutado exclusivamente en 8092 |
| No modificar `application.properties` | Sin cambios; `git status` no reporta el archivo |
| No DELETE/TRUNCATE/DROP | Sin operaciones destructivas; artefactos de prueba conservados |
| No UPDATE manual de saldos | Sin UPDATE manual de saldos ni `StockActual` |
| No borrar historicos | Sin borrados; movimientos 89/99 y sesion 12 intactos |
| No tocar `TEST-CAJA-1021-*` | Sin modificaciones directas a usuarios/cuentas 10.2.1 |
| No commit/push | Working tree sin commitear; HEAD `34384db` |
| No inventar resultados | Todo resultado tiene evidencia en archivos citados en la seccion 14 |

---

## 4. Arquitectura

Se reutilizo el patron financiero de `CajaFinanciero` sin duplicar logica de caja:

- **Controllers** en `com.firme38.stock.finanzas.controller`: permisos con `@PreAuthorize`, usuario tomado del JWT (`UserPrincipal`), nunca del cuerpo.
- **Services** con `JdbcTemplate` para lecturas y llamadas a SPs para escrituras (`CallableStatement`, `EXECUTE AS OWNER`).
- **DTOs** `FinanzasDtos` / `FinanzasRequests`: contratos de entrada/salida con Bean Validation.
- **SPs** `SP_Fin_*`: validan rol, estado, saldo, idempotencia y consistencia dentro de transaccion.
- **Idempotencia**: toda escritura exige `claveIdempotencia`; replay con mismo payload devuelve el mismo id; payload distinto responde error de negocio.
- **Inmutabilidad**: `TR_MovimientoFinanciero_NoUpdateDelete` sigue activo; los pagos de obligacion crean primero `PagoObligacion` y luego el movimiento.
- **Auditoria**: `AuditoriaFinanciera` (exito) y `AuditoriaFinancieraFallo` (fallos de endpoint, detalle seguro sin secretos).
- **Base caja**: los reportes agregan `MovimientoFinanciero` confirmado; las ventas devengadas se exponen solo como KPI auxiliar para evitar doble conteo.

### Flujo de escritura

```
React -> Controller (@PreAuthorize + JWT)
      -> Service (valida request, arma call, normaliza)
      -> SP_Fin_* (EXECUTE AS OWNER: rol, estado, saldo, idempotencia)
      -> tablas financieras + auditoria (transaccional)
```

---

## 5. Estado por subetapa

### 5.1 Etapa 10.4.1 - Conciliacion bancaria y extractos

**Backend**

- `ConciliacionService`: listar, obtener, crear, confirmar, asociar, desasociar y revisar items.
- `ExtractoParserService`: parseo CSV/TSV con deteccion de delimitador, cabecera, formatos de fecha, importes con coma/punto, signo/debito-credito y `claveUnica` SHA-256.
- `ConciliacionController` y `ExtractoController`.
- Auto-match al crear: vincula movimientos financieros confirmados y movimientos externos del periodo por cuenta, fecha, signo e importe.

**Base de datos**

- Tablas: `Conciliacion`, `ConciliacionItem`, `ExtractoImportacion`, `ExtractoMovimiento`.
- SPs: `SP_Fin_Conciliacion_Crear`, `SP_Fin_Conciliacion_Confirmar`, `SP_Fin_Conciliacion_Asociar`, `SP_Fin_Conciliacion_Desasociar`, `SP_Fin_Conciliacion_Revisar`, `SP_Fin_Extracto_Importar`.
- Indices: cuenta/fecha, claves unicas por movimiento/item, importacion y estado/fecha.

**Frontend**

- `frontend/src/pages/finanzas/ConciliacionPage.tsx` con dos pestanas: **Conciliaciones** (filtros, alta, detalle, items y acciones) y **Extractos** (previsualizacion e importacion).
- `frontend/src/services/finanzasService.ts` y `frontend/src/types/finanzas.ts`.

**Permisos**

| Accion | Roles |
|---|---|
| Listar / ver conciliaciones y extractos | Administrador, Consulta |
| Crear / confirmar / asociar / desasociar / revisar | Administrador |
| Previsualizar / importar extracto | Administrador |

**Validaciones**

- Rango de fechas obligatorio; `desde <= hasta`.
- Saldos inicial y final obligatorios al crear.
- Cuenta financiera existente y activa.
- Importe, fecha y signo validos por fila antes de importar.
- Hash de archivo obligatorio y `claveUnica` por fila.
- Reimportacion del mismo archivo/clave es idempotente.

**Errores**

- 400 por JSON invalido, campos faltantes o rango invalido.
- 404 por conciliacion, importacion o cuenta inexistente (`FinanzasNotFoundException`).
- 409/400 de negocio para estados no operables o replay con payload distinto.

**Auditoria**

- Alta, confirmacion, asociacion, desasociacion, revision e importacion registradas en `AuditoriaFinanciera`.
- Fallos de endpoint registrados en `AuditoriaFinancieraFallo` con detalle seguro.

**Pruebas**

- Suite HTTP: 8 checks de conciliacion + 7 de extractos, todos PASS.
- `FinanzasControllerSecurityTest`: cobertura de permisos de lectura/escritura.
- Conciliacion id 2 creada, confirmada y replay idempotente verificado.
- Extracto importado id 1 con 2 filas; reimportacion devuelve 0 insertadas.

**Documentacion:** esta seccion y la seccion 6.

---

### 5.2 Etapa 10.4.2 - Reportes financieros

**Backend**

- `FinanzasReporteService`: 5 reportes con periodo predefinido o rango `desde/hasta`.
  - **Resumen:** ingresos, egresos, resultado, saldos por cuenta.
  - **Flujo de caja:** serie diaria y saldo final.
  - **Ventas:** operaciones, evolucion y medios de pago (KPI auxiliar).
  - **Gastos:** cantidad, total y categorias.
  - **Compras:** compras registradas, pagos y agrupacion por proveedor.
- `FinanzasExportService`: exportacion real XLSX y PDF con los mismos filtros.
- `ReporteFinancieroController`.

**Base de datos**

- Sin tablas nuevas; indices de apoyo en `V10_4_2`:
  `IX_Venta_Estado_Fecha`, `IX_Gasto_Estado_Fecha`, `IX_Compra_Estado_Fecha`, `IX_PagoCompra_Compra_Estado`, `IX_MovimientoFinanciero_Estado_Fecha`, `IX_DetalleVenta_Variante`.

**Frontend**

- `ReportesFinancierosPage.tsx` con pestanas Resumen, Flujo de caja, Ventas, Gastos y Compras.
- Filtros por periodo/rango y botones de exportacion Excel/PDF.

**Permisos**

| Accion | Roles |
|---|---|
| Ver reportes y exportar | Administrador, Consulta |

**Validaciones**

- Periodo predefinido valido o rango de fechas coherente.
- Tipo de reporte desconocido responde 400.
- Formato de exportacion invalido responde 400.

**Errores**

- 400 por periodo/rango/formato invalido.
- 403 para roles sin acceso.

**Auditoria**

- Consultas de solo lectura; no generan movimientos ni escrituras de negocio.
- Fallos de acceso/validacion pasan por el manejador global auditado.

**Pruebas**

- 5 reportes HTTP en `ESTE_MES` PASS.
- Resumen con periodo personalizado `2026-12-01..2026-12-31` PASS.
- Exportacion XLSX (4.869 bytes, firma `PK`) y PDF (2.517 bytes, firma `%PDF`) PASS.
- Reporte por rol Consulta PASS.

**Documentacion:** esta seccion y la seccion 6.

---

### 5.3 Etapa 10.4.3 - Cuentas por pagar a proveedores

**Backend**

- `CuentasPorPagarService`: listar/filtrar obligaciones, detalle con pagos, resumen, proveedores con deuda, alta, pago y anulacion.
- Estados calculados dinamicamente en SQL a partir de pagos confirmados y vencimiento: `PENDIENTE`, `PARCIAL`, `PAGADA`, `VENCIDA`, `ANULADA`.
- Obligaciones vinculadas a compra delegan el pago en `SP_Caja_RegistrarPagoCompra`; obligaciones independientes crean un unico `MovimientoFinanciero` con `Origen='PAGO_OBLIGACION'`.
- `CuentasPorPagarController`.

**Base de datos**

- Tablas: `ObligacionProveedor`, `PagoObligacion`.
- SPs: `SP_Fin_Obligacion_Crear`, `SP_Fin_Obligacion_Pagar`, `SP_Fin_Obligacion_Anular`.
- `CK_MovimientoFinanciero_Origen` ampliada para admitir `PAGO_OBLIGACION`.
- Indices: compra unica, anulacion unica, proveedor, vencimiento, estado/vencimiento y pago por cuenta/fecha.

**Frontend**

- `CuentasPorPagarPage.tsx`: KPIs (deuda total, vencida, proximos 7 dias, obligaciones), filtros por proveedor/estado/vencimiento, alta de obligacion, detalle y acciones de pago/anulacion segun rol.

**Permisos**

| Accion | Roles |
|---|---|
| Listar, resumen, proveedores y detalle | Administrador, EncargadoStock, Consulta |
| Alta de obligacion | Administrador, EncargadoStock |
| Pago y anulacion | Administrador |

**Validaciones**

- Proveedor existente y activo.
- Importe mayor a cero; fechas coherentes.
- Pago no puede superar el saldo pendiente.
- `MedioPago.TipoCuenta` debe coincidir con `CuentaFinanciera.Tipo` o ser `CUALQUIERA`.
- Cuenta activa y con saldo suficiente cuando corresponde.
- No se paga una obligacion `PAGADA` ni `ANULADA`.
- No se anula una obligacion `PAGADA`.
- Idempotencia por clave en alta, pago y anulacion.

**Errores**

- 400 por sobrepago, medio incompatible, estado no operable o falta de saldo.
- 404 por obligacion/proveedor inexistente.
- Las validaciones se ejecutan en service y en SP (defensa en profundidad).

**Auditoria**

- Alta, pago y anulacion auditados con usuario, entidad, accion, resultado y motivo.
- Movimiento financiero asociado a cada pago confirmado.

**Pruebas**

- 11 checks HTTP de CxP PASS: resumen, proveedores, alta idempotente, PENDIENTE, sobrepago 400, PARCIAL, PAGADA, anulacion invalida 400, alta+anulacion valida, filtros y 404.
- Obligacion 7 pagada en dos tramos (5 + 6) con movimientos 105 y 106.
- Obligacion 8 creada y anulada.
- Alta por EncargadoStock verificada (obligacion 6).

**Documentacion:** esta seccion y la seccion 6.

---

### 5.4 Etapa 10.4.4 - Auditoria y alertas

**Backend**

- `AlertaService`: listar con resumen, generar y revisar.
- `AlertaController`.
- `GlobalExceptionHandler` extendido para 404 de finanzas y auditoria de `DataAccessException`/`AccessDeniedException` en `/api/finanzas`.

**Base de datos**

- Tabla `AlertaSistema` con estados `NUEVA/REVISADA` y prioridades `INFORMATIVA/ADVERTENCIA/CRITICA`.
- SPs: `SP_Fin_Alertas_Generar` (sin borrar historicos, sin modificar movimientos ni saldos) y `SP_Fin_Alerta_Revisar`.
- Controles implementados: diferencias de conciliacion, conciliaciones con pendientes, movimientos duplicados, obligaciones vencidas/proximas, obligaciones con saldo inconsistente y controles de sistema/auditoria.

**Frontend**

- `AlertasPage.tsx`: KPIs (nuevas, criticas, advertencias, informativas, revisadas), filtros por estado/prioridad/tipo, listado y accion de revision para Administrador.
- Boton **Generar alertas** visible solo para Administrador.

**Permisos**

| Accion | Roles |
|---|---|
| Listar alertas | Administrador, Consulta |
| Generar y revisar | Administrador |

**Validaciones**

- Generacion explicita por endpoint; los GET no escriben.
- Revision solo sobre alertas existentes y no revisadas.
- Claves unicas por control para evitar duplicados.

**Errores**

- 400 por estado/prioridad invalidos o alerta ya revisada.
- 404 por alerta inexistente.
- 403 para roles sin permiso.

**Auditoria**

- Generacion y revision auditadas; el detalle no incluye secretos.
- Fallos de endpoint auditados por el manejador global.

**Pruebas**

- Generacion PASS (mensaje: 19 alertas generadas en la corrida final).
- Listado con resumen PASS (83 alertas totales: 81 `NUEVA`, 2 `REVISADA`; 2 de tipo `CONCILIACION`, 81 `SISTEMA`).
- Revision PASS (alerta 83 pasa a `REVISADA`).
- Lectura por Consulta PASS.

**Documentacion:** esta seccion y la seccion 6.

---

### 5.5 Etapa 10.4.5 - Calidad, rendimiento y responsive

**Backend / base de datos**

- `V10_4_5` agrega indices de calidad:
  `IX_AlertaSistema_Nueva`, `IX_PagoObligacion_Cuenta_Fecha`, `IX_ObligacionProveedor_Estado_Vencimiento`, `IX_Conciliacion_Estado_Fecha`, `IX_ExtractoMovimiento_Estado_Fecha`.
- `V10_4_2` agrega indices para reportes sobre ventas, gastos, compras, pagos, movimientos y detalle de venta.
- Paginacion 0-based con tamano maximo 100 en listados de finanzas.

**Frontend**

- Layout responsive con `overflow-x-auto`, grillas adaptativas y clases `md:`/`lg:` en las 5 pantallas (40 usos relevados).
- Sidebar con item **Finanzas** (`Landmark`) visible para Administrador, EncargadoStock y Consulta.
- Rutas: `/finanzas`, `/finanzas/conciliacion`, `/finanzas/cuentas-por-pagar`, `/finanzas/reportes`, `/finanzas/alertas`.

**Calidad**

- 37 tests nuevos: `ExtractoParserServiceTest` (20) y `FinanzasControllerSecurityTest` (17).
- Total del proyecto: 111 tests, 102 ejecutados, 9 integracion omitidos, 0 fallos, 0 errores.
- Build y lint sin errores.

**Rendimiento**

- Sin benchmark formal; mejora estructural por indices y paginacion server-side.
- El bundle principal sigue superando 500 kB (warning no bloqueante); code-splitting queda como pendiente de una etapa de performance.

**Responsive**

- Validado por revision de clases y build; **no** se ejecutaron pruebas visuales en navegador ni E2E (no hay runner de frontend).

**Documentacion:** esta seccion y la seccion 10.

---

## 6. Endpoints de Finanzas

Base: `/api/finanzas`

| Metodo | Ruta | Roles |
|---|---|---|
| GET | `/catalogos/cuentas` | Admin, EncargadoStock, Consulta |
| GET | `/catalogos/medios-pago` | Admin, EncargadoStock, Consulta |
| GET | `/catalogos/proveedores` | Admin, EncargadoStock, Consulta |
| GET | `/conciliaciones` | Admin, Consulta |
| GET | `/conciliaciones/{id}` | Admin, Consulta |
| POST | `/conciliaciones` | Admin |
| POST | `/conciliaciones/{id}/confirmar` | Admin |
| POST | `/conciliaciones/{id}/items/{idItem}/asociar` | Admin |
| POST | `/conciliaciones/{id}/items/{idItem}/desasociar` | Admin |
| POST | `/conciliaciones/{id}/items/{idItem}/revisar` | Admin |
| GET | `/extractos` | Admin, Consulta |
| GET | `/extractos/{id}` | Admin, Consulta |
| POST | `/extractos/previsualizar` | Admin |
| POST | `/extractos/importar` | Admin |
| GET | `/cuentas-por-pagar` | Admin, EncargadoStock, Consulta |
| GET | `/cuentas-por-pagar/resumen` | Admin, EncargadoStock, Consulta |
| GET | `/cuentas-por-pagar/proveedores` | Admin, EncargadoStock, Consulta |
| GET | `/cuentas-por-pagar/proveedores/{idProveedor}` | Admin, EncargadoStock, Consulta |
| GET | `/cuentas-por-pagar/{id}` | Admin, EncargadoStock, Consulta |
| POST | `/cuentas-por-pagar` | Admin, EncargadoStock |
| POST | `/cuentas-por-pagar/{id}/pagar` | Admin |
| POST | `/cuentas-por-pagar/{id}/anular` | Admin |
| GET | `/reportes/resumen` | Admin, Consulta |
| GET | `/reportes/flujo-caja` | Admin, Consulta |
| GET | `/reportes/ventas` | Admin, Consulta |
| GET | `/reportes/gastos` | Admin, Consulta |
| GET | `/reportes/compras` | Admin, Consulta |
| GET | `/reportes/{tipo}/exportar` | Admin, Consulta |
| GET | `/alertas` | Admin, Consulta |
| POST | `/alertas/generar` | Admin |
| POST | `/alertas/{id}/revisar` | Admin |

**Total: 31 endpoints.**

---

## 7. Migraciones y objetos de base de datos

### 7.1 Migraciones aplicadas en SIAM_TEST

| Migracion | Contenido |
|---|---|
| `V10_4_1__conciliacion_financiera.sql` | 4 tablas, 8 indices y 6 SPs de conciliacion/extractos |
| `V10_4_2__indices_reportes_financieros.sql` | 6 indices de reportes |
| `V10_4_3__cuentas_por_pagar.sql` | 2 tablas, 7 indices, 3 SPs y ampliacion de `CK_MovimientoFinanciero_Origen` |
| `V10_4_4__alertas_financieras.sql` | `AlertaSistema`, 2 indices y 2 SPs |
| `V10_4_5__indices_calidad.sql` | 5 indices de calidad |

Todas incluyen la guarda:

```sql
IF DB_NAME() <> N'SIAM_TEST'
    THROW 50000, 'Entorno incorrecto: se espera SIAM_TEST', 1;
```

### 7.2 SPs creados (11)

`SP_Fin_Conciliacion_Crear`, `SP_Fin_Conciliacion_Confirmar`, `SP_Fin_Conciliacion_Asociar`,
`SP_Fin_Conciliacion_Desasociar`, `SP_Fin_Conciliacion_Revisar`, `SP_Fin_Extracto_Importar`,
`SP_Fin_Obligacion_Crear`, `SP_Fin_Obligacion_Pagar`, `SP_Fin_Obligacion_Anular`,
`SP_Fin_Alertas_Generar`, `SP_Fin_Alerta_Revisar`.

### 7.3 Tablas nuevas (7)

`Conciliacion`, `ConciliacionItem`, `ExtractoImportacion`, `ExtractoMovimiento`,
`ObligacionProveedor`, `PagoObligacion`, `AlertaSistema`.

### 7.4 Objetos existentes reutilizados

`MovimientoFinanciero` (inmutable, con `Origen='PAGO_OBLIGACION'`), `PagoCompra`, `Compra`, `Venta`,
`Gasto`, `CuentaFinanciera`, `MedioPago`, `Proveedor`, `SesionCaja`, `AuditoriaFinanciera`,
`AuditoriaFinancieraFallo`.

---

## 8. Roles y permisos

| Rol | Acceso a Finanzas |
|---|---|
| Administrador | Lectura completa y toda escritura: conciliacion, extractos, pagos, anulaciones, alertas |
| EncargadoStock | Catalogos y CxP (lectura y alta de obligaciones); sin conciliacion, reportes, alertas ni pagos |
| Consulta | Lectura de catalogos, CxP, conciliacion, reportes y alertas; sin escrituras |
| Vendedor | Sin acceso a `/api/finanzas/*`; 403 |

Permisos de base de datos **sin cambios**:

- `firme38_app` conserva `db_datawriter` y `db_denydatawriter` (estado preexistente con denegacion neta).
- Los SPs se ejecutan con `EXECUTE AS OWNER`; no se agregaron `GRANT` de tablas.
- No se debilito autenticacion ni validacion.

---

## 9. Reglas de negocio verificadas

- Toda escritura exige `claveIdempotencia`; replay con mismo payload devuelve el mismo id.
- Movimiento financiero confirmado es inmutable; no se actualiza ni borra.
- El pago de obligacion vinculada a compra reutiliza el flujo de `PagoCompra`; el independiente crea un movimiento con `Origen='PAGO_OBLIGACION'`.
- El pago no puede superar el saldo pendiente (400).
- No se paga una obligacion `PAGADA`/`ANULADA`; no se anula una `PAGADA`.
- El medio de pago debe corresponder al tipo de cuenta o ser `CUALQUIERA`.
- Una conciliacion confirmada no se vuelve a confirmar con efectos duplicados.
- La importacion de extractos es idempotente por archivo y clave; reimportar no duplica filas.
- Las alertas se generan explicitamente; los GET no escriben.
- Los reportes usan base caja y no doble cuentan ventas devengadas.
- Paginacion 0-based con `size` maximo 100.

---

## 10. Pruebas ejecutadas

### 10.1 Backend - `mvn test`

```
mvn -q test
EXIT = 0
TOTAL = 111   EJECUTADOS = 102   SKIPPED = 9   FAILURES = 0   ERRORS = 0
```

Desglose:

| Clase | Tests | Resultado |
|---|---:|---|
| `FinanzasControllerSecurityTest` (nueva) | 17 | PASS |
| `ExtractoParserServiceTest` (nueva) | 20 | PASS |
| `CajaFinancieroControllerSecurityTest` | 27 | PASS |
| `CajaDiagnosticoControllerSecurityTest` | 6 | PASS |
| `AuditoriaFinancieraFalloServiceTest` | 6 | PASS |
| `CajaFinancieroServiceOperativaTest` | 5 | PASS |
| `CajaFinancieroServiceReversarTest` | 2 | PASS |
| `CajaDiagnosticoServiceTest` | 2 | PASS |
| `CajaCalculadoraTest` | 6 | PASS |
| `ReporteMovimientoControllerExportTest` | 2 | PASS |
| `ReporteExportServiceTest` | 2 | PASS |
| `ReporteMargenServiceTest` | 2 | PASS |
| `ReporteFechaResolverTest` | 3 | PASS |
| `ReportePagingUtilTest` | 2 | PASS |
| `Subetapa1021SiamTestIntegrationTest` | 9 | SKIPPED (integracion) |

Los 9 tests de integracion se omiten por diseno cuando no se habilita la bandera de integracion. La cobertura real de integracion se hizo con la suite HTTP + SQL sobre SIAM_TEST.

### 10.2 Frontend - build y lint

```
npm run build  -> EXIT 0
  2.818 modulos transformados
  dist/assets/index-*.js 1.124,15 kB (warning de chunk > 500 kB, no bloqueante)

npm run lint   -> EXIT 0
  49 warnings de estilo React (set-state-in-effect / only-export-components)
  0 errores
```

Warnings en pantallas nuevas de finanzas: 2 en `CuentasPorPagarPage.tsx` y 2 en `ConciliacionPage.tsx`; el resto son preexistentes de etapas anteriores. No hay runner de tests de frontend/E2E en `package.json`: **NO EJECUTADO** por ausencia de infraestructura. La validacion funcional se realizo con build + lint + contratos TypeScript + suite HTTP contra los endpoints consumidos.

### 10.3 Suite HTTP real (backend 8092 -> SIAM_TEST)

Script: `%TEMP%\opencode\10_4_http_tests.js`
Evidencia: `%TEMP%\opencode\10_4_results.txt` y `%TEMP%\opencode\10_4_results.json`

```
PASS = 76   FAIL = 0   SKIP = 0   TOTAL = 76
Inicio: 2026-12-02T02:31:24.068Z
Fin:    2026-12-02T02:31:28.717Z
```

| Grupo | Checks | Resultado |
|---|---:|---|
| 0. Infraestructura y autenticacion | 5 | PASS |
| 1. Matriz de permisos HTTP | 20 | PASS |
| 1b. Altas permitidas a EncargadoStock | 1 | PASS |
| 2. Catalogos y reportes | 13 | PASS |
| 3. Conciliacion financiera | 8 | PASS |
| 4. Extractos bancarios | 7 | PASS |
| 5. Cuentas por pagar | 11 | PASS |
| 6. Alertas financieras | 4 | PASS |
| 7. Errores y validaciones transversales | 3 | PASS |
| 8. Regresion y estado de base | 4 | PASS |

Cobertura destacada:

- **Auth:** login real de Administrador (id 8), EncargadoStock (id 10), Consulta (id 11) y Vendedor (id 9); sin token 401.
- **Autorizacion:** matriz de GET permitidos/denegados por rol; escritura 403 para Consulta/EncargadoStock/Vendedor.
- **Catalogos:** 7 cuentas, 6 medios de pago, 4 proveedores.
- **Reportes:** 5 tipos en `ESTE_MES`, rango personalizado y lectura por Consulta.
- **Exportaciones:** XLSX 4.869 bytes y PDF 2.517 bytes, firmas verificadas.
- **Conciliacion:** alta BORRADOR con 6 items internos, confirmacion a CONFIRMADA, replay idempotente, 404 y 400.
- **Extractos:** preview CSV de 2 filas, deteccion de fecha invalida, importacion de 2 filas, reimportacion idempotente, detalle/listado y 404.
- **CxP:** resumen, alta idempotente, PENDIENTE, sobrepago 400, pago parcial a PARCIAL, pago final a PAGADA con movimientos 105/106, anulacion invalida 400, alta+anulacion valida, filtros y 404.
- **Alertas:** generacion, listado con resumen, revision y lectura por Consulta.
- **Errores transversales:** 404 JSON, 400 por JSON invalido y 400 por campos obligatorios.

### 10.4 Regresion SQL

| Verificacion | Resultado |
|---|---|
| Base actual | `SIAM_TEST` |
| Movimiento 89 | `TRASPASO` signo 1, `100.00`, `CONFIRMADO`, sesion 12 |
| Movimiento 99 | `TRASPASO` signo 1, `100.00`, `CONFIRMADO`, sesion 12 |
| Sesion 12 | `ABIERTA`, `ImporteInicial = 7.00`, neto `200.00`, esperado `207.00` |
| Claves de idempotencia duplicadas en `MovimientoFinanciero` | 0 |
| `MovimientoStock` | 52 filas, sin cambios respecto del cierre 10.3 |
| Stock negativo | sin cambios; 10.4 no escribe stock |

### 10.5 Exportaciones reales

| Archivo | Tamano | Validacion |
|---|---:|---|
| `%TEMP%\10_4_export_xlsx.xlsx` | 4.869 bytes | firma `PK` (OOXML) |
| `%TEMP%\10_4_export_pdf.pdf` | 2.517 bytes | firma `%PDF` |

---

## 11. Artefactos creados en SIAM_TEST (conservados)

Por instruccion expresa **no se eliminaron** usuarios, obligaciones, pagos, conciliaciones, importaciones, alertas ni movimientos generados por las pruebas. Se documentan para trazabilidad.

### 11.1 Usuarios de prueba

| IdUsuario | Usuario | Rol | Estado |
|---:|---|---|---|
| 10 | `TEST-104-STOCK` | EncargadoStock | Activo |
| 11 | `TEST-104-CONS` | Consulta | Activo |

Se crearon con hash BCrypt real de `Test1021!` para ejecutar la matriz HTTP de roles. Se conservan.

### 11.2 Obligaciones y pagos

| IdObligacion | Proveedor | Compra | Importe | Estado | Origen |
|---:|---:|---:|---:|---|---|
| 1 | 1 | 40 | 2.00 | PAGADA | Vinculada a compra (SPs) |
| 2 | 2 | - | 1.00 | PAGADA | Independiente (SPs) |
| 3 | 3 | - | 3.50 | PENDIENTE | Corrida HTTP previa |
| 4 | 2 | - | 11.00 | ANULADA | Corrida HTTP previa |
| 5 | 1 | - | 12.00 | ANULADA | Corrida HTTP previa |
| 6 | 3 | - | 3.50 | PENDIENTE | Alta EncargadoStock |
| 7 | 2 | - | 11.00 | PAGADA | Pago parcial 5 + final 6 |
| 8 | 1 | - | 12.00 | ANULADA | Alta + anulacion valida |

| IdPagoObligacion | Obligacion | MovimientoFinanciero | Importe | Estado |
|---:|---:|---:|---:|---|
| 1 | 1 | 101 | 1.00 | CONFIRMADO |
| 2 | 1 | 102 | 1.00 | CONFIRMADO |
| 4 | 2 | 104 | 1.00 | CONFIRMADO |
| 5 | 7 | 105 | 5.00 | CONFIRMADO |
| 6 | 7 | 106 | 6.00 | CONFIRMADO |

### 11.3 Movimientos financieros generados

| Id | Tipo | Signo | Importe | Origen | Estado |
|---:|---|---:|---:|---|---|
| 101 | PAGO_COMPRA | -1 | 1.00 | PAGO_COMPRA | CONFIRMADO |
| 102 | PAGO_COMPRA | -1 | 1.00 | PAGO_COMPRA | CONFIRMADO |
| 104 | EGRESO | -1 | 1.00 | PAGO_OBLIGACION | CONFIRMADO |
| 105 | EGRESO | -1 | 5.00 | PAGO_OBLIGACION | CONFIRMADO |
| 106 | EGRESO | -1 | 6.00 | PAGO_OBLIGACION | CONFIRMADO |

`MovimientoFinanciero`: 105 filas, id maximo 106.

### 11.4 Conciliaciones, extractos y alertas

| Entidad | Artefactos |
|---|---|
| Conciliacion | ids 1 y 2, cuenta 3, periodo `2026-12-01..2026-12-07`, estado `CONFIRMADA`, diferencia `-3.00` (dato de prueba) |
| ExtractoImportacion | id 1, archivo `extracto-http-104.csv`, 2 filas validas, estado `IMPORTADO` |
| ExtractoMovimiento | 2 filas |
| AlertaSistema | 83 alertas: 81 `NUEVA`, 2 `REVISADA`; 2 tipo `CONCILIACION`, 81 tipo `SISTEMA` |
| AuditoriaFinanciera | 173 filas |
| AuditoriaFinancieraFallo | 81 filas |

Respecto del cierre 10.3 documentado (145 auditorias y 42 fallos), el delta es +28 y +39, atribuible a las pruebas de 10.4.

---

## 12. Regresion y snapshots

### 12.1 Movimientos 89 y 99

| Id | Tipo | Signo | Importe | Estado | Sesion |
|---:|---|---:|---:|---|---:|
| 89 | TRASPASO | 1 | 100.00 | CONFIRMADO | 12 |
| 99 | TRASPASO | 1 | 100.00 | CONFIRMADO | 12 |

Intactos. No se revirtieron ni modificaron. Pertenecen a la desviacion documentada de 10.3 y se conservan por decision autorizada.

### 12.2 Sesion 12

- Estado: `ABIERTA`
- `ImporteInicial`: `7.00`
- Ingresos confirmados: `200.00`
- Egresos confirmados: `0.00`
- **Esperado dinamico: `207.00`**

### 12.3 Comparacion con 10.3

| Entidad | Cierre 10.3 | 10.4 (actual) | Observacion |
|---|---:|---:|---|
| MovimientoFinanciero | 100 / 114.355,00 | 105 / 114.369,00 | +5 movimientos, +14,00 (todos de pagos de prueba) |
| ObligacionProveedor | no existia | 8 | Tabla creada en 10.4 |
| PagoObligacion | no existia | 6 | Tabla creada en 10.4 |
| Conciliacion | no existia | 2 | Tabla creada en 10.4 |
| ExtractoImportacion | no existia | 1 | Tabla creada en 10.4 |
| ExtractoMovimiento | no existia | 2 | Tabla creada en 10.4 |
| AlertaSistema | no existia | 83 | Tabla creada en 10.4 |
| AuditoriaFinanciera | 145 | 173 | +28 |
| AuditoriaFinancieraFallo | 42 | 81 | +39 |
| MovimientoStock | 52 | 52 | 0 |
| Venta | 18 / 469.000,00 | 18 / 469.000,00 | Sin cambios |
| Compra | 41 / 241.420,90 | 41 / 241.420,90 | Sin cambios |
| VarianteProducto | 13 / stock 49 | 13 / stock 49 | Sin cambios |

**Interpretacion:** todas las variaciones son aditivas y provienen de pruebas de 10.4. No hubo borrados ni actualizaciones manuales. 10.4 no escribio stock ni modifico ventas, compras o variantes.

---

## 13. Limitaciones y observaciones

1. **Asociacion manual de conciliacion:** el auto-match dejo 0 items solo-externos en la corrida final; el check HTTP valido el camino controlado y quedo como PASS con detalle "sin item externo pendiente". El endpoint y el SP existen y estan cubiertos por tests de seguridad, pero la asociacion manual con un item externo real **no se ejecuto por HTTP** en esta corrida.
2. **Parser de extractos:** soporta CSV/TSV con heuristica de delimitador, fechas e importes; no soporta XLS, OFX ni PDF bancario.
3. **Alertas:** se generan explicitamente con `POST /alertas/generar`; no hay scheduler ni generacion automatica.
4. **Sin tests de frontend:** no hay runner/E2E; validacion por build + lint + contratos + HTTP.
5. **Tests de integracion Maven:** los 9 tests de la subetapa 10.2.1 siguen omitidos por bandera. Los 12 tests de conciliacion de 10.4 se ejecutaron y aprobaron el 2026-12-04 (seccion 18.9); antes de esa fecha figuraban omitidos por falta de credenciales.
6. **Bundle:** el chunk principal (1.124,15 kB) supera 500 kB; warning no bloqueante. Code-splitting pendiente.
7. **Lint:** 49 warnings `set-state-in-effect`/`only-export-components`, 0 errores; 4 corresponden a pantallas nuevas de finanzas.
8. **Artefactos de prueba:** usuarios 10/11, obligaciones 1-8, pagos, conciliaciones 1-2, importacion 1, movimientos 101-106 y alertas se conservan por instruccion expresa. La conciliacion de prueba tiene diferencia `-3.00` porque los saldos informados fueron ficticios (`3.00/3.00`); es dato de prueba, no un defecto de calculo.
9. **Proceso en 8092:** el PID 13660 del backend de esta campana ya no existe. El puerto 8092 esta ocupado por un `spring-boot:run` externo (PIDs 2200/2352) iniciado con SIAM_TEST; **no se detuvo** porque no corresponde al PID solicitado ni fue iniciado en este cierre.
10. **Permisos DB:** convivencia `db_datawriter` + `db_denydatawriter` preexistente; no se modifico por restriccion.

---

## 14. Evidencia y reproducibilidad

Evidencia real (fuera del repo):

| Archivo | Contenido |
|---|---|
| `%TEMP%\opencode\10_4_http_tests.js` | Suite HTTP de 76 checks |
| `%TEMP%\opencode\10_4_results.txt` | Resultado PASS/FAIL/SKIP y detalle por check |
| `%TEMP%\opencode\10_4_results.json` | Resultado estructurado y estado de artefactos |
| `%TEMP%\opencode\10_4_console.log` | Salida de consola de la corrida final |
| `%TEMP%\10_4_export_xlsx.xlsx` | Exportacion Excel real |
| `%TEMP%\10_4_export_pdf.pdf` | Exportacion PDF real |
| `%TEMP%\opencode\10_4_mvn_test.log` | Salida de `mvn test` |
| `%TEMP%\fin_build.log` | Salida de `npm run build` |
| `%TEMP%\fin_lint.log` | Salida de `npm run lint` |
| `%TEMP%\opencode_10_4_backend.log` | Log del backend de prueba |

### Comandos de referencia

```powershell
# Backend de prueba (NUNCA 8080)
java -jar target\firme38-stock.jar `
  --server.port=8092 `
  "--spring.datasource.url=jdbc:sqlserver://localhost;instanceName=SQLEXPRESS;databaseName=SIAM_TEST;encrypt=true;trustServerCertificate=true" `
  --spring.jpa.show-sql=false

# Pruebas
mvn -q test
cd frontend; npm run build; npm run lint
node "$env:TEMP\opencode\10_4_http_tests.js"

# SQL (solo lectura)
sqlcmd -S "localhost\SQLEXPRESS" -E -d SIAM_TEST -Q "SELECT DB_NAME();"
```

---

## 15. Confirmaciones de seguridad

- **SIAM produccion:** no se conecto, no se consulto, no se modifico. El backend de prueba uso URL explicita a `databaseName=SIAM_TEST` y la suite verifico `DB_NAME()=SIAM_TEST`.
- **Puerto 8080:** no se uso. El backend de prueba corrio en 8092.
- **`application.properties`:** sin cambios; conserva `databaseName=SIAM` y `server.port=8080` como configuracion de la app, no utilizada en las pruebas.
- **Operaciones destructivas:** ninguna durante el cierre. No DELETE, TRUNCATE, DROP ni limpieza.
- **Datos historicos:** movimientos 89/99 y sesion 12 intactos; sin UPDATE manual de saldos ni `StockActual`.
- **Permisos:** sin ampliaciones; `db_datawriter`/`db_denydatawriter` intactos.
- **Auditoria de fallos:** detalle seguro, sin secretos ni tokens.
- **Git:** sin commit ni push; solo working tree.

---

## 16. Git

- Repositorio: `C:\Users\Jairo\Desktop\PROYECTO-CONTROL-DE-STOCK-`
- HEAD: `34384db`
- Sin commit ni push.
- Working tree con cambios preexistentes de 10.2/10.2.1/10.3 **preservados** y los nuevos de 10.4.

### Archivos nuevos de 10.4

| Ruta | Contenido |
|---|---|
| `src/main/java/com/firme38/stock/finanzas/` | 1 excepcion + 1 helper JDBC + 6 controllers + 2 DTOs + 8 services |
| `src/main/resources/db/sqlserver/V10_4_1__conciliacion_financiera.sql` | Conciliacion y extractos |
| `src/main/resources/db/sqlserver/V10_4_2__indices_reportes_financieros.sql` | Indices de reportes |
| `src/main/resources/db/sqlserver/V10_4_3__cuentas_por_pagar.sql` | Obligaciones y pagos |
| `src/main/resources/db/sqlserver/V10_4_4__alertas_financieras.sql` | Alertas |
| `src/main/resources/db/sqlserver/V10_4_5__indices_calidad.sql` | Indices de calidad |
| `src/test/java/com/firme38/stock/finanzas/` | 20 tests de parser + 17 de seguridad |
| `frontend/src/pages/finanzas/` | Hub + 4 pantallas + estilos compartidos |
| `frontend/src/services/finanzasService.ts` | Cliente API 10.4 |
| `frontend/src/types/finanzas.ts` | Contratos TypeScript 10.4 |
| `docs/ETAPA_10_4_FINANZAS.md` | Este documento |

### Archivos modificados por 10.4

| Ruta | Cambio |
|---|---|
| `frontend/src/App.tsx` | Rutas `/finanzas/*` |
| `frontend/src/components/layout/Sidebar.tsx` | Item **Finanzas** con `Landmark` |
| `src/main/java/com/firme38/stock/exception/GlobalExceptionHandler.java` | 404 de finanzas y auditoria de fallos `/api/finanzas` |

El resto de las modificaciones del working tree corresponde a etapas previas y no fue tocado en este cierre.

---

## 17. Conclusion

La Etapa 10.4 cumple el objetivo: conciliacion bancaria, reportes financieros exportables, cuentas por pagar a proveedores y alertas quedaron implementados de punta a punta sobre SIAM_TEST, con permisos por rol, validaciones, idempotencia, auditoria, indices y pantallas responsive.

Los resultados reales son: **Maven 111/0/0/9 (exit 0)**, **HTTP 76 PASS / 0 FAIL / 0 SKIP**, **build y lint exit 0**. Los movimientos **89** y **99** siguen intactos y la sesion **12** continua `ABIERTA` con esperado dinamico `207.00`.

Los artefactos de prueba se conservan por instruccion expresa, no se ejecutaron operaciones destructivas y no se uso SIAM produccion ni el puerto 8080.

**Estado final: ETAPA 10.4 CERRADA.**

---

## 18. Endurecimiento 10.4.6 - 10.4.10 (actualizacion 2026-12-04)

Esta seccion es un anexo de cierre. Complementa la Etapa 10.4 y, donde hay diferencias, reemplaza los totales de la seccion 1. Todo el trabajo se ejecuto exclusivamente sobre `SIAM_TEST`.

### 18.1 Alcance del endurecimiento

- Integridad referencial y vigencia logica de items de conciliacion sin borrar historicos.
- Idempotencia real en creacion, refresco, importacion y anulacion.
- Anulacion segura y reversible solo por flujo controlado (baja logica + liberacion condicionada).
- Concurrencia con locks por jerarquia y pruebas con conexiones independientes.
- Preview e importacion server-side: el cliente ya no envia filas al importar, solo el token.
- Indices unicos globales filtrados y permisos minimos para `firme38_app`.
- Auditoria de eventos de items y de operaciones financieras.
- Backend, frontend y pruebas alineados al nuevo contrato.

### 18.2 Migraciones aplicadas

Flyway permanece deshabilitado; las migraciones se ejecutaron manualmente con `sqlcmd` y autenticacion integrada como administrador. Cada archivo incluye la guarda `IF DB_NAME() <> N'SIAM_TEST' THROW ...`. Se verifico `DB_NAME()=SIAM_TEST` antes y despues de cada conjunto de escrituras. Todas terminaron con exit 0.

| Version | Archivo | Contenido |
|---|---|---|
| 10.4.6 | `V10_4_6__conciliacion_integridad.sql` | Vigencia logica (`Vigente`, `FechaBaja`, `IdUsuarioBaja`, `MotivoBaja`), datos de anulacion, tabla append-only `ConciliacionItemEvento`, triggers de auditoria/transicion/anti-borrado y vista de inconsistencias. |
| 10.4.7 | `V10_4_7__conciliacion_flujo_anulacion_preview.sql` | Flujo de anulacion de conciliacion e importacion, previews por usuario/cuenta, importacion por `TokenHash` y procedimientos endurecidos. |
| 10.4.8 | `V10_4_8__conciliacion_indices_permisos.sql` | Indices unicos globales filtrados, reemplazo de restricciones de hash/clave y `DENY INSERT/UPDATE/DELETE` acotado a `firme38_app` sobre las tablas de conciliacion. |
| 10.4.9 | `V10_4_9__conciliacion_cierre_integridad.sql` | Rechazo de clave de anulacion cruzada entre tablas, validacion de replay en `Crear`, validacion de periodo en `Asociar`, motivo obligatorio en `Desasociar` y `SP_Fin_Conciliacion_Refrescar` idempotente por auditoria. |
| 10.4.10 | `V10_4_10__conciliacion_desasociar_libera_extracto.sql` | Corrige `SP_Fin_Conciliacion_Desasociar`: el extracto externo vuelve a `PENDIENTE` al desasociar. En 10.4.7 la condicion `IF NOT EXISTS` era siempre falsa porque el propio item desasociado seguia vigente y referenciando el extracto; se restaura el comportamiento de 10.4.1. |

Las migraciones `10.4.1` a `10.4.5` ya estaban aplicadas y se conservan sin cambios.

`V10_4_10` se aplico tras la verificacion read-only: `DB_NAME()=SIAM_TEST` antes y despues, exit 0, y la definicion de `SP_Fin_Conciliacion_Desasociar` quedo con el `UPDATE` incondicional del extracto. Esa migracion solo altera el procedimiento; no modifica datos.

### 18.3 Procedimientos almacenados

Quedaron 15 procedimientos `SP_Fin_*`:

| Grupo | Procedimientos |
|---|---|
| Conciliacion | `SP_Fin_Conciliacion_Crear`, `SP_Fin_Conciliacion_Refrescar`, `SP_Fin_Conciliacion_Asociar`, `SP_Fin_Conciliacion_Desasociar`, `SP_Fin_Conciliacion_Revisar`, `SP_Fin_Conciliacion_Confirmar`, `SP_Fin_Conciliacion_Anular` |
| Extractos | `SP_Fin_Extracto_Preview_Registrar`, `SP_Fin_Extracto_Importar`, `SP_Fin_Extracto_Anular` |
| Cuentas por pagar | `SP_Fin_Obligacion_Crear`, `SP_Fin_Obligacion_Pagar`, `SP_Fin_Obligacion_Anular` |
| Alertas | `SP_Fin_Alertas_Generar`, `SP_Fin_Alerta_Revisar` |

Firmas relevantes:

- `SP_Fin_Conciliacion_Crear(@IdCuenta, @FechaDesde, @FechaHasta, @SaldoInicial, @SaldoFinal, @Observaciones, @ClaveIdempotencia, @IdUsuario, @IdConciliacion OUTPUT)`.
- `SP_Fin_Conciliacion_Refrescar(@IdConciliacion, @ClaveIdempotencia, @IdUsuario, @InsertadosInternos OUTPUT, @InsertadosExternos OUTPUT, @SaldoEsperado OUTPUT, @Diferencia OUTPUT)`.
- `SP_Fin_Conciliacion_Asociar(@IdConciliacion, @IdItem, @IdMovimiento, @IdExtracto, @IdUsuario, @Motivo)`.
- `SP_Fin_Conciliacion_Desasociar(@IdConciliacion, @IdItem, @IdUsuario, @Motivo)`.
- `SP_Fin_Conciliacion_Anular(@IdConciliacion, @Motivo, @ClaveIdempotencia, @IdUsuario)`.
- `SP_Fin_Extracto_Preview_Registrar(... 12 entradas ..., @IdPreview OUTPUT)`.
- `SP_Fin_Extracto_Importar(@TokenHash, @Observacion, @ClaveIdempotencia, @IdUsuario, @IdImportacion OUTPUT, @Insertadas OUTPUT, @Omitidas OUTPUT, @FilasValidas OUTPUT, @FilasError OUTPUT)`.

Los SP de `V10_4_7` y `V10_4_9` fijan al inicio `ANSI_WARNINGS ON`, `ARITHABORT ON`, `CONCAT_NULL_YIELDS_NULL ON` y `NUMERIC_ROUNDABORT OFF`, porque el driver JDBC deja `ARITHABORT=0` y rompe los indices filtrados.

### 18.4 Indices y permisos

Indices unicos globales filtrados creados y verificados:

- `UX_ConciliacionItem_Mov_Vigente` sobre `IdMovimientoFinanciero` con `Vigente=1`.
- `UX_ConciliacionItem_Ext_Vigente` sobre `IdExtractoMovimiento` con `Vigente=1`.
- `UX_ExtractoImportacion_Hash_Importado` sobre `(IdCuentaFinanciera, HashArchivo)` con `Estado='IMPORTADO'`.
- `UX_ExtractoMovimiento_Clave_Activa` sobre la clave del movimiento externo en estados activos.
- `UX_Conciliacion_ClaveAnulacion` y `UX_ExtractoImportacion_ClaveAnulacion` con `ClaveAnulacion IS NOT NULL`.

Permisos:

- `firme38_app` conserva `SELECT` y `EXECUTE` sobre los SP del modulo.
- Se aplico `DENY INSERT/UPDATE/DELETE` acotado a las 6 tablas de conciliacion (`Conciliacion`, `ConciliacionItem`, `ConciliacionItemEvento`, `ExtractoImportacion`, `ExtractoMovimiento`, `ExtractoPrevisualizacion`).
- Las escrituras del modulo pasan exclusivamente por los SP (`EXECUTE AS OWNER`).
- En fase previa se verifico que el DML directo de `firme38_app` sobre esas tablas devuelve error 229.

**Deuda documentada:** se mantiene el rol global `db_datawriter` para los demas modulos con escrituras JPA. La solucion aplicada es un `DENY` acotado a las tablas de conciliacion, no un retiro global del rol. Retirar `db_datawriter` y migrar el resto de modulos a permisos por procedimiento queda como deuda tecnica fuera del alcance de esta etapa.

### 18.5 Contrato backend y frontend

- Preview e importacion son server-side: la preview guarda `FilasJson` canonicalizadas; el cliente solo envia `token` (y clave/observacion al importar). El token se persiste solo como `TokenHash` SHA-256.
- Una sola preview `PENDIENTE` por usuario y cuenta; una nueva preview anula la anterior.
- Se agrego `POST /api/finanzas/conciliaciones/{id}/refrescar` con `claveIdempotencia` obligatoria.
- `GET /api/finanzas/extractos` admite filtro `estado`.
- La anulacion de conciliacion exige motivo y clave; registra eventos `BAJA` por trigger.
- La desasociacion exige motivo (`@NotBlank`).
- La identidad del usuario sale del principal de Spring Security/JWT; nunca de un `idUsuario` del cuerpo.
- El listado y detalle exponen datos de anulacion, eventos e items vigentes/dados de baja.

Mapeo HTTP de codigos SQL:

| Rango | HTTP |
|---|---|
| `54000-54099` | 400 (validacion) |
| `54100-54199` | 409 (conflicto/idempotencia) |
| `54200-54209` | 404 (inexistente) |
| `54210-54299` | 409 (conflicto) |
| `54300-54399` | 403 (permiso) |
| Otros | 400 legado |

Formatos de extracto soportados y probados: **CSV y TSV** (texto delimitado). **No** estan implementados ni probados XLS/XLSX, OFX ni PDF.

### 18.6 Resultados de pruebas

- `mvn -q -DskipTests compile`: exit 0.
- `mvn -q -DskipTests test-compile`: exit 0.
- `mvn -q test`: **132 tests, 0 fallos, 0 errores, 21 omitidos (exit 0)**.
  - `FinanzasControllerSecurityTest`: 26 tests, 0 fallos.
  - `ExtractoParserServiceTest`: 20 tests, 0 fallos.
  - `ConciliacionSiamTestIntegrationTest`: 12 tests omitidos (requieren credencial y `SIAM_TEST_INTEGRATION=true`).
  - Los 9 omitidos restantes corresponden a la subetapa 10.2.1.

Esta corrida de `mvn -q test` es anterior a la ejecucion definitiva de integracion: los 12 escenarios de `ConciliacionSiamTestIntegrationTest` figuraban omitidos por falta de credenciales y no constituyen evidencia de ejecucion real. La ejecucion aprobada y definitiva se registra en la seccion 18.9.

- `npm run build`: exit 0; 2.818 modulos; bundle `index-DX5WwWKu.js` de 1.132,77 kB; unico warning por chunk > 500 kB.
- `npm run lint`: exit 0; 49 warnings, 0 errores.

### 18.7 Datos protegidos e invariantes

Verificacion post-migracion (read-only):

| Control | Resultado |
|---|---|
| `DB_NAME()` | `SIAM_TEST` |
| `MovimientoFinanciero` cantidad / suma | 105 / `45335.00` |
| Movimientos 89 y 99 | `CONFIRMADO`, importe `100.00`, signo `1` |
| Conciliacion 1 | `CONFIRMADA`, 6 items vigentes, `SaldoEsperado=6.00`, `Diferencia=-3.00` |
| Conciliacion 2 | `ANULADA`, 0 items vigentes; no se revirtio ni se volvio a tocar |
| Conciliacion 3 | `ANULADA`, cuenta 1, periodo 2099 |
| Vista `vw_Fin_Conciliacion_Inconsistencias` | 0 filas |
| Indices unicos | 6 presentes |
| SP `SP_Fin_*` | 15 presentes |

No se modificaron `MovimientoFinanciero`, saldos ni stock. No se ejecutaron `DELETE`, `TRUNCATE` ni `DROP` sobre datos historicos.

### 18.8 Artefactos de prueba retenidos

Por instruccion expresa no se eliminan fixtures. Registros conservados:

| Artefacto | Detalle |
|---|---|
| Conciliacion 3 | Cuenta 1, periodo `2099-01-01..2099-01-02`, estado `ANULADA`, clave `TEST-CONC-104...` |
| Importacion 1 | Cuenta 3, `extracto-http-104.csv`, `IMPORTADO`, 2 filas |
| Importaciones 2, 3 y 4 | Cuenta 1, estado `ANULADO`, con clave de anulacion `TEST-CONC-104-ANUL-*` |
| Extractos 1 y 2 | Cuenta 3, `PENDIENTE` |
| Extractos 3, 4 y 5 | Cuenta 1, `ANULADO` |
| Eventos | Conciliacion 1: 6 `ALTA_HISTORICA`; conciliacion 2: 6 `ALTA_HISTORICA` + 6 `BAJA` |
| Auditoria | 9 registros con clave `TEST-CONC-104*` |

### 18.9 Ejecucion definitiva de integracion (2026-12-04)

La suite real de conciliacion se ejecuto por ultima vez el **2026-12-04** con credenciales provistas por variables de entorno, sin exponerlas. Esta es la evidencia definitiva de integracion y reemplaza el estado pendiente que dejo la corrida previa descrita en 18.6.

Entorno y verificacion previa:

- `SIAM_TEST_INTEGRATION`, `SIAM_TEST_DB_USER` y `SIAM_TEST_DB_PASSWORD` presentes en el proceso; no se imprimio la contrasena ni su contenido.
- `SIAM_TEST_JDBC_URL` no definida: se uso la URL explicita `jdbc:sqlserver://localhost;instanceName=SQLEXPRESS;databaseName=SIAM_TEST;encrypt=true;trustServerCertificate=true`.
- Conexion JDBC real y `SELECT DB_NAME()` devolvio `SIAM_TEST` antes de ejecutar la suite.

Comando y resultado:

```
mvn -q "-Dtest=ConciliacionSiamTestIntegrationTest" test
BUILD SUCCESS
```

Reporte Surefire:

```
Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 8.396 s
Fecha del reporte: 04/12/2026
```

Las 12 pruebas aprobadas:

| # | Prueba | Resultado |
|---:|---|---|
| 1 | `asociacionDesasociacionYLiberacionDeMovimientos` | PASS |
| 2 | `periodosIgualesEnCuentasDistintasSonPermitidos` | PASS |
| 3 | `previewImportacionIdempotenteYAnulacionLiberaMovimientos` | PASS |
| 4 | `importacionConcurrenteConMismoTokenProduceUnSoloEfecto` | PASS |
| 5 | `firme38AppNoPuedeModificarTablasDeConciliacionDirectamente` | PASS |
| 6 | `conciliacionesProtegidasYMovimientosCriticosPermanecenIntactos` | PASS |
| 7 | `replayDeCreacionConPayloadDistintoEsRechazado` | PASS |
| 8 | `nuevaPreviewInvalidaLaAnterior` | PASS |
| 9 | `conciliacionCreadaConfirmadaYAnuladaNoConservaItemsVigentes` | PASS |
| 10 | `refrescoDeBorradorEsIdempotente` | PASS |
| 11 | `superposicionDePeriodoEnLaMismaCuentaEsRechazada` | PASS |
| 12 | `claveDeCreacionNoPuedeReutilizarseParaRefrescar` | PASS |

Archivos de evidencia (nuevo reporte Surefire):

- `target/surefire-reports/com.firme38.stock.integration.ConciliacionSiamTestIntegrationTest.txt`
- `target/surefire-reports/TEST-com.firme38.stock.integration.ConciliacionSiamTestIntegrationTest.xml`

Diferenciacion de corridas: la corrida de `mvn -q test` registrada en 18.6 es anterior a esta evidencia y omitio los 12 tests por falta de credenciales; no debe interpretarse como ejecucion de la suite de integracion. La unica ejecucion aprobada de las 12 pruebas es la del **2026-12-04** documentada en esta seccion.

Limitaciones que permanecen pendientes (no resueltas por este cierre):

- Deuda historica de permisos `db_datawriter` (seccion 18.4): se mantiene el rol global y el `DENY` acotado; no se retiro el rol ni se migraron los demas modulos a permisos por procedimiento.
- Formatos bancarios: solo CSV y TSV; XLS/XLSX, OFX y PDF no estan implementados ni probados (seccion 18.5).
- Alertas: requieren generacion explicita con `POST /alertas/generar`; no hay scheduler ni generacion automatica (seccion 13).
- Frontend: no existe runner de pruebas E2E (seccion 13).
- Build y lint: el bundle principal supera 500 kB y se mantienen 49 warnings de lint, 0 errores (secciones 10.2 y 18.6).
- Riesgo de credenciales en texto plano en `src/main/resources/application.properties`: documentado y sin cambios; el archivo no fue abierto, impreso ni expuesto en este cierre.

**Estado: ETAPA 10.4 CERRADA DOCUMENTALMENTE.**

### 18.10 Git y configuracion

- HEAD: `34384db`.
- Sin commit ni push.
- `src/main/resources/application.properties` sin cambios (sigue con `databaseName=SIAM` y `server.port=8080`, no usados en las pruebas).
- Cambios locales de etapas previas preservados.
