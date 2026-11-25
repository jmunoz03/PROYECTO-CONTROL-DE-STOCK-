import { useEffect, useState } from 'react'
import { Users } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { getClientes } from '../services/clienteService'
import type { ClienteResponse } from '../types'

export function ClientesPage() {
  const [clientes, setClientes] = useState<ClienteResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    ;(async () => {
      try {
        setLoading(true)
        const data = await getClientes()
        if (active) { setClientes(data); setError(null) }
      } catch (e) {
        if (active) setError(e instanceof Error ? e.message : 'No se pudieron cargar los clientes')
      } finally { if (active) setLoading(false) }
    })()
    return () => { active = false }
  }, [])

  return (
    <>
      <Header title="Clientes" subtitle="Listado real de clientes" />
      <main className="p-6 lg:p-8 space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        <Panel title="Clientes" subtitle="Datos reales desde GET /api/clientes">
          {loading ? <div className="text-sm text-[var(--firme-muted)]">Cargando clientes...</div>
            : clientes.length === 0 ? <EmptyState icon={Users} title="Sin clientes" description="No hay clientes para mostrar." />
            : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead><tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]"><th className="py-2 pr-3 font-medium">ID</th><th className="py-2 pr-3 font-medium">Nombre</th><th className="py-2 pr-3 font-medium">Apellido</th><th className="py-2 font-medium">DNI</th></tr></thead>
                  <tbody>
                    {clientes.map(c => (
                      <tr key={c.id} className="border-b border-[var(--firme-border)] last:border-0">
                        <td className="py-3 pr-3">#{c.id}</td><td className="py-3 pr-3">{c.nombre}</td><td className="py-3 pr-3">{c.apellido}</td><td className="py-3">{c.dni}</td>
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
