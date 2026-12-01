package com.firme38.stock.caja.util;

import java.util.List;

/**
 * Textos y constantes del modo diagnóstico de caja.
 * No contienen datos de negocio: solo advertencias y etiquetas fijas.
 */
public final class CajaDiagnosticoConstantes {

    public static final String MODO = "DIAGNOSTICO";

    public static final String NOMBRE_EFECTIVO_TEORICO = "Efectivo teórico declarado";
    public static final String MEDIO_EFECTIVO = "EFECTIVO";
    public static final String MEDIO_DEBITO = "DEBITO";
    public static final String MEDIO_CREDITO = "CREDITO";
    public static final String MEDIO_TRANSFERENCIA = "TRANSFERENCIA";
    public static final String MEDIO_NO_INFORMADO = "NO_INFORMADO";

    public static final List<String> MEDIOS_PRINCIPALES =
            List.of(MEDIO_EFECTIVO, MEDIO_DEBITO, MEDIO_CREDITO, MEDIO_TRANSFERENCIA);

    public static final String ADVERTENCIA_LEGADO =
            "Las ventas históricas no contienen detalle de cobros. Este reporte utiliza el medio de pago declarado en la venta y no representa una caja real.";

    public static final String ACLARACION_EFECTIVO_TEORICO =
            "Solo ventas confirmadas con medio declarado EFECTIVO. No es dinero contado, saldo disponible ni efectivo real.";

    public static final List<String> ADVERTENCIAS_FINANCIERAS = List.of(
            "No existen sesiones de caja.",
            "No existen arqueos.",
            "No existen gastos registrados.",
            "No existen pagos detallados de ventas.",
            "No existen pagos detallados a proveedores.",
            "No se puede calcular el efectivo real.",
            "Las compras recibidas no implican que estén pagadas.",
            "Las compras pendientes no deben interpretarse automáticamente como deuda."
    );

    private CajaDiagnosticoConstantes() {
    }
}
