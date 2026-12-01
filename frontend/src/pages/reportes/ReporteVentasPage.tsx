import { useCallback, useEffect, useState } from 'react'
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid, PieChart, Pie, Cell } from 'recharts'
import { Header } from '../../components/layout/Header'
import { Panel } from '../../components/ui/Panel'
import { StatCard } from '../../components/ui/StatCard'
import { EmptyState } from '../../components/ui/EmptyState'
import { PeriodFilter, type PeriodValue } from '../../components/reportes/PeriodFilter'
import { ExportButtons } from '../../components/reportes/ExportButtons'
import { PaginationBar } from '../../components/reportes/PaginationBar'
import { reporteService } from '../../services/reporteService'
import { formatCurrency, formatDateTime } from '../../utils/format'
import type { VentaReporteResumen, VentaReporteDetalle, ProductoVendidoReporte, ReportePageResponse } from '../../types/reportes'
import { ShoppingBag, DollarSign, Receipt, Ban } from 'lucide-react'

const COLORS = ['#1F3A5F', '#C8A96A', '#4F7CAC', '#7BAE7F', '#D96C6C', '#8B8CFB']

export function ReporteVentasPage() {
  const [period, setPeriod] = useState<PeriodValue>({ periodo: 'ESTE_MES', desde: '', hasta: '' })
  const [estado, setEstado] = useState('')
  const [medioPago, setMedioPago] = useState('')
  const [resumen, setResumen] = useState<VentaReporteResumen | null>(null)
  const [detalle, setDetalle] = useState<ReportePageResponse<VentaReporteDetalle> | null>(null)
  const [productos, setProductos] = useState<ReportePageResponse<ProductoVendidoReporte> | null>(null)
  const [pageDet, setPageDet] = useState(0)
  const [pageProd, setPageProd] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const params = useCallback(() => ({ ...period, estado: estado || undefined, medioPago: medioPago || undefined }), [period, estado, medioPago])

  const load = useCallback(async (pd = pageDet, pp = pageProd) => {
    try {
      setLoading(true); setError(null)
      const p = params()
      const [r, d, pr] = await Promise.all([
        reporteService.ventasResumen(p),
        reporteService.ventasDetalle({ ...p, page: pd, size: 20, sort: 'fecha,desc' }),
        reporteService.ventasProductos({ ...p, page: pp, size: 20, sort: 'unidadesVendidas,desc' }),
      ])
      setResumen(r); setDetalle(d); setProductos(pr)
    } catch (e) { setError(e instanceof Error ? e.message : 'Error cargando reporte de ventas') }
    finally { setLoading(false) }
  }, [params, pageDet, pageProd])

  useEffect(() => { void load(0, 0); setPageDet(0); setPageProd(0) }, [period, estado, medioPago]) // eslint-disable-line

  return (
    <>
      <Header title="Reporte de Ventas" subtitle="Ventas confirmadas, anuladas y detalle por período" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        <Panel title="Filtros" subtitle="Períodos inclusivos en zona horaria Argentina (UTC-3)">
          <div className="space-y-3">
            <PeriodFilter value={period} onChange={setPeriod} />
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
              <label className="text-sm"><span className="text-[var(--firme-muted)]">Estado</span>
                <select className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" value={estado} onChange={e => setEstado(e.target.value)}>
                  <option value="">Todos</option><option value="CONFIRMADA">CONFIRMADA</option><option value="ANULADA">ANULADA</option>
                </select>
              </label>
              <label className="text-sm"><span className="text-[var(--firme-muted)]">Medio de pago</span>
                <select className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" value={medioPago} onChange={e => setMedioPago(e.target.value)}>
                  <option value="">Todos</option><option value="EFECTIVO">EFECTIVO</option><option value="TRANSFERENCIA">TRANSFERENCIA</option><option value="TARJETA">TARJETA</option><option value="OTRO">OTRO</option>
                </select>
              </label>
              <div className="flex items-end"><button type="button" onClick={() => { setPeriod({ periodo: 'ESTE_MES', desde: '', hasta: '' }); setEstado(''); setMedioPago('') }} className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm">Limpiar filtros</button></div>
            </div>
          </div>
        </Panel>

        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
          <StatCard title="Total vendido" value={loading ? '...' : formatCurrency(resumen?.totalVendido ?? 0)} detail="Ventas CONFIRMADAS" icon={DollarSign} />
          <StatCard title="Cantidad ventas" value={loading ? '...' : (resumen?.cantidadVentas ?? 0)} detail="Confirmadas en período" icon={ShoppingBag} />
          <StatCard title="Ticket promedio" value={loading ? '...' : formatCurrency(resumen?.ticketPromedio ?? 0)} detail="Total confirmado / cantidad confirmadas" icon={Receipt} />
          <StatCard title="Anuladas" value={loading ? '...' : (resumen?.cantidadAnuladas ?? 0)} detail={formatCurrency(resumen?.totalAnulado ?? 0)} icon={Ban} tone={(resumen?.cantidadAnuladas ?? 0) > 0 ? 'warning' : 'default'} />
        </div>

        <div className="grid grid-cols-1 xl:grid-cols-2 gap-6">
          <Panel title="Ventas por día" subtitle="Según filtros aplicados (estado efectivo por defecto CONFIRMADA en desglose)">
            <div className="h-72">{(resumen?.porDia?.length ?? 0) === 0 ? <EmptyState title="Sin datos" description="No hay ventas para el período." /> : (
              <ResponsiveContainer width="100%" height="100%"><BarChart data={resumen?.porDia ?? []}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="fecha" tick={{ fontSize: 12 }} /><YAxis tick={{ fontSize: 12 }} /><Tooltip formatter={(v: any) => formatCurrency(Number(v))} /><Bar dataKey="total" fill="#1F3A5F" /></BarChart></ResponsiveContainer>
            )}</div>
          </Panel>
          <Panel title="Ventas por medio de pago" subtitle="Desglose por medio de pago">
            <div className="h-72">{(resumen?.porMedioPago?.length ?? 0) === 0 ? <EmptyState title="Sin datos" description="No hay datos para el período." /> : (
              <ResponsiveContainer width="100%" height="100%"><PieChart><Pie data={resumen?.porMedioPago ?? []} dataKey="total" nameKey="medioPago" outerRadius={100} label={(e: any) => e.medioPago}>{(resumen?.porMedioPago ?? []).map((_, i) => <Cell key={i} fill={COLORS[i % COLORS.length]} />)}</Pie><Tooltip formatter={(v: any) => formatCurrency(Number(v))} /></PieChart></ResponsiveContainer>
            )}</div>
          </Panel>
        </div>

        <Panel title="Detalle de ventas" subtitle="Datos paginados desde backend" action={<ExportButtons disabled={loading} onExportExcel={() => reporteService.exportar('/api/reportes/ventas/detalle/export/excel', params(), 'reporte_ventas_detalle.xlsx')} onExportPdf={() => reporteService.exportar('/api/reportes/ventas/detalle/export/pdf', params(), 'reporte_ventas_detalle.pdf')} />}>
          <div className="overflow-x-auto">
            <table className="w-full text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]"><th className="py-2 pr-2">ID</th><th className="py-2 pr-2">Fecha</th><th className="py-2 pr-2">Estado</th><th className="py-2 pr-2">Cliente</th><th className="py-2 pr-2">Vendedor</th><th className="py-2 pr-2">Medio</th><th className="py-2 pr-2">Items</th><th className="py-2">Total</th></tr></thead>
              <tbody>{(detalle?.content ?? []).map(v => <tr key={v.idVenta} className="border-b border-[var(--firme-border)] last:border-0"><td className="py-2 pr-2">{v.idVenta}</td><td className="py-2 pr-2 whitespace-nowrap">{formatDateTime(v.fecha)}</td><td className="py-2 pr-2">{v.estado}</td><td className="py-2 pr-2">{v.clienteNombre}</td><td className="py-2 pr-2">{v.vendedor}</td><td className="py-2 pr-2">{v.medioPago}</td><td className="py-2 pr-2">{v.cantidadItems}</td><td className="py-2 font-medium">{formatCurrency(v.total)}</td></tr>)}</tbody></table>
          </div>
          {!loading && (detalle?.content.length ?? 0) === 0 && <EmptyState title="Sin ventas" description="No hay ventas para los filtros seleccionados." />}
          {detalle && <PaginationBar page={detalle.page} totalPages={detalle.totalPages} totalElements={detalle.totalElements} onPage={(p) => { setPageDet(p); void load(p, pageProd) }} />}
        </Panel>

        <Panel title="Productos vendidos" subtitle="Agregado por variante (solo CONFIRMADA por defecto)" action={<ExportButtons disabled={loading} onExportExcel={() => reporteService.exportar('/api/reportes/ventas/productos/export/excel', params(), 'reporte_ventas_productos.xlsx')} onExportPdf={() => reporteService.exportar('/api/reportes/ventas/productos/export/pdf', params(), 'reporte_ventas_productos.pdf')} />}>
          <div className="overflow-x-auto">
            <table className="w-full text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]"><th className="py-2 pr-2">Producto</th><th className="py-2 pr-2">SKU</th><th className="py-2 pr-2">Talle</th><th className="py-2 pr-2">Color</th><th className="py-2 pr-2">Categoría</th><th className="py-2 pr-2">Unid.</th><th className="py-2">Importe</th></tr></thead>
              <tbody>{(productos?.content ?? []).map((p, i) => <tr key={`${p.varianteId}-${i}`} className="border-b border-[var(--firme-border)] last:border-0"><td className="py-2 pr-2">{p.productoNombre}</td><td className="py-2 pr-2">{p.sku}</td><td className="py-2 pr-2">{p.talle}</td><td className="py-2 pr-2">{p.color}</td><td className="py-2 pr-2">{p.categoria}</td><td className="py-2 pr-2">{p.unidadesVendidas}</td><td className="py-2 font-medium">{formatCurrency(p.importeVendido)}</td></tr>)}</tbody></table>
          </div>
          {!loading && (productos?.content.length ?? 0) === 0 && <EmptyState title="Sin productos" description="No hay productos vendidos para los filtros seleccionados." />}
          {productos && <PaginationBar page={productos.page} totalPages={productos.totalPages} totalElements={productos.totalElements} onPage={(p) => { setPageProd(p); void load(pageDet, p) }} />}
        </Panel>
      </main>
    </>
  )
}
