package com.firme38.stock.caja.util;

import com.firme38.stock.caja.dto.CajaCompraAgrupadaDTO;
import com.firme38.stock.caja.dto.CajaDiagnosticoDTO;
import com.firme38.stock.caja.dto.CajaEfectivoTeoricoDTO;
import com.firme38.stock.caja.dto.CajaMedioPagoDTO;
import com.firme38.stock.caja.dto.CajaResumenPeriodoDTO;
import com.firme38.stock.caja.dto.CajaVentaAgrupadaDTO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cálculos puros del diagnóstico de caja.
 * No accede a base de datos y no persiste nada.
 */
public final class CajaCalculadora {

    private CajaCalculadora() {
    }

    public static CajaDiagnosticoDTO calcular(LocalDate desde, LocalDate hasta,
                                              List<CajaVentaAgrupadaDTO> ventas,
                                              List<CajaCompraAgrupadaDTO> compras) {
        Map<String, AcumuladorMedio> porMedio = new LinkedHashMap<>();
        for (String medio : CajaDiagnosticoConstantes.MEDIOS_PRINCIPALES) {
            porMedio.put(medio, new AcumuladorMedio());
        }

        long ventasConfirmadasCantidad = 0L;
        BigDecimal ventasConfirmadasImporte = BigDecimal.ZERO;
        long ventasAnuladasCantidad = 0L;
        BigDecimal ventasAnuladasImporte = BigDecimal.ZERO;

        for (CajaVentaAgrupadaDTO fila : safe(ventas)) {
            String estado = normalizarEstado(fila.estado());
            if (!"CONFIRMADA".equals(estado) && !"ANULADA".equals(estado)) {
                continue;
            }
            String medio = normalizarMedio(fila.medioPago());
            AcumuladorMedio acc = porMedio.computeIfAbsent(medio, k -> new AcumuladorMedio());
            BigDecimal importe = nvl(fila.importe());

            if ("CONFIRMADA".equals(estado)) {
                acc.confirmadasCantidad += fila.cantidad();
                acc.confirmadasImporte = acc.confirmadasImporte.add(importe);
                ventasConfirmadasCantidad += fila.cantidad();
                ventasConfirmadasImporte = ventasConfirmadasImporte.add(importe);
            } else {
                acc.anuladasCantidad += fila.cantidad();
                acc.anuladasImporte = acc.anuladasImporte.add(importe);
                ventasAnuladasCantidad += fila.cantidad();
                ventasAnuladasImporte = ventasAnuladasImporte.add(importe);
            }
        }

        List<CajaMedioPagoDTO> ventasPorMedio = new ArrayList<>();
        for (Map.Entry<String, AcumuladorMedio> e : porMedio.entrySet()) {
            AcumuladorMedio a = e.getValue();
            ventasPorMedio.add(new CajaMedioPagoDTO(e.getKey(), a.confirmadasCantidad, a.confirmadasImporte,
                    a.anuladasCantidad, a.anuladasImporte));
        }

        long comprasRecibidas = 0L;
        BigDecimal importeComprasRecibidas = BigDecimal.ZERO;
        long comprasPendientes = 0L;
        BigDecimal importeComprasPendientes = BigDecimal.ZERO;
        long comprasAnuladas = 0L;
        BigDecimal importeComprasAnuladas = BigDecimal.ZERO;

        for (CajaCompraAgrupadaDTO fila : safe(compras)) {
            String estado = normalizarEstado(fila.estado());
            BigDecimal importe = nvl(fila.importe());
            switch (estado) {
                case "RECIBIDA" -> {
                    comprasRecibidas += fila.cantidad();
                    importeComprasRecibidas = importeComprasRecibidas.add(importe);
                }
                case "PENDIENTE" -> {
                    comprasPendientes += fila.cantidad();
                    importeComprasPendientes = importeComprasPendientes.add(importe);
                }
                case "ANULADA" -> {
                    comprasAnuladas += fila.cantidad();
                    importeComprasAnuladas = importeComprasAnuladas.add(importe);
                }
                default -> {
                    // Otros estados no forman parte del diagnóstico solicitado.
                }
            }
        }

        CajaResumenPeriodoDTO resumen = new CajaResumenPeriodoDTO(
                ventasConfirmadasCantidad, ventasConfirmadasImporte,
                ventasAnuladasCantidad, ventasAnuladasImporte,
                comprasRecibidas, importeComprasRecibidas,
                comprasPendientes, importeComprasPendientes,
                comprasAnuladas, importeComprasAnuladas
        );

        AcumuladorMedio efectivo = porMedio.get(CajaDiagnosticoConstantes.MEDIO_EFECTIVO);
        CajaEfectivoTeoricoDTO efectivoTeorico = new CajaEfectivoTeoricoDTO(
                CajaDiagnosticoConstantes.NOMBRE_EFECTIVO_TEORICO,
                CajaDiagnosticoConstantes.MEDIO_EFECTIVO,
                efectivo == null ? 0L : efectivo.confirmadasCantidad,
                efectivo == null ? BigDecimal.ZERO : efectivo.confirmadasImporte,
                CajaDiagnosticoConstantes.ACLARACION_EFECTIVO_TEORICO
        );

        return new CajaDiagnosticoDTO(
                CajaDiagnosticoConstantes.MODO,
                desde,
                hasta,
                resumen,
                List.copyOf(ventasPorMedio),
                efectivoTeorico,
                CajaDiagnosticoConstantes.ADVERTENCIA_LEGADO,
                CajaDiagnosticoConstantes.ADVERTENCIAS_FINANCIERAS
        );
    }

    public static String normalizarMedio(String medio) {
        if (medio == null || medio.isBlank()) {
            return CajaDiagnosticoConstantes.MEDIO_NO_INFORMADO;
        }
        return medio.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizarEstado(String estado) {
        return estado == null ? "" : estado.trim().toUpperCase(Locale.ROOT);
    }

    private static BigDecimal nvl(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }

    private static <T> List<T> safe(List<T> lista) {
        return lista == null ? List.of() : lista;
    }

    private static final class AcumuladorMedio {
        private long confirmadasCantidad;
        private BigDecimal confirmadasImporte = BigDecimal.ZERO;
        private long anuladasCantidad;
        private BigDecimal anuladasImporte = BigDecimal.ZERO;
    }
}
