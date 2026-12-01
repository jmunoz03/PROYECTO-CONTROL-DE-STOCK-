export interface Notificacion {
  clave: string
  tipo: 'STOCK_BAJO' | 'SIN_STOCK' | 'COMPRA_PENDIENTE' | string
  prioridad: 'CRITICA' | 'ALTA' | 'MEDIA' | 'BAJA' | string
  titulo: string
  descripcion: string
  fecha: string | null
  ruta: string
  referenciaId: number | null
}

export interface NotificacionResumen {
  pendientes: number
  stockBajo: number
  sinStock: number
  criticasInventario: number
  comprasPendientes: number
}
