export interface CategoriaResponse {
  id: number
  nombre: string
  descripcion?: string | null
  activo: number
  cantidadProductos: number
}

export interface CategoriaRequest {
  nombre: string
  descripcion?: string | null
}

export interface CategoriaEstadoRequest {
  activo: number
}

export interface MarcaResponse {
  id: number
  nombre: string
  activo: number
  cantidadProductos: number
}

export interface MarcaRequest {
  nombre: string
}

export interface MarcaEstadoRequest {
  activo: number
}

export interface ProductoResponse {
  id: number
  nombre: string
  descripcion?: string | null
  precioBase?: number | string | null
  categoriaId?: number | null
  categoriaNombre?: string | null
  marcaId?: number | null
  marcaNombre?: string | null
  activo: number | boolean
}

export interface ProductoRequest {
  nombre: string
  descripcion?: string | null
  categoriaId: number
  marcaId: number
  precioBase: number
  activo: boolean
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

export interface VarianteProductoRequest {
  productoId: number
  segmentoId: number
  talleId: number
  colorId: number
  sku: string
  precioVenta: number
  stockMinimo: number
}

export interface SegmentoResponse {
  id: number
  nombre: string
}

export interface TalleResponse {
  id: number
  descripcion: string
}

export interface ColorResponse {
  id: number
  nombre: string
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

export interface AjusteStockRequest {
  varianteId: number
  nuevaCantidad: number
  usuarioId: number
  observacion: string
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

export interface DetalleCompraRequest {
  varianteId: number
  cantidad: number
  costoUnitario: number
}

export interface RegistrarCompraRequest {
  proveedorId: number
  usuarioId: number
  nroComprobante?: string | null
  detalles: DetalleCompraRequest[]
}

export interface RecibirCompraRequest {
  usuarioId: number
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
  email?: string | null
  telefono?: string | null
  direccion?: string | null
  activo: number
}

export interface ClienteRequest {
  nombre: string
  apellido: string
  dni: string
  email?: string | null
  telefono?: string | null
  direccion?: string | null
}

export interface ClienteEstadoRequest {
  activo: number
}

export interface UsuarioResponse {
  id: number
  nombreUsuario: string
  nombre: string
  apellido: string
  email: string
  rol: string
  idRol: number
  activo: number
}

export interface RolResponse {
  id: number
  nombre: string
  descripcion?: string | null
}

export interface UsuarioRequest {
  nombreUsuario: string
  email: string
  nombre: string
  apellido: string
  idRol: number
  contrasena?: string
}

export interface UsuarioEstadoRequest {
  activo: number
}

export interface ResetContrasenaRequest {
  nuevaContrasena: string
}

export interface ProveedorResponse {
  id: number
  razonSocial: string
  cuit: string
  telefono?: string | null
  email?: string | null
  direccion?: string | null
  activo: number
  cantidadCompras: number
}

export interface ProveedorRequest {
  razonSocial: string
  cuit: string
  telefono?: string | null
  email?: string | null
  direccion?: string | null
}

export interface ProveedorEstadoRequest {
  activo: number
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