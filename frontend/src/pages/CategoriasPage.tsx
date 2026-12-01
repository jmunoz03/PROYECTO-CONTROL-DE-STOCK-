import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { AlertCircle, CheckCircle2, Pencil, Plus, Power, Search, Tags, X } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { cambiarEstadoCategoria, createCategoria, getCategorias, updateCategoria } from '../services/productService'
import type { CategoriaResponse } from '../types'

type Notice = { type: 'success' | 'error'; text: string } | null

function normalizarTexto(v: string) { return v.trim() }

export function CategoriasPage() {
  const [searchParams] = useSearchParams()
  const [items, setItems] = useState<CategoriaResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<Notice>(null)
  const [search, setSearch] = useState(() => searchParams.get('q') ?? '')

  useEffect(() => {
    const q = searchParams.get('q')
    if (q !== null) setSearch(q)
  }, [searchParams])

  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState<CategoriaResponse | null>(null)
  const [nombre, setNombre] = useState('')
  const [descripcion, setDescripcion] = useState('')
  const [formError, setFormError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const [togglingId, setTogglingId] = useState<number | null>(null)

  async function load(q?: string) {
    const data = await getCategorias(q !== undefined ? { q } : undefined)
    setItems(data)
    return data
  }

  async function refresh() {
    try {
      setLoading(true)
      await load(search)
      setError(null)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'No se pudieron cargar categorías')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    let active = true
    ;(async () => {
      try {
        setLoading(true)
        const data = await getCategorias()
        if (active) { setItems(data); setError(null) }
      } catch (e) {
        if (active) setError(e instanceof Error ? e.message : 'No se pudieron cargar categorías')
      } finally {
        if (active) setLoading(false)
      }
    })()
    return () => { active = false }
  }, [])

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase()
    if (!q) return items
    return items.filter(c => c.nombre.toLowerCase().includes(q) || (c.descripcion ?? '').toLowerCase().includes(q))
  }, [items, search])

  function openCreate() {
    setEditing(null)
    setNombre('')
    setDescripcion('')
    setFormError(null)
    setNotice(null)
    setModalOpen(true)
  }

  function openEdit(c: CategoriaResponse) {
    setEditing(c)
    setNombre(c.nombre)
    setDescripcion(c.descripcion ?? '')
    setFormError(null)
    setNotice(null)
    setModalOpen(true)
  }

  function closeModal() {
    if (saving) return
    setModalOpen(false)
    setFormError(null)
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    if (saving) return
    setFormError(null)
    setNotice(null)
    const n = normalizarTexto(nombre)
    const d = normalizarTexto(descripcion)
    if (!n) { setFormError('El nombre es obligatorio.'); return }
    if (n.length > 50) { setFormError('El nombre no puede superar los 50 caracteres.'); return }
    if (d.length > 200) { setFormError('La descripción no puede superar los 200 caracteres.'); return }

    try {
      setSaving(true)
      if (editing) {
        const updated = await updateCategoria(editing.id, { nombre: n, descripcion: d || null })
        setNotice({ type: 'success', text: `Categoría actualizada: ${updated.nombre}.` })
      } else {
        const created = await createCategoria({ nombre: n, descripcion: d || null })
        setNotice({ type: 'success', text: `Categoría creada: ${created.nombre} (ID ${created.id}).` })
      }
      await refresh()
      setModalOpen(false)
    } catch (err) {
      setFormError(err instanceof Error ? err.message : 'No se pudo guardar la categoría.')
    } finally {
      setSaving(false)
    }
  }

  async function onToggle(c: CategoriaResponse) {
    if (togglingId !== null) return
    const nextActivo = c.activo === 1 ? 0 : 1
    const action = nextActivo === 1 ? 'reactivar' : 'desactivar'
    let msg = `¿Confirmás ${action} la categoría "${c.nombre}"?`
    if (nextActivo === 0 && Number(c.cantidadProductos) > 0) {
      msg = `Esta categoría tiene ${c.cantidadProductos} producto(s) asociado(s). Al desactivarla, no estará disponible para nuevas altas, pero los productos existentes conservarán su categoría.\n\n¿Confirmás desactivar "${c.nombre}"?`
    }
    if (!window.confirm(msg)) return

    try {
      setTogglingId(c.id)
      setNotice(null)
      const updated = await cambiarEstadoCategoria(c.id, { activo: nextActivo })
      setNotice({ type: 'success', text: `Categoría ${updated.activo === 1 ? 'activada' : 'desactivada'}: ${updated.nombre}.` })
      await refresh()
    } catch (err) {
      setNotice({ type: 'error', text: err instanceof Error ? err.message : 'No se pudo cambiar el estado.' })
    } finally {
      setTogglingId(null)
    }
  }

  return (
    <>
      <Header title="Categorías" subtitle="Gestión de categorías de productos" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        {notice && (
          <div className={`rounded-xl border px-4 py-3 text-sm flex items-start gap-2 ${notice.type === 'success' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-red-50 border-red-200 text-red-700'}`}>
            {notice.type === 'success' ? <CheckCircle2 size={16} className="mt-0.5 shrink-0" /> : <AlertCircle size={16} className="mt-0.5 shrink-0" />}
            <span>{notice.text}</span>
          </div>
        )}

        <Panel
          title="Categorías"
          subtitle="Datos reales desde /api/categorias"
          action={
            <button type="button" onClick={openCreate} className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium hover:opacity-95">
              <Plus size={16} /> Nueva categoría
            </button>
          }
        >
          <div className="space-y-4">
            <div className="flex flex-col sm:flex-row gap-3">
              <label className="relative flex-1">
                <Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-[var(--firme-muted)]" />
                <input value={search} onChange={e => setSearch(e.target.value)} placeholder="Buscar por nombre o descripción..."
                  className="w-full pl-9 pr-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20" />
              </label>
              {search.trim() && (
                <button type="button" onClick={() => setSearch('')} className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm text-[var(--firme-muted)] hover:text-[var(--firme-text)] inline-flex items-center gap-2">
                  <X size={16} /> Limpiar
                </button>
              )}
            </div>

            <div className="text-xs text-[var(--firme-muted)]">{loading ? 'Cargando categorías...' : `${filtered.length} categoría(s)`}</div>

            {loading ? (
              <div className="py-10 text-sm text-[var(--firme-muted)]">Cargando categorías...</div>
            ) : filtered.length === 0 ? (
              <EmptyState icon={Tags} title={search.trim() ? 'Sin resultados' : 'Sin categorías'} description={search.trim() ? 'No hay categorías que coincidan con la búsqueda.' : 'No hay categorías para mostrar.'} />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                      <th className="py-2 pr-3 font-medium">Nombre</th>
                      <th className="py-2 pr-3 font-medium">Descripción</th>
                      <th className="py-2 pr-3 font-medium">Productos asociados</th>
                      <th className="py-2 pr-3 font-medium">Estado</th>
                      <th className="py-2 font-medium text-right">Acciones</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filtered.map(c => {
                      const activo = Number(c.activo) === 1
                      const busy = togglingId === c.id
                      return (
                        <tr key={c.id} className="border-b border-[var(--firme-border)] last:border-0 hover:bg-[var(--firme-surface-alt)]/40">
                          <td className="py-3 pr-3 font-medium text-[var(--firme-text)]">{c.nombre}</td>
                          <td className="py-3 pr-3 text-[var(--firme-muted)] max-w-[280px] truncate" title={c.descripcion ?? ''}>{c.descripcion || '—'}</td>
                          <td className="py-3 pr-3">{Number(c.cantidadProductos ?? 0)}</td>
                          <td className="py-3 pr-3">
                            <span className={`inline-flex items-center px-2.5 py-1 rounded-full text-xs font-medium border ${activo ? 'bg-emerald-50 text-emerald-700 border-emerald-200' : 'bg-gray-100 text-gray-600 border-gray-200'}`}>
                              {activo ? 'Activa' : 'Inactiva'}
                            </span>
                          </td>
                          <td className="py-3">
                            <div className="flex justify-end gap-2">
                              <button type="button" onClick={() => openEdit(c)} disabled={busy || saving} className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[var(--firme-border)] text-[var(--firme-text)] hover:bg-white disabled:opacity-50">
                                <Pencil size={14} /> Editar
                              </button>
                              <button type="button" onClick={() => void onToggle(c)} disabled={busy || saving}
                                className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border text-xs font-medium disabled:opacity-50 ${activo ? 'border-amber-200 text-amber-700 hover:bg-amber-50' : 'border-emerald-200 text-emerald-700 hover:bg-emerald-50'}`}>
                                <Power size={14} /> {busy ? '...' : activo ? 'Desactivar' : 'Activar'}
                              </button>
                            </div>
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

        {modalOpen && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/35" onClick={closeModal}>
            <div className="w-full max-w-xl bg-white rounded-2xl border border-[var(--firme-border)] shadow-xl max-h-[90vh] overflow-hidden" onClick={e => e.stopPropagation()}>
              <div className="px-5 py-4 border-b border-[var(--firme-border)] flex items-start justify-between gap-4">
                <div>
                  <h3 className="text-lg font-semibold text-[var(--firme-text)]">{editing ? 'Editar categoría' : 'Nueva categoría'}</h3>
                  <p className="text-sm text-[var(--firme-muted)]">{editing ? 'Modificá los datos de la categoría.' : 'Completá los datos para crear una categoría.'}</p>
                </div>
                <button type="button" onClick={closeModal} disabled={saving} className="p-2 rounded-lg hover:bg-[var(--firme-bg-soft)] text-[var(--firme-muted)] disabled:opacity-50"><X size={18} /></button>
              </div>
              <form className="p-5 space-y-4" onSubmit={onSubmit}>
                {formError && (
                  <div className="rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-red-700 flex items-start gap-2">
                    <AlertCircle size={16} className="mt-0.5 shrink-0" /><span>{formError}</span>
                  </div>
                )}
                <label className="text-sm block">
                  <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Nombre <span className="text-red-500">*</span></span>
                  <input value={nombre} onChange={e => setNombre(e.target.value)} maxLength={50} required disabled={saving}
                    className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm outline-none focus:ring-2 focus:ring-[var(--firme-primary-soft)]" placeholder="Ej: Accesorios" />
                </label>
                <label className="text-sm block">
                  <span className="block mb-1.5 font-medium text-[var(--firme-text)]">Descripción</span>
                  <textarea value={descripcion} onChange={e => setDescripcion(e.target.value)} maxLength={200} rows={3} disabled={saving}
                    className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm outline-none focus:ring-2 focus:ring-[var(--firme-primary-soft)] resize-y" placeholder="Descripción opcional" />
                </label>
                <div className="flex flex-col-reverse sm:flex-row justify-end gap-2 pt-2 border-t border-[var(--firme-border)]">
                  <button type="button" onClick={closeModal} disabled={saving} className="px-4 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm font-medium hover:bg-[var(--firme-bg-soft)] disabled:opacity-50">Cancelar</button>
                  <button type="submit" disabled={saving} className="inline-flex items-center justify-center px-4 py-2.5 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium hover:opacity-95 disabled:opacity-60">
                    {saving ? 'Guardando...' : editing ? 'Guardar cambios' : 'Crear categoría'}
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}
      </main>
    </>
  )
}