import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { AlertCircle, CheckCircle2, Eye, Filter, Package, Plus, Search, X } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { StatusBadge } from '../components/ui/StatusBadge'
import { VariantFormModal } from '../components/VariantFormModal'
import { createProducto, getCategorias, getMarcas, getProductos, getVariantesByProducto } from '../services/productService'
import { createVariante, getColores, getSegmentos, getTalles } from '../services/variantService'
import { formatCurrency } from '../utils/format'
import type { CategoriaResponse, ColorResponse, MarcaResponse, ProductoResponse, SegmentoResponse, TalleResponse, VarianteProductoRequest, VarianteProductoResponse } from '../types'

type Notice = { type: 'success' | 'error'; text: string } | null

function isActive(value: number | boolean): boolean {
  return value === true || value === 1
}

export function ProductsPage() {
  const [searchParams] = useSearchParams()
  const [productos, setProductos] = useState<ProductoResponse[]>([])
  const [categorias, setCategorias] = useState<CategoriaResponse[]>([])
  const [marcas, setMarcas] = useState<MarcaResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<Notice>(null)

  const [search, setSearch] = useState(() => searchParams.get('q') ?? '')
  const [categoriaId, setCategoriaId] = useState('')
  const [marcaId, setMarcaId] = useState('')

  useEffect(() => {
    const q = searchParams.get('q')
    if (q !== null) setSearch(q)
  }, [searchParams])

  const [selected, setSelected] = useState<ProductoResponse | null>(null)
  const [variantes, setVariantes] = useState<VarianteProductoResponse[]>([])
  const [loadingVariantes, setLoadingVariantes] = useState(false)
  const [variantesError, setVariantesError] = useState<string | null>(null)

  const [createOpen, setCreateOpen] = useState(false)
  const [creating, setCreating] = useState(false)
  const [createError, setCreateError] = useState<string | null>(null)
  const [nombre, setNombre] = useState('')
  const [descripcion, setDescripcion] = useState('')
  const [createCategoriaId, setCreateCategoriaId] = useState('')
  const [createMarcaId, setCreateMarcaId] = useState('')
  const [precioBase, setPrecioBase] = useState('')
  const [activo, setActivo] = useState(true)

  const [segmentos, setSegmentos] = useState<SegmentoResponse[]>([])
  const [talles, setTalles] = useState<TalleResponse[]>([])
  const [colores, setColores] = useState<ColorResponse[]>([])
  const [variantModalOpen, setVariantModalOpen] = useState(false)
  const [savingVariant, setSavingVariant] = useState(false)
  const [variantSaveError, setVariantSaveError] = useState<string | null>(null)

  async function loadProductos() {
    const data = await getProductos()
    setProductos(data)
    return data
  }

  useEffect(() => {
    let active = true
    ;(async () => {
      try {
        setLoading(true)
        const [prods, cats, marcasRes, segs, tals, cols] = await Promise.all([
          getProductos(),
          getCategorias(),
          getMarcas(),
          getSegmentos(),
          getTalles(),
          getColores(),
        ])
        if (!active) return
        setProductos(prods)
        setCategorias(cats)
        setMarcas(marcasRes)
        setSegmentos(segs)
        setTalles(tals)
        setColores(cols)
        setError(null)
      } catch (e) {
        if (active) setError(e instanceof Error ? e.message : 'No se pudieron cargar los productos')
      } finally {
        if (active) setLoading(false)
      }
    })()
    return () => { active = false }
  }, [])

  useEffect(() => {
    if (!selected) {
      setVariantes([])
      setVariantesError(null)
      return
    }
    let active = true
    ;(async () => {
      try {
        setLoadingVariantes(true)
        const data = await getVariantesByProducto(selected.id)
        if (active) {
          setVariantes(data)
          setVariantesError(null)
        }
      } catch (e) {
        if (active) setVariantesError(e instanceof Error ? e.message : 'No se pudieron cargar las variantes')
      } finally {
        if (active) setLoadingVariantes(false)
      }
    })()
    return () => { active = false }
  }, [selected])

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase()
    return productos.filter((p) => {
      const matchName = !q || p.nombre.toLowerCase().includes(q) || (p.descripcion ?? '').toLowerCase().includes(q)
      const matchCat = !categoriaId || String(p.categoriaId ?? '') === categoriaId
      const matchMarca = !marcaId || String(p.marcaId ?? '') === marcaId
      return matchName && matchCat && matchMarca
    })
  }, [productos, search, categoriaId, marcaId])

  const hasFilters = search.trim() !== '' || categoriaId !== '' || marcaId !== ''

  const clearFilters = () => {
    setSearch('')
    setCategoriaId('')
    setMarcaId('')
  }

  function resetCreateForm() {
    setNombre('')
    setDescripcion('')
    setCreateCategoriaId('')
    setCreateMarcaId('')
    setPrecioBase('')
    setActivo(true)
    setCreateError(null)
  }

  function openCreate() {
    resetCreateForm()
    setNotice(null)
    setCreateOpen(true)
  }

  function closeCreate() {
    if (creating) return
    setCreateOpen(false)
    setCreateError(null)
  }

  async function onCreate(e: FormEvent) {
    e.preventDefault()
    if (creating) return
    setCreateError(null)
    setNotice(null)

    const nombreNormalizado = nombre.trim()
    const descripcionNormalizada = descripcion.trim()
    const precioNormalizado = precioBase.trim().replace(',', '.')

    if (!nombreNormalizado) {
      setCreateError('El nombre es obligatorio.')
      return
    }
    if (nombreNormalizado.length > 100) {
      setCreateError('El nombre no puede superar los 100 caracteres.')
      return
    }
    if (descripcionNormalizada.length > 500) {
      setCreateError('La descripción no puede superar los 500 caracteres.')
      return
    }
    if (!createCategoriaId) {
      setCreateError('La categoría es obligatoria.')
      return
    }
    if (!createMarcaId) {
      setCreateError('La marca es obligatoria.')
      return
    }
    if (!precioNormalizado) {
      setCreateError('El precio base es obligatorio.')
      return
    }
    const precio = Number(precioNormalizado)
    if (!Number.isFinite(precio) || precio < 0) {
      setCreateError('El precio base debe ser un número mayor o igual a 0.')
      return
    }

    try {
      setCreating(true)
      const creado = await createProducto({
        nombre: nombreNormalizado,
        descripcion: descripcionNormalizada || null,
        categoriaId: Number(createCategoriaId),
        marcaId: Number(createMarcaId),
        precioBase: precio,
        activo,
      })
      await loadProductos()
      setCreateOpen(false)
      resetCreateForm()
      setNotice({ type: 'success', text: `Producto creado correctamente: ${creado.nombre} (ID ${creado.id}).` })
    } catch (e) {
      const message = e instanceof Error ? e.message : 'No se pudo crear el producto.'
      setCreateError(message)
    } finally {
      setCreating(false)
    }
  }

  async function handleCreateVariant(request: VarianteProductoRequest) {
    try {
      setSavingVariant(true)
      setVariantSaveError(null)
      const created = await createVariante(request)
      if (selected) {
        const vars = await getVariantesByProducto(selected.id)
        setVariantes(vars)
      }
      setVariantModalOpen(false)
      setNotice({ type: 'success', text: `Variante creada: ${created.sku} (ID ${created.id}).` })
    } catch (e) {
      setVariantSaveError(e instanceof Error ? e.message : 'No se pudo crear la variante.')
    } finally {
      setSavingVariant(false)
    }
  }

  return (
    <>
      <Header title="Productos" subtitle="Administración del catálogo de productos Firme38" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && (
          <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">
            No se pudo cargar el módulo de productos: {error}
          </div>
        )}

        {notice && (
          <div className={`rounded-xl border px-4 py-3 text-sm flex items-start gap-2 ${notice.type === 'success' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-red-50 border-red-200 text-red-700'}`}>
            {notice.type === 'success' ? <CheckCircle2 size={16} className="mt-0.5 shrink-0" /> : <AlertCircle size={16} className="mt-0.5 shrink-0" />}
            <span>{notice.text}</span>
          </div>
        )}

        <Panel
          title="Catálogo de productos"
          subtitle="Datos reales desde /productos, /categorias y /api/marcas"
          action={
            <button
              type="button"
              onClick={openCreate}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium hover:opacity-95"
            >
              <Plus size={16} />
              Nuevo producto
            </button>
          }
        >
          <div className="space-y-4">
            <div className="grid grid-cols-1 md:grid-cols-4 gap-3">
              <label className="relative md:col-span-2">
                <Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-[var(--firme-muted)]" />
                <input
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder="Buscar por nombre..."
                  className="w-full pl-9 pr-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20 focus:border-[var(--firme-primary)]"
                />
              </label>

              <label className="relative">
                <Filter size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-[var(--firme-muted)]" />
                <select
                  value={categoriaId}
                  onChange={(e) => setCategoriaId(e.target.value)}
                  className="w-full pl-9 pr-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20"
                >
                  <option value="">Todas las categorías</option>
                  {categorias.map((c) => <option key={c.id} value={String(c.id)}>{c.nombre}{Number(c.activo) === 1 ? '' : ' (Inactiva)'}</option>)}
                </select>
              </label>

              <div className="flex gap-2">
                <select
                  value={marcaId}
                  onChange={(e) => setMarcaId(e.target.value)}
                  className="flex-1 px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20"
                >
                  <option value="">Todas las marcas</option>
                  {marcas.map((m) => <option key={m.id} value={String(m.id)}>{m.nombre}{Number(m.activo) === 1 ? '' : ' (Inactiva)'}</option>)}
                </select>
                {hasFilters && (
                  <button
                    type="button"
                    onClick={clearFilters}
                    className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm text-[var(--firme-muted)] hover:text-[var(--firme-text)] hover:bg-[var(--firme-surface-alt)]"
                    title="Limpiar filtros"
                  >
                    <X size={16} />
                  </button>
                )}
              </div>
            </div>

            <div className="text-xs text-[var(--firme-muted)]">
              {loading ? 'Cargando productos...' : `${filtered.length} producto(s) encontrado(s)`}
            </div>

            {loading ? (
              <div className="py-10 text-sm text-[var(--firme-muted)]">Cargando catálogo...</div>
            ) : filtered.length === 0 ? (
              <EmptyState
                icon={Package}
                title={hasFilters ? 'Sin resultados' : 'Sin productos'}
                description={hasFilters
                  ? 'No hay productos que coincidan con la búsqueda o filtros seleccionados. Probá limpiar filtros.'
                  : 'No hay productos registrados en el sistema.'}
              />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                      <th className="py-2 pr-3 font-medium">Producto</th>
                      <th className="py-2 pr-3 font-medium">Categoría</th>
                      <th className="py-2 pr-3 font-medium">Marca</th>
                      <th className="py-2 pr-3 font-medium">Estado</th>
                      <th className="py-2 font-medium text-right">Acción</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filtered.map((p) => (
                      <tr key={p.id} className="border-b border-[var(--firme-border)] last:border-0 hover:bg-[var(--firme-surface-alt)]/40">
                        <td className="py-3 pr-3">
                          <div className="font-medium text-[var(--firme-text)]">{p.nombre}</div>
                          <div className="text-xs text-[var(--firme-muted)] max-w-[360px] truncate" title={p.descripcion ?? ''}>{p.descripcion || 'Sin descripción'}</div>
                        </td>
                        <td className="py-3 pr-3 text-[var(--firme-muted)]">{p.categoriaNombre || '-'}</td>
                        <td className="py-3 pr-3 text-[var(--firme-muted)]">{p.marcaNombre || '-'}</td>
                        <td className="py-3 pr-3">
                          <StatusBadge value={isActive(p.activo) ? 'RECIBIDA' : 'ANULADA'} />
                          <span className="sr-only">{isActive(p.activo) ? 'Activo' : 'Inactivo'}</span>
                        </td>
                        <td className="py-3 text-right">
                          <button
                            type="button"
                            onClick={() => setSelected(p)}
                            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[var(--firme-border)] text-[var(--firme-text)] hover:bg-white"
                          >
                            <Eye size={15} /> Ver detalle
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

        {createOpen && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/35" onClick={closeCreate}>
            <div className="w-full max-w-2xl bg-white rounded-2xl border border-[var(--firme-border)] shadow-xl max-h-[90vh] overflow-hidden" onClick={(e) => e.stopPropagation()}>
              <div className="px-5 py-4 border-b border-[var(--firme-border)] flex items-start justify-between gap-4">
                <div>
                  <h3 className="text-lg font-semibold text-[var(--firme-text)]">Nuevo producto</h3>
                  <p className="text-sm text-[var(--firme-muted)]">Completá los datos para dar de alta un producto.</p>
                </div>
                <button type="button" onClick={closeCreate} disabled={creating} className="p-2 rounded-lg hover:bg-[var(--firme-bg-soft)] text-[var(--firme-muted)] disabled:opacity-50">
                  <X size={18} />
                </button>
              </div>
              <form className="p-5 overflow-auto max-h-[calc(90vh-140px)] space-y-4" onSubmit={onCreate}>
                {createError && (
                  <div className="rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-red-700 flex items-start gap-2">
                    <AlertCircle size={16} className="mt-0.5 shrink-0" />
                    <span>{createError}</span>
                  </div>
                )}
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <label className="sm:col-span-2 text-sm">
                    <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Nombre <span className="text-red-500">*</span></span>
                    <input
                      value={nombre}
                      onChange={(e) => setNombre(e.target.value)}
                      maxLength={100}
                      required
                      placeholder="Ej: Remera Oversize"
                      className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm outline-none focus:ring-2 focus:ring-[var(--firme-primary-soft)]"
                    />
                  </label>
                  <label className="sm:col-span-2 text-sm">
                    <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Descripción</span>
                    <textarea
                      value={descripcion}
                      onChange={(e) => setDescripcion(e.target.value)}
                      maxLength={500}
                      rows={3}
                      placeholder="Descripción opcional del producto"
                      className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm outline-none focus:ring-2 focus:ring-[var(--firme-primary-soft)] resize-y"
                    />
                  </label>
                  <label className="text-sm">
                    <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Categoría <span className="text-red-500">*</span></span>
                    <select
                      value={createCategoriaId}
                      onChange={(e) => setCreateCategoriaId(e.target.value)}
                      required
                      className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm outline-none focus:ring-2 focus:ring-[var(--firme-primary-soft)]"
                    >
                      <option value="">Seleccionar categoría</option>
                      {categorias.filter(c => Number(c.activo) === 1).map((c) => <option key={c.id} value={String(c.id)}>{c.nombre}</option>)}
                    </select>
                  </label>
                  <label className="text-sm">
                    <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Marca <span className="text-red-500">*</span></span>
                    <select
                      value={createMarcaId}
                      onChange={(e) => setCreateMarcaId(e.target.value)}
                      required
                      className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm outline-none focus:ring-2 focus:ring-[var(--firme-primary-soft)]"
                    >
                      <option value="">Seleccionar marca</option>
                      {marcas.filter(m => Number(m.activo) === 1).map((m) => <option key={m.id} value={String(m.id)}>{m.nombre}</option>)}
                    </select>
                  </label>
                  <label className="text-sm">
                    <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Precio base <span className="text-red-500">*</span></span>
                    <input
                      type="number"
                      min="0"
                      step="0.01"
                      inputMode="decimal"
                      value={precioBase}
                      onChange={(e) => setPrecioBase(e.target.value)}
                      required
                      placeholder="0.00"
                      className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm outline-none focus:ring-2 focus:ring-[var(--firme-primary-soft)]"
                    />
                  </label>
                  <label className="text-sm flex items-center gap-3 sm:mt-7">
                    <input
                      type="checkbox"
                      checked={activo}
                      onChange={(e) => setActivo(e.target.checked)}
                      className="h-4 w-4 rounded border-[var(--firme-border)]"
                    />
                    <span className="font-medium text-[var(--firme-text)]">Producto activo</span>
                  </label>
                </div>
                <div className="flex flex-col-reverse sm:flex-row justify-end gap-2 pt-2 border-t border-[var(--firme-border)]">
                  <button type="button" onClick={closeCreate} disabled={creating} className="px-4 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm font-medium hover:bg-[var(--firme-bg-soft)] disabled:opacity-50">
                    Cancelar
                  </button>
                  <button type="submit" disabled={creating} className="inline-flex items-center justify-center px-4 py-2.5 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium hover:opacity-95 disabled:opacity-60">
                    {creating ? 'Guardando...' : 'Crear producto'}
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}

        <VariantFormModal
          open={variantModalOpen && !!selected}
          onClose={() => { if (!savingVariant) { setVariantModalOpen(false); setVariantSaveError(null) } }}
          onSubmit={handleCreateVariant}
          saving={savingVariant}
          error={variantSaveError}
          productos={productos}
          segmentos={segmentos}
          talles={talles}
          colores={colores}
          initialProductoId={selected?.id ?? null}
        />

        {selected && (
          <div className="fixed inset-0 z-50 flex justify-end bg-black/30" onClick={() => setSelected(null)}>
            <div className="w-full max-w-2xl bg-white h-full shadow-2xl border-l border-[var(--firme-border)] overflow-y-auto" onClick={(e) => e.stopPropagation()}>
              <div className="px-6 py-5 border-b border-[var(--firme-border)] flex items-start justify-between gap-4 sticky top-0 bg-white z-10">
                <div>
                  <p className="text-xs text-[var(--firme-muted)]">Detalle de producto</p>
                  <h2 className="text-lg font-semibold text-[var(--firme-text)]">{selected.nombre}</h2>
                </div>
                <button type="button" onClick={() => setSelected(null)} className="h-9 w-9 rounded-lg border border-[var(--firme-border)] flex items-center justify-center text-[var(--firme-muted)] hover:text-[var(--firme-text)]">
                  <X size={18} />
                </button>
              </div>

              <div className="p-6 space-y-6">
                <div className="grid grid-cols-2 gap-4 text-sm">
                  <div><p className="text-[var(--firme-muted)]">ID</p><p className="font-medium">{selected.id}</p></div>
                  <div><p className="text-[var(--firme-muted)]">Estado</p><p><StatusBadge value={isActive(selected.activo) ? 'RECIBIDA' : 'ANULADA'} /> <span className="ml-1">{isActive(selected.activo) ? 'Activo' : 'Inactivo'}</span></p></div>
                  <div><p className="text-[var(--firme-muted)]">Categoría</p><p className="font-medium">{selected.categoriaNombre || '-'}{(() => { const cat = categorias.find(c => c.id === selected.categoriaId); return cat && Number(cat.activo) !== 1 ? <span className="ml-2 inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-medium bg-gray-100 text-gray-600 border border-gray-200">Categoría inactiva</span> : null })()}</p></div>
                  <div><p className="text-[var(--firme-muted)]">Marca</p><p className="font-medium">{selected.marcaNombre || '-'}{(() => { const m = marcas.find(x => x.id === selected.marcaId); return m && Number(m.activo) !== 1 ? <span className="ml-2 inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-medium bg-gray-100 text-gray-600 border border-gray-200">Marca inactiva</span> : null })()}</p></div>
                  <div className="col-span-2"><p className="text-[var(--firme-muted)]">Descripción</p><p className="font-medium">{selected.descripcion || 'Sin descripción'}</p></div>
                  <div className="col-span-2"><p className="text-[var(--firme-muted)]">Precio base</p><p className="font-medium">{selected.precioBase != null ? formatCurrency(Number(selected.precioBase)) : 'No disponible'}</p></div>
                </div>

                <div>
                  <div className="flex items-center justify-between mb-3 gap-3">
                    <div>
                      <h3 className="text-sm font-semibold text-[var(--firme-text)]">Variantes asociadas</h3>
                      <span className="text-xs text-[var(--firme-muted)]">/api/variantes/producto/{selected.id}</span>
                    </div>
                    <button
                      type="button"
                      onClick={() => { setVariantSaveError(null); setVariantModalOpen(true) }}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[var(--firme-primary)] text-white text-xs font-medium hover:opacity-95"
                    >
                      <Plus size={14} /> Agregar variante
                    </button>
                  </div>
                  {loadingVariantes ? (
                    <div className="text-sm text-[var(--firme-muted)]">Cargando variantes...</div>
                  ) : variantesError ? (
                    <div className="rounded-lg border border-red-200 bg-red-50 text-red-700 px-3 py-2 text-sm">{variantesError}</div>
                  ) : variantes.length === 0 ? (
                    <EmptyState icon={Package} title="Sin variantes" description="Este producto no tiene variantes registradas." />
                  ) : (
                    <div className="overflow-x-auto border border-[var(--firme-border)] rounded-xl">
                      <table className="w-full text-sm">
                        <thead>
                          <tr className="text-left text-[var(--firme-muted)] bg-[var(--firme-surface-alt)]/50 border-b border-[var(--firme-border)]">
                            <th className="py-2 px-3 font-medium">SKU</th>
                            <th className="py-2 px-3 font-medium">Talle</th>
                            <th className="py-2 px-3 font-medium">Color</th>
                            <th className="py-2 px-3 font-medium">Precio</th>
                            <th className="py-2 px-3 font-medium">Stock</th>
                          </tr>
                        </thead>
                        <tbody>
                          {variantes.map((v) => (
                            <tr key={v.id} className="border-b border-[var(--firme-border)] last:border-0">
                              <td className="py-2 px-3 font-medium">{v.sku}</td>
                              <td className="py-2 px-3">{v.talleDescripcion}</td>
                              <td className="py-2 px-3">{v.colorNombre}</td>
                              <td className="py-2 px-3">{formatCurrency(v.precioVenta)}</td>
                              <td className="py-2 px-3">
                                <span className={Number(v.stockActual) <= Number(v.stockMinimo) ? 'text-amber-700 font-medium' : ''}>
                                  {v.stockActual}
                                </span>
                                <span className="text-[var(--firme-muted)]"> / min {v.stockMinimo}</span>
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>
              </div>
            </div>
          </div>
        )}
      </main>
    </>
  )
}