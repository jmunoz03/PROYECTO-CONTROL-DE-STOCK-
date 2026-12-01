import { useEffect, useState } from 'react'
import { Header } from '../../components/layout/Header'
import { Panel } from '../../components/ui/Panel'
import { StatCard } from '../../components/ui/StatCard'
import { EmptyState } from '../../components/ui/EmptyState'
import { PeriodFilter, type PeriodValue } from '../../components/reportes/PeriodFilter'
import { ExportButtons } from '../../components/reportes/ExportButtons'
import { PaginationBar } from '../../components/reportes/PaginationBar'
import { reporteService } from '../../services/reporteService'
import { formatCurrency, formatDateTime } from '../../utils/format'
import type { MargenResumen, MargenDetalle, ReportePageResponse } from '../../types/reportes'
import { DollarSign, TrendingUp, AlertCircle } from 'lucide-react'

export function ReporteGananciasPage() {
  const [period, setPeriod] = useState<PeriodValue>({ periodo: 'ESTE_MES', desde: '', hasta: '' })
  const [resumen, setResumen] = useState<MargenResumen | null>(null)
  const [detalle, setDetalle] = useState<ReportePageResponse<MargenDetalle> | null>(null)
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const params = () => ({ ...period })
  const load = async (p = page) => {
    try { setLoading(true); setError(null)
      const [r, d] = await Promise.all([reporteService.margenResumen(params()), reporteService.margenDetalle({ ...params(), page: p, size: 20, sort: 'fecha,desc' })])
      setResumen(r); setDetalle(d)
    } catch (e) { setError(e instanceof Error ? e.message : 'Error cargando ganancias estimadas') }
    finally { setLoading(false) }
  }
  useEffect(() => { void load(0); setPage(0) }, [period]) // eslint-disable-line

  return (
    <>
      <Header title="Ganancias estimadas" subtitle="Solo Administrador — cálculo estimado por último costo recibido" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        <div className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800 flex gap-2">
          <AlertCircle size={16} className="mt-0.5 shrink-0" />
          <span><strong>{resumen?.advertencia || 'MARGEN ESTIMADO — CALCULADO CON EL ÚLTIMO COSTO RECIBIDO'}</strong>. No es ganancia contable ni rentabilidad exacta. Una compra futura puede alterar el margen estimado de períodos anteriores.</span>
        </div>
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        <Panel title="Filtros"><PeriodFilter value={period} onChange={setPeriod} /></Panel>

        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
          <StatCard title="Ingreso neto" value={loading ? '...' : formatCurrency(resumen?.ingresoNeto ?? 0)} detail="Ventas CONFIRMADAS con costo de referencia" icon={DollarSign} />
          <StatCard title="Costo estimado" value={loading ? '...' : formatCurrency(resumen?.costoEstimado ?? 0)} detail="Último costo recibido por variante" icon={DollarSign} />
          <StatCard title="Margen bruto estimado" value={loading ? '...' : formatCurrency(resumen?.margenBrutoEstimado ?? 0)} detail={`${(resumen?.margenPorcentual ?? 0).toFixed(2)}%`} icon={TrendingUp} />
          <StatCard title="Sin costo referencia" value={loading ? '...' : (resumen?.ventasSinCostoReferencia ?? 0)} detail={formatCurrency(resumen?.importeSinCostoReferencia ?? 0)} icon={AlertCircle} tone={(resumen?.ventasSinCostoReferencia ?? 0) > 0 ? 'warning' : 'default'} />
        </div>

        <Panel title="Detalle por venta" action={<ExportButtons disabled={loading} onExportExcel={() => reporteService.exportar('/api/reportes/ganancias/detalle/export/excel', params(), 'reporte_ganancias_detalle.xlsx')} onExportPdf={() => reporteService.exportar('/api/reportes/ganancias/detalle/export/pdf', params(), 'reporte_ganancias_detalle.pdf')} />}>
          <div className="overflow-x-auto"><table className="w-full text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b"><th className="py-2 pr-2">Venta</th><th className="py-2 pr-2">Fecha</th><th className="py-2 pr-2">Cliente</th><th className="py-2 pr-2">Ingreso neto</th><th className="py-2 pr-2">Costo est.</th><th className="py-2 pr-2">Margen</th><th className="py-2 pr-2">%</th><th className="py-2">Costo ref.</th></tr></thead>
            <tbody>{(detalle?.content ?? []).map(m => <tr key={m.ventaId} className="border-b last:border-0"><td className="py-2 pr-2">{m.ventaId}</td><td className="py-2 pr-2">{formatDateTime(m.fecha)}</td><td className="py-2 pr-2">{m.cliente}</td><td className="py-2 pr-2">{formatCurrency(m.ingresoNeto)}</td><td className="py-2 pr-2">{m.tieneCostoReferencia ? formatCurrency(m.costoEstimado) : '-'}</td><td className="py-2 pr-2">{m.tieneCostoReferencia ? formatCurrency(m.margenBrutoEstimado) : '-'}</td><td className="py-2 pr-2">{m.tieneCostoReferencia ? `${m.margenPorcentual.toFixed(2)}%` : '-'}</td><td className="py-2">{m.tieneCostoReferencia ? 'Sí' : 'Sin costo de referencia'}</td></tr>)}</tbody></table></div>
          {!loading && (detalle?.content.length ?? 0) === 0 && <EmptyState title="Sin datos" description="No hay ventas confirmadas para el período." />}
          {detalle && <PaginationBar page={detalle.page} totalPages={detalle.totalPages} totalElements={detalle.totalElements} onPage={(p) => { setPage(p); void load(p) }} />}
        </Panel>
      </main>
    </>
  )
}
