import { useEffect, useState } from 'react'
import { UserCog } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { StatusBadge } from '../components/ui/StatusBadge'
import { getUsuarios } from '../services/usuarioService'
import type { UsuarioResponse } from '../types'

export function UsuariosPage() {
  const [usuarios, setUsuarios] = useState<UsuarioResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    ;(async () => {
      try {
        setLoading(true)
        const data = await getUsuarios()
        if (active) { setUsuarios(data); setError(null) }
      } catch (e) {
        if (active) setError(e instanceof Error ? e.message : 'No se pudieron cargar los usuarios')
      } finally { if (active) setLoading(false) }
    })()
    return () => { active = false }
  }, [])

  return (
    <>
      <Header title="Usuarios" subtitle="Usuarios activos (sin datos sensibles)" />
      <main className="p-6 lg:p-8 space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        <Panel title="Usuarios" subtitle="Datos reales desde GET /api/usuarios (solo campos no sensibles)">
          {loading ? <div className="text-sm text-[var(--firme-muted)]">Cargando usuarios...</div>
            : usuarios.length === 0 ? <EmptyState icon={UserCog} title="Sin usuarios" description="No hay usuarios activos para mostrar." />
            : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead><tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]"><th className="py-2 pr-3 font-medium">ID</th><th className="py-2 pr-3 font-medium">Usuario</th><th className="py-2 pr-3 font-medium">Nombre</th><th className="py-2 pr-3 font-medium">Rol</th><th className="py-2 font-medium">Activo</th></tr></thead>
                  <tbody>
                    {usuarios.map(u => (
                      <tr key={u.id} className="border-b border-[var(--firme-border)] last:border-0">
                        <td className="py-3 pr-3">#{u.id}</td>
                        <td className="py-3 pr-3">{u.nombreUsuario}</td>
                        <td className="py-3 pr-3">{u.nombre} {u.apellido}</td>
                        <td className="py-3 pr-3">{u.rol}</td>
                        <td className="py-3"><StatusBadge value={u.activo ? 'ACTIVO' : 'INACTIVO'} /></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
        </Panel>
      </main>
    </>
  )
}
