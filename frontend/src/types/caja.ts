export interface CajaResumenPeriodo {
  cantidadVentasConfirmadas: number
  importeVentasConfirmadas: number
  cantidadVentasAnuladas: number
  importeVentasAnuladas: number
  comprasRecibidas: number
  importeComprasRecibidas: number
  comprasPendientes: number
  importeComprasPendientes: number
  comprasAnuladas: number
  importeComprasAnuladas: number
}

export interface CajaMedioPago {
  medioPago: string
  confirmadasCantidad: number
  confirmadasImporte: number
  anuladasCantidad: number
  anuladasImporte: number
}

export interface CajaEfectivoTeorico {
  nombre: string
  medioPago: string
  cantidadVentasConfirmadas: number
  importe: number
  aclaracion: string
}

export interface CajaDiagnostico {
  modo: string
  desde: string
  hasta: string
  resumen: CajaResumenPeriodo
  ventasPorMedio: CajaMedioPago[]
  efectivoTeorico: CajaEfectivoTeorico
  advertenciaLegado: string
  advertencias: string[]
}
