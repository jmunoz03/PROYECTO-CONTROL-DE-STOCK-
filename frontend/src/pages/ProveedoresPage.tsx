import { useEffect, useMemo, useState } from 'react'
import { Eye, Truck } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { getProveedores } from '../services/proveedorService'
import type { ProveedorResponse } from '../types'

export function ProveedoresPage() {
  const [proveedores, setProveedores] = useState<ProveedorResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  const [selected, setSelected] = useState<ProveedorResponse | null>(null)

  useEffect(() => {
    let active = true
    ;(async () => {
      try {
        setLoading(true)
        const data = await getProveedores()
        if (active) { setProveedores(data); setError(null) }
      } catch (e) {
        if (active) setError(e instanceof Error ? e.message : 'No se pudieron cargar los proveedores')
      } finally {
        if (active) setLoading(false)
      }
    })()
    return () => { active = false }
  }, [])

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase()
    if (!q) return proveedores
    return proveedores.filter(p =>
      (p.razonSocial ?? '').toLowerCase().includes(q) || (p.cuit ?? '').toLowerCase().includes(q)
    )
  }, [proveedores, search])

  return (
    <>
      <Header title="Proveedores" subtitle="Gestión y consulta de proveedores" />
      <main className="p-6 lg:p-8 space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}

        <Panel title="Proveedores" subtitle="Datos reales desde GET /api/proveedores">
          <div className="mb-4">
            <input
              value={search}
              onChange={e => setSearch(e.target.value)}
              placeholder="Buscar por razón social o CUIT..."
              className="w-full md:max-w-sm px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm"
            />
          </div>

          {loading ? <div className="text-sm text-[var(--firme-muted)]">Cargando proveedores...</div>
            : proveedores.length === 0 ? <EmptyState icon={Truck} title="Sin proveedores" description="No hay proveedores para mostrar." />
            : filtered.length === 0 ? <EmptyState icon={Truck} title="Sin resultados" description="No hay proveedores que coincidan con la búsqueda." />
            : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                      <th className="py-2 pr-3 font-medium">ID</th>
                      <th className="py-2 pr-3 font-medium">Razón social</th>
                      <th className="py-2 pr-3 font-medium">CUIT</th>
                      <th className="py-2 pr-3 font-medium">Teléfono</th>
                      <th className="py-2 pr-3 font-medium">Email</th>
                      <th className="py-2 font-medium">Acción</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filtered.map(p => (
                      <tr key={p.id} className="border-b border-[var(--firme-border)] last:border-0">
                        <td className="py-3 pr-3">#{p.id}</td>
                        <td className="py-3 pr-3 font-medium">{p.razonSocial}</td>
                        <td className="py-3 pr-3">{p.cuit}</td>
                        <td className="py-3 pr-3 text-[var(--firme-muted)]">{p.telefono || '—'}</td>
                        <td className="py-3 pr-3 text-[var(--firme-muted)]">{p.email || '—'}</td>
                        <td className="py-3">
                          <button type="button" onClick={() => setSelected(p)} className="inline-flex items-center gap-1 text-[var(--firme-primary)] hover:underline">
                            <Eye size={14} /> Ver detalle
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
        </Panel>

        <Panel title="Detalle de proveedor" subtitle={selected ? `Proveedor #${selected.id}` : 'Seleccioná un proveedor para ver su detalle'}>
          {!selected ? <EmptyState icon={Truck} title="Sin proveedor seleccionado" description="Usá “Ver detalle” para consultar un proveedor." />
            : (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-sm">
                <div><span className="text-[var(--firme-muted)]">ID:</span> <span className="font-medium">#{selected.id}</span></div>
                <div><span className="text-[var(--firme-muted)]">Razón social:</span> <span className="font-medium">{selected.razonSocial}</span></div>
                <div><span className="text-[var(--firme-muted)]">CUIT:</span> <span className="font-medium">{selected.cuit}</span></div>
                <div><span className="text-[var(--firme-muted)]">Teléfono:</span> <span className="font-medium">{selected.telefono || '—'}</span></div>
                <div><span className="text-[var(--firme-muted)]">Email:</span> <span className="font-medium">{selected.email || '—'}</span></div>
                <div className="sm:col-span-2"><span className="text-[var(--firme-muted)]">Dirección:</span> <span className="font-medium">{selected.direccion || '—'}</span></div>
              </div>
            )}
        </Panel>
      </main>
    </>
  )
}
