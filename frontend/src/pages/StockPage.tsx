import { useEffect, useMemo, useState } from 'react'
import { Boxes, Search, X, SlidersHorizontal, AlertTriangle, ArrowLeftRight } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { StatusBadge } from '../components/ui/StatusBadge'
import { getMovimientosStock, getVariantes } from '../services/variantService'
import { formatDateTime } from '../utils/format'
import type { MovimientoStockResponse, VarianteProductoResponse } from '../types'

type StockFilter = 'todos' | 'normal' | 'bajo'

function isStockBajo(v: VarianteProductoResponse) {
  return Number(v.stockActual) <= Number(v.stockMinimo)
}

function sortMovimientos(movs: MovimientoStockResponse[]) {
  return [...movs].sort((a, b) => {
    const da = new Date(a.fecha).getTime(); const db = new Date(b.fecha).getTime()
    if (!Number.isNaN(da) && !Number.isNaN(db) && da !== db) return db - da
    return b.id - a.id
  })
}

export function StockPage() {
  const [variantes, setVariantes] = useState<VarianteProductoResponse[]>([])
  const [movimientos, setMovimientos] = useState<MovimientoStockResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  const [stockFilter, setStockFilter] = useState<StockFilter>('todos')

  useEffect(() => {
    let active = true
    ;(async () => {
      try {
        setLoading(true)
        const [vars, movs] = await Promise.all([getVariantes(), getMovimientosStock()])
        if (active) { setVariantes(vars); setMovimientos(sortMovimientos(movs)); setError(null) }
      } catch (e) {
        if (active) setError(e instanceof Error ? e.message : 'No se pudo cargar el stock')
      } finally {
        if (active) setLoading(false)
      }
    })()
    return () => { active = false }
  }, [])

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase()
    return variantes.filter(v => {
      const matchQ = !q || v.productoNombre.toLowerCase().includes(q) || v.sku.toLowerCase().includes(q)
      const bajo = isStockBajo(v)
      const matchStock = stockFilter === 'todos' || (stockFilter === 'bajo' && bajo) || (stockFilter === 'normal' && !bajo)
      return matchQ && matchStock
    })
  }, [variantes, search, stockFilter])

  const bajos = useMemo(() => variantes.filter(isStockBajo).length, [variantes])
  const hasFilters = search.trim() !== '' || stockFilter !== 'todos'

  return (
    <>
      <Header title="Stock" subtitle="Consulta de stock actual por variante" />
      <main className="p-6 lg:p-8 space-y-6">
        {error && (
          <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">
            No se pudo cargar stock: {error}. Verificá el backend de pruebas en puerto 8081 (SIAM_TEST).
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div className="bg-white border border-[var(--firme-border)] rounded-2xl p-5">
            <p className="text-sm text-[var(--firme-muted)]">Variantes monitoreadas</p>
            <p className="mt-2 text-3xl font-semibold">{loading ? '...' : variantes.length}</p>
          </div>
          <div className="bg-white border border-[var(--firme-border)] rounded-2xl p-5">
            <p className="text-sm text-[var(--firme-muted)]">Stock bajo</p>
            <p className={`mt-2 text-3xl font-semibold ${bajos > 0 ? 'text-amber-700' : ''}`}>{loading ? '...' : bajos}</p>
            <p className="text-xs text-[var(--firme-muted)] mt-1">stockActual &lt;= stockMinimo</p>
          </div>
          <div className="bg-white border border-[var(--firme-border)] rounded-2xl p-5 flex items-center justify-between gap-3">
            <div>
              <p className="text-sm text-[var(--firme-muted)]">Ajuste de stock</p>
              <p className="text-xs text-[var(--firme-muted)] mt-1">Disponible en una próxima etapa</p>
            </div>
            <button type="button" disabled title="Disponible en una próxima etapa" className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-[var(--firme-primary)] text-white text-sm opacity-60 cursor-not-allowed">
              <SlidersHorizontal size={16} /> Ajustar
            </button>
          </div>
        </div>

        <Panel title="Stock por variante" subtitle="Datos reales desde /api/variantes">
          <div className="space-y-4">
            <div className="grid grid-cols-1 md:grid-cols-4 gap-3">
              <label className="relative md:col-span-2">
                <Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-[var(--firme-muted)]" />
                <input value={search} onChange={e => setSearch(e.target.value)} placeholder="Buscar por producto o SKU..."
                  className="w-full pl-9 pr-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20" />
              </label>
              <select value={stockFilter} onChange={e => setStockFilter(e.target.value as StockFilter)} className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20">
                <option value="todos">Todos los estados</option>
                <option value="normal">Stock normal</option>
                <option value="bajo">Stock bajo</option>
              </select>
              <div className="flex items-center">
                {hasFilters && (
                  <button type="button" onClick={() => { setSearch(''); setStockFilter('todos') }} className="inline-flex items-center gap-2 px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm text-[var(--firme-muted)] hover:text-[var(--firme-text)]">
                    <X size={16} /> Limpiar filtros
                  </button>
                )}
              </div>
            </div>

            <div className="text-xs text-[var(--firme-muted)]">{loading ? 'Cargando stock...' : `${filtered.length} variante(s)`}</div>

            {loading ? (
              <div className="py-10 text-sm text-[var(--firme-muted)]">Cargando stock...</div>
            ) : filtered.length === 0 ? (
              <EmptyState icon={Boxes} title={hasFilters ? 'Sin resultados' : 'Sin variantes'} description={hasFilters ? 'No hay variantes para los filtros seleccionados.' : 'No hay variantes registradas.'} />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                      <th className="py-2 pr-3 font-medium">Producto / SKU</th>
                      <th className="py-2 pr-3 font-medium">Talle / Color</th>
                      <th className="py-2 pr-3 font-medium">Stock actual</th>
                      <th className="py-2 pr-3 font-medium">Stock mínimo</th>
                      <th className="py-2 font-medium">Estado</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filtered.map(v => {
                      const bajo = isStockBajo(v)
                      return (
                        <tr key={v.id} className={`border-b border-[var(--firme-border)] last:border-0 ${bajo ? 'bg-amber-50/40' : ''}`}>
                          <td className="py-3 pr-3">
                            <div className="font-medium text-[var(--firme-text)]">{v.productoNombre}</div>
                            <div className="text-xs text-[var(--firme-muted)]">{v.sku}</div>
                          </td>
                          <td className="py-3 pr-3 text-[var(--firme-muted)]">{v.talleDescripcion} · {v.colorNombre}</td>
                          <td className="py-3 pr-3">
                            <span className={`text-base font-semibold ${bajo ? 'text-amber-700' : 'text-[var(--firme-text)]'}`}>{v.stockActual}</span>
                            <span className="text-xs text-[var(--firme-muted)] ml-1">unid.</span>
                          </td>
                          <td className="py-3 pr-3 text-[var(--firme-muted)]">{v.stockMinimo} unid.</td>
                          <td className="py-3">
                            {bajo ? (
                              <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-medium bg-amber-50 text-amber-700 border border-amber-200">
                                <AlertTriangle size={13} /> Stock bajo
                              </span>
                            ) : (
                              <span className="inline-flex items-center px-2.5 py-1 rounded-full text-xs font-medium bg-emerald-50 text-emerald-700 border border-emerald-200">Normal</span>
                            )}
                          </td>
                        </tr>
                      )
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </Panel>

        <Panel title="Historial de movimientos de stock" subtitle="Datos reales desde /api/movimientos-stock (color no disponible en DTO de movimiento)">
          {loading ? (
            <div className="text-sm text-[var(--firme-muted)]">Cargando movimientos...</div>
          ) : movimientos.length === 0 ? (
            <EmptyState icon={ArrowLeftRight} title="Sin movimientos" description="No hay movimientos de stock registrados." />
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead>
                  <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                    <th className="py-2 pr-3 font-medium">Fecha</th>
                    <th className="py-2 pr-3 font-medium">Producto</th>
                    <th className="py-2 pr-3 font-medium">Talle</th>
                    <th className="py-2 pr-3 font-medium">Color</th>
                    <th className="py-2 pr-3 font-medium">Tipo</th>
                    <th className="py-2 pr-3 font-medium">Cantidad</th>
                    <th className="py-2 font-medium">Observación</th>
                  </tr>
                </thead>
                <tbody>
                  {movimientos.slice(0, 20).map(m => (
                    <tr key={m.id} className="border-b border-[var(--firme-border)] last:border-0">
                      <td className="py-3 pr-3 whitespace-nowrap text-[var(--firme-muted)]">{formatDateTime(m.fecha)}</td>
                      <td className="py-3 pr-3 font-medium text-[var(--firme-text)]">{m.productoNombre}</td>
                      <td className="py-3 pr-3">{m.talle}</td>
                      <td className="py-3 pr-3 text-[var(--firme-muted)]">—</td>
                      <td className="py-3 pr-3"><StatusBadge value={m.tipo} /></td>
                      <td className="py-3 pr-3 font-medium">{m.cantidad}</td>
                      <td className="py-3 text-[var(--firme-muted)] max-w-[260px] truncate" title={m.observacion ?? ''}>{m.observacion || '-'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {movimientos.length > 20 && <p className="text-xs text-[var(--firme-muted)] mt-3">Mostrando 20 de {movimientos.length} movimientos.</p>}
            </div>
          )}
        </Panel>
      </main>
    </>
  )
}