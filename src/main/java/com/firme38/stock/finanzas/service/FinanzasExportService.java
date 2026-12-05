package com.firme38.stock.finanzas.service;

import com.firme38.stock.configuracion.service.ConfiguracionNegocioService;
import com.firme38.stock.finanzas.dto.FinanzasDtos.*;
import com.firme38.stock.report.export.ReporteExportService;
import com.firme38.stock.report.export.ReporteExportService.ExportMeta;
import com.firme38.stock.report.util.ReporteExportUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Exportacion Excel/PDF de los reportes financieros de la Etapa 10.4.2.
 */
@Service
public class FinanzasExportService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final FinanzasReporteService reporteService;
    private final ReporteExportService exportService;
    private final ConfiguracionNegocioService configuracionService;

    public FinanzasExportService(FinanzasReporteService reporteService, ReporteExportService exportService,
                                 ConfiguracionNegocioService configuracionService) {
        this.reporteService = reporteService;
        this.exportService = exportService;
        this.configuracionService = configuracionService;
    }

    public ResponseEntity<byte[]> exportar(String tipo, String periodo, String desde, String hasta, String formato) {
        boolean pdf = "pdf".equalsIgnoreCase(formato);
        String nombre = switch (tipo) {
            case "resumen" -> "Resumen financiero";
            case "flujo-caja" -> "Flujo de caja";
            case "ventas" -> "Ventas";
            case "gastos" -> "Gastos";
            case "compras" -> "Compras";
            default -> throw new IllegalArgumentException("Tipo de reporte desconocido: " + tipo);
        };

        List<String> headers = new ArrayList<>();
        List<List<Object>> rows = new ArrayList<>();
        List<String> totalLabels = new ArrayList<>();
        List<Object> totalValues = new ArrayList<>();
        String periodoTexto;

        switch (tipo) {
            case "resumen" -> {
                ResumenFinancieroDTO r = reporteService.resumen(periodo, desde, hasta);
                periodoTexto = texto(r.periodo());
                headers.addAll(List.of("Concepto", "Importe"));
                agregar(rows, "Ventas devengadas (KPI)", r.ingresosVentas());
                agregar(rows, "Cobros de ventas", r.ingresosCobros());
                agregar(rows, "Otros ingresos", r.otrosIngresos());
                agregar(rows, "Ajustes / reversiones", r.ajustes());
                agregar(rows, "Gastos", r.egresosGastos());
                agregar(rows, "Pagos de compras", r.egresosCompras());
                agregar(rows, "Pagos de obligaciones", r.egresosObligaciones());
                agregar(rows, "Otros egresos", r.otrosEgresos());
                agregar(rows, "Transferencias", r.transferencias());
                agregar(rows, "Total ingresos", r.totalIngresos());
                agregar(rows, "Total egresos", r.totalEgresos());
                agregar(rows, "Resultado", r.resultado());
                agregar(rows, "Resultado periodo anterior", r.resultadoAnterior());
                for (SaldoCuentaDTO saldo : r.saldosCuenta()) {
                    agregar(rows, "Saldo " + saldo.cuenta(), saldo.saldo());
                }
                totalLabels.addAll(List.of("Total ingresos", "Total egresos", "Resultado"));
                totalValues.addAll(List.of(r.totalIngresos(), r.totalEgresos(), r.resultado()));
            }
            case "flujo-caja" -> {
                FlujoCajaDTO f = reporteService.flujoCaja(periodo, desde, hasta);
                periodoTexto = texto(f.periodo());
                headers.addAll(List.of("Fecha", "Ingresos", "Egresos", "Gastos", "Cobros", "Pagos",
                        "Traspasos", "Saldo acumulado"));
                for (FlujoCajaDiaDTO dia : f.dias()) {
                    rows.add(List.of(dia.fecha().format(FMT), dia.ingresos(), dia.egresos(), dia.gastos(),
                            dia.cobros(), dia.pagos(), dia.traspasos(), dia.saldoAcumulado()));
                }
                totalLabels.addAll(List.of("Total ingresos", "Total egresos", "Saldo final"));
                totalValues.addAll(List.of(f.totalIngresos(), f.totalEgresos(), f.saldoFinal()));
            }
            case "ventas" -> {
                VentasReporteDTO v = reporteService.ventas(periodo, desde, hasta);
                periodoTexto = texto(v.periodo());
                headers.addAll(List.of("Fecha", "Cantidad", "Total"));
                for (VentaPeriodoDTO fila : v.evolucion()) {
                    rows.add(List.of(fila.fecha().format(FMT), fila.cantidad(), fila.total()));
                }
                totalLabels.addAll(List.of("Operaciones", "Importe total", "Anuladas", "Importe anulado"));
                totalValues.addAll(List.of(v.operaciones(), v.importeTotal(), v.anuladas(), v.importeAnulado()));
            }
            case "gastos" -> {
                GastosReporteDTO g = reporteService.gastos(periodo, desde, hasta);
                periodoTexto = texto(g.periodo());
                headers.addAll(List.of("Fecha", "Cantidad", "Total"));
                for (GastoPeriodoDTO fila : g.evolucion()) {
                    rows.add(List.of(fila.fecha().format(FMT), fila.cantidad(), fila.total()));
                }
                totalLabels.addAll(List.of("Cantidad", "Total"));
                totalValues.addAll(List.of(g.cantidad(), g.total()));
            }
            case "compras" -> {
                ComprasReporteDTO c = reporteService.compras(periodo, desde, hasta);
                periodoTexto = texto(c.periodo());
                headers.addAll(List.of("Proveedor", "Compras", "Total compras", "Total pagado", "Saldo pendiente"));
                for (CompraProveedorDTO fila : c.porProveedor()) {
                    rows.add(List.of(fila.proveedor(), fila.compras(), fila.totalCompras(),
                            fila.totalPagado(), fila.saldoPendiente()));
                }
                totalLabels.addAll(List.of("Compras registradas", "Importe total", "Total pagado", "Saldo pendiente"));
                totalValues.addAll(List.of(c.comprasRegistradas(), c.importeTotal(), c.totalPagado(), c.saldoPendiente()));
            }
            default -> throw new IllegalStateException("Tipo de reporte no soportado.");
        }

        String nombreComercial;
        try {
            nombreComercial = configuracionService.obtenerActual().nombreComercial();
        } catch (RuntimeException e) {
            nombreComercial = "Firme38";
        }
        ExportMeta meta = new ExportMeta(nombreComercial == null ? "Firme38" : nombreComercial, nombre,
                periodoTexto, "Base caja - movimientos confirmados", ReporteExportUtil.usuarioActual());

        String archivo = ReporteExportUtil.safeFilename(
                "finanzas_" + tipo + "_" + periodoTexto.replace('/', '-').replace(' ', '_'));
        if (pdf) {
            return ReporteExportUtil.pdfResponse(
                    exportService.pdf(meta, headers, rows, totalLabels, totalValues), archivo + ".pdf");
        }
        return ReporteExportUtil.excelResponse(
                exportService.excel(meta, headers, rows, totalLabels, totalValues), archivo + ".xlsx");
    }

    private static void agregar(List<List<Object>> rows, String concepto, BigDecimal importe) {
        rows.add(List.of(concepto, importe));
    }

    private static String texto(PeriodoDTO periodo) {
        return periodo.desde().format(FMT) + " - " + periodo.hasta().format(FMT);
    }
}
