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
        StringBuilder sql = new StringBuilder("""
                SELECT m.IdMovimientoFinanciero, m.IdCuentaFinanciera, cf.Nombre AS CuentaNombre,
                       m.IdSesionCaja, m.TipoMovimiento, m.Signo, m.Importe, m.FechaMovimiento,
                       m.IdUsuario, m.Origen, m.IdOrigen, m.Estado, m.Observacion,
                       m.ClaveIdempotencia, m.IdMovimientoReversado
                FROM dbo.MovimientoFinanciero m
                INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = m.IdCuentaFinanciera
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
                rs.getObject("IdMovimientoReversado") == null ? null : rs.getLong("IdMovimientoReversado"));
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
        List<Object> args = new ArrayList<>();
        if (estado != null && !estado.isBlank()) {
            sql.append(" WHERE t.Estado = ? ");
            args.add(estado.trim().toUpperCase());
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
        Long id = ejecutar("{call dbo.SP_Caja_ReversarMovimiento(?,?,?,?,?,?)}",
                List.of(p(Types.BIGINT, idMovimiento),
                        p(Types.INTEGER, usuarioId),
                        p(Types.VARCHAR, request.motivo()),
                        p(Types.VARCHAR, request.claveIdempotencia()),
                        p(Types.INTEGER, request.idSesionCajaReversion())),
                Map.of(5, Types.BIGINT),
                cs -> cs.getLong(5));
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
    /* Infraestructura JDBC                                                */
    /* ------------------------------------------------------------------ */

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
