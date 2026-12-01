import { useEffect, useState, type FormEvent } from 'react'
import { UserCog, Plus, Pencil, KeyRound, ShieldOff, ShieldCheck } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { StatusBadge } from '../components/ui/StatusBadge'
import { ApiError } from '../services/apiClient'
import { cambiarEstadoUsuario, createUsuario, getRoles, getUsuarios, resetContrasenaUsuario, updateUsuario } from '../services/usuarioService'
import type { RolResponse, UsuarioResponse } from '../types'
import { useAuth } from '../context/AuthContext'

type FormState = {
  id?: number
  nombreUsuario: string
  email: string
  nombre: string
  apellido: string
  idRol: number | ''
  contrasena: string
}

const emptyForm: FormState = { nombreUsuario: '', email: '', nombre: '', apellido: '', idRol: '', contrasena: '' }

export function UsuariosPage() {
  const { user: currentUser } = useAuth()
  const [usuarios, setUsuarios] = useState<UsuarioResponse[]>([])
  const [roles, setRoles] = useState<RolResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [q, setQ] = useState('')
  const [showForm, setShowForm] = useState(false)
  const [form, setForm] = useState<FormState>(emptyForm)
  const [saving, setSaving] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)
  const [resetId, setResetId] = useState<number | null>(null)
  const [resetPass, setResetPass] = useState('')
  const [resetError, setResetError] = useState<string | null>(null)

  async function load() {
    try {
      setLoading(true)
      const [u, r] = await Promise.all([getUsuarios(q || undefined), getRoles()])
      setUsuarios(u)
      setRoles(r)
      setError(null)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'No se pudieron cargar los usuarios')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { load() }, []) // eslint-disable-line react-hooks/exhaustive-deps

  function openCreate() {
    setForm({ ...emptyForm, idRol: roles[0]?.id ?? '' })
    setFormError(null)
    setShowForm(true)
  }
  function openEdit(u: UsuarioResponse) {
    setForm({ id: u.id, nombreUsuario: u.nombreUsuario, email: u.email, nombre: u.nombre, apellido: u.apellido, idRol: u.idRol, contrasena: '' })
    setFormError(null)
    setShowForm(true)
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setFormError(null)
    if (form.idRol === '') { setFormError('Seleccione un rol'); return }
    setSaving(true)
    try {
      const payload = {
        nombreUsuario: form.nombreUsuario.trim(),
        email: form.email.trim(),
        nombre: form.nombre.trim(),
        apellido: form.apellido.trim(),
        idRol: Number(form.idRol),
        ...(form.id ? {} : { contrasena: form.contrasena }),
      }
      if (form.id) await updateUsuario(form.id, payload)
      else await createUsuario(payload)
      setShowForm(false)
      await load()
    } catch (e) {
      setFormError(e instanceof ApiError ? e.message : 'No se pudo guardar el usuario')
    } finally {
      setSaving(false)
    }
  }

  async function toggleEstado(u: UsuarioResponse) {
    setError(null)
    try {
      await cambiarEstadoUsuario(u.id, { activo: u.activo ? 0 : 1 })
      await load()
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'No se pudo cambiar el estado')
    }
  }

  async function submitReset(e: FormEvent) {
    e.preventDefault()
    if (resetId == null) return
    setResetError(null)
    try {
      await resetContrasenaUsuario(resetId, { nuevaContrasena: resetPass })
      setResetId(null)
      setResetPass('')
    } catch (e) {
      setResetError(e instanceof ApiError ? e.message : 'No se pudo cambiar la contraseña')
    }
  }

  return (
    <>
      <Header title="Usuarios" subtitle="Gestión de usuarios, roles y accesos" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}

        <Panel
          title="Usuarios"
          subtitle="Administración de cuentas (solo Administrador)"
          action={
            <div className="flex gap-2">
              <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Buscar..." className="rounded-lg border border-[var(--firme-border)] px-3 py-2 text-sm" />
              <button onClick={load} className="rounded-lg border border-[var(--firme-border)] px-3 py-2 text-sm">Buscar</button>
              <button onClick={openCreate} className="inline-flex items-center gap-2 rounded-lg bg-[var(--firme-primary)] text-white px-3 py-2 text-sm"><Plus size={16} />Nuevo</button>
            </div>
          }
        >
          {loading ? <div className="text-sm text-[var(--firme-muted)]">Cargando usuarios...</div>
            : usuarios.length === 0 ? <EmptyState icon={UserCog} title="Sin usuarios" description="No hay usuarios para mostrar." />
            : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead><tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                    <th className="py-2 pr-3 font-medium">ID</th><th className="py-2 pr-3 font-medium">Usuario</th><th className="py-2 pr-3 font-medium">Nombre</th>
                    <th className="py-2 pr-3 font-medium">Email</th><th className="py-2 pr-3 font-medium">Rol</th><th className="py-2 pr-3 font-medium">Estado</th><th className="py-2 font-medium">Acciones</th>
                  </tr></thead>
                  <tbody>
                    {usuarios.map(u => (
                      <tr key={u.id} className="border-b border-[var(--firme-border)] last:border-0">
                        <td className="py-3 pr-3">#{u.id}</td>
                        <td className="py-3 pr-3">{u.nombreUsuario}</td>
                        <td className="py-3 pr-3">{u.nombre} {u.apellido}</td>
                        <td className="py-3 pr-3">{u.email}</td>
                        <td className="py-3 pr-3">{u.rol}</td>
                        <td className="py-3 pr-3"><StatusBadge value={u.activo ? 'ACTIVO' : 'INACTIVO'} /></td>
                        <td className="py-3">
                          <div className="flex gap-2">
                            <button className="p-1.5 rounded border border-[var(--firme-border)]" title="Editar" onClick={() => openEdit(u)}><Pencil size={14} /></button>
                            <button className="p-1.5 rounded border border-[var(--firme-border)]" title="Reset contraseña" onClick={() => { setResetId(u.id); setResetPass(''); setResetError(null) }}><KeyRound size={14} /></button>
                            <button className="p-1.5 rounded border border-[var(--firme-border)]" title={u.activo ? 'Desactivar' : 'Activar'} onClick={() => toggleEstado(u)} disabled={u.id === currentUser?.id && !!u.activo}>
                              {u.activo ? <ShieldOff size={14} /> : <ShieldCheck size={14} />}
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
        </Panel>

        {showForm && (
          <div className="fixed inset-0 bg-black/30 flex items-center justify-center p-4 z-50">
            <form onSubmit={onSubmit} className="bg-white rounded-xl border border-[var(--firme-border)] w-full max-w-lg p-6 space-y-4">
              <h3 className="text-lg font-semibold">{form.id ? 'Editar usuario' : 'Nuevo usuario'}</h3>
              {formError && <div className="rounded-lg border border-red-200 bg-red-50 text-red-700 px-3 py-2 text-sm">{formError}</div>}
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <label className="text-sm">Nombre<input className="mt-1 w-full rounded-lg border border-[var(--firme-border)] px-3 py-2" value={form.nombre} onChange={e=>setForm(f=>({...f,nombre:e.target.value}))} required /></label>
                <label className="text-sm">Apellido<input className="mt-1 w-full rounded-lg border border-[var(--firme-border)] px-3 py-2" value={form.apellido} onChange={e=>setForm(f=>({...f,apellido:e.target.value}))} required /></label>
                <label className="text-sm">Usuario<input className="mt-1 w-full rounded-lg border border-[var(--firme-border)] px-3 py-2" value={form.nombreUsuario} onChange={e=>setForm(f=>({...f,nombreUsuario:e.target.value}))} required /></label>
                <label className="text-sm">Email<input type="email" className="mt-1 w-full rounded-lg border border-[var(--firme-border)] px-3 py-2" value={form.email} onChange={e=>setForm(f=>({...f,email:e.target.value}))} required /></label>
                <label className="text-sm">Rol<select className="mt-1 w-full rounded-lg border border-[var(--firme-border)] px-3 py-2" value={form.idRol} onChange={e=>setForm(f=>({...f,idRol:e.target.value?Number(e.target.value):''}))} required>
                  <option value="">Seleccionar</option>
                  {roles.map(r => <option key={r.id} value={r.id}>{r.nombre}</option>)}
                </select></label>
                {!form.id && <label className="text-sm">Contraseña<input type="password" minLength={8} className="mt-1 w-full rounded-lg border border-[var(--firme-border)] px-3 py-2" value={form.contrasena} onChange={e=>setForm(f=>({...f,contrasena:e.target.value}))} required /></label>}
              </div>
              <div className="flex justify-end gap-2">
                <button type="button" onClick={() => setShowForm(false)} className="rounded-lg border border-[var(--firme-border)] px-4 py-2 text-sm">Cancelar</button>
                <button type="submit" disabled={saving} className="rounded-lg bg-[var(--firme-primary)] text-white px-4 py-2 text-sm disabled:opacity-60">{saving ? 'Guardando...' : 'Guardar'}</button>
              </div>
            </form>
          </div>
        )}

        {resetId != null && (
          <div className="fixed inset-0 bg-black/30 flex items-center justify-center p-4 z-50">
            <form onSubmit={submitReset} className="bg-white rounded-xl border border-[var(--firme-border)] w-full max-w-md p-6 space-y-4">
              <h3 className="text-lg font-semibold">Resetear contraseña</h3>
              {resetError && <div className="rounded-lg border border-red-200 bg-red-50 text-red-700 px-3 py-2 text-sm">{resetError}</div>}
              <label className="text-sm block">Nueva contraseña<input type="password" minLength={8} className="mt-1 w-full rounded-lg border border-[var(--firme-border)] px-3 py-2" value={resetPass} onChange={e=>setResetPass(e.target.value)} required /></label>
              <div className="flex justify-end gap-2">
                <button type="button" onClick={() => setResetId(null)} className="rounded-lg border border-[var(--firme-border)] px-4 py-2 text-sm">Cancelar</button>
                <button type="submit" className="rounded-lg bg-[var(--firme-primary)] text-white px-4 py-2 text-sm">Guardar</button>
              </div>
            </form>
          </div>
        )}
      </main>
    </>
  )
}
