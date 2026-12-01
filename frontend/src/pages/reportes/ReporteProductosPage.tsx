import { useEffect, useState } from 'react'
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid } from 'recharts'
import { Header } from '../../components/layout/Header'
import { Panel } from '../../components/ui/Panel'
import { EmptyState } from '../../components/ui/EmptyState'
import { PeriodFilter, type PeriodValue } from '../../components/reportes/PeriodFilter'
import { ExportButtons } from '../../components/reportes/ExportButtons'
import { PaginationBar } from '../../components/reportes/PaginationBar'
import { reporteService } from '../../services/reporteService'
import { formatCurrency } from '../../utils/format'
import type { ProductoVendidoReporte, ReportePageResponse } from '../../types/reportes'

export function ReporteProductosPage() {
  const [period, setPeriod] = useState<PeriodValue>({ periodo: 'ESTE_MES', desde: '', hasta: '' })
  const [top, setTop] = useState(10)
  const [ordenPor, setOrdenPor] = useState('unidades')
  const [data, setData] = useState<ReportePageResponse<ProductoVendidoReporte> | null>(null)
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const params = () => ({ ...period, top, ordenPor })
  const load = async (p = page) => {
    try { setLoading(true); setError(null); setData(await reporteService.ranking({ ...params(), page: p, size: 20 })) }
    catch (e) { setError(e instanceof Error ? e.message : 'Error cargando ranking') }
    finally { setLoading(false) }
  }
  useEffect(() => { void load(0); setPage(0) }, [period, top, ordenPor]) // eslint-disable-line

  return (
    <>
      <Header title="Productos más vendidos" subtitle="Ranking por unidades o importe (solo ventas CONFIRMADAS)" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        <Panel title="Filtros"><div className="space-y-3"><PeriodFilter value={period} onChange={setPeriod} />
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
            <label className="text-sm"><span className="text-[var(--firme-muted)]">Top</span><select className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" value={top} onChange={e => setTop(Number(e.target.value))}>{[5,10,20,50,100].map(n => <option key={n} value={n}>{n}</option>)}</select></label>
            <label className="text-sm"><span className="text-[var(--firme-muted)]">Ordenar por</span><select className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" value={ordenPor} onChange={e => setOrdenPor(e.target.value)}><option value="unidades">Unidades</option><option value="importe">Importe</option></select></label>
          </div></div></Panel>

        <Panel title="Ranking" action={<ExportButtons disabled={loading} onExportExcel={() => reporteService.exportar('/api/reportes/productos-mas-vendidos/export/excel', params(), 'reporte_ranking.xlsx')} onExportPdf={() => reporteService.exportar('/api/reportes/productos-mas-vendidos/export/pdf', params(), 'reporte_ranking.pdf')} />}>
          <div className="h-72 mb-4">{(data?.content?.length ?? 0) === 0 ? <EmptyState title="Sin datos" description="No hay ventas confirmadas para el período." /> : (
            <ResponsiveContainer width="100%" height="100%"><BarChart data={data?.content ?? []}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="sku" tick={{ fontSize: 11 }} /><YAxis tick={{ fontSize: 12 }} /><Tooltip /><Bar dataKey={ordenPor === 'importe' ? 'importeVendido' : 'unidadesVendidas'} fill="#C8A96A" /></BarChart></ResponsiveContainer>
          )}</div>
          <div className="overflow-x-auto"><table className="w-full text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b"><th className="py-2 pr-2">Producto</th><th className="py-2 pr-2">SKU</th><th className="py-2 pr-2">Talle</th><th className="py-2 pr-2">Color</th><th className="py-2 pr-2">Categoría</th><th className="py-2 pr-2">Unidades</th><th className="py-2">Importe</th></tr></thead>
            <tbody>{(data?.content ?? []).map((p, i) => <tr key={`${p.varianteId}-${i}`} className="border-b last:border-0"><td className="py-2 pr-2">{p.productoNombre}</td><td className="py-2 pr-2">{p.sku}</td><td className="py-2 pr-2">{p.talle}</td><td className="py-2 pr-2">{p.color}</td><td className="py-2 pr-2">{p.categoria}</td><td className="py-2 pr-2 font-medium">{p.unidadesVendidas}</td><td className="py-2">{formatCurrency(p.importeVendido)}</td></tr>)}</tbody></table></div>
          {data && <PaginationBar page={data.page} totalPages={data.totalPages} totalElements={data.totalElements} onPage={(p) => { setPage(p); void load(p) }} />}
        </Panel>
      </main>
    </>
  )
}
