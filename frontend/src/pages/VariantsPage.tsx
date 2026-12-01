import { useEffect, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { AlertCircle, CheckCircle2, Eye, Layers3, Pencil, Plus, Search, X } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { VariantFormModal } from '../components/VariantFormModal'
import { getProductos } from '../services/productService'
import { createVariante, getColores, getSegmentos, getTalles, getVariantes, updateVariante } from '../services/variantService'
import { formatCurrency } from '../utils/format'
import type { ColorResponse, ProductoResponse, SegmentoResponse, TalleResponse, VarianteProductoRequest, VarianteProductoResponse } from '../types'

type Notice = { type: 'success' | 'error'; text: string } | null

function stockBajo(v: VarianteProductoResponse): boolean {
  return Number(v.stockActual) <= Number(v.stockMinimo)
}

export function VariantsPage() {
  const [searchParams] = useSearchParams()
  const [variantes, setVariantes] = useState<VarianteProductoResponse[]>([])
  const [productos, setProductos] = useState<ProductoResponse[]>([])
  const [segmentos, setSegmentos] = useState<SegmentoResponse[]>([])
  const [talles, setTalles] = useState<TalleResponse[]>([])
  const [colores, setColores] = useState<ColorResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<Notice>(null)

  const [search, setSearch] = useState(() => searchParams.get('q') ?? '')

  useEffect(() => {
    const q = searchParams.get('q')
    if (q !== null) setSearch(q)
  }, [searchParams])
  const [productoFiltro, setProductoFiltro] = useState('')
  const [segmentoFiltro, setSegmentoFiltro] = useState('')
  const [talleFiltro, setTalleFiltro] = useState('')
  const [colorFiltro, setColorFiltro] = useState('')

  const [selected, setSelected] = useState<VarianteProductoResponse | null>(null)
  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState<VarianteProductoResponse | null>(null)
  const [saving, setSaving] = useState(false)
  const [saveError, setSaveError] = useState<string | null>(null)

  async function loadVariantes() {
    const data = await getVariantes()
    setVariantes(data)
    return data
  }

  useEffect(() => {
    let active = true
    ;(async () => {
      try {
        setLoading(true)
        const [vars, prods, segs, tals, cols] = await Promise.all([
          getVariantes(),
          getProductos(),
          getSegmentos(),
          getTalles(),
          getColores(),
        ])
        if (!active) return
        setVariantes(vars)
        setProductos(prods)
        setSegmentos(segs)
        setTalles(tals)
        setColores(cols)
        setError(null)
      } catch (e) {
        if (active) setError(e instanceof Error ? e.message : 'No se pudieron cargar las variantes')
      } finally {
        if (active) setLoading(false)
      }
    })()
    return () => { active = false }
  }, [])

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase()
    return variantes.filter(v => {
      const matchQ = !q || [v.productoNombre, v.sku, v.talleDescripcion, v.colorNombre, v.segmentoNombre].some(x => (x ?? '').toLowerCase().includes(q))
      const matchProd = !productoFiltro || String(v.productoId) === productoFiltro
      const matchSeg = !segmentoFiltro || String(v.segmentoId) === segmentoFiltro
      const matchTalle = !talleFiltro || String(v.talleId) === talleFiltro
      const matchColor = !colorFiltro || String(v.colorId) === colorFiltro
      return matchQ && matchProd && matchSeg && matchTalle && matchColor
    })
  }, [variantes, search, productoFiltro, segmentoFiltro, talleFiltro, colorFiltro])

  const hasFilters = !!(search.trim() || productoFiltro || segmentoFiltro || talleFiltro || colorFiltro)
  const clearFilters = () => { setSearch(''); setProductoFiltro(''); setSegmentoFiltro(''); setTalleFiltro(''); setColorFiltro('') }

  function openCreate() {
    setEditing(null)
    setSaveError(null)
    setNotice(null)
    setModalOpen(true)
  }

  function openEdit(v: VarianteProductoResponse) {
    setEditing(v)
    setSaveError(null)
    setNotice(null)
    setModalOpen(true)
  }

  async function handleSave(request: VarianteProductoRequest) {
    try {
      setSaving(true)
      setSaveError(null)
      if (editing) {
        const updated = await updateVariante(editing.id, request)
        await loadVariantes()
        setSelected(prev => prev?.id === updated.id ? updated : prev)
        setNotice({ type: 'success', text: `Variante actualizada: ${updated.sku}` })
      } else {
        const created = await createVariante(request)
        await loadVariantes()
        setNotice({ type: 'success', text: `Variante creada: ${created.sku} (ID ${created.id})` })
      }
      setModalOpen(false)
      setEditing(null)
    } catch (e) {
      setSaveError(e instanceof Error ? e.message : 'No se pudo guardar la variante')
    } finally {
      setSaving(false)
    }
  }

  return (
    <>
      <Header title="Variantes" subtitle="Gestión de variantes de productos por segmento, talle y color" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && (
          <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">
            No se pudo cargar el módulo de variantes: {error}
          </div>
        )}
        {notice && (
          <div className={`rounded-xl border px-4 py-3 text-sm flex items-start gap-2 ${notice.type === 'success' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-red-50 border-red-200 text-red-700'}`}>
            {notice.type === 'success' ? <CheckCircle2 size={16} className="mt-0.5 shrink-0" /> : <AlertCircle size={16} className="mt-0.5 shrink-0" />}
            <span>{notice.text}</span>
          </div>
        )}

        <Panel
          title="Listado de variantes"
          subtitle="Datos reales desde /api/variantes"
          action={
            <button type="button" onClick={openCreate} className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium hover:opacity-95">
              <Plus size={16} /> Nueva variante
            </button>
          }
        >
          <div className="space-y-4">
            <div className="grid grid-cols-1 md:grid-cols-6 gap-3">
              <label className="relative md:col-span-2">
                <Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-[var(--firme-muted)]" />
                <input value={search} onChange={e => setSearch(e.target.value)} placeholder="Buscar por producto, SKU, talle, color..."
                  className="w-full pl-9 pr-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20" />
              </label>
              <select value={productoFiltro} onChange={e => setProductoFiltro(e.target.value)} className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm">
                <option value="">Todos los productos</option>
                {productos.map(p => <option key={p.id} value={String(p.id)}>{p.nombre}</option>)}
              </select>
              <select value={segmentoFiltro} onChange={e => setSegmentoFiltro(e.target.value)} className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm">
                <option value="">Todos los segmentos</option>
                {segmentos.map(s => <option key={s.id} value={String(s.id)}>{s.nombre}</option>)}
              </select>
              <select value={talleFiltro} onChange={e => setTalleFiltro(e.target.value)} className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm">
                <option value="">Todos los talles</option>
                {talles.map(t => <option key={t.id} value={String(t.id)}>{t.descripcion}</option>)}
              </select>
              <div className="flex gap-2">
                <select value={colorFiltro} onChange={e => setColorFiltro(e.target.value)} className="flex-1 px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm">
                  <option value="">Todos los colores</option>
                  {colores.map(c => <option key={c.id} value={String(c.id)}>{c.nombre}</option>)}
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
                      <th className="py-2 pr-3 font-medium">Segmento</th>
                      <th className="py-2 pr-3 font-medium">Talle</th>
                      <th className="py-2 pr-3 font-medium">Color</th>
                      <th className="py-2 pr-3 font-medium">Precio</th>
                      <th className="py-2 pr-3 font-medium">Stock</th>
                      <th className="py-2 font-medium text-right">Acciones</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filtered.map(v => (
                      <tr key={v.id} className="border-b border-[var(--firme-border)] last:border-0 hover:bg-[var(--firme-surface-alt)]/40">
                        <td className="py-3 pr-3 font-medium text-[var(--firme-text)]">{v.productoNombre}</td>
                        <td className="py-3 pr-3 text-[var(--firme-muted)]">{v.sku}</td>
                        <td className="py-3 pr-3">{v.segmentoNombre}</td>
                        <td className="py-3 pr-3">{v.talleDescripcion}</td>
                        <td className="py-3 pr-3">{v.colorNombre}</td>
                        <td className="py-3 pr-3">{formatCurrency(v.precioVenta)}</td>
                        <td className="py-3 pr-3">
                          <span className={stockBajo(v) ? 'text-amber-700 font-semibold' : 'font-medium'}>{v.stockActual}</span>
                          <span className="text-xs text-[var(--firme-muted)]"> / min {v.stockMinimo}</span>
                        </td>
                        <td className="py-3 text-right">
                          <div className="inline-flex gap-2">
                            <button type="button" onClick={() => setSelected(v)} className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[var(--firme-border)] hover:bg-white"><Eye size={15} /> Ver</button>
                            <button type="button" onClick={() => openEdit(v)} className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[var(--firme-border)] hover:bg-white"><Pencil size={15} /> Editar</button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </Panel>

        <VariantFormModal
          open={modalOpen}
          onClose={() => { if (!saving) { setModalOpen(false); setEditing(null); setSaveError(null) } }}
          onSubmit={handleSave}
          saving={saving}
          error={saveError}
          productos={productos}
          segmentos={segmentos}
          talles={talles}
          colores={colores}
          editing={editing}
        />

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
                <div><p className="text-[var(--firme-muted)]">Producto</p><p className="font-medium">{selected.productoNombre} (ID {selected.productoId})</p></div>
                <div><p className="text-[var(--firme-muted)]">Segmento</p><p className="font-medium">{selected.segmentoNombre}</p></div>
                <div><p className="text-[var(--firme-muted)]">Talle</p><p className="font-medium">{selected.talleDescripcion}</p></div>
                <div><p className="text-[var(--firme-muted)]">Color</p><p className="font-medium">{selected.colorNombre}</p></div>
                <div><p className="text-[var(--firme-muted)]">SKU</p><p className="font-medium">{selected.sku}</p></div>
                <div><p className="text-[var(--firme-muted)]">Precio venta</p><p className="font-medium">{formatCurrency(selected.precioVenta)}</p></div>
                <div><p className="text-[var(--firme-muted)]">Stock actual / mínimo</p>
                  <p className={`font-medium ${stockBajo(selected) ? 'text-amber-700' : ''}`}>{selected.stockActual} / {selected.stockMinimo} {stockBajo(selected) ? '(bajo)' : '(normal)'}</p>
                </div>
                <div className="col-span-2 pt-2">
                  <button type="button" onClick={() => { setSelected(null); openEdit(selected) }} className="inline-flex items-center gap-2 px-4 py-2 rounded-lg border border-[var(--firme-border)] text-sm font-medium hover:bg-[var(--firme-bg-soft)]">
                    <Pencil size={15} /> Editar variante
                  </button>
                </div>
              </div>
            </div>
          </div>
        )}
      </main>
    </>
  )
}
