package com.firme38.stock.finanzas.service;

import com.firme38.stock.finanzas.FinanzasNotFoundException;
import com.firme38.stock.finanzas.dto.FinanzasDtos.*;
import com.firme38.stock.finanzas.dto.FinanzasRequests.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.firme38.stock.finanzas.service.FinanzasJdbc.*;

@Service
public class ConciliacionService {

    private static final int MAX_PAGE_SIZE = 100;

    private final JdbcTemplate jdbcTemplate;
    private final ExtractoParserService parserService;

    public ConciliacionService(JdbcTemplate jdbcTemplate, ExtractoParserService parserService) {
        this.jdbcTemplate = jdbcTemplate;
        this.parserService = parserService;
    }

    /* ------------------------------------------------------------------ */
    /* Conciliaciones                                                     */
    /* ------------------------------------------------------------------ */

    @Transactional(readOnly = true)
    public PageResponse<ConciliacionDTO> listar(Integer idCuenta, String estado, int page, int size) {
        int pagina = normalizarPagina(page, size);
        List<Object> args = new ArrayList<>();
        StringBuilder filtro = new StringBuilder(" WHERE 1 = 1 ");
        if (idCuenta != null) {
            filtro.append(" AND c.IdCuentaFinanciera = ? ");
            args.add(idCuenta);
        }
        if (hasText(estado)) {
            filtro.append(" AND c.Estado = ? ");
            args.add(estado.trim().toUpperCase());
        }

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.Conciliacion c " + filtro, Long.class, args.toArray());

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pagina * size);
        pageArgs.add(size);
        List<ConciliacionDTO> items = jdbcTemplate.query(
                "SELECT c.IdConciliacion, c.IdCuentaFinanciera, cf.Nombre AS CuentaNombre, c.FechaDesde, c.FechaHasta, " +
                        "c.SaldoInicialInformado, c.SaldoFinalInformado, c.SaldoEsperado, c.Diferencia, c.Estado, " +
                        "c.Observaciones, c.IdUsuario, c.FechaCreacion, c.FechaConfirmacion, " +
                        "c.FechaAnulacion, c.IdUsuarioAnulacion, c.MotivoAnulacion, c.ClaveAnulacion, " +
                        "(SELECT COUNT(*) FROM dbo.ConciliacionItem i WHERE i.IdConciliacion = c.IdConciliacion AND i.Vigente = 1) AS TotalItems, " +
                        "(SELECT COUNT(*) FROM dbo.ConciliacionItem i WHERE i.IdConciliacion = c.IdConciliacion AND i.Vigente = 1 AND i.Estado = 'CONCILIADO') AS Conciliados, " +
                        "(SELECT COUNT(*) FROM dbo.ConciliacionItem i WHERE i.IdConciliacion = c.IdConciliacion AND i.Vigente = 1 AND i.Estado = 'PENDIENTE') AS Pendientes, " +
                        "(SELECT COUNT(*) FROM dbo.ConciliacionItem i WHERE i.IdConciliacion = c.IdConciliacion AND i.Vigente = 1 AND i.Estado = 'REVISADO') AS Revisados " +
                        "FROM dbo.Conciliacion c " +
                        "INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = c.IdCuentaFinanciera " +
                        filtro +
                        " ORDER BY c.FechaCreacion DESC, c.IdConciliacion DESC " +
                        "OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                cabeceraMapper(), pageArgs.toArray());
        return PageResponse.of(items, pagina, size, total == null ? 0 : total);
    }

    @Transactional(readOnly = true)
    public ConciliacionDetalleDTO obtener(Integer id) {
        ConciliacionDTO cabecera = buscarCabecera(id);

        Map<Long, List<ConciliacionItemEventoDTO>> eventosPorItem = new HashMap<>();
        jdbcTemplate.query(
                "SELECT IdEvento, IdConciliacionItem, TipoEvento, EstadoAnterior, EstadoNuevo, " +
                        "IdMovimientoFinanciero, IdExtractoMovimiento, IdUsuario, Fecha, Motivo, Detalle " +
                        "FROM dbo.ConciliacionItemEvento WHERE IdConciliacion = ? ORDER BY IdEvento",
                (ResultSetExtractor<Void>) rs -> {
                    while (rs.next()) {
                        ConciliacionItemEventoDTO evento = new ConciliacionItemEventoDTO(
                                rs.getLong("IdEvento"), rs.getString("TipoEvento"),
                                rs.getString("EstadoAnterior"), rs.getString("EstadoNuevo"),
                                rs.getObject("IdMovimientoFinanciero") == null ? null : rs.getLong("IdMovimientoFinanciero"),
                                rs.getObject("IdExtractoMovimiento") == null ? null : rs.getLong("IdExtractoMovimiento"),
                                rs.getObject("IdUsuario") == null ? null : rs.getInt("IdUsuario"),
                                ldt(rs.getTimestamp("Fecha")), rs.getString("Motivo"), rs.getString("Detalle"));
                        eventosPorItem.computeIfAbsent(rs.getLong("IdConciliacionItem"), k -> new ArrayList<>())
                                .add(evento);
                    }
                    return null;
                },
                id);

        List<ConciliacionItemDTO> items = jdbcTemplate.query(
                "SELECT ci.IdConciliacionItem, ci.Estado, ci.Diferencia, ci.Motivo, ci.FechaActualizacion, " +
                        "ci.Vigente, ci.FechaBaja, ci.IdUsuarioBaja, ci.MotivoBaja, " +
                        "m.IdMovimientoFinanciero AS MovId, m.TipoMovimiento AS MovTipo, m.Signo AS MovSigno, " +
                        "m.Importe AS MovImporte, m.FechaMovimiento AS MovFecha, m.Origen AS MovOrigen, " +
                        "m.Observacion AS MovObservacion, " +
                        "e.IdExtractoMovimiento AS ExtId, e.Fecha AS ExtFecha, e.Importe AS ExtImporte, " +
                        "e.Signo AS ExtSigno, e.Tipo AS ExtTipo, e.Descripcion AS ExtDescripcion, " +
                        "e.Referencia AS ExtReferencia, e.Estado AS ExtEstado " +
                        "FROM dbo.ConciliacionItem ci " +
                        "LEFT JOIN dbo.MovimientoFinanciero m ON m.IdMovimientoFinanciero = ci.IdMovimientoFinanciero " +
                        "LEFT JOIN dbo.ExtractoMovimiento e ON e.IdExtractoMovimiento = ci.IdExtractoMovimiento " +
                        "WHERE ci.IdConciliacion = ? ORDER BY ci.IdConciliacionItem",
                (rs, i) -> {
                    MovimientoInternoDTO interno = rs.getObject("MovId") == null ? null : new MovimientoInternoDTO(
                            rs.getLong("MovId"), rs.getString("MovTipo"), rs.getInt("MovSigno"),
                            rs.getBigDecimal("MovImporte"), ldt(rs.getTimestamp("MovFecha")),
                            rs.getString("MovOrigen"), rs.getString("MovObservacion"));
                    MovimientoExternoDTO externo = rs.getObject("ExtId") == null ? null : new MovimientoExternoDTO(
                            rs.getLong("ExtId"), ld(rs.getDate("ExtFecha")), rs.getBigDecimal("ExtImporte"),
                            rs.getInt("ExtSigno"), rs.getString("ExtTipo"), rs.getString("ExtDescripcion"),
                            rs.getString("ExtReferencia"), rs.getString("ExtEstado"));
                    long itemId = rs.getLong("IdConciliacionItem");
                    return new ConciliacionItemDTO(itemId, rs.getString("Estado"),
                            rs.getBigDecimal("Diferencia"), rs.getString("Motivo"),
                            ldt(rs.getTimestamp("FechaActualizacion")),
                            rs.getBoolean("Vigente"), ldt(rs.getTimestamp("FechaBaja")),
                            rs.getObject("IdUsuarioBaja") == null ? null : rs.getInt("IdUsuarioBaja"),
                            rs.getString("MotivoBaja"), interno, externo,
                            eventosPorItem.getOrDefault(itemId, List.of()));
                },
                id);
        return new ConciliacionDetalleDTO(cabecera, items);
    }

    @Transactional
    public OperacionResponse crear(CrearConciliacionRequest request, Integer idUsuario) {
        Integer id = call(jdbcTemplate, "{call dbo.SP_Fin_Conciliacion_Crear(?,?,?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, request.idCuentaFinanciera()),
                        p(Types.DATE, java.sql.Date.valueOf(request.fechaDesde())),
                        p(Types.DATE, java.sql.Date.valueOf(request.fechaHasta())),
                        p(Types.DECIMAL, request.saldoInicialInformado()),
                        p(Types.DECIMAL, request.saldoFinalInformado()),
                        p(Types.VARCHAR, trim(request.observaciones())),
                        p(Types.VARCHAR, trim(request.claveIdempotencia())),
                        p(Types.INTEGER, idUsuario)),
                Map.of(9, Types.INTEGER),
                cs -> cs.getInt(9));
        String estado = estadoConciliacion(id);
        return new OperacionResponse("Conciliacion", id.longValue(),
                "Conciliacion creada o existente.", estado);
    }

    @Transactional
    public OperacionResponse confirmar(Integer id, ConfirmarConciliacionRequest request, Integer idUsuario) {
        buscarCabecera(id);
        call(jdbcTemplate, "{call dbo.SP_Fin_Conciliacion_Confirmar(?,?,?)}",
                List.of(p(Types.INTEGER, id),
                        p(Types.VARCHAR, trim(request.claveIdempotencia())),
                        p(Types.INTEGER, idUsuario)));
        return new OperacionResponse("Conciliacion", id.longValue(),
                "Conciliacion confirmada.", "CONFIRMADA");
    }

    @Transactional
    public OperacionResponse asociar(Integer id, Long idItem, AsociarItemRequest request, Integer idUsuario) {
        if (request.idMovimientoFinanciero() == null && request.idExtractoMovimiento() == null) {
            throw new IllegalArgumentException("Debe indicar el movimiento interno o externo a asociar.");
        }
        buscarCabecera(id);
        call(jdbcTemplate, "{call dbo.SP_Fin_Conciliacion_Asociar(?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, id),
                        p(Types.BIGINT, idItem),
                        p(Types.BIGINT, request.idMovimientoFinanciero()),
                        p(Types.BIGINT, request.idExtractoMovimiento()),
                        p(Types.INTEGER, idUsuario),
                        p(Types.VARCHAR, trim(request.motivo()))));
        return new OperacionResponse("ConciliacionItem", idItem, "Movimientos asociados.", "CONCILIADO");
    }

    @Transactional
    public OperacionResponse desasociar(Integer id, Long idItem, DesasociarItemRequest request, Integer idUsuario) {
        buscarCabecera(id);
        call(jdbcTemplate, "{call dbo.SP_Fin_Conciliacion_Desasociar(?,?,?,?)}",
                List.of(p(Types.INTEGER, id),
                        p(Types.BIGINT, idItem),
                        p(Types.INTEGER, idUsuario),
                        p(Types.VARCHAR, trim(request.motivo()))));
        return new OperacionResponse("ConciliacionItem", idItem, "Item desasociado.", "PENDIENTE");
    }

    @Transactional
    public OperacionResponse revisar(Integer id, Long idItem, RevisarItemRequest request, Integer idUsuario) {
        buscarCabecera(id);
        call(jdbcTemplate, "{call dbo.SP_Fin_Conciliacion_Revisar(?,?,?,?)}",
                List.of(p(Types.INTEGER, id),
                        p(Types.BIGINT, idItem),
                        p(Types.VARCHAR, trim(request.motivo())),
                        p(Types.INTEGER, idUsuario)));
        return new OperacionResponse("ConciliacionItem", idItem, "Item revisado.", "REVISADO");
    }

    @Transactional
    public OperacionResponse anular(Integer id, AnularConciliacionRequest request, Integer idUsuario) {
        buscarCabecera(id);
        call(jdbcTemplate, "{call dbo.SP_Fin_Conciliacion_Anular(?,?,?,?)}",
                List.of(p(Types.INTEGER, id),
                        p(Types.VARCHAR, trim(request.motivo())),
                        p(Types.VARCHAR, trim(request.claveIdempotencia())),
                        p(Types.INTEGER, idUsuario)));
        return new OperacionResponse("Conciliacion", id.longValue(),
                "Conciliacion anulada.", "ANULADA");
    }

    /**
     * Agrega al borrador los movimientos internos y externos del periodo que aun
     * no esten vinculados, recalcula saldo esperado/diferencia y audita la accion.
     * El procedimiento es idempotente por clave de idempotencia.
     */
    @Transactional
    public ConciliacionRefreshDTO refrescar(Integer id, RefrescarConciliacionRequest request, Integer idUsuario) {
        buscarCabecera(id);
        Map<Integer, Integer> outs = new LinkedHashMap<>();
        outs.put(4, Types.INTEGER);
        outs.put(5, Types.INTEGER);
        outs.put(6, Types.DECIMAL);
        outs.put(7, Types.DECIMAL);
        return call(jdbcTemplate, "{call dbo.SP_Fin_Conciliacion_Refrescar(?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, id),
                        p(Types.VARCHAR, trim(request.claveIdempotencia())),
                        p(Types.INTEGER, idUsuario)),
                outs,
                cs -> new ConciliacionRefreshDTO(id, cs.getInt(4), cs.getInt(5),
                        cs.getBigDecimal(6), cs.getBigDecimal(7),
                        "Borrador refrescado: " + cs.getInt(4) + " movimiento(s) interno(s) y "
                                + cs.getInt(5) + " externo(s) agregados."));
    }

    private ConciliacionDTO buscarCabecera(Integer id) {
        List<ConciliacionDTO> lista = jdbcTemplate.query(
                "SELECT c.IdConciliacion, c.IdCuentaFinanciera, cf.Nombre AS CuentaNombre, c.FechaDesde, c.FechaHasta, " +
                        "c.SaldoInicialInformado, c.SaldoFinalInformado, c.SaldoEsperado, c.Diferencia, c.Estado, " +
                        "c.Observaciones, c.IdUsuario, c.FechaCreacion, c.FechaConfirmacion, " +
                        "c.FechaAnulacion, c.IdUsuarioAnulacion, c.MotivoAnulacion, c.ClaveAnulacion, " +
                        "(SELECT COUNT(*) FROM dbo.ConciliacionItem i WHERE i.IdConciliacion = c.IdConciliacion AND i.Vigente = 1) AS TotalItems, " +
                        "(SELECT COUNT(*) FROM dbo.ConciliacionItem i WHERE i.IdConciliacion = c.IdConciliacion AND i.Vigente = 1 AND i.Estado = 'CONCILIADO') AS Conciliados, " +
                        "(SELECT COUNT(*) FROM dbo.ConciliacionItem i WHERE i.IdConciliacion = c.IdConciliacion AND i.Vigente = 1 AND i.Estado = 'PENDIENTE') AS Pendientes, " +
                        "(SELECT COUNT(*) FROM dbo.ConciliacionItem i WHERE i.IdConciliacion = c.IdConciliacion AND i.Vigente = 1 AND i.Estado = 'REVISADO') AS Revisados " +
                        "FROM dbo.Conciliacion c " +
                        "INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = c.IdCuentaFinanciera " +
                        "WHERE c.IdConciliacion = ?",
                cabeceraMapper(), id);
        if (lista.isEmpty()) {
            throw new FinanzasNotFoundException("La conciliacion " + id + " no existe.");
        }
        return lista.get(0);
    }

    private RowMapper<ConciliacionDTO> cabeceraMapper() {
        return (rs, i) -> new ConciliacionDTO(
                rs.getInt("IdConciliacion"), rs.getInt("IdCuentaFinanciera"), rs.getString("CuentaNombre"),
                ld(rs.getDate("FechaDesde")), ld(rs.getDate("FechaHasta")),
                rs.getBigDecimal("SaldoInicialInformado"), rs.getBigDecimal("SaldoFinalInformado"),
                rs.getBigDecimal("SaldoEsperado"), rs.getBigDecimal("Diferencia"), rs.getString("Estado"),
                rs.getString("Observaciones"), rs.getInt("IdUsuario"),
                ldt(rs.getTimestamp("FechaCreacion")), ldt(rs.getTimestamp("FechaConfirmacion")),
                ldt(rs.getTimestamp("FechaAnulacion")),
                rs.getObject("IdUsuarioAnulacion") == null ? null : rs.getInt("IdUsuarioAnulacion"),
                rs.getString("MotivoAnulacion"), rs.getString("ClaveAnulacion"),
                rs.getLong("TotalItems"), rs.getLong("Conciliados"), rs.getLong("Pendientes"), rs.getLong("Revisados"));
    }

    private String estadoConciliacion(Integer id) {
        List<String> estados = jdbcTemplate.queryForList(
                "SELECT Estado FROM dbo.Conciliacion WHERE IdConciliacion = ?", String.class, id);
        return estados.isEmpty() ? null : estados.get(0);
    }

    /* ------------------------------------------------------------------ */
    /* Extractos                                                          */
    /* ------------------------------------------------------------------ */

    @Transactional(readOnly = true)
    public PageResponse<ExtractoImportacionDTO> listarImportaciones(Integer idCuenta, String estado, int page, int size) {
        int pagina = normalizarPagina(page, size);
        List<Object> args = new ArrayList<>();
        StringBuilder filtro = new StringBuilder(" WHERE 1 = 1 ");
        if (idCuenta != null) {
            filtro.append(" AND i.IdCuentaFinanciera = ? ");
            args.add(idCuenta);
        }
        if (hasText(estado)) {
            filtro.append(" AND i.Estado = ? ");
            args.add(estado.trim().toUpperCase());
        }
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.ExtractoImportacion i " + filtro, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pagina * size);
        pageArgs.add(size);
        List<ExtractoImportacionDTO> items = jdbcTemplate.query(
                "SELECT i.IdImportacion, i.IdCuentaFinanciera, cf.Nombre AS CuentaNombre, i.NombreArchivo, i.HashArchivo, " +
                        "i.FilasTotal, i.FilasValidas, i.FilasError, i.FilasOmitidas, i.Estado, i.FechaImportacion, i.Observacion, " +
                        "i.FechaAnulacion, i.IdUsuarioAnulacion, i.MotivoAnulacion, i.ClaveAnulacion " +
                        "FROM dbo.ExtractoImportacion i " +
                        "INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = i.IdCuentaFinanciera " +
                        filtro + " ORDER BY i.FechaImportacion DESC, i.IdImportacion DESC " +
                        "OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                importacionMapper(), pageArgs.toArray());
        return PageResponse.of(items, pagina, size, total == null ? 0 : total);
    }

    @Transactional(readOnly = true)
    public ExtractoImportacionDetalleDTO obtenerImportacion(Integer id) {
        List<ExtractoImportacionDTO> cabeceras = jdbcTemplate.query(
                "SELECT i.IdImportacion, i.IdCuentaFinanciera, cf.Nombre AS CuentaNombre, i.NombreArchivo, i.HashArchivo, " +
                        "i.FilasTotal, i.FilasValidas, i.FilasError, i.FilasOmitidas, i.Estado, i.FechaImportacion, i.Observacion, " +
                        "i.FechaAnulacion, i.IdUsuarioAnulacion, i.MotivoAnulacion, i.ClaveAnulacion " +
                        "FROM dbo.ExtractoImportacion i " +
                        "INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = i.IdCuentaFinanciera " +
                        "WHERE i.IdImportacion = ?",
                importacionMapper(), id);
        if (cabeceras.isEmpty()) {
            throw new FinanzasNotFoundException("La importacion " + id + " no existe.");
        }
        List<ExtractoMovimientoDTO> movimientos = jdbcTemplate.query(
                "SELECT IdExtractoMovimiento, NroFila, Fecha, Importe, Signo, Tipo, Descripcion, Referencia, IdExterno, Estado " +
                        "FROM dbo.ExtractoMovimiento WHERE IdImportacion = ? ORDER BY NroFila",
                (rs, i) -> new ExtractoMovimientoDTO(rs.getLong("IdExtractoMovimiento"), rs.getInt("NroFila"),
                        ld(rs.getDate("Fecha")), rs.getBigDecimal("Importe"), rs.getInt("Signo"),
                        rs.getString("Tipo"), rs.getString("Descripcion"), rs.getString("Referencia"),
                        rs.getString("IdExterno"), rs.getString("Estado")),
                id);
        return new ExtractoImportacionDetalleDTO(cabeceras.get(0), movimientos);
    }

    @Transactional
    public ExtractoPreviewDTO previsualizar(PreviewExtractoRequest request, Integer idUsuario) {
        return parserService.previsualizar(request, idUsuario);
    }

    /**
     * Importa el extracto usando exclusivamente las filas canonicalizadas que el
     * servidor guardo al registrar la previsualizacion. El token se envia en claro
     * una sola vez y se convierte en hash antes de tocar la base.
     */
    @Transactional
    public ImportacionResultDTO importar(ImportarExtractoRequest request, Integer idUsuario) {
        String tokenHash = ExtractoParserService.sha256Hex(trim(request.token()));
        Map<Integer, Integer> outs = new LinkedHashMap<>();
        outs.put(5, Types.INTEGER);
        outs.put(6, Types.INTEGER);
        outs.put(7, Types.INTEGER);
        outs.put(8, Types.INTEGER);
        outs.put(9, Types.INTEGER);
        int[] resultado = call(jdbcTemplate, "{call dbo.SP_Fin_Extracto_Importar(?,?,?,?,?,?,?,?,?)}",
                List.of(p(Types.CHAR, tokenHash),
                        p(Types.VARCHAR, trim(request.observacion())),
                        p(Types.VARCHAR, trim(request.claveIdempotencia())),
                        p(Types.INTEGER, idUsuario)),
                outs,
                cs -> new int[]{cs.getInt(5), cs.getInt(6), cs.getInt(7), cs.getInt(8), cs.getInt(9)});
        int insertadas = resultado[1];
        int omitidas = resultado[2];
        String mensaje = "Extracto importado: " + insertadas + " fila(s) insertadas, " + omitidas + " omitida(s).";
        return new ImportacionResultDTO(resultado[0], insertadas, omitidas, resultado[4], mensaje);
    }

    @Transactional
    public OperacionResponse anularImportacion(Integer id, AnularExtractoRequest request, Integer idUsuario) {
        call(jdbcTemplate, "{call dbo.SP_Fin_Extracto_Anular(?,?,?,?)}",
                List.of(p(Types.INTEGER, id),
                        p(Types.VARCHAR, trim(request.motivo())),
                        p(Types.VARCHAR, trim(request.claveIdempotencia())),
                        p(Types.INTEGER, idUsuario)));
        return new OperacionResponse("ExtractoImportacion", id.longValue(),
                "Importacion anulada.", "ANULADO");
    }

    private RowMapper<ExtractoImportacionDTO> importacionMapper() {
        return (rs, i) -> new ExtractoImportacionDTO(
                rs.getInt("IdImportacion"), rs.getInt("IdCuentaFinanciera"), rs.getString("CuentaNombre"),
                rs.getString("NombreArchivo"), rs.getString("HashArchivo"),
                rs.getInt("FilasTotal"), rs.getInt("FilasValidas"), rs.getInt("FilasError"), rs.getInt("FilasOmitidas"),
                rs.getString("Estado"), ldt(rs.getTimestamp("FechaImportacion")), rs.getString("Observacion"),
                ldt(rs.getTimestamp("FechaAnulacion")),
                rs.getObject("IdUsuarioAnulacion") == null ? null : rs.getInt("IdUsuarioAnulacion"),
                rs.getString("MotivoAnulacion"), rs.getString("ClaveAnulacion"));
    }

    private static int normalizarPagina(int page, int size) {
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("El tamano de pagina debe estar entre 1 y " + MAX_PAGE_SIZE + ".");
        }
        if (page < 0) {
            throw new IllegalArgumentException("El numero de pagina no puede ser negativo.");
        }
        return page;
    }
}
