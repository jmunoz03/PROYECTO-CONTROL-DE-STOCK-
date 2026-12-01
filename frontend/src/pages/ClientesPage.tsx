import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { AlertCircle, CheckCircle2, Eye, Pencil, Plus, Power, Search, Users, X } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { cambiarEstadoCliente, createCliente, getClientes, updateCliente } from '../services/clienteService'
import type { ClienteResponse } from '../types'

type Notice = { type: 'success' | 'error'; text: string } | null
const emptyForm = { nombre: '', apellido: '', dni: '', email: '', telefono: '', direccion: '' }

export function ClientesPage() {
  const [searchParams] = useSearchParams()
  const [items, setItems] = useState<ClienteResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<Notice>(null)
  const [search, setSearch] = useState(() => searchParams.get('q') ?? '')

  useEffect(() => {
    const q = searchParams.get('q')
    if (q !== null) setSearch(q)
  }, [searchParams])
  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState<ClienteResponse | null>(null)
  const [form, setForm] = useState(emptyForm)
  const [formError, setFormError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const [togglingId, setTogglingId] = useState<number | null>(null)
  const [selected, setSelected] = useState<ClienteResponse | null>(null)

  async function refresh() {
    try { setLoading(true); setItems(await getClientes(search ? { q: search } : undefined)); setError(null) }
    catch (e) { setError(e instanceof Error ? e.message : 'No se pudieron cargar clientes') }
    finally { setLoading(false) }
  }
  useEffect(() => { let a = true; (async () => { try { setLoading(true); const d = await getClientes(); if (a) { setItems(d); setError(null) } } catch (e) { if (a) setError(e instanceof Error ? e.message : 'No se pudieron cargar clientes') } finally { if (a) setLoading(false) } })(); return () => { a = false } }, [])

  const filtered = useMemo(() => { const q = search.trim().toLowerCase(); if (!q) return items; return items.filter(c => `${c.nombre} ${c.apellido} ${c.dni} ${c.telefono ?? ''} ${c.email ?? ''}`.toLowerCase().includes(q)) }, [items, search])

  function openCreate() { setEditing(null); setForm(emptyForm); setFormError(null); setNotice(null); setModalOpen(true) }
  function openEdit(c: ClienteResponse) { setEditing(c); setForm({ nombre: c.nombre, apellido: c.apellido, dni: c.dni, email: c.email ?? '', telefono: c.telefono ?? '', direccion: c.direccion ?? '' }); setFormError(null); setNotice(null); setModalOpen(true) }
  function closeModal() { if (saving) return; setModalOpen(false); setFormError(null) }
  function set<K extends keyof typeof emptyForm>(k: K, v: string) { setForm(f => ({ ...f, [k]: v })) }

  async function onSubmit(e: FormEvent) {
    e.preventDefault(); if (saving) return; setFormError(null); setNotice(null)
    const nombre = form.nombre.trim(), apellido = form.apellido.trim(), dni = form.dni.trim()
    if (!nombre) { setFormError('El nombre es obligatorio.'); return }
    if (!apellido) { setFormError('El apellido es obligatorio.'); return }
    if (!dni) { setFormError('El DNI es obligatorio.'); return }
    const payload = { nombre, apellido, dni, email: form.email.trim() || null, telefono: form.telefono.trim() || null, direccion: form.direccion.trim() || null }
    try {
      setSaving(true)
      if (editing) { const up = await updateCliente(editing.id, payload); setNotice({ type: 'success', text: `Cliente actualizado: ${up.nombre} ${up.apellido}.` }); if (selected?.id === up.id) setSelected(up) }
      else { const cr = await createCliente(payload); setNotice({ type: 'success', text: `Cliente creado: ${cr.nombre} ${cr.apellido} (ID ${cr.id}).` }) }
      await refresh(); setModalOpen(false)
    } catch (err) { setFormError(err instanceof Error ? err.message : 'No se pudo guardar el cliente.') }
    finally { setSaving(false) }
  }

  async function onToggle(c: ClienteResponse) {
    if (togglingId !== null) return
    const next = c.activo === 1 ? 0 : 1
    const msg = next === 0 ? `¿Confirmás desactivar al cliente "${c.nombre} ${c.apellido}"? Si tiene ventas históricas, se preservarán.` : `¿Confirmás reactivar al cliente "${c.nombre} ${c.apellido}"?`
    if (!window.confirm(msg)) return
    try {
      setTogglingId(c.id); setNotice(null)
      const up = await cambiarEstadoCliente(c.id, { activo: next })
      setNotice({ type: 'success', text: `Cliente ${up.activo === 1 ? 'activado' : 'desactivado'}: ${up.nombre} ${up.apellido}.` })
      if (selected?.id === up.id) setSelected(up)
      await refresh()
    } catch (err) { setNotice({ type: 'error', text: err instanceof Error ? err.message : 'No se pudo cambiar el estado.' }) }
    finally { setTogglingId(null) }
  }

  return (<>
    <Header title="Clientes" subtitle="Gestión de clientes" />
    <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
      {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
      {notice && <div className={`rounded-xl border px-4 py-3 text-sm flex items-start gap-2 ${notice.type === 'success' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-red-50 border-red-200 text-red-700'}`}>{notice.type === 'success' ? <CheckCircle2 size={16} className="mt-0.5 shrink-0" /> : <AlertCircle size={16} className="mt-0.5 shrink-0" />}<span>{notice.text}</span></div>}
      <Panel title="Clientes" subtitle="Datos reales desde /api/clientes" action={<button type="button" onClick={openCreate} className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium hover:opacity-95"><Plus size={16} /> Nuevo cliente</button>}>
        <div className="space-y-4">
          <div className="flex flex-col sm:flex-row gap-3">
            <label className="relative flex-1"><Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-[var(--firme-muted)]" /><input value={search} onChange={e => setSearch(e.target.value)} placeholder="Buscar por nombre, DNI, teléfono..." className="w-full pl-9 pr-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20" /></label>
            {search.trim() && <button type="button" onClick={() => setSearch('')} className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm text-[var(--firme-muted)] inline-flex items-center gap-2"><X size={16} />Limpiar</button>}
          </div>
          <div className="text-xs text-[var(--firme-muted)]">{loading ? 'Cargando clientes...' : `${filtered.length} cliente(s)`}</div>
          {loading ? <div className="py-10 text-sm text-[var(--firme-muted)]">Cargando clientes...</div>
            : filtered.length === 0 ? <EmptyState icon={Users} title={search.trim() ? 'Sin resultados' : 'Sin clientes'} description={search.trim() ? 'No hay clientes que coincidan con la búsqueda.' : 'No hay clientes para mostrar.'} />
            : <div className="overflow-x-auto"><table className="w-full text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]"><th className="py-2 pr-3 font-medium">Nombre</th><th className="py-2 pr-3 font-medium">DNI</th><th className="py-2 pr-3 font-medium">Teléfono</th><th className="py-2 pr-3 font-medium">Estado</th><th className="py-2 font-medium text-right">Acciones</th></tr></thead><tbody>
              {filtered.map(c => { const activo = Number(c.activo) === 1; const busy = togglingId === c.id; return (
                <tr key={c.id} className="border-b border-[var(--firme-border)] last:border-0 hover:bg-[var(--firme-surface-alt)]/40">
                  <td className="py-3 pr-3 font-medium text-[var(--firme-text)]">{c.nombre} {c.apellido}</td>
                  <td className="py-3 pr-3">{c.dni}</td>
                  <td className="py-3 pr-3 text-[var(--firme-muted)]">{c.telefono || '—'}</td>
                  <td className="py-3 pr-3"><span className={`inline-flex items-center px-2.5 py-1 rounded-full text-xs font-medium border ${activo ? 'bg-emerald-50 text-emerald-700 border-emerald-200' : 'bg-gray-100 text-gray-600 border-gray-200'}`}>{activo ? 'Activo' : 'Inactivo'}</span></td>
                  <td className="py-3"><div className="flex justify-end gap-2 flex-wrap">
                    <button type="button" onClick={() => setSelected(c)} className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[var(--firme-border)] text-[var(--firme-muted)] hover:text-[var(--firme-text)]"><Eye size={14} />Detalle</button>
                    <button type="button" onClick={() => openEdit(c)} disabled={busy || saving} className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[var(--firme-border)] text-[var(--firme-text)] hover:bg-white disabled:opacity-50"><Pencil size={14} />Editar</button>
                    <button type="button" onClick={() => void onToggle(c)} disabled={busy || saving} className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border text-xs font-medium disabled:opacity-50 ${activo ? 'border-amber-200 text-amber-700 hover:bg-amber-50' : 'border-emerald-200 text-emerald-700 hover:bg-emerald-50'}`}><Power size={14} />{busy ? '...' : activo ? 'Desactivar' : 'Activar'}</button>
                  </div></td>
                </tr>) })}
            </tbody></table></div>}
        </div>
      </Panel>

      <Panel title="Detalle de cliente" subtitle={selected ? `Cliente #${selected.id}` : 'Seleccioná un cliente para ver su detalle'}>
        {!selected ? <EmptyState icon={Users} title="Sin cliente seleccionado" description="Usá “Detalle” para consultar un cliente." /> : (
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-sm">
            <div><span className="text-[var(--firme-muted)]">ID:</span> <span className="font-medium">#{selected.id}</span></div>
            <div><span className="text-[var(--firme-muted)]">Nombre:</span> <span className="font-medium">{selected.nombre} {selected.apellido}</span></div>
            <div><span className="text-[var(--firme-muted)]">DNI:</span> <span className="font-medium">{selected.dni}</span></div>
            <div><span className="text-[var(--firme-muted)]">Email:</span> <span className="font-medium">{selected.email || '—'}</span></div>
            <div><span className="text-[var(--firme-muted)]">Teléfono:</span> <span className="font-medium">{selected.telefono || '—'}</span></div>
            <div><span className="text-[var(--firme-muted)]">Estado:</span> <span className="font-medium">{Number(selected.activo) === 1 ? 'Activo' : 'Inactivo'}</span></div>
            <div className="sm:col-span-2"><span className="text-[var(--firme-muted)]">Dirección:</span> <span className="font-medium">{selected.direccion || '—'}</span></div>
          </div>)}
      </Panel>

      {modalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/35" onClick={closeModal}>
          <div className="w-full max-w-2xl bg-white rounded-2xl border border-[var(--firme-border)] shadow-xl max-h-[90vh] overflow-auto" onClick={e => e.stopPropagation()}>
            <div className="px-5 py-4 border-b border-[var(--firme-border)] flex items-start justify-between gap-4">
              <div><h3 className="text-lg font-semibold text-[var(--firme-text)]">{editing ? 'Editar cliente' : 'Nuevo cliente'}</h3><p className="text-sm text-[var(--firme-muted)]">{editing ? 'Modificá los datos del cliente.' : 'Completá los datos para crear un cliente.'}</p></div>
              <button type="button" onClick={closeModal} disabled={saving} className="p-2 rounded-lg hover:bg-[var(--firme-bg-soft)] text-[var(--firme-muted)] disabled:opacity-50"><X size={18} /></button>
            </div>
            <form className="p-5 space-y-4" onSubmit={onSubmit}>
              {formError && <div className="rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-red-700 flex items-start gap-2"><AlertCircle size={16} className="mt-0.5 shrink-0" /><span>{formError}</span></div>}
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <label className="text-sm block"><span className="block mb-1.5 font-medium">Nombre <span className="text-red-500">*</span></span><input value={form.nombre} onChange={e => set('nombre', e.target.value)} maxLength={50} required disabled={saving} className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm" /></label>
                <label className="text-sm block"><span className="block mb-1.5 font-medium">Apellido <span className="text-red-500">*</span></span><input value={form.apellido} onChange={e => set('apellido', e.target.value)} maxLength={50} required disabled={saving} className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm" /></label>
                <label className="text-sm block"><span className="block mb-1.5 font-medium">DNI <span className="text-red-500">*</span></span><input value={form.dni} onChange={e => set('dni', e.target.value)} maxLength={10} required disabled={saving} className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm" /></label>
                <label className="text-sm block"><span className="block mb-1.5 font-medium">Teléfono</span><input value={form.telefono} onChange={e => set('telefono', e.target.value)} maxLength={20} disabled={saving} className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm" /></label>
                <label className="text-sm block sm:col-span-2"><span className="block mb-1.5 font-medium">Email</span><input value={form.email} onChange={e => set('email', e.target.value)} maxLength={100} disabled={saving} className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm" /></label>
                <label className="text-sm block sm:col-span-2"><span className="block mb-1.5 font-medium">Dirección</span><input value={form.direccion} onChange={e => set('direccion', e.target.value)} maxLength={150} disabled={saving} className="w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm" /></label>
              </div>
              <div className="flex flex-col-reverse sm:flex-row justify-end gap-2 pt-2 border-t border-[var(--firme-border)]">
                <button type="button" onClick={closeModal} disabled={saving} className="px-4 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm font-medium hover:bg-[var(--firme-bg-soft)] disabled:opacity-50">Cancelar</button>
                <button type="submit" disabled={saving} className="inline-flex items-center justify-center px-4 py-2.5 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium hover:opacity-95 disabled:opacity-60">{saving ? 'Guardando...' : editing ? 'Guardar cambios' : 'Crear cliente'}</button>
              </div>
            </form>
          </div>
        </div>
      )}
    </main>
  </>)
}