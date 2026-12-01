package com.firme38.stock.caja.util;

import com.firme38.stock.caja.dto.CajaCompraAgrupadaDTO;
import com.firme38.stock.caja.dto.CajaDiagnosticoDTO;
import com.firme38.stock.caja.dto.CajaMedioPagoDTO;
import com.firme38.stock.caja.dto.CajaVentaAgrupadaDTO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CajaCalculadoraTest {

    private static final LocalDate DESDE = LocalDate.of(2026, 11, 1);
    private static final LocalDate HASTA = LocalDate.of(2026, 11, 30);

    private static List<CajaVentaAgrupadaDTO> ventasDemo() {
        return List.of(
                new CajaVentaAgrupadaDTO("EFECTIVO", "CONFIRMADA", 5, new BigDecimal("117000.00")),
                new CajaVentaAgrupadaDTO("TRANSFERENCIA", "CONFIRMADA", 1, new BigDecimal("96000.00")),
                new CajaVentaAgrupadaDTO("CREDITO", "CONFIRMADA", 1, new BigDecimal("25000.00")),
                new CajaVentaAgrupadaDTO("EFECTIVO", "ANULADA", 2, new BigDecimal("48000.00")),
                new CajaVentaAgrupadaDTO("CREDITO", "ANULADA", 1, new BigDecimal("15000.00")),
                new CajaVentaAgrupadaDTO("DEBITO", "ANULADA", 1, new BigDecimal("30000.00"))
        );
    }

    private static List<CajaCompraAgrupadaDTO> comprasDemo() {
        return List.of(
                new CajaCompraAgrupadaDTO("RECIBIDA", 4, new BigDecimal("76246.90")),
                new CajaCompraAgrupadaDTO("PENDIENTE", 1, new BigDecimal("75000.00")),
                new CajaCompraAgrupadaDTO("ANULADA", 2, new BigDecimal("90000.00"))
        );
    }

    @Test
    void resumenCoincideConFilasAgrupadas() {
        CajaDiagnosticoDTO dto = CajaCalculadora.calcular(DESDE, HASTA, ventasDemo(), comprasDemo());

        assertEquals(DESDE, dto.desde());
        assertEquals(HASTA, dto.hasta());
        assertEquals(CajaDiagnosticoConstantes.MODO, dto.modo());
        assertEquals(7L, dto.resumen().cantidadVentasConfirmadas());
        assertEquals(0, new BigDecimal("238000.00").compareTo(dto.resumen().importeVentasConfirmadas()));
        assertEquals(4L, dto.resumen().cantidadVentasAnuladas());
        assertEquals(0, new BigDecimal("93000.00").compareTo(dto.resumen().importeVentasAnuladas()));
        assertEquals(4L, dto.resumen().comprasRecibidas());
        assertEquals(0, new BigDecimal("76246.90").compareTo(dto.resumen().importeComprasRecibidas()));
        assertEquals(1L, dto.resumen().comprasPendientes());
        assertEquals(0, new BigDecimal("75000.00").compareTo(dto.resumen().importeComprasPendientes()));
        assertEquals(2L, dto.resumen().comprasAnuladas());
        assertEquals(0, new BigDecimal("90000.00").compareTo(dto.resumen().importeComprasAnuladas()));
    }

    @Test
    void efectivoTeoricoSoloIncluyeVentasConfirmadas() {
        CajaDiagnosticoDTO dto = CajaCalculadora.calcular(DESDE, HASTA, ventasDemo(), comprasDemo());

        assertEquals(CajaDiagnosticoConstantes.NOMBRE_EFECTIVO_TEORICO, dto.efectivoTeorico().nombre());
        assertEquals(CajaDiagnosticoConstantes.MEDIO_EFECTIVO, dto.efectivoTeorico().medioPago());
        assertEquals(5L, dto.efectivoTeorico().cantidadVentasConfirmadas());
        assertEquals(0, new BigDecimal("117000.00").compareTo(dto.efectivoTeorico().importe()));
        assertEquals(0, new BigDecimal("48000.00").compareTo(
                buscar(dto, "EFECTIVO").anuladasImporte()));
    }

    @Test
    void agrupaMediosDeclaradosEnOrdenFijo() {
        CajaDiagnosticoDTO dto = CajaCalculadora.calcular(DESDE, HASTA, ventasDemo(), comprasDemo());

        assertEquals(4, dto.ventasPorMedio().size());
        assertEquals("EFECTIVO", dto.ventasPorMedio().get(0).medioPago());
        assertEquals("DEBITO", dto.ventasPorMedio().get(1).medioPago());
        assertEquals("CREDITO", dto.ventasPorMedio().get(2).medioPago());
        assertEquals("TRANSFERENCIA", dto.ventasPorMedio().get(3).medioPago());

        CajaMedioPagoDTO debito = buscar(dto, "DEBITO");
        assertEquals(0L, debito.confirmadasCantidad());
        assertEquals(0, BigDecimal.ZERO.compareTo(debito.confirmadasImporte()));
        assertEquals(1L, debito.anuladasCantidad());
        assertEquals(0, new BigDecimal("30000.00").compareTo(debito.anuladasImporte()));

        CajaMedioPagoDTO credito = buscar(dto, "CREDITO");
        assertEquals(1L, credito.confirmadasCantidad());
        assertEquals(0, new BigDecimal("25000.00").compareTo(credito.confirmadasImporte()));

        CajaMedioPagoDTO transferencia = buscar(dto, "TRANSFERENCIA");
        assertEquals(1L, transferencia.confirmadasCantidad());
        assertEquals(0, new BigDecimal("96000.00").compareTo(transferencia.confirmadasImporte()));
    }

    @Test
    void normalizaMedioNuloOEnBlancoComoNoInformado() {
        List<CajaVentaAgrupadaDTO> ventas = List.of(
                new CajaVentaAgrupadaDTO(null, "CONFIRMADA", 1, new BigDecimal("100.00")),
                new CajaVentaAgrupadaDTO("  transferencia ", "CONFIRMADA", 1, new BigDecimal("200.00"))
        );

        CajaDiagnosticoDTO dto = CajaCalculadora.calcular(DESDE, HASTA, ventas, List.of());

        assertEquals("NO_INFORMADO", dto.ventasPorMedio().get(4).medioPago());
        assertEquals("TRANSFERENCIA", CajaCalculadora.normalizarMedio("  transferencia "));
        assertEquals(2L, dto.resumen().cantidadVentasConfirmadas());
    }

    @Test
    void sinDatosDevuelveCerosYLosCuatroMedios() {
        CajaDiagnosticoDTO dto = CajaCalculadora.calcular(DESDE, HASTA, List.of(), List.of());

        assertEquals(4, dto.ventasPorMedio().size());
        assertEquals(0L, dto.resumen().cantidadVentasConfirmadas());
        assertEquals(0, BigDecimal.ZERO.compareTo(dto.resumen().importeVentasConfirmadas()));
        assertEquals(0L, dto.efectivoTeorico().cantidadVentasConfirmadas());
        assertEquals(0, BigDecimal.ZERO.compareTo(dto.efectivoTeorico().importe()));
        assertEquals(0L, dto.resumen().comprasRecibidas());
    }

    @Test
    void incluyeAdvertenciaLegadoYAdvertenciasFinancieras() {
        CajaDiagnosticoDTO dto = CajaCalculadora.calcular(DESDE, HASTA, List.of(), List.of());

        assertEquals("Las ventas históricas no contienen detalle de cobros. Este reporte utiliza el medio de pago declarado en la venta y no representa una caja real.", dto.advertenciaLegado());
        assertTrue(dto.advertencias().contains("No existen sesiones de caja."));
        assertTrue(dto.advertencias().contains("No existen arqueos."));
        assertTrue(dto.advertencias().contains("No se puede calcular el efectivo real."));
        assertTrue(dto.advertencias().contains("Las compras recibidas no implican que estén pagadas."));
        assertTrue(dto.advertencias().contains("Las compras pendientes no deben interpretarse automáticamente como deuda."));
        assertFalse(dto.advertencias().isEmpty());
    }

    private CajaMedioPagoDTO buscar(CajaDiagnosticoDTO dto, String medio) {
        return dto.ventasPorMedio().stream()
                .filter(m -> medio.equals(m.medioPago()))
                .findFirst()
                .orElseThrow();
    }
}
