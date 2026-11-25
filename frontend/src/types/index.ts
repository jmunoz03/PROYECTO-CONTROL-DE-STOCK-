export interface CategoriaResponse {
  id: number
  nombre: string
  descripcion?: string | null
}

export interface MarcaResponse {
  id: number
  nombre: string
}

export interface ProductoResponse {
  id: number
  nombre: string
  descripcion?: string | null
  categoriaId?: number | null
  categoriaNombre?: string | null
  marcaId?: number | null
  marcaNombre?: string | null
  activo: number | boolean
}

export interface VarianteProductoResponse {
  id: number
  productoId: number
  productoNombre: string
  segmentoId: number
  segmentoNombre: string
  talleId: number
  talleDescripcion: string
  colorId: number
  colorNombre: string
  sku: string
  precioVenta: number
  stockActual: number
  stockMinimo: number
}

export type TipoMovimiento = 'ENTRADA' | 'SALIDA' | 'AJUSTE' | 'VENTA' | 'DEVOLUCION'

export interface MovimientoStockResponse {
  id: number
  varianteProductoId: number
  productoNombre: string
  talle: string
  tipo: TipoMovimiento
  cantidad: number
  observacion?: string | null
  fecha: string
}

export interface DetalleCompraResponse {
  nroLinea: number
  varianteId: number
  cantidad: number
  costoUnitario: number
}

export interface CompraResponse {
  id: number
  proveedorId: number
  usuarioId: number
  fecha: string
  nroComprobante?: string | null
  total: number
  estado: string
  detalles: DetalleCompraResponse[]
}

export interface DetalleVentaResponse {
  nroLinea: number
  varianteId: number
  productoNombre: string
  sku: string
  talle: string
  color: string
  cantidad: number
  precioUnitario: number
  descuento: number
}

export interface VentaResponse {
  id: number
  fecha: string
  clienteId?: number | null
  clienteNombre: string
  usuarioId: number
  usuarioNombre: string
  medioPago: string
  total: number
  estado: string
  detalles: DetalleVentaResponse[]
}

export interface ClienteResponse {
  id: number
  nombre: string
  apellido: string
  dni: string
}

export interface UsuarioResponse {
  id: number
  nombreUsuario: string
  nombre: string
  apellido: string
  rol: string
  activo: number
}

export interface ProveedorResponse {
  id: number
  razonSocial: string
  cuit: string
  telefono?: string | null
  email?: string | null
  direccion?: string | null
}

export interface RegistrarVentaRequest {
  clienteId: number
  usuarioId: number
  medioPago: string
  varianteId: number
  cantidad: number
  descuento: number
}

export interface AnularVentaRequest {
  usuarioId: number
}