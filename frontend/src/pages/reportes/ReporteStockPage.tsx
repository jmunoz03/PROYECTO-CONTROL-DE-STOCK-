import { useEffect, useState } from 'react'
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid } from 'recharts'
import { Header } from '../../components/layout/Header'
import { Panel } from '../../components/ui/Panel'
import { StatCard } from '../../components/ui/StatCard'
import { EmptyState } from '../../components/ui/EmptyState'
import { ExportButtons } from '../../components/reportes/ExportButtons'
import { PaginationBar } from '../../components/reportes/PaginationBar'
import { reporteService } from '../../services/reporteService'
import { formatCurrency } from '../../utils/format'
import type { StockReporteResumen, StockReporteDetalle, StockCategoriaReporte, StockMarcaReporte, ReportePageResponse } from '../../types/reportes'
import { Boxes, AlertTriangle, XCircle, CheckCircle2 } from 'lucide-react'

export function ReporteStockPage() {
  const [estadoStock, setEstadoStock] = useState('')
  const [resumen, setResumen] = useState<StockReporteResumen | null>(null)
  const [detalle, setDetalle] = useState<ReportePageResponse<StockReporteDetalle> | null>(null)
  const [categorias, setCategorias] = useState<StockCategoriaReporte[]>([])
  const [marcas, setMarcas] = useState<StockMarcaReporte[]>([])
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const params = () => ({ estadoStock: estadoStock || undefined })
  const load = async (p = page) => {
    try { setLoading(true); setError(null)
      const [r, d, c, m] = await Promise.all([reporteService.stockResumen(params()), reporteService.stockDetalle({ ...params(), page: p, size: 20, sort: 'stockActual,asc' }), reporteService.stockCategorias(), reporteService.stockMarcas()])
      setResumen(r); setDetalle(d); setCategorias(c); setMarcas(m)
    } catch (e) { setError(e instanceof Error ? e.message : 'Error cargando reporte de stock') }
    finally { setLoading(false) }
  }
  useEffect(() => { void load(0); setPage(0) }, [estadoStock]) // eslint-disable-line

  return (
    <>
      <Header title="Reporte de Stock" subtitle="Stock actual, alertas y distribución (solo lectura)" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
          <StatCard title="Stock total" value={loading ? '...' : (resumen?.stockTotal ?? 0)} detail="Unidades en variantes" icon={Boxes} />
          <StatCard title="Con stock" value={loading ? '...' : (resumen?.variantesConStock ?? 0)} detail="Variantes con stock > 0" icon={CheckCircle2} />
          <StatCard title="Sin stock" value={loading ? '...' : (resumen?.variantesSinStock ?? 0)} detail="StockActual = 0 (crítico)" icon={XCircle} tone={(resumen?.variantesSinStock ?? 0) > 0 ? 'danger' : 'default'} />
          <StatCard title="Stock bajo" value={loading ? '...' : (resumen?.variantesStockBajo ?? 0)} detail="StockActual <= StockMinimo" icon={AlertTriangle} tone={(resumen?.variantesStockBajo ?? 0) > 0 ? 'warning' : 'default'} />
        </div>

        <div className="grid grid-cols-1 xl:grid-cols-2 gap-6">
          <Panel title="Stock por categoría"><div className="h-72">{categorias.length === 0 ? <EmptyState title="Sin datos" description="No hay categorías." /> : <ResponsiveContainer width="100%" height="100%"><BarChart data={categorias}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="categoria" tick={{ fontSize: 11 }} /><YAxis tick={{ fontSize: 12 }} /><Tooltip /><Bar dataKey="stockTotal" fill="#1F3A5F" /></BarChart></ResponsiveContainer>}</div></Panel>
          <Panel title="Stock por marca"><div className="h-72">{marcas.length === 0 ? <EmptyState title="Sin datos" description="No hay marcas." /> : <ResponsiveContainer width="100%" height="100%"><BarChart data={marcas}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="marca" tick={{ fontSize: 11 }} /><YAxis tick={{ fontSize: 12 }} /><Tooltip /><Bar dataKey="stockTotal" fill="#4F7CAC" /></BarChart></ResponsiveContainer>}</div></Panel>
        </div>

        <Panel title="Detalle de stock por variante" action={<ExportButtons disabled={loading} onExportExcel={() => reporteService.exportar('/api/reportes/stock/detalle/export/excel', params(), 'reporte_stock_detalle.xlsx')} onExportPdf={() => reporteService.exportar('/api/reportes/stock/detalle/export/pdf', params(), 'reporte_stock_detalle.pdf')} />}>
          <div className="mb-3 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
            <label className="text-sm"><span className="text-[var(--firme-muted)]">Estado stock</span><select className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" value={estadoStock} onChange={e => setEstadoStock(e.target.value)}><option value="">Todos</option><option value="SIN_STOCK">Sin stock</option><option value="STOCK_BAJO">Stock bajo</option><option value="STOCK_SUFICIENTE">Stock suficiente</option></select></label>
          </div>
          <div className="overflow-x-auto"><table className="w-full text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b"><th className="py-2 pr-2">Producto</th><th className="py-2 pr-2">SKU</th><th className="py-2 pr-2">Talle</th><th className="py-2 pr-2">Color</th><th className="py-2 pr-2">Stock</th><th className="py-2 pr-2">Mín.</th><th className="py-2 pr-2">Precio</th><th className="py-2">Estado</th></tr></thead>
            <tbody>{(detalle?.content ?? []).map(s => <tr key={s.varianteId} className="border-b last:border-0"><td className="py-2 pr-2">{s.productoNombre}</td><td className="py-2 pr-2">{s.sku}</td><td className="py-2 pr-2">{s.talle}</td><td className="py-2 pr-2">{s.color}</td><td className="py-2 pr-2 font-medium">{s.stockActual}</td><td className="py-2 pr-2">{s.stockMinimo}</td><td className="py-2 pr-2">{formatCurrency(s.precioVenta)}</td><td className="py-2">{s.estadoStock}</td></tr>)}</tbody></table></div>
          {!loading && (detalle?.content.length ?? 0) === 0 && <EmptyState title="Sin variantes" description="No hay variantes para los filtros seleccionados." />}
          {detalle && <PaginationBar page={detalle.page} totalPages={detalle.totalPages} totalElements={detalle.totalElements} onPage={(p) => { setPage(p); void load(p) }} />}
        </Panel>
      </main>
    </>
  )
}
