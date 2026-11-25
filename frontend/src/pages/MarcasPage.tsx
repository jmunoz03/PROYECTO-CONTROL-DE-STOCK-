import { useEffect, useState } from 'react'
import { BadgePercent } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { getMarcas } from '../services/productService'
import type { MarcaResponse } from '../types'

export function MarcasPage() {
  const [items, setItems] = useState<MarcaResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    ;(async () => {
      try { setLoading(true); const data = await getMarcas(); if (active) { setItems(data); setError(null) } }
      catch (e) { if (active) setError(e instanceof Error ? e.message : 'No se pudieron cargar marcas') }
      finally { if (active) setLoading(false) }
    })()
    return () => { active = false }
  }, [])

  return (
    <>
      <Header title="Marcas" subtitle="Marcas comerciales" />
      <main className="p-6 lg:p-8 space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        <Panel title="Marcas" subtitle="Datos reales desde GET /api/marcas">
          {loading ? <div className="text-sm text-[var(--firme-muted)]">Cargando marcas...</div>
            : items.length === 0 ? <EmptyState icon={BadgePercent} title="Sin marcas" description="No hay marcas para mostrar." />
            : <div className="overflow-x-auto"><table className="w-full text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]"><th className="py-2 pr-3 font-medium">ID</th><th className="py-2 font-medium">Nombre</th></tr></thead><tbody>{items.map(m => (<tr key={m.id} className="border-b border-[var(--firme-border)] last:border-0"><td className="py-3 pr-3">#{m.id}</td><td className="py-3 font-medium">{m.nombre}</td></tr>))}</tbody></table></div>}
        </Panel>
      </main>
    </>
  )
}
