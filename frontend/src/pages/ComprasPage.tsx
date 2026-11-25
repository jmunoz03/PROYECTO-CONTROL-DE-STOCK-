import { useEffect, useMemo, useState, type ReactNode } from 'react'
import { ShoppingCart } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { EmptyState } from '../components/ui/EmptyState'
import { StatusBadge } from '../components/ui/StatusBadge'
import { getCompras } from '../services/compraService'
import { getProveedores } from '../services/proveedorService'
import { getVariantes } from '../services/variantService'
import { formatCurrency, formatDateTime } from '../utils/format'
import type { CompraResponse, ProveedorResponse, VarianteProductoResponse } from '../types'

function ComprasPanel({ title, subtitle, children }: { title: string; subtitle?: string; children: ReactNode }) {
  return (
    <section className="bg-white border border-[var(--firme-border)] rounded-2xl shadow-[0_1px_2px_rgba(16,24,40,0.03)]">
      <div className="px-5 py-4 border-b border-[var(--firme-border)] rounded-t-2xl">
        <h2 className="text-base font-semibold text-[var(--firme-text)]">{title}</h2>
        {subtitle && <p className="text-sm text-[var(--firme-muted)]">{subtitle}</p>}
      </div>
      <div className="p-5 overflow-x-auto">{children}</div>
    </section>
  )
}

export function ComprasPage() {
  const [items, setItems] = useState<CompraResponse[]>([])
  const [proveedores, setProveedores] = useState<ProveedorResponse[]>([])
  const [variantes, setVariantes] = useState<VarianteProductoResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [selected, setSelected] = useState<CompraResponse | null>(null)

  useEffect(() => {
    let active = true
    ;(async () => {
      try {
        setLoading(true)
        const [data, provs, vars] = await Promise.all([
          getCompras(),
          getProveedores().catch(() => [] as ProveedorResponse[]),
          getVariantes().catch(() => [] as VarianteProductoResponse[]),
        ])
        if (active) { setItems(data); setProveedores(provs); setVariantes(vars); setError(null) }
      }
      catch (e) { if (active) setError(e instanceof Error ? e.message : 'No se pudieron cargar compras') }
      finally { if (active) setLoading(false) }
    })()
    return () => { active = false }
  }, [])

  const proveedorNombre = (id: number) => proveedores.find(p => p.id === id)?.razonSocial ?? `#${id}`
  const varianteById = useMemo(() => new Map(variantes.map(v => [v.id, v])), [variantes])
  const varianteDescripcion = (id: number) => {
    const v = varianteById.get(id)
    if (!v) return `Variante #${id}`
    const parts = [v.productoNombre, v.segmentoNombre, v.talleDescripcion, v.colorNombre]
      .map(p => (typeof p === 'string' ? p.trim() : ''))
      .filter(Boolean)
    return parts.length > 0 ? parts.join(' · ') : `Variante #${id}`
  }

  const sorted = useMemo(() => [...items].sort((a, b) => {
    const da = new Date(a.fecha).getTime(); const db = new Date(b.fecha).getTime()
    if (!Number.isNaN(da) && !Number.isNaN(db) && da !== db) return db - da
    return b.id - a.id
  }), [items])

  return (
    <>
      <Header title="Compras" subtitle="Compras y recepción de mercadería" />
      <main className="p-6 lg:p-8 space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        <ComprasPanel title="Compras" subtitle="Datos reales desde GET /api/compras">
          {loading ? <div className="text-sm text-[var(--firme-muted)]">Cargando compras...</div>
            : sorted.length === 0 ? <EmptyState icon={ShoppingCart} title="Sin compras" description="No hay compras para mostrar." />
            : (
              <div className="min-w-full">
                <table className="w-full min-w-[860px] text-sm">
                  <thead><tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]"><th className="py-2 pr-3 font-medium">ID</th><th className="py-2 pr-3 font-medium">Fecha</th><th className="py-2 pr-3 font-medium">Comprobante</th><th className="py-2 pr-3 font-medium">Proveedor</th><th className="py-2 pr-3 font-medium">Usuario</th><th className="py-2 pr-3 font-medium">Total</th><th className="py-2 pr-3 font-medium">Estado</th><th className="py-2 font-medium">Acción</th></tr></thead>
                  <tbody>{sorted.map(c => (
                    <tr key={c.id} className="border-b border-[var(--firme-border)] last:border-0">
                      <td className="py-3 pr-3 whitespace-nowrap">#{c.id}</td>
                      <td className="py-3 pr-3 whitespace-nowrap text-[var(--firme-muted)]">{formatDateTime(c.fecha)}</td>
                      <td className="py-3 pr-3 whitespace-nowrap">{c.nroComprobante || '—'}</td>
                      <td className="py-3 pr-3">{proveedorNombre(c.proveedorId)}</td>
                      <td className="py-3 pr-3 whitespace-nowrap">#{c.usuarioId}</td>
                      <td className="py-3 pr-3 whitespace-nowrap font-medium">{formatCurrency(c.total)}</td>
                      <td className="py-3 pr-3"><StatusBadge value={c.estado} /></td>
                      <td className="py-3 whitespace-nowrap"><button type="button" className="text-[var(--firme-primary)] hover:underline" onClick={() => setSelected(c)}>Ver detalle</button></td>
                    </tr>
                  ))}</tbody>
                </table>
              </div>
            )}
        </ComprasPanel>

        <ComprasPanel title="Detalle de compra" subtitle={selected ? `Compra #${selected.id}` : 'Seleccioná una compra'}>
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
              <div className="min-w-full">
                <table className="w-full min-w-[560px] text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]"><th className="py-2 pr-3 font-medium">Línea</th><th className="py-2 pr-3 font-medium">Variante</th><th className="py-2 pr-3 font-medium">Cantidad</th><th className="py-2 font-medium">Costo unit.</th></tr></thead>
                  <tbody>{(selected.detalles ?? []).map(d => (<tr key={`${selected.id}-${d.nroLinea}`} className="border-b border-[var(--firme-border)] last:border-0"><td className="py-2 pr-3 whitespace-nowrap">{d.nroLinea}</td><td className="py-2 pr-3 max-w-[420px]" title={varianteDescripcion(d.varianteId)}><span className="block truncate">{varianteDescripcion(d.varianteId)}</span></td><td className="py-2 pr-3 whitespace-nowrap">{d.cantidad}</td><td className="py-2 whitespace-nowrap">{formatCurrency(d.costoUnitario)}</td></tr>))}</tbody>
                </table>
              </div>
            </div>
          )}
        </ComprasPanel>
      </main>
    </>
  )
}
