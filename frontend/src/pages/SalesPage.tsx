import { useEffect, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { AlertCircle, CheckCircle2, Eye, ShoppingBag, XCircle } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { StatusBadge } from '../components/ui/StatusBadge'
import { getClientes } from '../services/clienteService'
import { getUsuarios } from '../services/usuarioService'
import { getVariantes } from '../services/variantService'
import { anularVenta, getVentaById, getVentas, registrarVenta } from '../services/ventaService'
import { formatCurrency, formatDateTime } from '../utils/format'
import type { ClienteResponse, UsuarioResponse, VarianteProductoResponse, VentaResponse } from '../types'

type Notice = { type: 'success' | 'error'; text: string } | null
const MEDIOS_PAGO = ['EFECTIVO', 'DEBITO', 'CREDITO', 'TRANSFERENCIA']

export function SalesPage() {
  const [searchParams] = useSearchParams()
  const [ventas, setVentas] = useState<VentaResponse[]>([])
  const [clientes, setClientes] = useState<ClienteResponse[]>([])
  const [usuarios, setUsuarios] = useState<UsuarioResponse[]>([])
  const [variantes, setVariantes] = useState<VarianteProductoResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [search, setSearch] = useState('')
  const [estadoFilter, setEstadoFilter] = useState('TODOS')
  const [medioFilter, setMedioFilter] = useState('TODOS')
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const [detalle, setDetalle] = useState<VentaResponse | null>(null)
  const [detalleLoading, setDetalleLoading] = useState(false)
  const [detalleError, setDetalleError] = useState<string | null>(null)

  const [clienteId, setClienteId] = useState('')
  const [usuarioId, setUsuarioId] = useState('')
  const [medioPago, setMedioPago] = useState('EFECTIVO')
  const [varianteId, setVarianteId] = useState('')
  const [cantidad, setCantidad] = useState('1')
  const [descuento, setDescuento] = useState('0')
  const [registrando, setRegistrando] = useState(false)
  const [registroNotice, setRegistroNotice] = useState<Notice>(null)

  const [anularUsuarioId, setAnularUsuarioId] = useState('')
  const [anulandoId, setAnulandoId] = useState<number | null>(null)
  const [anularNotice, setAnularNotice] = useState<Notice>(null)

  const loadAll = async () => {
    try {
      setLoading(true)
      const [vts, cls, usrs, vars] = await Promise.all([getVentas(), getClientes(), getUsuarios(), getVariantes()])
      setVentas(vts)
      setClientes(cls)
      setUsuarios(usrs)
      setVariantes(vars)
      setError(null)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'No se pudieron cargar los datos de ventas')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { void loadAll() }, [])

  const selectedVariante = useMemo(() => variantes.find(v => String(v.id) === varianteId) ?? null, [variantes, varianteId])

  const filteredVentas = useMemo(() => {
    const q = search.trim().toLowerCase()
    return ventas.filter(v => {
      const matchesSearch = !q || String(v.id).includes(q) || (v.clienteNombre ?? '').toLowerCase().includes(q)
      const matchesEstado = estadoFilter === 'TODOS' || String(v.estado).toUpperCase() === estadoFilter
      const matchesMedio = medioFilter === 'TODOS' || String(v.medioPago).toUpperCase() === medioFilter
      return matchesSearch && matchesEstado && matchesMedio
    })
  }, [ventas, search, estadoFilter, medioFilter])

  const estados = useMemo(() => ['TODOS', ...Array.from(new Set(ventas.map(v => String(v.estado).toUpperCase())))], [ventas])
  const medios = useMemo(() => ['TODOS', ...Array.from(new Set(ventas.map(v => String(v.medioPago).toUpperCase())))], [ventas])

  const openDetalle = async (id: number) => {
    setSelectedId(id)
    setDetalleLoading(true)
    setDetalleError(null)
    try {
      const v = await getVentaById(id)
      setDetalle(v)
    } catch (e) {
      setDetalle(null)
      setDetalleError(e instanceof Error ? e.message : 'No se pudo cargar el detalle de la venta')
    } finally {
      setDetalleLoading(false)
    }
  }

  useEffect(() => {
    const ventaId = Number(searchParams.get('ventaId') || '')
    if (ventaId > 0) void openDetalle(ventaId)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams])

  const onRegistrar = async (e: React.FormEvent) => {
    e.preventDefault()
    setRegistroNotice(null)
    const cId = Number(clienteId)
    const uId = Number(usuarioId)
    const vId = Number(varianteId)
    const cant = Number(cantidad)
    const desc = Number(descuento)

    if (!Number.isInteger(cId) || cId <= 0) return setRegistroNotice({ type: 'error', text: 'Seleccioná un cliente válido.' })
    if (!Number.isInteger(uId) || uId <= 0) return setRegistroNotice({ type: 'error', text: 'Seleccioná un usuario válido.' })
    if (!medioPago.trim()) return setRegistroNotice({ type: 'error', text: 'Seleccioná un medio de pago.' })
    if (!Number.isInteger(vId) || vId <= 0) return setRegistroNotice({ type: 'error', text: 'Seleccioná una variante válida.' })
    if (!Number.isInteger(cant) || cant <= 0) return setRegistroNotice({ type: 'error', text: 'La cantidad debe ser un entero mayor a 0.' })
    if (!Number.isFinite(desc) || desc < 0) return setRegistroNotice({ type: 'error', text: 'El descuento no puede ser negativo.' })
    if (selectedVariante && cant > Number(selectedVariante.stockActual)) {
      return setRegistroNotice({ type: 'error', text: `La cantidad (${cant}) supera el stock disponible (${selectedVariante.stockActual}).` })
    }

    try {
      setRegistrando(true)
      const msg = await registrarVenta({ clienteId: cId, usuarioId: uId, medioPago, varianteId: vId, cantidad: cant, descuento: desc })
      setRegistroNotice({ type: 'success', text: typeof msg === 'string' ? msg : 'Venta registrada correctamente.' })
      setCantidad('1')
      setDescuento('0')
      await loadAll()
    } catch (err) {
      setRegistroNotice({ type: 'error', text: err instanceof Error ? err.message : 'Error al registrar la venta.' })
    } finally {
      setRegistrando(false)
    }
  }

  const onAnular = async (venta: VentaResponse) => {
    setAnularNotice(null)
    if (String(venta.estado).toUpperCase() !== 'CONFIRMADA') return
    const uId = Number(anularUsuarioId)
    if (!Number.isInteger(uId) || uId <= 0) {
      setAnularNotice({ type: 'error', text: 'Seleccioná el usuario que anula antes de confirmar.' })
      return
    }
    const ok = window.confirm(`¿Confirmás anular la venta #${venta.id}? La devolución de stock la maneja SQL.`)
    if (!ok) return
    try {
      setAnulandoId(venta.id)
      const msg = await anularVenta(venta.id, { usuarioId: uId })
      setAnularNotice({ type: 'success', text: typeof msg === 'string' ? msg : 'Venta anulada correctamente.' })
      await loadAll()
      if (selectedId === venta.id) await openDetalle(venta.id)
    } catch (err) {
      setAnularNotice({ type: 'error', text: err instanceof Error ? err.message : 'Error al anular la venta.' })
    } finally {
      setAnulandoId(null)
    }
  }

  const NoticeBox = ({ notice }: { notice: Notice }) => {
    if (!notice) return null
    const ok = notice.type === 'success'
    return (
      <div className={`rounded-xl border px-4 py-3 text-sm flex gap-2 ${ok ? 'border-emerald-200 bg-emerald-50 text-emerald-700' : 'border-red-200 bg-red-50 text-red-700'}`}>
        {ok ? <CheckCircle2 size={16} className="mt-0.5 shrink-0" /> : <XCircle size={16} className="mt-0.5 shrink-0" />}
        <span>{notice.text}</span>
      </div>
    )
  }

  return (
    <>
      <Header title="Ventas" subtitle="Historial, detalle, registro y anulación (backend real)" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}

        <Panel title="Historial de ventas" subtitle="Datos reales desde GET /api/ventas">
          <div className="flex flex-col md:flex-row gap-3 mb-4">
            <input value={search} onChange={e => setSearch(e.target.value)} placeholder="Buscar por ID o cliente..." className="w-full md:max-w-xs px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm" />
            <select value={estadoFilter} onChange={e => setEstadoFilter(e.target.value)} className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm bg-white">
              {estados.map(e => <option key={e} value={e}>{e === 'TODOS' ? 'Todos los estados' : e}</option>)}
            </select>
            <select value={medioFilter} onChange={e => setMedioFilter(e.target.value)} className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm bg-white">
              {medios.map(m => <option key={m} value={m}>{m === 'TODOS' ? 'Todos los medios' : m}</option>)}
            </select>
          </div>

          {loading ? <div className="text-sm text-[var(--firme-muted)]">Cargando ventas...</div>
            : ventas.length === 0 ? <EmptyState icon={ShoppingBag} title="Sin ventas" description="No hay ventas registradas para mostrar." />
            : filteredVentas.length === 0 ? <EmptyState icon={ShoppingBag} title="Sin resultados" description="No hay ventas que coincidan con la búsqueda o filtros." />
            : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                      <th className="py-2 pr-3 font-medium">ID</th>
                      <th className="py-2 pr-3 font-medium">Fecha</th>
                      <th className="py-2 pr-3 font-medium">Cliente</th>
                      <th className="py-2 pr-3 font-medium">Vendedor</th>
                      <th className="py-2 pr-3 font-medium">Medio</th>
                      <th className="py-2 pr-3 font-medium">Total</th>
                      <th className="py-2 pr-3 font-medium">Estado</th>
                      <th className="py-2 font-medium">Acción</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filteredVentas.map(v => (
                      <tr key={v.id} className="border-b border-[var(--firme-border)] last:border-0">
                        <td className="py-3 pr-3 font-medium">#{v.id}</td>
                        <td className="py-3 pr-3 whitespace-nowrap text-[var(--firme-muted)]">{formatDateTime(v.fecha)}</td>
                        <td className="py-3 pr-3">{v.clienteNombre || '—'}</td>
                        <td className="py-3 pr-3">{v.usuarioNombre || '—'}</td>
                        <td className="py-3 pr-3">{v.medioPago}</td>
                        <td className="py-3 pr-3 font-medium">{formatCurrency(v.total)}</td>
                        <td className="py-3 pr-3"><StatusBadge value={v.estado} /></td>
                        <td className="py-3">
                          <button type="button" onClick={() => void openDetalle(v.id)} className="inline-flex items-center gap-1 text-[var(--firme-primary)] hover:underline">
                            <Eye size={14} /> Ver detalle
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
        </Panel>

        <Panel title="Detalle de venta" subtitle={selectedId ? `Venta #${selectedId}` : 'Seleccioná una venta para ver su detalle'}>
          {detalleLoading ? <div className="text-sm text-[var(--firme-muted)]">Cargando detalle...</div>
            : detalleError ? <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{detalleError}</div>
            : !detalle ? <EmptyState icon={ShoppingBag} title="Sin venta seleccionada" description="Usá “Ver detalle” en el historial para consultar una venta." />
            : (
              <div className="space-y-4">
                <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3 text-sm">
                  <div><span className="text-[var(--firme-muted)]">ID:</span> <span className="font-medium">#{detalle.id}</span></div>
                  <div><span className="text-[var(--firme-muted)]">Fecha:</span> <span className="font-medium">{formatDateTime(detalle.fecha)}</span></div>
                  <div><span className="text-[var(--firme-muted)]">Estado:</span> <StatusBadge value={detalle.estado} /></div>
                  <div><span className="text-[var(--firme-muted)]">Cliente:</span> <span className="font-medium">{detalle.clienteNombre || '—'}</span></div>
                  <div><span className="text-[var(--firme-muted)]">Vendedor:</span> <span className="font-medium">{detalle.usuarioNombre || '—'}</span></div>
                  <div><span className="text-[var(--firme-muted)]">Medio de pago:</span> <span className="font-medium">{detalle.medioPago}</span></div>
                  <div><span className="text-[var(--firme-muted)]">Total:</span> <span className="font-semibold">{formatCurrency(detalle.total)}</span></div>
                </div>
                <div className="overflow-x-auto">
                  <table className="w-full text-sm">
                    <thead>
                      <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                        <th className="py-2 pr-3 font-medium">Producto</th>
                        <th className="py-2 pr-3 font-medium">SKU</th>
                        <th className="py-2 pr-3 font-medium">Talle</th>
                        <th className="py-2 pr-3 font-medium">Color</th>
                        <th className="py-2 pr-3 font-medium">Cant.</th>
                        <th className="py-2 pr-3 font-medium">P. unit.</th>
                        <th className="py-2 font-medium">Descuento</th>
                      </tr>
                    </thead>
                    <tbody>
                      {(detalle.detalles ?? []).map(d => (
                        <tr key={`${detalle.id}-${d.nroLinea}`} className="border-b border-[var(--firme-border)] last:border-0">
                          <td className="py-2 pr-3">{d.productoNombre}</td>
                          <td className="py-2 pr-3 text-[var(--firme-muted)]">{d.sku}</td>
                          <td className="py-2 pr-3">{d.talle}</td>
                          <td className="py-2 pr-3">{d.color}</td>
                          <td className="py-2 pr-3">{d.cantidad}</td>
                          <td className="py-2 pr-3">{formatCurrency(d.precioUnitario)}</td>
                          <td className="py-2">{formatCurrency(d.descuento)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                {String(detalle.estado).toUpperCase() === 'CONFIRMADA' && (
                  <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 space-y-3">
                    <p className="text-sm font-medium text-amber-800">Anular venta</p>
                    <p className="text-xs text-amber-700">Solo para ventas CONFIRMADAS. La devolución de stock es responsabilidad de SQL (SP/trigger existentes).</p>
                    <div className="flex flex-col sm:flex-row gap-3 items-end">
                      <label className="text-sm w-full sm:max-w-xs">
                        <span className="text-[var(--firme-muted)]">Usuario que anula</span>
                        <select value={anularUsuarioId} onChange={e => setAnularUsuarioId(e.target.value)} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white">
                          <option value="">Seleccionar usuario</option>
                          {usuarios.map(u => <option key={u.id} value={String(u.id)}>{u.nombreUsuario} ({u.nombre} {u.apellido})</option>)}
                        </select>
                      </label>
                      <button type="button" onClick={() => void onAnular(detalle)} disabled={anulandoId === detalle.id} className="px-4 py-2.5 rounded-lg bg-red-600 text-white text-sm font-medium disabled:opacity-60">
                        {anulandoId === detalle.id ? 'Anulando...' : 'Anular venta'}
                      </button>
                    </div>
                    <NoticeBox notice={anularNotice} />
                  </div>
                )}
              </div>
            )}
        </Panel>

        <Panel title="Registrar venta" subtitle="POST /api/ventas/registrar (usar solo SIAM_TEST)">
          <form className="space-y-4" onSubmit={onRegistrar}>
            <NoticeBox notice={registroNotice} />
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <label className="text-sm">
                <span className="text-[var(--firme-muted)]">Cliente *</span>
                <select value={clienteId} onChange={e => setClienteId(e.target.value)} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white">
                  <option value="">Seleccionar cliente</option>
                  {clientes.filter(c => Number(c.activo) === 1).map(c => <option key={c.id} value={String(c.id)}>{c.apellido}, {c.nombre} (DNI {c.dni})</option>)}
                </select>
              </label>
              <label className="text-sm">
                <span className="text-[var(--firme-muted)]">Usuario / vendedor *</span>
                <select value={usuarioId} onChange={e => setUsuarioId(e.target.value)} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white">
                  <option value="">Seleccionar usuario</option>
                  {usuarios.map(u => <option key={u.id} value={String(u.id)}>{u.nombreUsuario} ({u.nombre} {u.apellido})</option>)}
                </select>
              </label>
            </div>
            <label className="text-sm block">
              <span className="text-[var(--firme-muted)]">Medio de pago *</span>
              <select value={medioPago} onChange={e => setMedioPago(e.target.value)} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white">
                {MEDIOS_PAGO.map(m => <option key={m} value={m}>{m}</option>)}
              </select>
            </label>
            <label className="text-sm block">
              <span className="text-[var(--firme-muted)]">Variante *</span>
              <select value={varianteId} onChange={e => setVarianteId(e.target.value)} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white">
                <option value="">Seleccionar variante</option>
                {variantes.map(v => (
                  <option key={v.id} value={String(v.id)}>#{v.id} · {v.productoNombre} · {v.talleDescripcion} · {v.colorNombre} · SKU {v.sku} · Stock {v.stockActual}</option>
                ))}
              </select>
            </label>
            {selectedVariante && (
              <div className="rounded-xl bg-[var(--firme-surface-alt)] border border-[var(--firme-border)] p-3 text-sm">
                <p className="font-medium text-[var(--firme-text)]">{selectedVariante.productoNombre}</p>
                <p className="text-[var(--firme-muted)]">SKU {selectedVariante.sku} · {selectedVariante.talleDescripcion} · {selectedVariante.colorNombre}</p>
                <p className="text-[var(--firme-muted)]">Precio: {formatCurrency(selectedVariante.precioVenta)} · Stock disponible: <span className="font-medium text-[var(--firme-text)]">{selectedVariante.stockActual}</span></p>
              </div>
            )}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <label className="text-sm"><span className="text-[var(--firme-muted)]">Cantidad *</span><input value={cantidad} onChange={e => setCantidad(e.target.value)} inputMode="numeric" className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" /></label>
              <label className="text-sm"><span className="text-[var(--firme-muted)]">Descuento</span><input value={descuento} onChange={e => setDescuento(e.target.value)} inputMode="decimal" className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" /></label>
            </div>
            <div className="text-xs text-amber-700 flex gap-2"><AlertCircle size={14} className="mt-0.5 shrink-0" /><span>Operación de escritura: usar solo contra backend localhost:8081/SIAM_TEST con datos controlados. No probar en SIAM.</span></div>
            <button type="submit" disabled={registrando} className="inline-flex items-center justify-center px-4 py-2.5 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium disabled:opacity-60">
              {registrando ? 'Registrando...' : 'Registrar venta'}
            </button>
          </form>
        </Panel>
      </main>
    </>
  )
}
