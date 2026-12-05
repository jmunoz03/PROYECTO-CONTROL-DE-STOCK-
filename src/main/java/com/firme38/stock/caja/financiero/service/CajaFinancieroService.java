package com.firme38.stock.caja.financiero.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.firme38.stock.caja.financiero.CajaFinancieroNotFoundException;
import com.firme38.stock.caja.financiero.dto.CajaFinancieroDtos.*;
import com.firme38.stock.caja.financiero.dto.CajaFinancieroRequests.*;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Servicio de la infraestructura financiera 10.2.
 * Las escrituras se delegan a procedimientos almacenados con EXECUTE AS OWNER;
 * las lecturas usan SELECT directo sobre las tablas nuevas.
 */
@Service
public class CajaFinancieroService {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public CajaFinancieroService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    /* ------------------------------------------------------------------ */
    /* Catalogos y configuracion                                           */
    /* ------------------------------------------------------------------ */

    public OperacionResponse crearCaja(CrearCajaRequest request, Integer usuarioId) {
        Integer id = ejecutar("{call dbo.SP_Caja_CrearCaja(?,?,?,?)}",
                List.of(p(Types.VARCHAR, request.nombre()),
                        p(Types.VARCHAR, request.descripcion()),
                        p(Types.INTEGER, usuarioId)),
                Map.of(4, Types.INTEGER),
                cs -> cs.getInt(4));
        return new OperacionResponse("Caja", id.longValue(), "Caja creada o existente.");
    }

    public OperacionResponse crearCuentaFinanciera(CrearCuentaFinancieraRequest request, Integer usuarioId) {
        Integer id = ejecutar("{call dbo.SP_Caja_CrearCuentaFinanciera(?,?,?,?,?)}",
                List.of(p(Types.VARCHAR, request.nombre()),
                        p(Types.VARCHAR, request.tipo()),
                        p(Types.VARCHAR, request.entidad()),
                        p(Types.INTEGER, usuarioId)),
                Map.of(5, Types.INTEGER),
                cs -> cs.getInt(5));
        return new OperacionResponse("CuentaFinanciera", id.longValue(), "Cuenta financiera creada o existente.");
    }

    public List<CajaDTO> listarCajas() {
        return jdbcTemplate.query("""
                SELECT IdCaja, Nombre, Descripcion, Estado, FechaCreacion
                FROM dbo.Caja
                ORDER BY Nombre
                """, (rs, i) -> new CajaDTO(
                rs.getInt("IdCaja"),
                rs.getString("Nombre"),
                rs.getString("Descripcion"),
                rs.getString("Estado"),
                toLdt(rs.getTimestamp("FechaCreacion"))));
    }

    public List<CuentaFinancieraDTO> listarCuentas(String tipo) {
        StringBuilder sql = new StringBuilder("""
                SELECT cf.IdCuentaFinanciera, cf.Nombre, cf.Tipo, cf.IdCaja, cf.Entidad, cf.Moneda, cf.Estado,
                       ISNULL(SUM(CASE WHEN m.Signo = 1 THEN m.Importe ELSE -m.Importe END), 0) AS Saldo
                FROM dbo.CuentaFinanciera cf
                LEFT JOIN dbo.MovimientoFinanciero m
                       ON m.IdCuentaFinanciera = cf.IdCuentaFinanciera AND m.Estado = 'CONFIRMADO'
                """);
        List<Object> args = new ArrayList<>();
        if (tipo != null && !tipo.isBlank()) {
            sql.append(" WHERE cf.Tipo = ? ");
            args.add(tipo.trim().toUpperCase());
        }
        sql.append("""
                GROUP BY cf.IdCuentaFinanciera, cf.Nombre, cf.Tipo, cf.IdCaja, cf.Entidad, cf.Moneda, cf.Estado
                ORDER BY cf.Tipo, cf.Nombre
                """);
        return jdbcTemplate.query(sql.toString(), (rs, i) -> new CuentaFinancieraDTO(
                rs.getInt("IdCuentaFinanciera"),
                rs.getString("Nombre"),
                rs.getString("Tipo"),
                (Integer) rs.getObject("IdCaja"),
                rs.getString("Entidad"),
                rs.getString("Moneda"),
                rs.getString("Estado"),
                nz(rs.getBigDecimal("Saldo"))), args.toArray());
    }

    public List<MedioPagoDTO> listarMediosPago() {
        return jdbcTemplate.query("""
                SELECT IdMedioPago, Codigo, Nombre, TipoCuenta, RequiereLiquidacion, Activo, Orden
                FROM dbo.MedioPago
                ORDER BY Orden, IdMedioPago
                """, (rs, i) -> new MedioPagoDTO(
                rs.getInt("IdMedioPago"),
                rs.getString("Codigo"),
                rs.getString("Nombre"),
                rs.getString("TipoCuenta"),
                rs.getBoolean("RequiereLiquidacion"),
                rs.getBoolean("Activo"),
                rs.getInt("Orden")));
    }

    public List<CategoriaGastoDTO> listarCategoriasGasto() {
        return jdbcTemplate.query("""
                SELECT IdCategoriaGasto, Nombre, Descripcion, Activo
                FROM dbo.CategoriaGasto
                ORDER BY Nombre
                """, (rs, i) -> new CategoriaGastoDTO(
                rs.getInt("IdCategoriaGasto"),
                rs.getString("Nombre"),
                rs.getString("Descripcion"),
                rs.getBoolean("Activo")));
    }

    /* ------------------------------------------------------------------ */
    /* Sesiones de caja                                                    */
    /* ------------------------------------------------------------------ */

    public OperacionResponse abrirSesion(AbrirSesionRequest request, Integer usuarioId) {
        Integer id = ejecutar("{call dbo.SP_Caja_AbrirSesion(?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, request.idCaja()),
                        p(Types.INTEGER, usuarioId),
                        p(Types.DECIMAL, request.importeInicial()),
                        p(Types.VARCHAR, request.observaciones()),
                        p(Types.VARCHAR, request.claveIdempotencia())),
                Map.of(6, Types.INTEGER),
                cs -> cs.getInt(6));
        return new OperacionResponse("SesionCaja", id.longValue(), "Sesión de caja abierta.");
    }

    public CierreSesionResponse cerrarSesion(Integer idSesionCaja, CerrarSesionRequest request, Integer usuarioId) {
        Map<Integer, Integer> outs = new LinkedHashMap<>();
        outs.put(6, Types.DECIMAL);
        outs.put(7, Types.DECIMAL);
        return ejecutar("{call dbo.SP_Caja_CerrarSesion(?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, idSesionCaja),
                        p(Types.INTEGER, usuarioId),
                        p(Types.DECIMAL, request.importeContado()),
                        p(Types.VARCHAR, request.observaciones()),
                        p(Types.VARCHAR, request.claveIdempotencia())),
                outs,
                cs -> new CierreSesionResponse(idSesionCaja, cs.getBigDecimal(6), request.importeContado(),
                        cs.getBigDecimal(7), "CERRADA"));
    }

    public List<SesionCajaDTO> listarSesiones(String estado, Integer idCaja) {
        StringBuilder sql = new StringBuilder(sesionSql());
        List<Object> args = new ArrayList<>();
        List<String> filtros = new ArrayList<>();
        if (estado != null && !estado.isBlank()) {
            filtros.add("s.Estado = ?");
            args.add(estado.trim().toUpperCase());
        }
        if (idCaja != null) {
            filtros.add("s.IdCaja = ?");
            args.add(idCaja);
        }
        if (!filtros.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", filtros));
        }
        sql.append(" ORDER BY s.FechaApertura DESC");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> mapSesion(rs), args.toArray());
    }

    public SesionCajaDTO obtenerSesion(Integer idSesionCaja) {
        List<SesionCajaDTO> list = jdbcTemplate.query(sesionSql() + " WHERE s.IdSesionCaja = ?",
                (rs, i) -> mapSesion(rs), idSesionCaja);
        if (list.isEmpty()) {
            throw new CajaFinancieroNotFoundException("La sesión de caja no existe.");
        }
        return list.get(0);
    }

    private String sesionSql() {
        return """
                SELECT s.IdSesionCaja, s.IdCaja, c.Nombre AS CajaNombre, s.IdUsuarioApertura,
                       CONCAT(u.Nombre, ' ', u.Apellido) AS UsuarioApertura,
                       s.FechaApertura, s.ImporteInicial, s.Estado, s.FechaCierre, s.IdUsuarioCierre,
                       s.ImporteEsperado, s.ImporteContado, s.Diferencia, s.Observaciones,
                       ISNULL((SELECT SUM(CASE WHEN m.Signo = 1 THEN m.Importe ELSE -m.Importe END)
                               FROM dbo.MovimientoFinanciero m
                               INNER JOIN dbo.CuentaFinanciera cf
                                       ON cf.IdCuentaFinanciera = m.IdCuentaFinanciera
                               WHERE m.IdSesionCaja = s.IdSesionCaja
                                 AND cf.Tipo = 'EFECTIVO'
                                 AND m.Estado = 'CONFIRMADO'), 0) AS EfectivoActual
                FROM dbo.SesionCaja s
                INNER JOIN dbo.Caja c ON c.IdCaja = s.IdCaja
                INNER JOIN dbo.Usuario u ON u.IdUsuario = s.IdUsuarioApertura
                """;
    }

    private SesionCajaDTO mapSesion(java.sql.ResultSet rs) throws SQLException {
        return new SesionCajaDTO(
                rs.getInt("IdSesionCaja"),
                rs.getInt("IdCaja"),
                rs.getString("CajaNombre"),
                rs.getInt("IdUsuarioApertura"),
                rs.getString("UsuarioApertura"),
                toLdt(rs.getTimestamp("FechaApertura")),
                rs.getBigDecimal("ImporteInicial"),
                rs.getString("Estado"),
                toLdt(rs.getTimestamp("FechaCierre")),
                (Integer) rs.getObject("IdUsuarioCierre"),
                rs.getBigDecimal("ImporteEsperado"),
                rs.getBigDecimal("ImporteContado"),
                rs.getBigDecimal("Diferencia"),
                rs.getString("Observaciones"),
                nz(rs.getBigDecimal("EfectivoActual")));
    }

    /* ------------------------------------------------------------------ */
    /* Movimientos, retiros, gastos y arqueos                              */
    /* ------------------------------------------------------------------ */

    public OperacionResponse registrarMovimiento(MovimientoManualRequest request, Integer usuarioId) {
        Long id = ejecutar("{call dbo.SP_Caja_RegistrarMovimiento(?,?,?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, request.idCuentaFinanciera()),
                        p(Types.INTEGER, request.idSesionCaja()),
                        p(Types.VARCHAR, request.tipoMovimiento()),
                        p(Types.SMALLINT, request.signo()),
                        p(Types.DECIMAL, request.importe()),
                        p(Types.INTEGER, usuarioId),
                        p(Types.VARCHAR, request.observacion()),
                        p(Types.VARCHAR, request.claveIdempotencia())),
                Map.of(9, Types.BIGINT),
                cs -> cs.getLong(9));
        return new OperacionResponse("MovimientoFinanciero", id, "Movimiento registrado.");
    }

    public OperacionResponse registrarRetiro(RetiroRequest request, Integer usuarioId) {
        Long id = ejecutar("{call dbo.SP_Caja_RegistrarRetiro(?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, request.idSesionCaja()),
                        p(Types.DECIMAL, request.importe()),
                        p(Types.INTEGER, usuarioId),
                        p(Types.VARCHAR, request.observacion()),
                        p(Types.VARCHAR, request.claveIdempotencia())),
                Map.of(6, Types.BIGINT),
                cs -> cs.getLong(6));
        return new OperacionResponse("MovimientoFinanciero", id, "Retiro registrado.");
    }

    public OperacionResponse registrarGasto(GastoRequest request, Integer usuarioId) {
        Integer id = ejecutar("{call dbo.SP_Caja_RegistrarGasto(?,?,?,?,?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, request.idCategoriaGasto()),
                        p(Types.VARCHAR, request.concepto()),
                        p(Types.DECIMAL, request.importe()),
                        p(Types.INTEGER, request.idMedioPago()),
                        p(Types.INTEGER, request.idCuentaFinanciera()),
                        p(Types.INTEGER, request.idSesionCaja()),
                        p(Types.INTEGER, usuarioId),
                        p(Types.VARCHAR, request.comprobante()),
                        p(Types.VARCHAR, request.observaciones()),
                        p(Types.VARCHAR, request.claveIdempotencia())),
                Map.of(11, Types.INTEGER),
                cs -> cs.getInt(11));
        return new OperacionResponse("Gasto", id.longValue(), "Gasto registrado.");
    }

    public OperacionResponse registrarArqueo(ArqueoRequest request, Integer usuarioId) {
        String detallesJson = serializarDetalles(request.detalles());
        Integer id = ejecutar("{call dbo.SP_Caja_RegistrarArqueo(?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, request.idSesionCaja()),
                        p(Types.INTEGER, usuarioId),
                        p(Types.DECIMAL, request.efectivoContado()),
                        p(Types.VARCHAR, request.observacion()),
                        p(Types.NVARCHAR, detallesJson),
                        p(Types.VARCHAR, request.claveIdempotencia())),
                Map.of(7, Types.INTEGER),
                cs -> cs.getInt(7));
        return new OperacionResponse("ArqueoCaja", id.longValue(), "Arqueo registrado.");
    }

    private String serializarDetalles(List<DetalleArqueoRequest> detalles) {
        if (detalles == null || detalles.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(detalles);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("No se pudo procesar el detalle del arqueo.");
        }
    }

    public List<MovimientoFinancieroDTO> listarMovimientos(Integer idSesionCaja, Integer idCuentaFinanciera) {
        return listarMovimientos(idSesionCaja, idCuentaFinanciera, null, null, null, null, null, null, null);
    }

    public List<MovimientoFinancieroDTO> listarMovimientos(
            Integer idSesionCaja, Integer idCuentaFinanciera, String tipo, String estado,
            String origen, LocalDate desde, LocalDate hasta, Integer idCaja, Integer idUsuario) {
        validarRango(desde, hasta);
        StringBuilder sql = new StringBuilder("""
                SELECT m.IdMovimientoFinanciero, m.IdCuentaFinanciera, cf.Nombre AS CuentaNombre,
                       cf.Tipo AS TipoCuenta, cf.IdCaja, c.Nombre AS CajaNombre,
                       m.IdSesionCaja, m.TipoMovimiento, m.Signo, m.Importe, m.FechaMovimiento,
                       m.IdUsuario, CONCAT(u.Nombre, ' ', u.Apellido) AS Usuario,
                       m.Origen, m.IdOrigen, m.Estado, m.Observacion,
                       m.ClaveIdempotencia, m.IdMovimientoReversado
                FROM dbo.MovimientoFinanciero m
                INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = m.IdCuentaFinanciera
                LEFT JOIN dbo.Caja c ON c.IdCaja = cf.IdCaja
                LEFT JOIN dbo.Usuario u ON u.IdUsuario = m.IdUsuario
                """);
        List<String> filtros = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (idSesionCaja != null) {
            filtros.add("m.IdSesionCaja = ?");
            args.add(idSesionCaja);
        }
        if (idCuentaFinanciera != null) {
            filtros.add("m.IdCuentaFinanciera = ?");
            args.add(idCuentaFinanciera);
        }
        if (idCaja != null) {
            filtros.add("cf.IdCaja = ?");
            args.add(idCaja);
        }
        if (idUsuario != null) {
            filtros.add("m.IdUsuario = ?");
            args.add(idUsuario);
        }
        if (tipo != null && !tipo.isBlank()) {
            filtros.add("m.TipoMovimiento = ?");
            args.add(tipo.trim().toUpperCase());
        }
        if (estado != null && !estado.isBlank()) {
            filtros.add("m.Estado = ?");
            args.add(estado.trim().toUpperCase());
        }
        if (origen != null && !origen.isBlank()) {
            filtros.add("m.Origen = ?");
            args.add(origen.trim().toUpperCase());
        }
        if (desde != null) {
            filtros.add("m.FechaMovimiento >= ?");
            args.add(java.sql.Date.valueOf(desde));
        }
        if (hasta != null) {
            filtros.add("m.FechaMovimiento < DATEADD(day, 1, ?)");
            args.add(java.sql.Date.valueOf(hasta));
        }
        if (!filtros.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", filtros));
        }
        sql.append(" ORDER BY m.IdMovimientoFinanciero DESC");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> mapMovimiento(rs), args.toArray());
    }

    private MovimientoFinancieroDTO mapMovimiento(java.sql.ResultSet rs) throws SQLException {
        return new MovimientoFinancieroDTO(
                rs.getLong("IdMovimientoFinanciero"),
                rs.getInt("IdCuentaFinanciera"),
                rs.getString("CuentaNombre"),
                (Integer) rs.getObject("IdSesionCaja"),
                rs.getString("TipoMovimiento"),
                rs.getInt("Signo"),
                rs.getBigDecimal("Importe"),
                toLdt(rs.getTimestamp("FechaMovimiento")),
                rs.getInt("IdUsuario"),
                rs.getString("Origen"),
                rs.getObject("IdOrigen") == null ? null : rs.getLong("IdOrigen"),
                rs.getString("Estado"),
                rs.getString("Observacion"),
                rs.getString("ClaveIdempotencia"),
                rs.getObject("IdMovimientoReversado") == null ? null : rs.getLong("IdMovimientoReversado"),
                (Integer) rs.getObject("IdCaja"),
                rs.getString("CajaNombre"),
                rs.getString("TipoCuenta"),
                rs.getString("Usuario"));
    }

    public List<GastoDTO> listarGastos(Integer idSesionCaja) {
        StringBuilder sql = new StringBuilder("""
                SELECT g.IdGasto, g.IdCategoriaGasto, cg.Nombre AS Categoria, g.Concepto, g.Importe,
                       g.IdMedioPago, mp.Nombre AS MedioPago, g.IdCuentaFinanciera, cf.Nombre AS CuentaNombre,
                       g.IdSesionCaja, g.FechaGasto, g.IdUsuario, g.Comprobante, g.Observaciones,
                       g.Estado, g.ClaveIdempotencia
                FROM dbo.Gasto g
                INNER JOIN dbo.CategoriaGasto cg ON cg.IdCategoriaGasto = g.IdCategoriaGasto
                INNER JOIN dbo.MedioPago mp ON mp.IdMedioPago = g.IdMedioPago
                INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = g.IdCuentaFinanciera
                """);
        List<Object> args = new ArrayList<>();
        if (idSesionCaja != null) {
            sql.append(" WHERE g.IdSesionCaja = ? ");
            args.add(idSesionCaja);
        }
        sql.append(" ORDER BY g.FechaGasto DESC, g.IdGasto DESC");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> new GastoDTO(
                rs.getInt("IdGasto"),
                rs.getInt("IdCategoriaGasto"),
                rs.getString("Categoria"),
                rs.getString("Concepto"),
                rs.getBigDecimal("Importe"),
                rs.getInt("IdMedioPago"),
                rs.getString("MedioPago"),
                rs.getInt("IdCuentaFinanciera"),
                rs.getString("CuentaNombre"),
                (Integer) rs.getObject("IdSesionCaja"),
                toLdt(rs.getTimestamp("FechaGasto")),
                rs.getInt("IdUsuario"),
                rs.getString("Comprobante"),
                rs.getString("Observaciones"),
                rs.getString("Estado"),
                rs.getString("ClaveIdempotencia")), args.toArray());
    }

    public List<ArqueoDTO> listarArqueos(Integer idSesionCaja) {
        StringBuilder sql = new StringBuilder("""
                SELECT IdArqueo, IdSesionCaja, IdUsuario, Fecha, EfectivoEsperado, EfectivoContado,
                       Diferencia, Observacion, Estado, ClaveIdempotencia
                FROM dbo.ArqueoCaja
                """);
        List<Object> args = new ArrayList<>();
        if (idSesionCaja != null) {
            sql.append(" WHERE IdSesionCaja = ? ");
            args.add(idSesionCaja);
        }
        sql.append(" ORDER BY Fecha DESC, IdArqueo DESC");
        List<ArqueoDTO> arqueos = jdbcTemplate.query(sql.toString(), (rs, i) -> new ArqueoDTO(
                rs.getInt("IdArqueo"),
                rs.getInt("IdSesionCaja"),
                rs.getInt("IdUsuario"),
                toLdt(rs.getTimestamp("Fecha")),
                rs.getBigDecimal("EfectivoEsperado"),
                rs.getBigDecimal("EfectivoContado"),
                rs.getBigDecimal("Diferencia"),
                rs.getString("Observacion"),
                rs.getString("Estado"),
                rs.getString("ClaveIdempotencia"),
                List.of()), args.toArray());

        List<ArqueoDTO> resultado = new ArrayList<>(arqueos.size());
        for (ArqueoDTO a : arqueos) {
            resultado.add(new ArqueoDTO(a.id(), a.idSesionCaja(), a.idUsuario(), a.fecha(),
                    a.efectivoEsperado(), a.efectivoContado(), a.diferencia(), a.observacion(),
                    a.estado(), a.claveIdempotencia(), listarDetallesArqueo(a.id())));
        }
        return resultado;
    }

    private List<ArqueoDetalleDTO> listarDetallesArqueo(Integer idArqueo) {
        return jdbcTemplate.query("""
                SELECT IdArqueoDetalle, NroLinea, Denominacion, Cantidad, Tipo, Subtotal
                FROM dbo.ArqueoDetalle
                WHERE IdArqueo = ?
                ORDER BY NroLinea
                """, (rs, i) -> new ArqueoDetalleDTO(
                rs.getInt("IdArqueoDetalle"),
                rs.getInt("NroLinea"),
                rs.getBigDecimal("Denominacion"),
                rs.getInt("Cantidad"),
                rs.getString("Tipo"),
                rs.getBigDecimal("Subtotal")), idArqueo);
    }

    /* ------------------------------------------------------------------ */
    /* Cobros de venta y pagos de compra                                   */
    /* ------------------------------------------------------------------ */

    public OperacionResponse registrarPagoVenta(PagoVentaRequest request, Integer usuarioId) {
        Integer id = ejecutar("{call dbo.SP_Caja_RegistrarPagoVenta(?,?,?,?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, request.idVenta()),
                        p(Types.INTEGER, request.idMedioPago()),
                        p(Types.INTEGER, request.idCuentaFinanciera()),
                        p(Types.INTEGER, request.idSesionCaja()),
                        p(Types.DECIMAL, request.importeAplicado()),
                        p(Types.DECIMAL, request.importeRecibido()),
                        p(Types.INTEGER, usuarioId),
                        p(Types.VARCHAR, request.observacion()),
                        p(Types.VARCHAR, request.claveIdempotencia())),
                Map.of(10, Types.INTEGER),
                cs -> cs.getInt(10));
        return new OperacionResponse("PagoVenta", id.longValue(), "Cobro de venta registrado.");
    }

    public OperacionResponse registrarPagoCompra(PagoCompraRequest request, Integer usuarioId) {
        Integer id = ejecutar("{call dbo.SP_Caja_RegistrarPagoCompra(?,?,?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, request.idCompra()),
                        p(Types.INTEGER, request.idMedioPago()),
                        p(Types.INTEGER, request.idCuentaFinanciera()),
                        p(Types.INTEGER, request.idSesionCaja()),
                        p(Types.DECIMAL, request.importe()),
                        p(Types.INTEGER, usuarioId),
                        p(Types.VARCHAR, request.observacion()),
                        p(Types.VARCHAR, request.claveIdempotencia())),
                Map.of(9, Types.INTEGER),
                cs -> cs.getInt(9));
        return new OperacionResponse("PagoCompra", id.longValue(), "Pago de compra registrado.");
    }

    public List<PagoVentaDTO> listarPagosVenta(Integer idVenta) {
        return jdbcTemplate.query("""
                SELECT p.IdPagoVenta, p.IdVenta, p.IdMedioPago, mp.Nombre AS MedioPago,
                       p.IdCuentaFinanciera, cf.Nombre AS CuentaNombre, p.IdSesionCaja,
                       p.ImporteAplicado, p.ImporteRecibido, p.Vuelto, p.FechaPago, p.IdUsuario,
                       p.Estado, p.Observacion, p.ClaveIdempotencia
                FROM dbo.PagoVenta p
                INNER JOIN dbo.MedioPago mp ON mp.IdMedioPago = p.IdMedioPago
                INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = p.IdCuentaFinanciera
                WHERE p.IdVenta = ?
                ORDER BY p.FechaPago DESC, p.IdPagoVenta DESC
                """, (rs, i) -> new PagoVentaDTO(
                rs.getInt("IdPagoVenta"),
                rs.getInt("IdVenta"),
                rs.getInt("IdMedioPago"),
                rs.getString("MedioPago"),
                rs.getInt("IdCuentaFinanciera"),
                rs.getString("CuentaNombre"),
                (Integer) rs.getObject("IdSesionCaja"),
                rs.getBigDecimal("ImporteAplicado"),
                rs.getBigDecimal("ImporteRecibido"),
                rs.getBigDecimal("Vuelto"),
                toLdt(rs.getTimestamp("FechaPago")),
                rs.getInt("IdUsuario"),
                rs.getString("Estado"),
                rs.getString("Observacion"),
                rs.getString("ClaveIdempotencia")), idVenta);
    }

    public List<PagoCompraDTO> listarPagosCompra(Integer idCompra) {
        return jdbcTemplate.query("""
                SELECT p.IdPagoCompra, p.IdCompra, p.IdMedioPago, mp.Nombre AS MedioPago,
                       p.IdCuentaFinanciera, cf.Nombre AS CuentaNombre, p.IdSesionCaja, p.Importe,
                       p.FechaPago, p.IdUsuario, p.Estado, p.Observacion, p.ClaveIdempotencia
                FROM dbo.PagoCompra p
                INNER JOIN dbo.MedioPago mp ON mp.IdMedioPago = p.IdMedioPago
                INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = p.IdCuentaFinanciera
                WHERE p.IdCompra = ?
                ORDER BY p.FechaPago DESC, p.IdPagoCompra DESC
                """, (rs, i) -> new PagoCompraDTO(
                rs.getInt("IdPagoCompra"),
                rs.getInt("IdCompra"),
                rs.getInt("IdMedioPago"),
                rs.getString("MedioPago"),
                rs.getInt("IdCuentaFinanciera"),
                rs.getString("CuentaNombre"),
                (Integer) rs.getObject("IdSesionCaja"),
                rs.getBigDecimal("Importe"),
                toLdt(rs.getTimestamp("FechaPago")),
                rs.getInt("IdUsuario"),
                rs.getString("Estado"),
                rs.getString("Observacion"),
                rs.getString("ClaveIdempotencia")), idCompra);
    }

    public PendienteVentaDTO pendienteVenta(Integer idVenta) {
        List<PendienteVentaDTO> list = jdbcTemplate.query("""
                SELECT v.IdVenta, v.Total,
                       ISNULL((SELECT SUM(p.ImporteAplicado) FROM dbo.PagoVenta p
                               WHERE p.IdVenta = v.IdVenta AND p.Estado = 'CONFIRMADO'), 0) AS Pagado
                FROM dbo.Venta v
                WHERE v.IdVenta = ?
                """, (rs, i) -> {
            BigDecimal total = rs.getBigDecimal("Total");
            BigDecimal pagado = nz(rs.getBigDecimal("Pagado"));
            return new PendienteVentaDTO(rs.getInt("IdVenta"), total, pagado, total.subtract(pagado));
        }, idVenta);
        if (list.isEmpty()) {
            throw new CajaFinancieroNotFoundException("La venta no existe.");
        }
        return list.get(0);
    }

    public PendienteCompraDTO pendienteCompra(Integer idCompra) {
        List<PendienteCompraDTO> list = jdbcTemplate.query("""
                SELECT c.IdCompra, c.Total,
                       ISNULL((SELECT SUM(p.Importe) FROM dbo.PagoCompra p
                               WHERE p.IdCompra = c.IdCompra AND p.Estado = 'CONFIRMADO'), 0) AS Pagado
                FROM dbo.Compra c
                WHERE c.IdCompra = ?
                """, (rs, i) -> {
            BigDecimal total = rs.getBigDecimal("Total");
            BigDecimal pagado = nz(rs.getBigDecimal("Pagado"));
            return new PendienteCompraDTO(rs.getInt("IdCompra"), total, pagado, total.subtract(pagado));
        }, idCompra);
        if (list.isEmpty()) {
            throw new CajaFinancieroNotFoundException("La compra no existe.");
        }
        return list.get(0);
    }

    /* ------------------------------------------------------------------ */
    /* Traspasos                                                           */
    /* ------------------------------------------------------------------ */

    public OperacionResponse registrarTraspaso(TraspasoRequest request, Integer usuarioId) {
        Integer id = ejecutar("{call dbo.SP_Caja_RegistrarTraspaso(?,?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, request.idCaja()),
                        p(Types.INTEGER, request.idSesionOrigen()),
                        p(Types.INTEGER, usuarioId),
                        p(Types.INTEGER, request.idUsuarioEntrante()),
                        p(Types.DECIMAL, request.importe()),
                        p(Types.VARCHAR, request.observacion()),
                        p(Types.VARCHAR, request.claveIdempotencia())),
                Map.of(8, Types.INTEGER),
                cs -> cs.getInt(8));
        return new OperacionResponse("TraspasoCaja", id.longValue(), "Traspaso creado y pendiente de confirmación.");
    }

    public OperacionResponse confirmarTraspaso(Integer idTraspaso, ConfirmarTraspasoRequest request, Integer usuarioId) {
        Map<Integer, Integer> outs = new LinkedHashMap<>();
        outs.put(5, Types.BIGINT);
        outs.put(6, Types.BIGINT);
        ejecutar("{call dbo.SP_Caja_ConfirmarTraspaso(?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, idTraspaso),
                        p(Types.INTEGER, usuarioId),
                        p(Types.INTEGER, request.idSesionDestino()),
                        p(Types.VARCHAR, request.claveIdempotencia())),
                outs,
                cs -> null);
        return new OperacionResponse("TraspasoCaja", idTraspaso.longValue(), "Traspaso confirmado.");
    }

    public OperacionResponse rechazarTraspaso(Integer idTraspaso, RechazarTraspasoRequest request, Integer usuarioId) {
        ejecutarSinSalida("{call dbo.SP_Caja_RechazarTraspaso(?,?,?,?)}",
                List.of(p(Types.INTEGER, idTraspaso),
                        p(Types.INTEGER, usuarioId),
                        p(Types.VARCHAR, request == null ? null : request.motivo()),
                        p(Types.VARCHAR, request == null ? null : request.claveIdempotencia())));
        return new OperacionResponse("TraspasoCaja", idTraspaso.longValue(), "Traspaso rechazado.");
    }

    public List<TraspasoDTO> listarTraspasos(String estado) {
        return listarTraspasos(estado, null);
    }

    public List<TraspasoDTO> listarTraspasos(String estado, Integer idSesion) {
        StringBuilder sql = new StringBuilder("""
                SELECT t.IdTraspasoCaja, t.IdCaja, c.Nombre AS CajaNombre, t.IdSesionOrigen,
                       t.IdSesionDestino, t.IdUsuarioSaliente,
                       CONCAT(us.Nombre, ' ', us.Apellido) AS UsuarioSaliente,
                       t.IdUsuarioEntrante, CONCAT(ue.Nombre, ' ', ue.Apellido) AS UsuarioEntrante,
                       t.Importe, t.FechaHora, t.Estado, t.ConfirmacionSaliente, t.ConfirmacionEntrante,
                       t.FechaConfirmacionSaliente, t.FechaConfirmacionEntrante, t.Observacion,
                       t.ClaveIdempotencia
                FROM dbo.TraspasoCaja t
                INNER JOIN dbo.Caja c ON c.IdCaja = t.IdCaja
                INNER JOIN dbo.Usuario us ON us.IdUsuario = t.IdUsuarioSaliente
                INNER JOIN dbo.Usuario ue ON ue.IdUsuario = t.IdUsuarioEntrante
                """);
        List<String> filtros = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (estado != null && !estado.isBlank()) {
            filtros.add("t.Estado = ?");
            args.add(estado.trim().toUpperCase());
        }
        if (idSesion != null) {
            filtros.add("(t.IdSesionOrigen = ? OR t.IdSesionDestino = ?)");
            args.add(idSesion);
            args.add(idSesion);
        }
        if (!filtros.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", filtros));
        }
        sql.append(" ORDER BY t.FechaHora DESC, t.IdTraspasoCaja DESC");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> new TraspasoDTO(
                rs.getInt("IdTraspasoCaja"),
                rs.getInt("IdCaja"),
                rs.getString("CajaNombre"),
                rs.getInt("IdSesionOrigen"),
                (Integer) rs.getObject("IdSesionDestino"),
                rs.getInt("IdUsuarioSaliente"),
                rs.getString("UsuarioSaliente"),
                rs.getInt("IdUsuarioEntrante"),
                rs.getString("UsuarioEntrante"),
                rs.getBigDecimal("Importe"),
                toLdt(rs.getTimestamp("FechaHora")),
                rs.getString("Estado"),
                rs.getBoolean("ConfirmacionSaliente"),
                rs.getBoolean("ConfirmacionEntrante"),
                toLdt(rs.getTimestamp("FechaConfirmacionSaliente")),
                toLdt(rs.getTimestamp("FechaConfirmacionEntrante")),
                rs.getString("Observacion"),
                rs.getString("ClaveIdempotencia")), args.toArray());
    }

    /* ------------------------------------------------------------------ */
    /* Reversiones y cuenta corriente de clientes                          */
    /* ------------------------------------------------------------------ */

    public OperacionResponse reversarMovimiento(Long idMovimiento, ReversionRequest request, Integer usuarioId) {
        // SP_Caja_ReversarMovimiento tiene el parametro OUTPUT en la posicion 5 y un
        // parametro de entrada posterior (posicion 6). El helper generico asigna entradas
        // de forma secuencial, por lo que no puede saltear la posicion OUTPUT.
        Long id = jdbcTemplate.execute((ConnectionCallback<Long>) connection -> {
            try (CallableStatement cs = connection.prepareCall("{call dbo.SP_Caja_ReversarMovimiento(?,?,?,?,?,?)}")) {
                cs.setLong(1, idMovimiento);
                cs.setInt(2, usuarioId);
                cs.setString(3, request.motivo());
                cs.setString(4, request.claveIdempotencia());
                cs.registerOutParameter(5, Types.BIGINT);
                if (request.idSesionCajaReversion() == null) {
                    cs.setNull(6, Types.INTEGER);
                } else {
                    cs.setInt(6, request.idSesionCajaReversion());
                }
                cs.execute();
                return cs.getLong(5);
            }
        });
        return new OperacionResponse("MovimientoFinanciero", id, "Reversión registrada.");
    }

    public OperacionResponse anularVentaConReversion(Integer idVenta, AnularVentaConReversionRequest request, Integer usuarioId) {
        ejecutarSinSalida("{call dbo.SP_Caja_AnularVentaConReversion(?,?,?,?,?)}",
                List.of(p(Types.INTEGER, idVenta),
                        p(Types.INTEGER, usuarioId),
                        p(Types.VARCHAR, request.motivo()),
                        p(Types.VARCHAR, request.claveIdempotencia()),
                        p(Types.INTEGER, request.idSesionCajaReversion())));
        return new OperacionResponse("Venta", idVenta.longValue(), "Venta anulada con reversión financiera.");
    }

    public OperacionResponse reversarTraspaso(Integer idTraspaso, ReversarTraspasoRequest request, Integer usuarioId) {
        ejecutarSinSalida("{call dbo.SP_Caja_ReversarTraspaso(?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, idTraspaso),
                        p(Types.INTEGER, usuarioId),
                        p(Types.VARCHAR, request.motivo()),
                        p(Types.VARCHAR, request.claveIdempotencia()),
                        p(Types.INTEGER, request.idSesionCajaReversionOrigen()),
                        p(Types.INTEGER, request.idSesionCajaReversionDestino())));
        return new OperacionResponse("TraspasoCaja", idTraspaso.longValue(), "Traspaso revertido.");
    }

    public OperacionResponse anularCompraConReversion(Integer idCompra, AnularCompraConReversionRequest request, Integer usuarioId) {
        ejecutarSinSalida("{call dbo.SP_Caja_AnularCompraConReversion(?,?,?,?,?)}",
                List.of(p(Types.INTEGER, idCompra),
                        p(Types.INTEGER, usuarioId),
                        p(Types.VARCHAR, request.motivo()),
                        p(Types.VARCHAR, request.claveIdempotencia()),
                        p(Types.INTEGER, request.idSesionCajaReversion())));
        return new OperacionResponse("Compra", idCompra.longValue(), "Compra anulada con reversión financiera.");
    }

    public OperacionResponse registrarMovimientoCuentaCliente(MovimientoCuentaClienteRequest request, Integer usuarioId) {
        Long id = ejecutar("{call dbo.SP_Caja_RegistrarMovimientoCuentaCliente(?,?,?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, request.idCliente()),
                        p(Types.INTEGER, request.idVenta()),
                        p(Types.VARCHAR, request.tipo()),
                        p(Types.DECIMAL, request.importe()),
                        p(Types.INTEGER, usuarioId),
                        p(Types.INTEGER, request.idPagoVenta()),
                        p(Types.VARCHAR, request.observacion()),
                        p(Types.VARCHAR, request.claveIdempotencia())),
                Map.of(9, Types.BIGINT),
                cs -> cs.getLong(9));
        return new OperacionResponse("MovimientoCuentaCliente", id, "Movimiento de cuenta corriente registrado.");
    }

    public CuentaClienteDTO obtenerCuentaCliente(Integer idCliente) {
        Integer existe = jdbcTemplate.query("SELECT IdCliente FROM dbo.Cliente WHERE IdCliente = ?",
                rs -> rs.next() ? rs.getInt(1) : null, idCliente);
        if (existe == null) {
            throw new CajaFinancieroNotFoundException("El cliente no existe.");
        }
        List<MovimientoCuentaClienteDTO> movimientos = jdbcTemplate.query("""
                SELECT IdMovimientoCuentaCliente, IdCliente, IdVenta, Tipo, Signo, Importe, Fecha,
                       IdUsuario, IdPagoVenta, Estado, Observacion, ClaveIdempotencia
                FROM dbo.MovimientoCuentaCliente
                WHERE IdCliente = ?
                ORDER BY Fecha DESC, IdMovimientoCuentaCliente DESC
                """, (rs, i) -> new MovimientoCuentaClienteDTO(
                rs.getLong("IdMovimientoCuentaCliente"),
                rs.getInt("IdCliente"),
                (Integer) rs.getObject("IdVenta"),
                rs.getString("Tipo"),
                rs.getInt("Signo"),
                rs.getBigDecimal("Importe"),
                toLdt(rs.getTimestamp("Fecha")),
                rs.getInt("IdUsuario"),
                (Integer) rs.getObject("IdPagoVenta"),
                rs.getString("Estado"),
                rs.getString("Observacion"),
                rs.getString("ClaveIdempotencia")), idCliente);
        BigDecimal saldo = jdbcTemplate.query("""
                SELECT ISNULL(SUM(CASE WHEN Signo = 1 THEN Importe ELSE -Importe END), 0) AS Saldo
                FROM dbo.MovimientoCuentaCliente
                WHERE IdCliente = ? AND Estado = 'CONFIRMADO'
                """, rs -> rs.next() ? nz(rs.getBigDecimal("Saldo")) : BigDecimal.ZERO, idCliente);
        return new CuentaClienteDTO(idCliente, saldo, movimientos);
    }

    /* ------------------------------------------------------------------ */
    /* Resumen y liquidaciones de tarjeta (solo lectura)                   */
    /* ------------------------------------------------------------------ */

    public ResumenFinancieroDTO resumen() {
        List<CuentaFinancieraDTO> cuentas = listarCuentas(null);
        BigDecimal efectivo = sumarTipo(cuentas, "EFECTIVO");
        BigDecimal bancos = sumarTipo(cuentas, "BANCO");
        BigDecimal billeteras = sumarTipo(cuentas, "BILLETERA");
        BigDecimal tarjetasPendientes = sumarTipo(cuentas, "TARJETA_PENDIENTE");
        BigDecimal tarjetasAcreditadas = sumarTipo(cuentas, "TARJETA_ACREDITADA");
        LocalDate hoy = LocalDate.now();
        return new ResumenFinancieroDTO(efectivo, bancos, billeteras, tarjetasPendientes, tarjetasAcreditadas,
                cuentas, hoy, hoy, LocalDateTime.now());
    }

    private BigDecimal sumarTipo(List<CuentaFinancieraDTO> cuentas, String tipo) {
        return cuentas.stream()
                .filter(c -> tipo.equals(c.tipo()))
                .map(CuentaFinancieraDTO::saldo)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public List<LiquidacionTarjetaDTO> listarLiquidacionesTarjeta(String estado) {
        StringBuilder sql = new StringBuilder("""
                SELECT IdLiquidacionTarjeta, IdPagoVenta, IdCuentaOrigen, IdCuentaDestino,
                       FechaCobro, FechaEstimadaAcreditacion, FechaAcreditacion, ImporteBruto,
                       Comision, Retenciones, ImporteNeto, Estado, IdUsuario, Observacion,
                       ClaveIdempotencia
                FROM dbo.LiquidacionTarjeta
                """);
        List<Object> args = new ArrayList<>();
        if (estado != null && !estado.isBlank()) {
            sql.append(" WHERE Estado = ? ");
            args.add(estado.trim().toUpperCase());
        }
        sql.append(" ORDER BY FechaCobro DESC, IdLiquidacionTarjeta DESC");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> new LiquidacionTarjetaDTO(
                rs.getInt("IdLiquidacionTarjeta"),
                (Integer) rs.getObject("IdPagoVenta"),
                rs.getInt("IdCuentaOrigen"),
                rs.getInt("IdCuentaDestino"),
                rs.getDate("FechaCobro") == null ? null : rs.getDate("FechaCobro").toLocalDate(),
                rs.getDate("FechaEstimadaAcreditacion") == null ? null : rs.getDate("FechaEstimadaAcreditacion").toLocalDate(),
                rs.getDate("FechaAcreditacion") == null ? null : rs.getDate("FechaAcreditacion").toLocalDate(),
                rs.getBigDecimal("ImporteBruto"),
                rs.getBigDecimal("Comision"),
                rs.getBigDecimal("Retenciones"),
                rs.getBigDecimal("ImporteNeto"),
                rs.getString("Estado"),
                rs.getInt("IdUsuario"),
                rs.getString("Observacion"),
                rs.getString("ClaveIdempotencia")), args.toArray());
    }

    /* ------------------------------------------------------------------ */
    /* Operativa de caja: resumen, historial, detalle, balance y cobros     */
    /* ------------------------------------------------------------------ */

    public SesionResumenDTO sesionResumen(Integer idSesionCaja) {
        SesionCajaDTO sesion = obtenerSesion(idSesionCaja);
        ResumenMovimientos mov = resumenMovimientos(idSesionCaja);
        ResumenCobros cobros = resumenCobros(idSesionCaja);
        ResumenGastos gastos = resumenGastos(idSesionCaja);
        ResumenArqueos arqueos = resumenArqueos(idSesionCaja);

        boolean cerrada = "CERRADA".equalsIgnoreCase(sesion.estado());
        BigDecimal esperado = cerrada
                ? nz(sesion.importeEsperado())
                : nz(sesion.importeInicial()).add(mov.ingresos()).subtract(mov.egresos());
        BigDecimal contado = cerrada ? sesion.importeContado() : null;
        BigDecimal diferencia = cerrada ? sesion.diferencia() : null;

        return new SesionResumenDTO(
                sesion.id(),
                sesion.idCaja(),
                sesion.cajaNombre(),
                sesion.estado(),
                sesion.usuarioApertura(),
                sesion.fechaApertura(),
                sesion.fechaCierre(),
                nz(sesion.importeInicial()),
                mov.ingresos(),
                mov.egresos(),
                esperado,
                contado,
                diferencia,
                cobros.importe(),
                cobros.cantidad(),
                gastos.importe(),
                gastos.cantidad(),
                mov.retiros(),
                mov.cantidadRetiros(),
                mov.traspasosRecibidos(),
                mov.traspasosEnviados(),
                mov.cantidadMovimientos(),
                arqueos.cantidad(),
                arqueos.ultimo());
    }

    private ResumenMovimientos resumenMovimientos(Integer idSesionCaja) {
        List<ResumenMovimientos> list = jdbcTemplate.query("""
                SELECT ISNULL(SUM(CASE WHEN m.Signo = 1 AND m.TipoMovimiento <> 'APERTURA'
                                       THEN m.Importe ELSE 0 END), 0) AS Ingresos,
                       ISNULL(SUM(CASE WHEN m.Signo = -1 THEN m.Importe ELSE 0 END), 0) AS Egresos,
                       ISNULL(SUM(CASE WHEN m.TipoMovimiento = 'RETIRO' THEN m.Importe ELSE 0 END), 0) AS Retiros,
                       ISNULL(SUM(CASE WHEN m.TipoMovimiento = 'RETIRO' THEN 1 ELSE 0 END), 0) AS CantidadRetiros,
                       ISNULL(SUM(CASE WHEN m.TipoMovimiento = 'TRASPASO' AND m.Signo = 1
                                       THEN m.Importe ELSE 0 END), 0) AS TraspasosRecibidos,
                       ISNULL(SUM(CASE WHEN m.TipoMovimiento = 'TRASPASO' AND m.Signo = -1
                                       THEN m.Importe ELSE 0 END), 0) AS TraspasosEnviados,
                       COUNT(*) AS CantidadMovimientos
                FROM dbo.MovimientoFinanciero m
                INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = m.IdCuentaFinanciera
                WHERE m.IdSesionCaja = ? AND cf.Tipo = 'EFECTIVO' AND m.Estado = 'CONFIRMADO'
                """, (rs, i) -> new ResumenMovimientos(
                rs.getBigDecimal("Ingresos"),
                rs.getBigDecimal("Egresos"),
                rs.getBigDecimal("Retiros"),
                rs.getInt("CantidadRetiros"),
                rs.getBigDecimal("TraspasosRecibidos"),
                rs.getBigDecimal("TraspasosEnviados"),
                rs.getInt("CantidadMovimientos")), idSesionCaja);
        return list.isEmpty()
                ? new ResumenMovimientos(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0,
                BigDecimal.ZERO, BigDecimal.ZERO, 0)
                : list.get(0);
    }

    private ResumenCobros resumenCobros(Integer idSesionCaja) {
        List<ResumenCobros> list = jdbcTemplate.query("""
                SELECT COUNT(*) AS Cantidad, ISNULL(SUM(ImporteAplicado), 0) AS Importe
                FROM dbo.PagoVenta
                WHERE IdSesionCaja = ? AND Estado = 'CONFIRMADO'
                """, (rs, i) -> new ResumenCobros(rs.getInt("Cantidad"), rs.getBigDecimal("Importe")),
                idSesionCaja);
        return list.isEmpty() ? new ResumenCobros(0, BigDecimal.ZERO) : list.get(0);
    }

    private ResumenGastos resumenGastos(Integer idSesionCaja) {
        List<ResumenGastos> list = jdbcTemplate.query("""
                SELECT COUNT(*) AS Cantidad, ISNULL(SUM(Importe), 0) AS Importe
                FROM dbo.Gasto
                WHERE IdSesionCaja = ? AND Estado = 'CONFIRMADO'
                """, (rs, i) -> new ResumenGastos(rs.getInt("Cantidad"), rs.getBigDecimal("Importe")),
                idSesionCaja);
        return list.isEmpty() ? new ResumenGastos(0, BigDecimal.ZERO) : list.get(0);
    }

    private ResumenArqueos resumenArqueos(Integer idSesionCaja) {
        List<ResumenArqueos> list = jdbcTemplate.query("""
                SELECT COUNT(*) AS Cantidad, MAX(Fecha) AS Ultimo
                FROM dbo.ArqueoCaja
                WHERE IdSesionCaja = ? AND Estado = 'CONFIRMADO'
                """, (rs, i) -> new ResumenArqueos(rs.getInt("Cantidad"), toLdt(rs.getTimestamp("Ultimo"))),
                idSesionCaja);
        return list.isEmpty() ? new ResumenArqueos(0, null) : list.get(0);
    }

    public List<HistorialSesionDTO> historialSesiones(String estado, Integer idCaja, LocalDate desde, LocalDate hasta) {
        validarRango(desde, hasta);
        StringBuilder sql = new StringBuilder("""
                SELECT s.IdSesionCaja, s.IdCaja, c.Nombre AS CajaNombre,
                       CONCAT(u.Nombre, ' ', u.Apellido) AS UsuarioApertura,
                       s.FechaApertura, s.FechaCierre, s.ImporteInicial, s.Estado,
                       s.ImporteEsperado, s.ImporteContado, s.Diferencia,
                       (SELECT COUNT(*) FROM dbo.MovimientoFinanciero m
                          INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = m.IdCuentaFinanciera
                         WHERE m.IdSesionCaja = s.IdSesionCaja AND cf.Tipo = 'EFECTIVO'
                           AND m.Estado = 'CONFIRMADO' AND m.TipoMovimiento <> 'APERTURA') AS CantidadMovimientos,
                       (SELECT ISNULL(SUM(m.Importe), 0) FROM dbo.MovimientoFinanciero m
                          INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = m.IdCuentaFinanciera
                         WHERE m.IdSesionCaja = s.IdSesionCaja AND cf.Tipo = 'EFECTIVO'
                           AND m.Estado = 'CONFIRMADO' AND m.Signo = 1
                           AND m.TipoMovimiento <> 'APERTURA') AS Ingresos,
                       (SELECT ISNULL(SUM(m.Importe), 0) FROM dbo.MovimientoFinanciero m
                          INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = m.IdCuentaFinanciera
                         WHERE m.IdSesionCaja = s.IdSesionCaja AND cf.Tipo = 'EFECTIVO'
                           AND m.Estado = 'CONFIRMADO' AND m.Signo = -1) AS Egresos,
                       (SELECT COUNT(*) FROM dbo.PagoVenta p
                         WHERE p.IdSesionCaja = s.IdSesionCaja AND p.Estado = 'CONFIRMADO') AS CantidadCobros,
                       (SELECT ISNULL(SUM(p.ImporteAplicado), 0) FROM dbo.PagoVenta p
                         WHERE p.IdSesionCaja = s.IdSesionCaja AND p.Estado = 'CONFIRMADO') AS VentasCobradas,
                       (SELECT COUNT(*) FROM dbo.Gasto g
                         WHERE g.IdSesionCaja = s.IdSesionCaja AND g.Estado = 'CONFIRMADO') AS CantidadGastos,
                       (SELECT ISNULL(SUM(g.Importe), 0) FROM dbo.Gasto g
                         WHERE g.IdSesionCaja = s.IdSesionCaja AND g.Estado = 'CONFIRMADO') AS Gastos,
                       (SELECT COUNT(*) FROM dbo.ArqueoCaja a
                         WHERE a.IdSesionCaja = s.IdSesionCaja AND a.Estado = 'CONFIRMADO') AS CantidadArqueos
                FROM dbo.SesionCaja s
                INNER JOIN dbo.Caja c ON c.IdCaja = s.IdCaja
                INNER JOIN dbo.Usuario u ON u.IdUsuario = s.IdUsuarioApertura
                """);
        List<String> filtros = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (estado != null && !estado.isBlank()) {
            filtros.add("s.Estado = ?");
            args.add(estado.trim().toUpperCase());
        }
        if (idCaja != null) {
            filtros.add("s.IdCaja = ?");
            args.add(idCaja);
        }
        if (desde != null) {
            filtros.add("s.FechaApertura >= ?");
            args.add(java.sql.Date.valueOf(desde));
        }
        if (hasta != null) {
            filtros.add("s.FechaApertura < DATEADD(day, 1, ?)");
            args.add(java.sql.Date.valueOf(hasta));
        }
        if (!filtros.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", filtros));
        }
        sql.append(" ORDER BY s.FechaApertura DESC, s.IdSesionCaja DESC");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> new HistorialSesionDTO(
                rs.getInt("IdSesionCaja"),
                rs.getInt("IdCaja"),
                rs.getString("CajaNombre"),
                rs.getString("UsuarioApertura"),
                toLdt(rs.getTimestamp("FechaApertura")),
                toLdt(rs.getTimestamp("FechaCierre")),
                rs.getBigDecimal("ImporteInicial"),
                rs.getString("Estado"),
                rs.getBigDecimal("ImporteEsperado"),
                rs.getBigDecimal("ImporteContado"),
                rs.getBigDecimal("Diferencia"),
                rs.getInt("CantidadMovimientos"),
                nz(rs.getBigDecimal("Ingresos")),
                nz(rs.getBigDecimal("Egresos")),
                rs.getInt("CantidadCobros"),
                nz(rs.getBigDecimal("VentasCobradas")),
                rs.getInt("CantidadGastos"),
                nz(rs.getBigDecimal("Gastos")),
                rs.getInt("CantidadArqueos")), args.toArray());
    }

    public SesionDetalleDTO sesionDetalle(Integer idSesionCaja) {
        SesionCajaDTO sesion = obtenerSesion(idSesionCaja);
        SesionResumenDTO resumen = sesionResumen(idSesionCaja);
        List<MovimientoFinancieroDTO> movimientos = listarMovimientos(idSesionCaja, null);
        List<GastoDTO> gastos = listarGastos(idSesionCaja);
        List<ArqueoDTO> arqueos = listarArqueos(idSesionCaja);
        List<PagoVentaDTO> cobros = listarCobros(idSesionCaja, null, null);
        List<TraspasoDTO> traspasos = listarTraspasos(null, idSesionCaja);
        return new SesionDetalleDTO(sesion, resumen, movimientos, gastos, arqueos, cobros, traspasos);
    }

    public List<PagoVentaDTO> listarCobros(Integer idSesionCaja, LocalDate desde, LocalDate hasta) {
        StringBuilder sql = new StringBuilder("""
                SELECT p.IdPagoVenta, p.IdVenta, p.IdMedioPago, mp.Nombre AS MedioPago,
                       p.IdCuentaFinanciera, cf.Nombre AS CuentaNombre, p.IdSesionCaja,
                       p.ImporteAplicado, p.ImporteRecibido, p.Vuelto, p.FechaPago, p.IdUsuario,
                       p.Estado, p.Observacion, p.ClaveIdempotencia
                FROM dbo.PagoVenta p
                INNER JOIN dbo.MedioPago mp ON mp.IdMedioPago = p.IdMedioPago
                INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = p.IdCuentaFinanciera
                """);
        List<String> filtros = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (idSesionCaja != null) {
            filtros.add("p.IdSesionCaja = ?");
            args.add(idSesionCaja);
        }
        if (desde != null) {
            filtros.add("p.FechaPago >= ?");
            args.add(java.sql.Date.valueOf(desde));
        }
        if (hasta != null) {
            filtros.add("p.FechaPago < DATEADD(day, 1, ?)");
            args.add(java.sql.Date.valueOf(hasta));
        }
        if (!filtros.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", filtros));
        }
        sql.append(" ORDER BY p.FechaPago DESC, p.IdPagoVenta DESC");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> new PagoVentaDTO(
                rs.getInt("IdPagoVenta"),
                rs.getInt("IdVenta"),
                rs.getInt("IdMedioPago"),
                rs.getString("MedioPago"),
                rs.getInt("IdCuentaFinanciera"),
                rs.getString("CuentaNombre"),
                (Integer) rs.getObject("IdSesionCaja"),
                rs.getBigDecimal("ImporteAplicado"),
                rs.getBigDecimal("ImporteRecibido"),
                rs.getBigDecimal("Vuelto"),
                toLdt(rs.getTimestamp("FechaPago")),
                rs.getInt("IdUsuario"),
                rs.getString("Estado"),
                rs.getString("Observacion"),
                rs.getString("ClaveIdempotencia")), args.toArray());
    }

    public List<VentaCobroDTO> listarVentasCobro(String estado, Integer idCliente,
                                                 LocalDate desde, LocalDate hasta,
                                                 boolean soloPendientes) {
        StringBuilder sql = new StringBuilder("""
                SELECT v.IdVenta, v.Fecha, v.IdCliente,
                       COALESCE(NULLIF(LTRIM(RTRIM(CONCAT(cl.Nombre, ' ', cl.Apellido))), ''),
                                'Consumidor final') AS Cliente,
                       v.MedioPago, v.Estado, v.Total,
                       ISNULL((SELECT SUM(p.ImporteAplicado) FROM dbo.PagoVenta p
                                WHERE p.IdVenta = v.IdVenta AND p.Estado = 'CONFIRMADO'), 0) AS Pagado
                FROM dbo.Venta v
                LEFT JOIN dbo.Cliente cl ON cl.IdCliente = v.IdCliente
                """);
        List<String> filtros = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        String estadoFiltro = (estado == null || estado.isBlank()) ? "CONFIRMADA" : estado.trim().toUpperCase();
        if (!"TODAS".equals(estadoFiltro)) {
            filtros.add("v.Estado = ?");
            args.add(estadoFiltro);
        }
        if (idCliente != null) {
            filtros.add("v.IdCliente = ?");
            args.add(idCliente);
        }
        if (desde != null) {
            filtros.add("v.Fecha >= ?");
            args.add(java.sql.Date.valueOf(desde));
        }
        if (hasta != null) {
            filtros.add("v.Fecha < DATEADD(day, 1, ?)");
            args.add(java.sql.Date.valueOf(hasta));
        }
        if (!filtros.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", filtros));
        }
        sql.append(" ORDER BY v.Fecha DESC, v.IdVenta DESC");
        List<VentaCobroDTO> ventas = jdbcTemplate.query(sql.toString(), (rs, i) -> {
            BigDecimal total = nz(rs.getBigDecimal("Total"));
            BigDecimal pagado = nz(rs.getBigDecimal("Pagado"));
            return new VentaCobroDTO(
                    rs.getInt("IdVenta"),
                    toLdt(rs.getTimestamp("Fecha")),
                    (Integer) rs.getObject("IdCliente"),
                    rs.getString("Cliente"),
                    rs.getString("MedioPago"),
                    rs.getString("Estado"),
                    total,
                    pagado,
                    total.subtract(pagado));
        }, args.toArray());
        if (!soloPendientes) {
            return ventas;
        }
        return ventas.stream().filter(v -> v.pendiente().compareTo(BigDecimal.ZERO) > 0).toList();
    }

    private static void validarRango(LocalDate desde, LocalDate hasta) {
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new IllegalArgumentException("La fecha desde no puede ser posterior a la fecha hasta.");
        }
    }

    public BalanceDTO balance(LocalDate desde, LocalDate hasta) {
        LocalDate desdeFinal = desde != null ? desde : LocalDate.now().withDayOfMonth(1);
        LocalDate hastaFinal = hasta != null ? hasta : LocalDate.now();
        if (desdeFinal.isAfter(hastaFinal)) {
            throw new IllegalArgumentException("La fecha desde no puede ser posterior a la fecha hasta.");
        }

        BigDecimal apertura = jdbcTemplate.query("""
                SELECT ISNULL(SUM(Importe), 0) AS Total
                FROM dbo.MovimientoFinanciero
                WHERE Estado = 'CONFIRMADO' AND TipoMovimiento = 'APERTURA'
                  AND FechaMovimiento >= ? AND FechaMovimiento < DATEADD(day, 1, ?)
                """, (rs, i) -> nz(rs.getBigDecimal("Total")),
                java.sql.Date.valueOf(desdeFinal), java.sql.Date.valueOf(hastaFinal)).get(0);

        List<BalanceItemDTO> porTipo = jdbcTemplate.query("""
                SELECT m.TipoMovimiento AS Clave,
                       ISNULL(SUM(CASE WHEN m.Signo = 1 THEN m.Importe ELSE 0 END), 0) AS Ingresos,
                       ISNULL(SUM(CASE WHEN m.Signo = -1 THEN m.Importe ELSE 0 END), 0) AS Egresos,
                       COUNT(*) AS Cantidad
                FROM dbo.MovimientoFinanciero m
                WHERE m.Estado = 'CONFIRMADO' AND m.TipoMovimiento <> 'APERTURA'
                  AND m.FechaMovimiento >= ? AND m.FechaMovimiento < DATEADD(day, 1, ?)
                GROUP BY m.TipoMovimiento
                ORDER BY m.TipoMovimiento
                """, (rs, i) -> balanceItem(
                rs.getString("Clave"), etiquetaTipo(rs.getString("Clave")),
                rs.getBigDecimal("Ingresos"), rs.getBigDecimal("Egresos"), rs.getInt("Cantidad")),
                java.sql.Date.valueOf(desdeFinal), java.sql.Date.valueOf(hastaFinal));

        List<BalanceItemDTO> porCuenta = jdbcTemplate.query("""
                SELECT cf.Nombre AS Clave, CONCAT(cf.Tipo, ' · ', cf.Nombre) AS Descripcion,
                       ISNULL(SUM(CASE WHEN m.Signo = 1 THEN m.Importe ELSE 0 END), 0) AS Ingresos,
                       ISNULL(SUM(CASE WHEN m.Signo = -1 THEN m.Importe ELSE 0 END), 0) AS Egresos,
                       COUNT(*) AS Cantidad
                FROM dbo.MovimientoFinanciero m
                INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = m.IdCuentaFinanciera
                WHERE m.Estado = 'CONFIRMADO' AND m.TipoMovimiento <> 'APERTURA'
                  AND m.FechaMovimiento >= ? AND m.FechaMovimiento < DATEADD(day, 1, ?)
                GROUP BY cf.IdCuentaFinanciera, cf.Tipo, cf.Nombre
                ORDER BY cf.Tipo, cf.Nombre
                """, (rs, i) -> balanceItem(
                rs.getString("Clave"), rs.getString("Descripcion"),
                rs.getBigDecimal("Ingresos"), rs.getBigDecimal("Egresos"), rs.getInt("Cantidad")),
                java.sql.Date.valueOf(desdeFinal), java.sql.Date.valueOf(hastaFinal));

        List<BalanceItemDTO> porDia = jdbcTemplate.query("""
                SELECT CONVERT(varchar(10), m.FechaMovimiento, 23) AS Clave,
                       ISNULL(SUM(CASE WHEN m.Signo = 1 THEN m.Importe ELSE 0 END), 0) AS Ingresos,
                       ISNULL(SUM(CASE WHEN m.Signo = -1 THEN m.Importe ELSE 0 END), 0) AS Egresos,
                       COUNT(*) AS Cantidad
                FROM dbo.MovimientoFinanciero m
                WHERE m.Estado = 'CONFIRMADO' AND m.TipoMovimiento <> 'APERTURA'
                  AND m.FechaMovimiento >= ? AND m.FechaMovimiento < DATEADD(day, 1, ?)
                GROUP BY CONVERT(varchar(10), m.FechaMovimiento, 23)
                ORDER BY Clave
                """, (rs, i) -> balanceItem(
                rs.getString("Clave"), rs.getString("Clave"),
                rs.getBigDecimal("Ingresos"), rs.getBigDecimal("Egresos"), rs.getInt("Cantidad")),
                java.sql.Date.valueOf(desdeFinal), java.sql.Date.valueOf(hastaFinal));

        List<BalanceItemDTO> porMedioPago = jdbcTemplate.query("""
                SELECT mp.Nombre AS Clave,
                       ISNULL(SUM(CASE WHEN x.Origen = 'COBRO' THEN x.Importe ELSE 0 END), 0) AS Ingresos,
                       ISNULL(SUM(CASE WHEN x.Origen = 'GASTO' THEN x.Importe ELSE 0 END), 0) AS Egresos,
                       COUNT(*) AS Cantidad
                FROM (
                    SELECT p.IdMedioPago, p.ImporteAplicado AS Importe, 'COBRO' AS Origen
                    FROM dbo.PagoVenta p
                    WHERE p.Estado = 'CONFIRMADO' AND p.FechaPago >= ? AND p.FechaPago < DATEADD(day, 1, ?)
                    UNION ALL
                    SELECT g.IdMedioPago, g.Importe, 'GASTO'
                    FROM dbo.Gasto g
                    WHERE g.Estado = 'CONFIRMADO' AND g.FechaGasto >= ? AND g.FechaGasto < DATEADD(day, 1, ?)
                ) x
                INNER JOIN dbo.MedioPago mp ON mp.IdMedioPago = x.IdMedioPago
                GROUP BY mp.IdMedioPago, mp.Nombre
                ORDER BY mp.Nombre
                """, (rs, i) -> balanceItem(
                rs.getString("Clave"), rs.getString("Clave"),
                rs.getBigDecimal("Ingresos"), rs.getBigDecimal("Egresos"), rs.getInt("Cantidad")),
                java.sql.Date.valueOf(desdeFinal), java.sql.Date.valueOf(hastaFinal),
                java.sql.Date.valueOf(desdeFinal), java.sql.Date.valueOf(hastaFinal));

        BigDecimal ingresos = sumarBalance(porTipo, true);
        BigDecimal egresos = sumarBalance(porTipo, false);
        BigDecimal ventasCobradas = montoTipo(porTipo, "COBRO_VENTA", true);
        BigDecimal pagosCompra = montoTipo(porTipo, "PAGO_COMPRA", false);
        BigDecimal gastos = montoTipo(porTipo, "GASTO", false);
        BigDecimal retiros = montoTipo(porTipo, "RETIRO", false);
        BigDecimal traspasosRecibidos = montoTipo(porTipo, "TRASPASO", true);
        BigDecimal traspasosEnviados = montoTipo(porTipo, "TRASPASO", false);

        return new BalanceDTO(desdeFinal, hastaFinal, LocalDateTime.now(), apertura,
                ingresos, egresos, ingresos.subtract(egresos),
                ventasCobradas, pagosCompra, gastos, retiros,
                traspasosRecibidos, traspasosEnviados,
                porTipo, porCuenta, porMedioPago, porDia);
    }

    private static BalanceItemDTO balanceItem(String clave, String descripcion,
                                              BigDecimal ingresos, BigDecimal egresos, int cantidad) {
        BigDecimal ing = nz(ingresos);
        BigDecimal egr = nz(egresos);
        return new BalanceItemDTO(clave, descripcion, ing, egr, ing.subtract(egr), cantidad);
    }

    private static BigDecimal sumarBalance(List<BalanceItemDTO> items, boolean ingresos) {
        return items.stream()
                .map(i -> ingresos ? i.ingresos() : i.egresos())
                .map(CajaFinancieroService::nz)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal montoTipo(List<BalanceItemDTO> items, String tipo, boolean ingresos) {
        return items.stream()
                .filter(i -> tipo.equals(i.clave()))
                .map(i -> ingresos ? i.ingresos() : i.egresos())
                .map(CajaFinancieroService::nz)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String etiquetaTipo(String tipo) {
        return switch (tipo == null ? "" : tipo) {
            case "INGRESO" -> "Ingreso manual";
            case "EGRESO" -> "Egreso manual";
            case "RETIRO" -> "Retiro";
            case "TRANSFERENCIA" -> "Transferencia entre cuentas";
            case "GASTO" -> "Gasto";
            case "COBRO_VENTA" -> "Cobro de venta";
            case "PAGO_COMPRA" -> "Pago de compra";
            case "TRASPASO" -> "Traspaso entre cajas";
            case "REVERSION" -> "Reversión";
            case "AJUSTE" -> "Ajuste";
            case "LIQUIDACION" -> "Liquidación de tarjeta";
            case "CIERRE" -> "Cierre";
            default -> tipo;
        };
    }

    /* ------------------------------------------------------------------ */
    /* Infraestructura JDBC                                                */
    /* ------------------------------------------------------------------ */

    private record ResumenMovimientos(
            BigDecimal ingresos,
            BigDecimal egresos,
            BigDecimal retiros,
            int cantidadRetiros,
            BigDecimal traspasosRecibidos,
            BigDecimal traspasosEnviados,
            int cantidadMovimientos
    ) {
    }

    private record ResumenCobros(int cantidad, BigDecimal importe) {
    }

    private record ResumenGastos(int cantidad, BigDecimal importe) {
    }

    private record ResumenArqueos(int cantidad, LocalDateTime ultimo) {
    }

    private record Param(int type, Object value) {
    }

    private static Param p(int type, Object value) {
        return new Param(type, value);
    }

    @FunctionalInterface
    private interface OutputReader<T> {
        T read(CallableStatement cs) throws SQLException;
    }

    private <T> T ejecutar(String sql, List<Param> params, Map<Integer, Integer> outs, OutputReader<T> reader) {
        return jdbcTemplate.execute((ConnectionCallback<T>) connection -> {
            try (CallableStatement cs = connection.prepareCall(sql)) {
                int indice = 1;
                for (Param param : params) {
                    if (param.value() == null) {
                        cs.setNull(indice, param.type());
                    } else {
                        cs.setObject(indice, param.value(), param.type());
                    }
                    indice++;
                }
                for (Map.Entry<Integer, Integer> out : outs.entrySet()) {
                    cs.registerOutParameter(out.getKey(), out.getValue());
                }
                cs.execute();
                return reader.read(cs);
            }
        });
    }

    private void ejecutarSinSalida(String sql, List<Param> params) {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (CallableStatement cs = connection.prepareCall(sql)) {
                int indice = 1;
                for (Param param : params) {
                    if (param.value() == null) {
                        cs.setNull(indice, param.type());
                    } else {
                        cs.setObject(indice, param.value(), param.type());
                    }
                    indice++;
                }
                cs.execute();
                return null;
            }
        });
    }

    private static LocalDateTime toLdt(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
