import { useEffect, useState } from 'react'
import { Tags } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { getCategorias } from '../services/productService'
import type { CategoriaResponse } from '../types'

export function CategoriasPage() {
  const [items, setItems] = useState<CategoriaResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    ;(async () => {
      try { setLoading(true); const data = await getCategorias(); if (active) { setItems(data); setError(null) } }
      catch (e) { if (active) setError(e instanceof Error ? e.message : 'No se pudieron cargar categorías') }
      finally { if (active) setLoading(false) }
    })()
    return () => { active = false }
  }, [])

  return (
    <>
      <Header title="Categorías" subtitle="Clasificación de productos" />
      <main className="p-6 lg:p-8 space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        <Panel title="Categorías" subtitle="Datos reales desde GET /categorias">
          {loading ? <div className="text-sm text-[var(--firme-muted)]">Cargando categorías...</div>
            : items.length === 0 ? <EmptyState icon={Tags} title="Sin categorías" description="No hay categorías para mostrar." />
            : <div className="overflow-x-auto"><table className="w-full text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]"><th className="py-2 pr-3 font-medium">ID</th><th className="py-2 pr-3 font-medium">Nombre</th><th className="py-2 font-medium">Descripción</th></tr></thead><tbody>{items.map(c => (<tr key={c.id} className="border-b border-[var(--firme-border)] last:border-0"><td className="py-3 pr-3">#{c.id}</td><td className="py-3 pr-3 font-medium">{c.nombre}</td><td className="py-3 text-[var(--firme-muted)]">{c.descripcion || '—'}</td></tr>))}</tbody></table></div>}
        </Panel>
      </main>
    </>
  )
}
