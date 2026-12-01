import { useEffect, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { AlertCircle, CheckCircle2, Eye, Plus, ShoppingCart, Trash2, XCircle } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { EmptyState } from '../components/ui/EmptyState'
import { Panel } from '../components/ui/Panel'
import { StatusBadge } from '../components/ui/StatusBadge'
import { getCompraById, getCompras, getMovimientosCompra, recibirCompra, registrarCompra } from '../services/compraService'
import { getProveedores } from '../services/proveedorService'
import { getUsuarios } from '../services/usuarioService'
import { getVariantes } from '../services/variantService'
import { formatCurrency, formatDateTime } from '../utils/format'
import type {
  CompraResponse,
  DetalleCompraRequest,
  MovimientoStockResponse,
  ProveedorResponse,
  UsuarioResponse,
  VarianteProductoResponse,
} from '../types'

type Notice = { type: 'success' | 'error'; text: string } | null

interface DetalleFormLine {
  varianteId: string
  cantidad: string
  costoUnitario: string
}

const emptyLine = (): DetalleFormLine => ({ varianteId: '', cantidad: '1', costoUnitario: '' })

export function ComprasPage() {
  const [searchParams] = useSearchParams()
  const [items, setItems] = useState<CompraResponse[]>([])
  const [proveedores, setProveedores] = useState<ProveedorResponse[]>([])
  const [usuarios, setUsuarios] = useState<UsuarioResponse[]>([])
  const [variantes, setVariantes] = useState<VarianteProductoResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [selected, setSelected] = useState<CompraResponse | null>(null)
  const [movimientos, setMovimientos] = useState<MovimientoStockResponse[]>([])
  const [movLoading, setMovLoading] = useState(false)
  const [movError, setMovError] = useState<string | null>(null)

  const [recibirUsuarioId, setRecibirUsuarioId] = useState('')
  const [recibiendoId, setRecibiendoId] = useState<number | null>(null)
  const [recibirNotice, setRecibirNotice] = useState<Notice>(null)

  const [proveedorId, setProveedorId] = useState('')
  const [registroUsuarioId, setRegistroUsuarioId] = useState('')
  const [nroComprobante, setNroComprobante] = useState('')
  const [lineas, setLineas] = useState<DetalleFormLine[]>([emptyLine()])
  const [registrando, setRegistrando] = useState(false)
  const [registroNotice, setRegistroNotice] = useState<Notice>(null)

  const admins = useMemo(() => usuarios.filter(u => String(u.rol).toUpperCase() === 'ADMINISTRADOR' && Number(u.activo) === 1), [usuarios])

  const loadAll = async (preferredSelectedId?: number | null) => {
    try {
      setLoading(true)
      const [data, provs, usrs, vars] = await Promise.all([
        getCompras(),
        getProveedores().catch(() => [] as ProveedorResponse[]),
        getUsuarios().catch(() => [] as UsuarioResponse[]),
        getVariantes().catch(() => [] as VarianteProductoResponse[]),
      ])
      setItems(data)
      setProveedores(provs)
      setUsuarios(usrs)
      setVariantes(vars)
      setError(null)

      const targetId = preferredSelectedId ?? selected?.id ?? null
      if (targetId != null) {
        const refreshed = data.find(c => c.id === targetId) ?? null
        setSelected(refreshed)
        if (refreshed) {
          void loadMovimientos(refreshed.id)
        } else {
          setMovimientos([])
          setMovError(null)
        }
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : 'No se pudieron cargar compras')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { void loadAll() }, []) // eslint-disable-line react-hooks/exhaustive-deps

  const loadMovimientos = async (compraId: number) => {
    try {
      setMovLoading(true)
      setMovError(null)
      const movs = await getMovimientosCompra(compraId)
      setMovimientos(movs)
    } catch (e) {
      setMovimientos([])
      setMovError(e instanceof Error ? e.message : 'No se pudieron cargar movimientos de la compra')
    } finally {
      setMovLoading(false)
    }
  }

  const proveedorNombre = (id: number) => proveedores.find(p => p.id === id)?.razonSocial ?? `#${id}`
  const varianteById = useMemo(() => new Map(variantes.map(v => [v.id, v])), [variantes])
  const varianteDescripcion = (id: number) => {
    const v = varianteById.get(id)
    if (!v) return `Variante #${id}`
    const parts = [v.productoNombre, v.segmentoNombre, v.talleDescripcion, v.colorNombre]
      .map(p => (typeof p === 'string' ? p.trim() : ''))
      .filter(Boolean)
    return parts.length > 0 ? `${parts.join(' · ')} (SKU ${v.sku})` : `Variante #${id}`
  }

  const sorted = useMemo(() => [...items].sort((a, b) => {
    const da = new Date(a.fecha).getTime(); const db = new Date(b.fecha).getTime()
    if (!Number.isNaN(da) && !Number.isNaN(db) && da !== db) return db - da
    return b.id - a.id
  }), [items])

  const openDetalle = (compra: CompraResponse) => {
    setSelected(compra)
    setRecibirNotice(null)
    void loadMovimientos(compra.id)
  }

  useEffect(() => {
    const compraId = Number(searchParams.get('compraId') || '')
    if (!(compraId > 0)) return
    let active = true
    ;(async () => {
      try {
        const compra = await getCompraById(compraId)
        if (!active) return
        setSelected(compra)
        setRecibirNotice(null)
        await loadMovimientos(compra.id)
      } catch {
        // ignorar si no existe o no tiene permisos; la lista mostrará el estado normal
      }
    })()
    return () => { active = false }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams])

  const onRecibir = async (compra: CompraResponse) => {
    setRecibirNotice(null)
    if (String(compra.estado).toUpperCase() !== 'PENDIENTE') return
    const uId = Number(recibirUsuarioId)
    if (!Number.isInteger(uId) || uId <= 0) {
      setRecibirNotice({ type: 'error', text: 'Seleccioná un usuario Administrador activo para recibir la compra.' })
      return
    }
    const usuario = admins.find(u => u.id === uId)
    if (!usuario) {
      setRecibirNotice({ type: 'error', text: 'El usuario seleccionado debe ser Administrador activo.' })
      return
    }
    const ok = window.confirm(`¿Confirmás recibir la compra #${compra.id}? El stock se actualiza exclusivamente mediante SP/trigger SQL.`)
    if (!ok) return
    try {
      setRecibiendoId(compra.id)
      const msg = await recibirCompra(compra.id, { usuarioId: uId })
      setRecibirNotice({ type: 'success', text: typeof msg === 'string' && msg.trim() ? msg : 'Compra recibida correctamente.' })
      await loadAll(compra.id)
    } catch (err) {
      setRecibirNotice({ type: 'error', text: err instanceof Error ? err.message : 'Error al recibir la compra.' })
    } finally {
      setRecibiendoId(null)
    }
  }

  const updateLinea = (idx: number, patch: Partial<DetalleFormLine>) => {
    setLineas(prev => prev.map((l, i) => i === idx ? { ...l, ...patch } : l))
  }
  const addLinea = () => setLineas(prev => [...prev, emptyLine()])
  const removeLinea = (idx: number) => setLineas(prev => prev.length <= 1 ? prev : prev.filter((_, i) => i !== idx))

  const lineasCalculadas = useMemo(() => lineas.map(l => {
    const cantidad = Number(l.cantidad)
    const costo = Number(l.costoUnitario)
    const subtotal = Number.isFinite(cantidad) && Number.isFinite(costo) && cantidad > 0 && costo >= 0 ? cantidad * costo : null
    return { ...l, subtotal }
  }), [lineas])
  const totalVisual = useMemo(() => lineasCalculadas.reduce((acc, l) => acc + (l.subtotal ?? 0), 0), [lineasCalculadas])

  const onRegistrar = async (e: React.FormEvent) => {
    e.preventDefault()
    setRegistroNotice(null)

    const pId = Number(proveedorId)
    const uId = Number(registroUsuarioId)
    const comp = nroComprobante.trim()

    if (!Number.isInteger(pId) || pId <= 0) return setRegistroNotice({ type: 'error', text: 'Seleccioná un proveedor válido.' })
    if (!Number.isInteger(uId) || uId <= 0) return setRegistroNotice({ type: 'error', text: 'Seleccioná un usuario Administrador activo.' })
    if (!admins.some(u => u.id === uId)) return setRegistroNotice({ type: 'error', text: 'El usuario debe ser Administrador activo.' })
    if (comp.length > 30) return setRegistroNotice({ type: 'error', text: 'El número de comprobante no puede superar 30 caracteres.' })
    if (lineas.length < 1) return setRegistroNotice({ type: 'error', text: 'La compra debe tener al menos una línea.' })

    const detalles: DetalleCompraRequest[] = []
    const variantesUsadas = new Set<number>()
    for (let i = 0; i < lineas.length; i++) {
      const l = lineas[i]
      const vId = Number(l.varianteId)
      const cant = Number(l.cantidad)
      const costo = Number(l.costoUnitario)
      const n = i + 1
      if (!Number.isInteger(vId) || vId <= 0) return setRegistroNotice({ type: 'error', text: `Línea ${n}: seleccioná una variante válida.` })
      if (variantesUsadas.has(vId)) return setRegistroNotice({ type: 'error', text: `Línea ${n}: la variante ya fue agregada. No se permiten variantes duplicadas.` })
      if (!Number.isInteger(cant) || cant <= 0) return setRegistroNotice({ type: 'error', text: `Línea ${n}: la cantidad debe ser un entero mayor a 0.` })
      if (!Number.isFinite(costo) || costo < 0) return setRegistroNotice({ type: 'error', text: `Línea ${n}: el costo unitario debe ser mayor o igual a 0.` })
      variantesUsadas.add(vId)
      detalles.push({ varianteId: vId, cantidad: cant, costoUnitario: costo })
    }

    const payload = {
      proveedorId: pId,
      usuarioId: uId,
      nroComprobante: comp ? comp : null,
      detalles,
    }

    try {
      setRegistrando(true)
      const msg = await registrarCompra(payload)
      setRegistroNotice({ type: 'success', text: typeof msg === 'string' && msg.trim() ? msg : 'Compra registrada correctamente.' })
      setProveedorId('')
      setRegistroUsuarioId('')
      setNroComprobante('')
      setLineas([emptyLine()])
      await loadAll(null)
    } catch (err) {
      setRegistroNotice({ type: 'error', text: err instanceof Error ? err.message : 'Error al registrar la compra.' })
    } finally {
      setRegistrando(false)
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
      <Header title="Compras" subtitle="Consulta, registro y recepción de compras (backend real)" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}

        <Panel title="Compras" subtitle="Datos reales desde GET /api/compras">
          {loading ? <div className="text-sm text-[var(--firme-muted)]">Cargando compras...</div>
            : sorted.length === 0 ? <EmptyState icon={ShoppingCart} title="Sin compras" description="No hay compras para mostrar." />
            : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[920px] text-sm">
                  <thead>
                    <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                      <th className="py-2 pr-3 font-medium">ID</th>
                      <th className="py-2 pr-3 font-medium">Fecha</th>
                      <th className="py-2 pr-3 font-medium">Comprobante</th>
                      <th className="py-2 pr-3 font-medium">Proveedor</th>
                      <th className="py-2 pr-3 font-medium">Usuario</th>
                      <th className="py-2 pr-3 font-medium">Total</th>
                      <th className="py-2 pr-3 font-medium">Estado</th>
                      <th className="py-2 font-medium">Acciones</th>
                    </tr>
                  </thead>
                  <tbody>
                    {sorted.map(c => (
                      <tr key={c.id} className="border-b border-[var(--firme-border)] last:border-0">
                        <td className="py-3 pr-3 whitespace-nowrap">#{c.id}</td>
                        <td className="py-3 pr-3 whitespace-nowrap text-[var(--firme-muted)]">{formatDateTime(c.fecha)}</td>
                        <td className="py-3 pr-3 whitespace-nowrap">{c.nroComprobante || '—'}</td>
                        <td className="py-3 pr-3">{proveedorNombre(c.proveedorId)}</td>
                        <td className="py-3 pr-3 whitespace-nowrap">#{c.usuarioId}</td>
                        <td className="py-3 pr-3 whitespace-nowrap font-medium">{formatCurrency(c.total)}</td>
                        <td className="py-3 pr-3"><StatusBadge value={c.estado} /></td>
                        <td className="py-3 whitespace-nowrap">
                          <div className="flex items-center gap-3">
                            <button type="button" className="inline-flex items-center gap-1 text-[var(--firme-primary)] hover:underline" onClick={() => openDetalle(c)}>
                              <Eye size={14} /> Ver detalle
                            </button>
                            {String(c.estado).toUpperCase() === 'PENDIENTE' && (
                              <span className="text-xs text-amber-700">Pendiente de recepción</span>
                            )}
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
        </Panel>

        <Panel title="Detalle de compra" subtitle={selected ? `Compra #${selected.id}` : 'Seleccioná una compra'}>
          {!selected ? <EmptyState icon={ShoppingCart} title="Sin compra seleccionada" description="Usá “Ver detalle” para consultar una compra." /> : (
            <div className="space-y-4">
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3 text-sm">
                <div><span className="text-[var(--firme-muted)]">ID:</span> <span className="font-medium">#{selected.id}</span></div>
                <div><span className="text-[var(--firme-muted)]">Fecha:</span> <span className="font-medium">{formatDateTime(selected.fecha)}</span></div>
                <div><span className="text-[var(--firme-muted)]">Estado:</span> <StatusBadge value={selected.estado} /></div>
                <div><span className="text-[var(--firme-muted)]">Comprobante:</span> <span className="font-medium">{selected.nroComprobante || '—'}</span></div>
                <div><span className="text-[var(--firme-muted)]">Proveedor:</span> <span className="font-medium">{proveedorNombre(selected.proveedorId)}</span></div>
                <div><span className="text-[var(--firme-muted)]">Usuario ID:</span> <span className="font-medium">{selected.usuarioId}</span></div>
                <div><span className="text-[var(--firme-muted)]">Total:</span> <span className="font-semibold">{formatCurrency(selected.total)}</span></div>
              </div>

              <div className="overflow-x-auto">
                <table className="w-full min-w-[560px] text-sm">
                  <thead>
                    <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                      <th className="py-2 pr-3 font-medium">Línea</th>
                      <th className="py-2 pr-3 font-medium">Variante</th>
                      <th className="py-2 pr-3 font-medium">Cantidad</th>
                      <th className="py-2 font-medium">Costo unit.</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(selected.detalles ?? []).map(d => (
                      <tr key={`${selected.id}-${d.nroLinea}`} className="border-b border-[var(--firme-border)] last:border-0">
                        <td className="py-2 pr-3 whitespace-nowrap">{d.nroLinea}</td>
                        <td className="py-2 pr-3 max-w-[420px]" title={varianteDescripcion(d.varianteId)}><span className="block truncate">{varianteDescripcion(d.varianteId)}</span></td>
                        <td className="py-2 pr-3 whitespace-nowrap">{d.cantidad}</td>
                        <td className="py-2 whitespace-nowrap">{formatCurrency(d.costoUnitario)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div className="space-y-2">
                <h3 className="text-sm font-semibold text-[var(--firme-text)]">Movimientos de la compra</h3>
                {movLoading ? <div className="text-sm text-[var(--firme-muted)]">Cargando movimientos...</div>
                  : movError ? <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{movError}</div>
                  : movimientos.length === 0 ? <div className="text-sm text-[var(--firme-muted)]">Sin movimientos asociados.</div>
                  : (
                    <div className="overflow-x-auto">
                      <table className="w-full min-w-[640px] text-sm">
                        <thead>
                          <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                            <th className="py-2 pr-3 font-medium">Fecha</th>
                            <th className="py-2 pr-3 font-medium">Tipo</th>
                            <th className="py-2 pr-3 font-medium">Producto</th>
                            <th className="py-2 pr-3 font-medium">Talle</th>
                            <th className="py-2 pr-3 font-medium">Cantidad</th>
                            <th className="py-2 font-medium">Observación</th>
                          </tr>
                        </thead>
                        <tbody>
                          {movimientos.map(m => (
                            <tr key={m.id} className="border-b border-[var(--firme-border)] last:border-0">
                              <td className="py-2 pr-3 whitespace-nowrap text-[var(--firme-muted)]">{formatDateTime(m.fecha)}</td>
                              <td className="py-2 pr-3"><StatusBadge value={m.tipo} /></td>
                              <td className="py-2 pr-3">{m.productoNombre}</td>
                              <td className="py-2 pr-3">{m.talle}</td>
                              <td className="py-2 pr-3">{m.cantidad}</td>
                              <td className="py-2">{m.observacion || '—'}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
              </div>

              {String(selected.estado).toUpperCase() === 'PENDIENTE' && (
                <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 space-y-3">
                  <p className="text-sm font-medium text-amber-800">Recibir compra</p>
                  <p className="text-xs text-amber-700">Solo compras PENDIENTE. La actualización de stock se realiza exclusivamente mediante SP/trigger SQL. No se reintenta automáticamente ante timeout/ambigüedad.</p>
                  <div className="flex flex-col sm:flex-row gap-3 items-end">
                    <label className="text-sm w-full sm:max-w-xs">
                      <span className="text-[var(--firme-muted)]">Usuario Administrador activo *</span>
                      <select value={recibirUsuarioId} onChange={e => setRecibirUsuarioId(e.target.value)} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white">
                        <option value="">Seleccionar usuario</option>
                        {admins.map(u => <option key={u.id} value={String(u.id)}>{u.nombreUsuario} ({u.nombre} {u.apellido})</option>)}
                      </select>
                    </label>
                    <button type="button" onClick={() => void onRecibir(selected)} disabled={recibiendoId === selected.id} className="px-4 py-2.5 rounded-lg bg-amber-600 text-white text-sm font-medium disabled:opacity-60">
                      {recibiendoId === selected.id ? 'Recibiendo...' : 'Recibir compra'}
                    </button>
                  </div>
                  <NoticeBox notice={recibirNotice} />
                </div>
              )}
              {String(selected.estado).toUpperCase() !== 'PENDIENTE' && <NoticeBox notice={recibirNotice} />}
            </div>
          )}
        </Panel>

        <Panel title="Registrar compra" subtitle="POST /api/compras/registrar (usar solo SIAM_TEST; no ejecutar en esta etapa)">
          <form className="space-y-4" onSubmit={onRegistrar}>
            <NoticeBox notice={registroNotice} />
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <label className="text-sm">
                <span className="text-[var(--firme-muted)]">Proveedor *</span>
                <select value={proveedorId} onChange={e => setProveedorId(e.target.value)} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white">
                  <option value="">Seleccionar proveedor</option>
                  {proveedores.filter(p => Number(p.activo) === 1).map(p => <option key={p.id} value={String(p.id)}>{p.razonSocial} ({p.cuit})</option>)}
                </select>
              </label>
              <label className="text-sm">
                <span className="text-[var(--firme-muted)]">Usuario Administrador activo *</span>
                <select value={registroUsuarioId} onChange={e => setRegistroUsuarioId(e.target.value)} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white">
                  <option value="">Seleccionar usuario</option>
                  {admins.map(u => <option key={u.id} value={String(u.id)}>{u.nombreUsuario} ({u.nombre} {u.apellido})</option>)}
                </select>
              </label>
            </div>

            <label className="text-sm block sm:max-w-sm">
              <span className="text-[var(--firme-muted)]">Nro. comprobante (opcional, máx. 30)</span>
              <input value={nroComprobante} onChange={e => setNroComprobante(e.target.value)} maxLength={30} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)]" />
            </label>

            <div className="space-y-3">
              <div className="flex items-center justify-between gap-3">
                <h3 className="text-sm font-semibold text-[var(--firme-text)]">Detalle de compra</h3>
                <button type="button" onClick={addLinea} className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg border border-[var(--firme-border)] text-sm hover:bg-[var(--firme-surface-alt)]">
                  <Plus size={14} /> Agregar línea
                </button>
              </div>

              <div className="space-y-3">
                {lineasCalculadas.map((linea, idx) => (
                  <div key={idx} className="rounded-xl border border-[var(--firme-border)] p-4 space-y-3 bg-[var(--firme-surface-alt)]/20">
                    <div className="flex items-center justify-between gap-3">
                      <p className="text-sm font-medium text-[var(--firme-text)]">Línea {idx + 1}</p>
                      <button type="button" onClick={() => removeLinea(idx)} disabled={lineas.length <= 1} className="inline-flex items-center gap-1 text-sm text-red-600 disabled:opacity-40 disabled:cursor-not-allowed">
                        <Trash2 size={14} /> Quitar
                      </button>
                    </div>
                    <div className="grid grid-cols-1 lg:grid-cols-4 gap-3">
                      <label className="text-sm lg:col-span-2">
                        <span className="text-[var(--firme-muted)]">Variante *</span>
                        <select value={linea.varianteId} onChange={e => updateLinea(idx, { varianteId: e.target.value })} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white">
                          <option value="">Seleccionar variante</option>
                          {variantes.map(v => (
                            <option key={v.id} value={String(v.id)}>#{v.id} · {v.productoNombre} · {v.talleDescripcion} · {v.colorNombre} · SKU {v.sku}</option>
                          ))}
                        </select>
                      </label>
                      <label className="text-sm">
                        <span className="text-[var(--firme-muted)]">Cantidad *</span>
                        <input value={linea.cantidad} onChange={e => updateLinea(idx, { cantidad: e.target.value })} inputMode="numeric" className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" />
                      </label>
                      <label className="text-sm">
                        <span className="text-[var(--firme-muted)]">Costo unitario *</span>
                        <input value={linea.costoUnitario} onChange={e => updateLinea(idx, { costoUnitario: e.target.value })} inputMode="decimal" className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" />
                      </label>
                    </div>
                    <div className="text-sm text-[var(--firme-muted)]">Subtotal: <span className="font-medium text-[var(--firme-text)]">{linea.subtotal == null ? '—' : formatCurrency(linea.subtotal)}</span></div>
                  </div>
                ))}
              </div>

              <div className="rounded-xl border border-[var(--firme-border)] bg-white px-4 py-3 text-sm flex items-center justify-between">
                <span className="text-[var(--firme-muted)]">Total visual</span>
                <span className="font-semibold text-[var(--firme-text)]">{formatCurrency(totalVisual)}</span>
              </div>
            </div>

            <div className="text-xs text-amber-700 flex gap-2"><AlertCircle size={14} className="mt-0.5 shrink-0" /><span>Operación de escritura: usar solo contra backend localhost:8081/SIAM_TEST con datos controlados. El stock no se actualiza desde Java; al recibir, se actualiza por SP/trigger SQL. No reintentar automáticamente ante timeout/ambigüedad.</span></div>
            <button type="submit" disabled={registrando} className="inline-flex items-center justify-center px-4 py-2.5 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium disabled:opacity-60">
              {registrando ? 'Registrando...' : 'Registrar compra'}
            </button>
          </form>
        </Panel>
      </main>
    </>
  )
}