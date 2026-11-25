import { useEffect, useMemo, useState } from 'react'
import { Layers3, Search, X, Eye, Filter } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { getVariantes } from '../services/variantService'
import { formatCurrency } from '../utils/format'
import type { VarianteProductoResponse } from '../types'

function stockBajo(v: VarianteProductoResponse): boolean {
  return Number(v.stockActual) <= Number(v.stockMinimo)
}

export function VariantsPage() {
  const [variantes, setVariantes] = useState<VarianteProductoResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  const [talle, setTalle] = useState('')
  const [color, setColor] = useState('')
  const [selected, setSelected] = useState<VarianteProductoResponse | null>(null)

  useEffect(() => {
    let active = true
    ;(async () => {
      try {
        setLoading(true)
        const data = await getVariantes()
        if (active) { setVariantes(data); setError(null) }
      } catch (e) {
        if (active) setError(e instanceof Error ? e.message : 'No se pudieron cargar las variantes')
      } finally {
        if (active) setLoading(false)
      }
    })()
    return () => { active = false }
  }, [])

  const talles = useMemo(() => Array.from(new Set(variantes.map(v => v.talleDescripcion).filter(Boolean))).sort(), [variantes])
  const colores = useMemo(() => Array.from(new Set(variantes.map(v => v.colorNombre).filter(Boolean))).sort(), [variantes])

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase()
    return variantes.filter(v => {
      const matchQ = !q || v.productoNombre.toLowerCase().includes(q) || v.sku.toLowerCase().includes(q)
      const matchTalle = !talle || v.talleDescripcion === talle
      const matchColor = !color || v.colorNombre === color
      return matchQ && matchTalle && matchColor
    })
  }, [variantes, search, talle, color])

  const hasFilters = search.trim() !== '' || talle !== '' || color !== ''
  const clearFilters = () => { setSearch(''); setTalle(''); setColor('') }

  return (
    <>
      <Header title="Variantes" subtitle="Variantes de productos por talle y color" />
      <main className="p-6 lg:p-8 space-y-6">
        {error && (
          <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">
            No se pudieron cargar las variantes: {error}. Verificá el backend de pruebas en puerto 8081 (SIAM_TEST).
          </div>
        )}

        <Panel title="Listado de variantes" subtitle="Datos reales desde /api/variantes">
          <div className="space-y-4">
            <div className="grid grid-cols-1 md:grid-cols-4 gap-3">
              <label className="relative md:col-span-2">
                <Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-[var(--firme-muted)]" />
                <input value={search} onChange={e => setSearch(e.target.value)} placeholder="Buscar por producto o SKU..."
                  className="w-full pl-9 pr-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20 focus:border-[var(--firme-primary)]" />
              </label>
              <label className="relative">
                <Filter size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-[var(--firme-muted)]" />
                <select value={talle} onChange={e => setTalle(e.target.value)} className="w-full pl-9 pr-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20">
                  <option value="">Todos los talles</option>
                  {talles.map(t => <option key={t} value={t}>{t}</option>)}
                </select>
              </label>
              <div className="flex gap-2">
                <select value={color} onChange={e => setColor(e.target.value)} className="flex-1 px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20">
                  <option value="">Todos los colores</option>
                  {colores.map(c => <option key={c} value={c}>{c}</option>)}
                </select>
                {hasFilters && (
                  <button type="button" onClick={clearFilters} title="Limpiar filtros" className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-[var(--firme-muted)] hover:text-[var(--firme-text)] hover:bg-[var(--firme-surface-alt)]">
                    <X size={16} />
                  </button>
                )}
              </div>
            </div>

            <div className="text-xs text-[var(--firme-muted)]">{loading ? 'Cargando variantes...' : `${filtered.length} variante(s) encontrada(s)`}</div>

            {loading ? (
              <div className="py-10 text-sm text-[var(--firme-muted)]">Cargando variantes...</div>
            ) : filtered.length === 0 ? (
              <EmptyState icon={Layers3} title={hasFilters ? 'Sin resultados' : 'Sin variantes'} description={hasFilters ? 'No hay variantes que coincidan con los filtros. Probá limpiar filtros.' : 'No hay variantes registradas en el sistema.'} />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                      <th className="py-2 pr-3 font-medium">Producto</th>
                      <th className="py-2 pr-3 font-medium">SKU</th>
                      <th className="py-2 pr-3 font-medium">Talle</th>
                      <th className="py-2 pr-3 font-medium">Color</th>
                      <th className="py-2 pr-3 font-medium">Precio venta</th>
                      <th className="py-2 pr-3 font-medium">Stock</th>
                      <th className="py-2 font-medium text-right">Acción</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filtered.map(v => (
                      <tr key={v.id} className="border-b border-[var(--firme-border)] last:border-0 hover:bg-[var(--firme-surface-alt)]/40">
                        <td className="py-3 pr-3 font-medium text-[var(--firme-text)]">{v.productoNombre}</td>
                        <td className="py-3 pr-3 text-[var(--firme-muted)]">{v.sku}</td>
                        <td className="py-3 pr-3">{v.talleDescripcion}</td>
                        <td className="py-3 pr-3">{v.colorNombre}</td>
                        <td className="py-3 pr-3">{formatCurrency(v.precioVenta)}</td>
                        <td className="py-3 pr-3">
                          <span className={stockBajo(v) ? 'text-amber-700 font-semibold' : 'font-medium'}>{v.stockActual}</span>
                          <span className="text-xs text-[var(--firme-muted)]"> / min {v.stockMinimo}</span>
                        </td>
                        <td className="py-3 text-right">
                          <button type="button" onClick={() => setSelected(v)} className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[var(--firme-border)] hover:bg-white">
                            <Eye size={15} /> Detalle
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </Panel>

        {selected && (
          <div className="fixed inset-0 z-50 flex justify-end bg-black/30" onClick={() => setSelected(null)}>
            <div className="w-full max-w-xl bg-white h-full shadow-2xl border-l border-[var(--firme-border)] overflow-y-auto" onClick={e => e.stopPropagation()}>
              <div className="px-6 py-5 border-b border-[var(--firme-border)] flex items-start justify-between gap-4 sticky top-0 bg-white z-10">
                <div>
                  <p className="text-xs text-[var(--firme-muted)]">Detalle de variante</p>
                  <h2 className="text-lg font-semibold text-[var(--firme-text)]">{selected.productoNombre}</h2>
                  <p className="text-sm text-[var(--firme-muted)]">{selected.sku}</p>
                </div>
                <button type="button" onClick={() => setSelected(null)} className="h-9 w-9 rounded-lg border border-[var(--firme-border)] flex items-center justify-center text-[var(--firme-muted)] hover:text-[var(--firme-text)]"><X size={18} /></button>
              </div>
              <div className="p-6 grid grid-cols-2 gap-4 text-sm">
                <div><p className="text-[var(--firme-muted)]">ID variante</p><p className="font-medium">{selected.id}</p></div>
                <div><p className="text-[var(--firme-muted)]">Producto ID</p><p className="font-medium">{selected.productoId}</p></div>
                <div><p className="text-[var(--firme-muted)]">Segmento</p><p className="font-medium">{selected.segmentoNombre}</p></div>
                <div><p className="text-[var(--firme-muted)]">SKU</p><p className="font-medium">{selected.sku}</p></div>
                <div><p className="text-[var(--firme-muted)]">Talle</p><p className="font-medium">{selected.talleDescripcion}</p></div>
                <div><p className="text-[var(--firme-muted)]">Color</p><p className="font-medium">{selected.colorNombre}</p></div>
                <div><p className="text-[var(--firme-muted)]">Precio venta</p><p className="font-medium">{formatCurrency(selected.precioVenta)}</p></div>
                <div><p className="text-[var(--firme-muted)]">Stock actual / mínimo</p>
                  <p className={`font-medium ${stockBajo(selected) ? 'text-amber-700' : ''}`}>{selected.stockActual} / {selected.stockMinimo} {stockBajo(selected) ? '(bajo)' : '(normal)'}</p>
                </div>
              </div>
            </div>
          </div>
        )}
      </main>
    </>
  )
}