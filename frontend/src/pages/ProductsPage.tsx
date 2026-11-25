import { useEffect, useMemo, useState } from 'react'
import { Package, Plus, Search, X, Eye, Filter } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { StatusBadge } from '../components/ui/StatusBadge'
import { getCategorias, getMarcas, getProductos, getVariantesByProducto } from '../services/productService'
import { formatCurrency } from '../utils/format'
import type { CategoriaResponse, MarcaResponse, ProductoResponse, VarianteProductoResponse } from '../types'

function isActive(value: number | boolean): boolean {
  return value === true || value === 1
}

export function ProductsPage() {
  const [productos, setProductos] = useState<ProductoResponse[]>([])
  const [categorias, setCategorias] = useState<CategoriaResponse[]>([])
  const [marcas, setMarcas] = useState<MarcaResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [search, setSearch] = useState('')
  const [categoriaId, setCategoriaId] = useState('')
  const [marcaId, setMarcaId] = useState('')

  const [selected, setSelected] = useState<ProductoResponse | null>(null)
  const [variantes, setVariantes] = useState<VarianteProductoResponse[]>([])
  const [loadingVariantes, setLoadingVariantes] = useState(false)
  const [variantesError, setVariantesError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    ;(async () => {
      try {
        setLoading(true)
        const [prods, cats, marcasRes] = await Promise.all([
          getProductos(),
          getCategorias(),
          getMarcas(),
        ])
        if (!active) return
        setProductos(prods)
        setCategorias(cats)
        setMarcas(marcasRes)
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
      const matchName = !q || p.nombre.toLowerCase().includes(q)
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

  return (
    <>
      <Header title="Productos" subtitle="Administración del catálogo de productos Firme38" />
      <main className="p-6 lg:p-8 space-y-6">
        {error && (
          <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">
            No se pudo cargar el módulo de productos: {error}. Verificá que el backend de pruebas esté activo en el puerto 8081 (SIAM_TEST).
          </div>
        )}

        <Panel
          title="Catálogo de productos"
          subtitle="Datos reales desde /productos, /categorias y /api/marcas"
          action={
            <button
              type="button"
              disabled
              title="Disponible en una próxima etapa"
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium opacity-60 cursor-not-allowed"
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
                  {categorias.map((c) => <option key={c.id} value={String(c.id)}>{c.nombre}</option>)}
                </select>
              </label>

              <div className="flex gap-2">
                <select
                  value={marcaId}
                  onChange={(e) => setMarcaId(e.target.value)}
                  className="flex-1 px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20"
                >
                  <option value="">Todas las marcas</option>
                  {marcas.map((m) => <option key={m.id} value={String(m.id)}>{m.nombre}</option>)}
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
                  <div><p className="text-[var(--firme-muted)]">Categoría</p><p className="font-medium">{selected.categoriaNombre || '-'}</p></div>
                  <div><p className="text-[var(--firme-muted)]">Marca</p><p className="font-medium">{selected.marcaNombre || '-'}</p></div>
                  <div className="col-span-2"><p className="text-[var(--firme-muted)]">Descripción</p><p className="font-medium">{selected.descripcion || 'Sin descripción'}</p></div>
                  <div className="col-span-2"><p className="text-[var(--firme-muted)]">Precio de venta (producto)</p><p className="font-medium">No disponible en DTO de producto; ver precios por variante.</p></div>
                </div>

                <div>
                  <div className="flex items-center justify-between mb-3">
                    <h3 className="text-sm font-semibold text-[var(--firme-text)]">Variantes asociadas</h3>
                    <span className="text-xs text-[var(--firme-muted)]">/api/variantes/producto/{selected.id}</span>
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