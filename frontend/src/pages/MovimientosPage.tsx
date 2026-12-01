import { useEffect, useMemo, useState } from 'react'
import { ArrowLeftRight } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { StatusBadge } from '../components/ui/StatusBadge'
import { getMovimientos } from '../services/movimientoService'
import { formatDateTime } from '../utils/format'
import type { MovimientoStockResponse } from '../types'

export function MovimientosPage() {
  const [items, setItems] = useState<MovimientoStockResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    ;(async () => {
      try { setLoading(true); const data = await getMovimientos(); if (active) { setItems(data); setError(null) } }
      catch (e) { if (active) setError(e instanceof Error ? e.message : 'No se pudieron cargar movimientos') }
      finally { if (active) setLoading(false) }
    })()
    return () => { active = false }
  }, [])

  const sorted = useMemo(() => [...items].sort((a, b) => {
    const da = new Date(a.fecha).getTime(); const db = new Date(b.fecha).getTime()
    if (!Number.isNaN(da) && !Number.isNaN(db) && da !== db) return db - da
    return b.id - a.id
  }), [items])

  return (
    <>
      <Header title="Movimientos" subtitle="Entradas, salidas, ajustes y devoluciones" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        <Panel title="Movimientos de stock" subtitle="Datos reales desde GET /api/movimientos-stock">
          {loading ? <div className="text-sm text-[var(--firme-muted)]">Cargando movimientos...</div>
            : sorted.length === 0 ? <EmptyState icon={ArrowLeftRight} title="Sin movimientos" description="No hay movimientos para mostrar." />
            : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead><tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]"><th className="py-2 pr-3 font-medium">ID</th><th className="py-2 pr-3 font-medium">Fecha</th><th className="py-2 pr-3 font-medium">Producto</th><th className="py-2 pr-3 font-medium">Talle</th><th className="py-2 pr-3 font-medium">Tipo</th><th className="py-2 pr-3 font-medium">Cant.</th><th className="py-2 font-medium">Obs.</th></tr></thead>
                  <tbody>{sorted.map(m => (
                    <tr key={m.id} className="border-b border-[var(--firme-border)] last:border-0">
                      <td className="py-3 pr-3">#{m.id}</td>
                      <td className="py-3 pr-3 whitespace-nowrap text-[var(--firme-muted)]">{formatDateTime(m.fecha)}</td>
                      <td className="py-3 pr-3">{m.productoNombre}</td>
                      <td className="py-3 pr-3">{m.talle}</td>
                      <td className="py-3 pr-3"><StatusBadge value={m.tipo} /></td>
                      <td className="py-3 pr-3 font-medium">{m.cantidad}</td>
                      <td className="py-3 text-[var(--firme-muted)]">{m.observacion || '—'}</td>
                    </tr>
                  ))}</tbody>
                </table>
              </div>
            )}
        </Panel>
      </main>
    </>
  )
}
