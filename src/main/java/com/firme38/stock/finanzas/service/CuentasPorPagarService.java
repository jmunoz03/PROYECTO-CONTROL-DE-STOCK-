package com.firme38.stock.finanzas.service;

import com.firme38.stock.finanzas.FinanzasNotFoundException;
import com.firme38.stock.finanzas.dto.FinanzasDtos.*;
import com.firme38.stock.finanzas.dto.FinanzasRequests.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.firme38.stock.finanzas.service.FinanzasJdbc.*;

/**
 * Cuentas por pagar exclusivamente a proveedores (Etapa 10.4.3).
 * Los saldos se derivan de los pagos confirmados; nunca se actualizan a mano.
 */
@Service
public class CuentasPorPagarService {

    private static final int MAX_PAGE_SIZE = 100;

    private static final String BASE = """
            WITH base AS (
                SELECT o.IdObligacion, o.IdProveedor, pr.RazonSocial, pr.CUIT, o.IdCompra,
                       o.FechaEmision, o.FechaVencimiento, o.ImporteOriginal, o.Descripcion,
                       o.Referencia, o.Estado AS EstadoGuardado, o.FechaCreacion,
                       CASE WHEN o.IdCompra IS NOT NULL
                            THEN (SELECT ISNULL(SUM(pc.Importe), 0) FROM dbo.PagoCompra pc
                                  WHERE pc.IdCompra = o.IdCompra AND pc.Estado = 'CONFIRMADO')
                            ELSE (SELECT ISNULL(SUM(po.Importe), 0) FROM dbo.PagoObligacion po
                                  WHERE po.IdObligacion = o.IdObligacion AND po.Estado = 'CONFIRMADO')
                       END AS Pagado
                FROM dbo.ObligacionProveedor o
                INNER JOIN dbo.Proveedor pr ON pr.IdProveedor = o.IdProveedor
            ), obs AS (
                SELECT b.*,
                       CAST(b.ImporteOriginal - b.Pagado AS DECIMAL(14,2)) AS SaldoPendiente,
                       CASE WHEN b.EstadoGuardado = 'ANULADA' THEN 'ANULADA'
                            WHEN b.ImporteOriginal - b.Pagado <= 0 THEN 'PAGADA'
                            WHEN b.FechaVencimiento < CAST(GETDATE() AS DATE) THEN 'VENCIDA'
                            WHEN b.Pagado > 0 THEN 'PARCIAL'
                            ELSE 'PENDIENTE' END AS Estado,
                       CASE WHEN b.EstadoGuardado <> 'ANULADA'
                                 AND b.FechaVencimiento < CAST(GETDATE() AS DATE)
                            THEN DATEDIFF(day, b.FechaVencimiento, CAST(GETDATE() AS DATE))
                            ELSE 0 END AS DiasAtraso
                FROM base b
            )
            """;

    private final JdbcTemplate jdbcTemplate;

    public CuentasPorPagarService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public PageResponse<ObligacionDTO> listar(Integer idProveedor, String estado, Integer idCompra,
                                              String desde, String hasta, int page, int size) {
        int pagina = normalizarPagina(page, size);
        List<Object> args = new ArrayList<>();
        StringBuilder filtro = new StringBuilder(" WHERE 1 = 1 ");
        if (idProveedor != null) {
            filtro.append(" AND IdProveedor = ? ");
            args.add(idProveedor);
        }
        if (idCompra != null) {
            filtro.append(" AND IdCompra = ? ");
            args.add(idCompra);
        }
        if (hasText(estado)) {
            filtro.append(" AND Estado = ? ");
            args.add(estado.trim().toUpperCase());
        }
        if (hasText(desde)) {
            filtro.append(" AND FechaVencimiento >= ? ");
            args.add(java.sql.Date.valueOf(desde.trim()));
        }
        if (hasText(hasta)) {
            filtro.append(" AND FechaVencimiento <= ? ");
            args.add(java.sql.Date.valueOf(hasta.trim()));
        }

        Long total = jdbcTemplate.queryForObject(
                BASE + "SELECT COUNT(*) FROM obs" + filtro, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pagina * size);
        pageArgs.add(size);
        List<ObligacionDTO> items = jdbcTemplate.query(
                BASE + "SELECT * FROM obs" + filtro +
                        " ORDER BY CASE WHEN Estado = 'ANULADA' THEN 1 ELSE 0 END, FechaVencimiento, IdObligacion " +
                        "OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                obligacionMapper(), pageArgs.toArray());
        return PageResponse.of(items, pagina, size, total == null ? 0 : total);
    }

    @Transactional(readOnly = true)
    public ObligacionDetalleDTO obtener(Integer id) {
        List<ObligacionDTO> cabeceras = jdbcTemplate.query(
                BASE + "SELECT * FROM obs WHERE IdObligacion = ?", obligacionMapper(), id);
        if (cabeceras.isEmpty()) {
            throw new FinanzasNotFoundException("La obligacion " + id + " no existe.");
        }
        List<PagoObligacionDTO> pagos = jdbcTemplate.query(
                "SELECT po.IdPagoObligacion, po.IdPagoCompra, po.IdMovimientoFinanciero, po.Importe, po.FechaPago, " +
                        "mp.Nombre AS MedioPago, po.IdCuentaFinanciera, cf.Nombre AS Cuenta, po.Referencia, " +
                        "po.Observacion, po.Estado, po.IdUsuario, " +
                        "LTRIM(RTRIM(ISNULL(u.Nombre, '') + ' ' + ISNULL(u.Apellido, ''))) AS Usuario " +
                        "FROM dbo.PagoObligacion po " +
                        "INNER JOIN dbo.MedioPago mp ON mp.IdMedioPago = po.IdMedioPago " +
                        "INNER JOIN dbo.CuentaFinanciera cf ON cf.IdCuentaFinanciera = po.IdCuentaFinanciera " +
                        "INNER JOIN dbo.Usuario u ON u.IdUsuario = po.IdUsuario " +
                        "WHERE po.IdObligacion = ? ORDER BY po.FechaPago, po.IdPagoObligacion",
                (rs, i) -> new PagoObligacionDTO(rs.getInt("IdPagoObligacion"),
                        (Integer) rs.getObject("IdPagoCompra"), (Long) rs.getObject("IdMovimientoFinanciero"),
                        rs.getBigDecimal("Importe"), ldt(rs.getTimestamp("FechaPago")),
                        rs.getString("MedioPago"), rs.getInt("IdCuentaFinanciera"), rs.getString("Cuenta"),
                        rs.getString("Referencia"), rs.getString("Observacion"), rs.getString("Estado"),
                        rs.getInt("IdUsuario"), rs.getString("Usuario")),
                id);
        return new ObligacionDetalleDTO(cabeceras.get(0), pagos);
    }

    @Transactional
    public OperacionResponse crear(CrearObligacionRequest request, Integer idUsuario) {
        Integer id = call(jdbcTemplate, "{call dbo.SP_Fin_Obligacion_Crear(?,?,?,?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, request.idProveedor()),
                        p(Types.INTEGER, request.idCompra()),
                        p(Types.DATE, java.sql.Date.valueOf(request.fechaEmision())),
                        p(Types.DATE, java.sql.Date.valueOf(request.fechaVencimiento())),
                        p(Types.DECIMAL, request.importeOriginal()),
                        p(Types.VARCHAR, trim(request.descripcion())),
                        p(Types.VARCHAR, trim(request.referencia())),
                        p(Types.VARCHAR, trim(request.claveIdempotencia())),
                        p(Types.INTEGER, idUsuario)),
                Map.of(10, Types.INTEGER),
                cs -> cs.getInt(10));
        String estado = estadoObligacion(id);
        return new OperacionResponse("ObligacionProveedor", id.longValue(),
                "Obligacion creada o existente.", estado);
    }

    @Transactional
    public OperacionResponse pagar(Integer id, PagarObligacionRequest request, Integer idUsuario) {
        exigirObligacion(id);
        int[] resultado = call(jdbcTemplate, "{call dbo.SP_Fin_Obligacion_Pagar(?,?,?,?,?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, id),
                        p(Types.INTEGER, request.idMedioPago()),
                        p(Types.INTEGER, request.idCuentaFinanciera()),
                        p(Types.INTEGER, request.idSesionCaja()),
                        p(Types.DECIMAL, request.importe()),
                        p(Types.VARCHAR, trim(request.referencia())),
                        p(Types.VARCHAR, trim(request.observacion())),
                        p(Types.VARCHAR, trim(request.claveIdempotencia())),
                        p(Types.INTEGER, idUsuario)),
                Map.of(10, Types.INTEGER, 11, Types.BIGINT),
                cs -> new int[]{cs.getInt(10), (int) cs.getLong(11)});
        return new OperacionResponse("PagoObligacion", (long) resultado[0],
                "Pago registrado. Movimiento financiero: " + resultado[1] + ".", "CONFIRMADO");
    }

    @Transactional
    public OperacionResponse anular(Integer id, AnularObligacionRequest request, Integer idUsuario) {
        exigirObligacion(id);
        call(jdbcTemplate, "{call dbo.SP_Fin_Obligacion_Anular(?,?,?,?)}",
                List.of(p(Types.INTEGER, id),
                        p(Types.VARCHAR, trim(request.motivo())),
                        p(Types.VARCHAR, trim(request.claveIdempotencia())),
                        p(Types.INTEGER, idUsuario)));
        return new OperacionResponse("ObligacionProveedor", id.longValue(),
                "Obligacion anulada.", "ANULADA");
    }

    @Transactional(readOnly = true)
    public ResumenCuentasPorPagarDTO resumen() {
        return jdbcTemplate.query(
                BASE + """
                        SELECT
                            ISNULL(SUM(CASE WHEN Estado <> 'ANULADA' AND SaldoPendiente > 0 THEN SaldoPendiente ELSE 0 END), 0) AS DeudaTotal,
                            ISNULL(SUM(CASE WHEN Estado = 'VENCIDA' THEN SaldoPendiente ELSE 0 END), 0) AS DeudaVencida,
                            ISNULL(SUM(CASE WHEN Estado NOT IN ('ANULADA','PAGADA') AND SaldoPendiente > 0
                                            AND FechaVencimiento BETWEEN CAST(GETDATE() AS DATE)
                                                AND DATEADD(day, 7, CAST(GETDATE() AS DATE))
                                       THEN SaldoPendiente ELSE 0 END), 0) AS DeudaProximos7Dias,
                            ISNULL(SUM(CASE WHEN Estado NOT IN ('ANULADA','PAGADA') AND SaldoPendiente > 0 THEN 1 ELSE 0 END), 0) AS Pendientes,
                            ISNULL(SUM(CASE WHEN Estado = 'VENCIDA' THEN 1 ELSE 0 END), 0) AS Vencidas
                        FROM obs
                        """,
                rs -> rs.next() ? new ResumenCuentasPorPagarDTO(
                        rs.getBigDecimal("DeudaTotal"), rs.getBigDecimal("DeudaVencida"),
                        rs.getBigDecimal("DeudaProximos7Dias"), rs.getLong("Pendientes"), rs.getLong("Vencidas"))
                        : new ResumenCuentasPorPagarDTO(java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO,
                        java.math.BigDecimal.ZERO, 0, 0));
    }

    @Transactional(readOnly = true)
    public List<ProveedorFinancieroDTO> listarProveedores() {
        List<ProveedorFinancieroDTO> proveedores = jdbcTemplate.query(
                BASE + """
                        SELECT IdProveedor, RazonSocial, CUIT,
                               ISNULL(SUM(CASE WHEN Estado NOT IN ('ANULADA','PAGADA') AND SaldoPendiente > 0
                                               THEN SaldoPendiente ELSE 0 END), 0) AS DeudaTotal,
                               ISNULL(SUM(CASE WHEN Estado = 'VENCIDA' THEN SaldoPendiente ELSE 0 END), 0) AS DeudaVencida,
                               ISNULL(SUM(CASE WHEN Estado NOT IN ('ANULADA','PAGADA') AND SaldoPendiente > 0
                                               THEN 1 ELSE 0 END), 0) AS ObligacionesPendientes,
                               ISNULL(SUM(CASE WHEN Estado = 'VENCIDA' THEN 1 ELSE 0 END), 0) AS ObligacionesVencidas
                        FROM obs
                        GROUP BY IdProveedor, RazonSocial, CUIT
                        HAVING SUM(CASE WHEN Estado NOT IN ('ANULADA','PAGADA') AND SaldoPendiente > 0 THEN 1 ELSE 0 END) > 0
                        ORDER BY DeudaVencida DESC, DeudaTotal DESC, RazonSocial
                        """,
                (rs, i) -> new ProveedorFinancieroDTO(rs.getInt("IdProveedor"), rs.getString("RazonSocial"),
                        rs.getString("CUIT"), rs.getBigDecimal("DeudaTotal"), rs.getBigDecimal("DeudaVencida"),
                        rs.getLong("ObligacionesPendientes"), rs.getLong("ObligacionesVencidas"), List.of()));
        List<ProveedorFinancieroDTO> resultado = new ArrayList<>();
        for (ProveedorFinancieroDTO proveedor : proveedores) {
            List<ObligacionDTO> proximos = jdbcTemplate.query(
                    BASE + "SELECT * FROM obs WHERE IdProveedor = ? AND Estado NOT IN ('ANULADA','PAGADA') " +
                            "AND SaldoPendiente > 0 ORDER BY FechaVencimiento, IdObligacion " +
                            "OFFSET 0 ROWS FETCH NEXT 5 ROWS ONLY",
                    obligacionMapper(), proveedor.idProveedor());
            resultado.add(new ProveedorFinancieroDTO(proveedor.idProveedor(), proveedor.razonSocial(),
                    proveedor.cuit(), proveedor.deudaTotal(), proveedor.deudaVencida(),
                    proveedor.obligacionesPendientes(), proveedor.obligacionesVencidas(), proximos));
        }
        return resultado;
    }

    @Transactional(readOnly = true)
    public ProveedorObligacionesDTO obtenerProveedor(Integer idProveedor) {
        List<ProveedorFinancieroDTO> resumenes = listarProveedores().stream()
                .filter(p -> p.idProveedor().equals(idProveedor))
                .toList();
        List<ObligacionDTO> obligaciones = jdbcTemplate.query(
                BASE + "SELECT * FROM obs WHERE IdProveedor = ? ORDER BY FechaVencimiento, IdObligacion",
                obligacionMapper(), idProveedor);

        ProveedorFinancieroDTO resumen;
        if (!resumenes.isEmpty()) {
            resumen = resumenes.get(0);
        } else {
            List<ProveedorFinancieroDTO> proveedor = jdbcTemplate.query(
                    "SELECT IdProveedor, RazonSocial, CUIT FROM dbo.Proveedor WHERE IdProveedor = ?",
                    (rs, i) -> new ProveedorFinancieroDTO(rs.getInt("IdProveedor"), rs.getString("RazonSocial"),
                            rs.getString("CUIT"), java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO,
                            0, 0, List.of()),
                    idProveedor);
            if (proveedor.isEmpty()) {
                throw new FinanzasNotFoundException("El proveedor " + idProveedor + " no existe.");
            }
            resumen = proveedor.get(0);
        }
        return new ProveedorObligacionesDTO(resumen, obligaciones);
    }

    private String estadoObligacion(Integer id) {
        List<String> estado = jdbcTemplate.queryForList(
                BASE + "SELECT Estado FROM obs WHERE IdObligacion = ?", String.class, id);
        return estado.isEmpty() ? null : estado.get(0);
    }

    private void exigirObligacion(Integer id) {
        Integer existe = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.ObligacionProveedor WHERE IdObligacion = ?", Integer.class, id);
        if (existe == null || existe == 0) {
            throw new FinanzasNotFoundException("La obligacion " + id + " no existe.");
        }
    }

    private RowMapper<ObligacionDTO> obligacionMapper() {
        return (rs, i) -> new ObligacionDTO(
                rs.getInt("IdObligacion"), rs.getInt("IdProveedor"), rs.getString("RazonSocial"),
                rs.getString("CUIT"), (Integer) rs.getObject("IdCompra"),
                ld(rs.getDate("FechaEmision")), ld(rs.getDate("FechaVencimiento")),
                rs.getBigDecimal("ImporteOriginal"), rs.getBigDecimal("Pagado"), rs.getBigDecimal("SaldoPendiente"),
                rs.getString("Estado"), rs.getLong("DiasAtraso"), rs.getString("Descripcion"),
                rs.getString("Referencia"), ldt(rs.getTimestamp("FechaCreacion")));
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
