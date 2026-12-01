import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { AlertCircle, BadgePercent, CheckCircle2, Pencil, Plus, Power, Search, X } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { cambiarEstadoMarca, createMarca, getMarcas, updateMarca } from '../services/productService'
import type { MarcaResponse } from '../types'

type Notice = { type: 'success' | 'error'; text: string } | null

export function MarcasPage() {
  const [searchParams] = useSearchParams()
  const [items, setItems] = useState<MarcaResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<Notice>(null)
  const [search, setSearch] = useState(() => searchParams.get('q') ?? '')

  useEffect(() => {
    const q = searchParams.get('q')
    if (q !== null) setSearch(q)
  }, [searchParams])
  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState<MarcaResponse | null>(null)
  const [nombre, setNombre] = useState('')
  const [formError, setFormError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const [togglingId, setTogglingId] = useState<number | null>(null)

  async function refresh() {
    try { setLoading(true); setItems(await getMarcas(search ? { q: search } : undefined)); setError(null) }
    catch (e) { setError(e instanceof Error ? e.message : 'No se pudieron cargar marcas') }
    finally { setLoading(false) }
  }

  useEffect(() => { let active = true; (async () => { try { setLoading(true); const data = await getMarcas(); if (active) { setItems(data); setError(null) } } catch (e) { if (active) setError(e instanceof Error ? e.message : 'No se pudieron cargar marcas') } finally { if (active) setLoading(false) } })(); return () => { active = false } }, [])

  const filtered = useMemo(() => { const q = search.trim().toLowerCase(); if (!q) return items; return items.filter(m => m.nombre.toLowerCase().includes(q)) }, [items, search])

  function openCreate() { setEditing(null); setNombre(''); setFormError(null); setNotice(null); setModalOpen(true) }
  function openEdit(m: MarcaResponse) { setEditing(m); setNombre(m.nombre); setFormError(null); setNotice(null); setModalOpen(true) }
  function closeModal() { if (saving) return; setModalOpen(false); setFormError(null) }

  async function onSubmit(e: FormEvent) {
    e.preventDefault(); if (saving) return; setFormError(null); setNotice(null)
    const n = nombre.trim()
    if (!n) { setFormError('El nombre es obligatorio.'); return }
    if (n.length > 50) { setFormError('El nombre no puede superar los 50 caracteres.'); return }
    try {
      setSaving(true)
      if (editing) { const up = await updateMarca(editing.id, { nombre: n }); setNotice({ type: 'success', text: `Marca actualizada: ${up.nombre}.` }) }
      else { const cr = await createMarca({ nombre: n }); setNotice({ type: 'success', text: `Marca creada: ${cr.nombre} (ID ${cr.id}).` }) }
      await refresh(); setModalOpen(false)
    } catch (err) { setFormError(err instanceof Error ? err.message : 'No se pudo guardar la marca.') }
    finally { setSaving(false) }
  }

  async function onToggle(m: MarcaResponse) {
    if (togglingId !== null) return
    const next = m.activo === 1 ? 0 : 1
    const action = next === 1 ? 'reactivar' : 'desactivar'
    let msg = `¿Confirmás ${action} la marca "${m.nombre}"?`
    if (next === 0 && Number(m.cantidadProductos) > 0) msg = `Esta marca tiene ${m.cantidadProductos} producto(s) asociado(s). Al desactivarla, no estará disponible para nuevas altas, pero los productos existentes conservarán su marca.\n\n¿Confirmás desactivar "${m.nombre}"?`
    if (!window.confirm(msg)) return
    try {
      setTogglingId(m.id); setNotice(null)
      const up = await cambiarEstadoMarca(m.id, { activo: next })
      setNotice({ type: 'success', text: `Marca ${up.activo === 1 ? 'activada' : 'desactivada'}: ${up.nombre}.` })
      await refresh()
    } catch (err) { setNotice({ type: 'error', text: err instanceof Error ? err.message : 'No se pudo cambiar el estado.' }) }
    finally { setTogglingId(null) }
  }

  return (
    <>
      <Header title="Marcas" subtitle="Gestión de marcas comerciales" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        {notice && <div className={`rounded-xl border px-4 py-3 text-sm flex items-start gap-2 ${notice.type === 'success' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-red-50 border-red-200 text-red-700'}`}>{notice.type === 'success' ? <CheckCircle2 size={16} className="mt-0.5 shrink-0" /> : <AlertCircle size={16} className="mt-0.5 shrink-0" />}<span>{notice.text}</span></div>}
        <Panel title="Marcas" subtitle="Datos reales desde /api/marcas" action={<button type="button" onClick={openCreate} className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium hover:opacity-95"><Plus size={16} /> Nueva marca</button>}>
          <div className="space-y-4">
            <div className="flex flex-col sm:flex-row gap-3">
              <label className="relative flex-1"><Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-[var(--firme-muted)]" /><input value={search} onChange={e => setSearch(e.target.value)} placeholder="Buscar por nombre..." className="w-full pl-9 pr-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20" /></label>
              {search.trim() && <button type="button" onClick={() => setSearch('')} className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm text-[var(--firme-muted)] hover:text-[var(--firme-text)] inline-flex items-center gap-2"><X size={16} /> Limpiar</button>}
            </div>
            <div className="text-xs text-[var(--firme-muted)]">{loading ? 'Cargando marcas...' : `${filtered.length} marca(s)`}</div>
            {loading ? <div className="py-10 text-sm text-[var(--firme-muted)]">Cargando marcas...</div>
              : filtered.length === 0 ? <EmptyState icon={BadgePercent} title={search.trim() ? 'Sin resultados' : 'Sin marcas'} description={search.trim() ? 'No hay marcas que coincidan con la búsqueda.' : 'No hay marcas para mostrar.'} />
              : <div className="overflow-x-auto"><table className="w-full text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]"><th className="py-2 pr-3 font-medium">Nombre</th><th className="py-2 pr-3 font-medium">Productos asociados</th><th className="py-2 pr-3 font-medium">Estado</th><th className="py-2 font-medium text-right">Acciones</th></tr></thead><tbody>
                {filtered.map(m => { const activo = Number(m.activo) === 1; const busy = togglingId === m.id; return (
                  <tr key={m.id} className="border-b border-[var(--firme-border)] last:border-0 hover:bg-[var(--firme-surface-alt)]/40">
                    <td className="py-3 pr-3 font-medium text-[var(--firme-text)]">{m.nombre}</td>
                    <td className="py-3 pr-3">{Number(m.cantidadProductos ?? 0)}</td>
                    <td className="py-3 pr-3"><span className={`inline-flex items-center px-2.5 py-1 rounded-full text-xs font-medium border ${activo ? 'bg-emerald-50 text-emerald-700 border-emerald-200' : 'bg-gray-100 text-gray-600 border-gray-200'}`}>{activo ? 'Activa' : 'Inactiva'}</span></td>
                    <td className="py-3"><div className="flex justify-end gap-2">
                      <button type="button" onClick={() => openEdit(m)} disabled={busy || saving} className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[var(--firme-border)] text-[var(--firme-text)] hover:bg-white disabled:opacity-50"><Pencil size={14} /> Editar</button>
                      <button type="button" onClick={() => void onToggle(m)} disabled={busy || saving} className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border text-xs font-medium disabled:opacity-50 ${activo ? 'border-amber-200 text-amber-700 hover:bg-amber-50' : 'border-emerald-200 text-emerald-700 hover:bg-emerald-50'}`}><Power size={14} /> {busy ? '...' : activo ? 'Desactivar' : 'Activar'}</button>
                    </div></td>
                  </tr>) })}
              </tbody></table></div>}
          </div>
        </Panel>

        {modalOpen && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/35" onClick={closeModal}>
            <div className="w-full max-w-xl bg-white rounded-2xl border border-[var(--firme-border)] shadow-xl max-h-[90vh] overflow-hidden" onClick={e => e.stopPropagation()}>
              <div className="px-5 py-4 border-b border-[var(--firme-border)] flex items-start justify-between gap-4">
                <div><h3 className="text-lg font-semibold text-[var(--firme-text)]">{editing ? 'Editar marca' : 'Nueva marca'}</h3><p className="text-sm text-[var(--firme-muted)]">{editing ? 'Modificá los datos de la marca.' : 'Completá los datos para crear una marca.'}</p></div>
                <button type="button" onClick={closeModal} disabled={saving} className="p-2 rounded-lg hover:bg-[var(--firme-bg-soft)] text-[var(--firme-muted)] disabled:opacity-50"><X size={18} /></button>
              </div>
              <form className="p-5 space-y-4" onSubmit={onSubmit}>
                {formError && <div className="rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-red-700 flex items-start gap-2"><AlertCircle size={16} className="mt-0.5 shrink-0" /><span>{formError}</span></div>}
                <label className="text-sm block"><span className="block mb-1.5 font-medium text-[var(--firme-text)]">Nombre <span className="text-red-500">*</span></span><input value={nombre} onChange={e => setNombre(e.target.value)} maxLength={50} required disabled={saving} className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm outline-none focus:ring-2 focus:ring-[var(--firme-primary-soft)]" placeholder="Ej: Nike" /></label>
                <div className="flex flex-col-reverse sm:flex-row justify-end gap-2 pt-2 border-t border-[var(--firme-border)]">
                  <button type="button" onClick={closeModal} disabled={saving} className="px-4 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm font-medium hover:bg-[var(--firme-bg-soft)] disabled:opacity-50">Cancelar</button>
                  <button type="submit" disabled={saving} className="inline-flex items-center justify-center px-4 py-2.5 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium hover:opacity-95 disabled:opacity-60">{saving ? 'Guardando...' : editing ? 'Guardar cambios' : 'Crear marca'}</button>
                </div>
              </form>
            </div>
          </div>
        )}
      </main>
    </>
  )
}