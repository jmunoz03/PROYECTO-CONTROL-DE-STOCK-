import { useEffect, useState } from 'react'
import { Header } from '../../components/layout/Header'
import { Panel } from '../../components/ui/Panel'
import { EmptyState } from '../../components/ui/EmptyState'
import { PeriodFilter, type PeriodValue } from '../../components/reportes/PeriodFilter'
import { ExportButtons } from '../../components/reportes/ExportButtons'
import { PaginationBar } from '../../components/reportes/PaginationBar'
import { reporteService } from '../../services/reporteService'
import { formatDateTime } from '../../utils/format'
import type { MovimientoReporte, ReportePageResponse } from '../../types/reportes'

export function ReporteMovimientosPage() {
  const [period, setPeriod] = useState<PeriodValue>({ periodo: 'ESTE_MES', desde: '', hasta: '' })
  const [tipoMovimiento, setTipoMovimiento] = useState('')
  const [data, setData] = useState<ReportePageResponse<MovimientoReporte> | null>(null)
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const params = () => ({ ...period, tipoMovimiento: tipoMovimiento || undefined })
  const load = async (p = page) => {
    try { setLoading(true); setError(null); setData(await reporteService.movimientos({ ...params(), page: p, size: 20, sort: 'fecha,desc' })) }
    catch (e) { setError(e instanceof Error ? e.message : 'Error cargando movimientos') }
    finally { setLoading(false) }
  }
  useEffect(() => { void load(0); setPage(0) }, [period, tipoMovimiento]) // eslint-disable-line

  return (
    <>
      <Header title="Reporte de Movimientos" subtitle="Historial read-only de movimientos de stock" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        <Panel title="Filtros"><div className="space-y-3"><PeriodFilter value={period} onChange={setPeriod} />
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3"><label className="text-sm"><span className="text-[var(--firme-muted)]">Tipo movimiento</span>
            <select className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" value={tipoMovimiento} onChange={e => setTipoMovimiento(e.target.value)}>
              <option value="">Todos</option>{['ENTRADA','SALIDA','AJUSTE','DEVOLUCION','VENTA'].map(t => <option key={t} value={t}>{t}</option>)}
            </select></label></div></div></Panel>

        <Panel title="Movimientos" action={<ExportButtons disabled={loading} onExportExcel={() => reporteService.exportar('/api/reportes/movimientos/export/excel', params(), 'reporte_movimientos.xlsx')} onExportPdf={() => reporteService.exportar('/api/reportes/movimientos/export/pdf', params(), 'reporte_movimientos.pdf')} />}>
          <div className="overflow-x-auto"><table className="w-full text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b"><th className="py-2 pr-2">Fecha</th><th className="py-2 pr-2">Producto</th><th className="py-2 pr-2">SKU</th><th className="py-2 pr-2">Tipo</th><th className="py-2 pr-2">Cant.</th><th className="py-2 pr-2">Usuario</th><th className="py-2 pr-2">Compra</th><th className="py-2 pr-2">Venta</th><th className="py-2">Obs.</th></tr></thead>
            <tbody>{(data?.content ?? []).map(m => <tr key={m.idMovimiento} className="border-b last:border-0"><td className="py-2 pr-2 whitespace-nowrap">{formatDateTime(m.fecha)}</td><td className="py-2 pr-2">{m.productoNombre}</td><td className="py-2 pr-2">{m.sku}</td><td className="py-2 pr-2">{m.tipoMovimiento}</td><td className="py-2 pr-2 font-medium">{m.cantidad}</td><td className="py-2 pr-2">{m.usuarioNombre}</td><td className="py-2 pr-2">{m.idCompra ?? '-'}</td><td className="py-2 pr-2">{m.idVenta ?? '-'}</td><td className="py-2 max-w-[200px] truncate" title={m.observacion ?? ''}>{m.observacion || '-'}</td></tr>)}</tbody></table></div>
          {!loading && (data?.content.length ?? 0) === 0 && <EmptyState title="Sin movimientos" description="No hay movimientos para los filtros seleccionados." />}
          {data && <PaginationBar page={data.page} totalPages={data.totalPages} totalElements={data.totalElements} onPage={(p) => { setPage(p); void load(p) }} />}
        </Panel>
      </main>
    </>
  )
}
