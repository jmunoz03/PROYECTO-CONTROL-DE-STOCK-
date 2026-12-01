import { useCallback, useEffect, useState } from 'react'
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid } from 'recharts'
import { Header } from '../../components/layout/Header'
import { Panel } from '../../components/ui/Panel'
import { StatCard } from '../../components/ui/StatCard'
import { EmptyState } from '../../components/ui/EmptyState'
import { PeriodFilter, type PeriodValue } from '../../components/reportes/PeriodFilter'
import { ExportButtons } from '../../components/reportes/ExportButtons'
import { PaginationBar } from '../../components/reportes/PaginationBar'
import { reporteService } from '../../services/reporteService'
import { formatCurrency, formatDateTime } from '../../utils/format'
import type { CompraReporteResumen, CompraReporteDetalle, CompraProductoReporte, ReportePageResponse } from '../../types/reportes'
import { ShoppingCart, DollarSign, Clock, Ban } from 'lucide-react'

export function ReporteComprasPage() {
  const [period, setPeriod] = useState<PeriodValue>({ periodo: 'ESTE_MES', desde: '', hasta: '' })
  const [estado, setEstado] = useState('')
  const [resumen, setResumen] = useState<CompraReporteResumen | null>(null)
  const [detalle, setDetalle] = useState<ReportePageResponse<CompraReporteDetalle> | null>(null)
  const [productos, setProductos] = useState<ReportePageResponse<CompraProductoReporte> | null>(null)
  const [pageDet, setPageDet] = useState(0)
  const [pageProd, setPageProd] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const params = useCallback(() => ({ ...period, estado: estado || undefined }), [period, estado])
  const load = useCallback(async (pd = pageDet, pp = pageProd) => {
    try {
      setLoading(true); setError(null)
      const p = params()
      const [r, d, pr] = await Promise.all([
        reporteService.comprasResumen(p),
        reporteService.comprasDetalle({ ...p, page: pd, size: 20, sort: 'fecha,desc' }),
        reporteService.comprasProductos({ ...p, page: pp, size: 20, sort: 'unidadesCompradas,desc' }),
      ])
      setResumen(r); setDetalle(d); setProductos(pr)
    } catch (e) { setError(e instanceof Error ? e.message : 'Error cargando reporte de compras') }
    finally { setLoading(false) }
  }, [params, pageDet, pageProd])
  useEffect(() => { void load(0, 0); setPageDet(0); setPageProd(0) }, [period, estado]) // eslint-disable-line

  return (
    <>
      <Header title="Reporte de Compras" subtitle="Compras recibidas, pendientes y anuladas" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}
        <Panel title="Filtros"><div className="space-y-3"><PeriodFilter value={period} onChange={setPeriod} />
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
            <label className="text-sm"><span className="text-[var(--firme-muted)]">Estado</span><select className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" value={estado} onChange={e => setEstado(e.target.value)}><option value="">Todos</option><option value="RECIBIDA">RECIBIDA</option><option value="PENDIENTE">PENDIENTE</option><option value="ANULADA">ANULADA</option></select></label>
            <div className="flex items-end"><button type="button" onClick={() => { setPeriod({ periodo: 'ESTE_MES', desde: '', hasta: '' }); setEstado('') }} className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm">Limpiar filtros</button></div>
          </div></div></Panel>

        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
          <StatCard title="Total recibido" value={loading ? '...' : formatCurrency(resumen?.totalRecibido ?? 0)} detail={`${resumen?.cantidadRecibidas ?? 0} compras`} icon={DollarSign} />
          <StatCard title="Recibidas" value={loading ? '...' : (resumen?.cantidadRecibidas ?? 0)} detail="Compras efectivas" icon={ShoppingCart} />
          <StatCard title="Pendientes" value={loading ? '...' : (resumen?.cantidadPendientes ?? 0)} detail={formatCurrency(resumen?.totalPendiente ?? 0)} icon={Clock} tone={(resumen?.cantidadPendientes ?? 0) > 0 ? 'warning' : 'default'} />
          <StatCard title="Anuladas" value={loading ? '...' : (resumen?.cantidadAnuladas ?? 0)} detail={formatCurrency(resumen?.totalAnulado ?? 0)} icon={Ban} />
        </div>

        <Panel title="Compras por día" subtitle="Desglose por estado efectivo seleccionado (por defecto RECIBIDA)">
          <div className="h-72">{(resumen?.porDia?.length ?? 0) === 0 ? <EmptyState title="Sin datos" description="No hay compras para el período." /> : (
            <ResponsiveContainer width="100%" height="100%"><BarChart data={resumen?.porDia ?? []}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="fecha" tick={{ fontSize: 12 }} /><YAxis tick={{ fontSize: 12 }} /><Tooltip formatter={(v: any) => formatCurrency(Number(v))} /><Bar dataKey="total" fill="#4F7CAC" /></BarChart></ResponsiveContainer>
          )}</div>
        </Panel>

        <Panel title="Detalle de compras" action={<ExportButtons disabled={loading} onExportExcel={() => reporteService.exportar('/api/reportes/compras/detalle/export/excel', params(), 'reporte_compras_detalle.xlsx')} onExportPdf={() => reporteService.exportar('/api/reportes/compras/detalle/export/pdf', params(), 'reporte_compras_detalle.pdf')} />}>
          <div className="overflow-x-auto"><table className="w-full text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b"><th className="py-2 pr-2">ID</th><th className="py-2 pr-2">Fecha</th><th className="py-2 pr-2">Estado</th><th className="py-2 pr-2">Proveedor</th><th className="py-2 pr-2">Usuario</th><th className="py-2 pr-2">Comprobante</th><th className="py-2">Total</th></tr></thead>
            <tbody>{(detalle?.content ?? []).map(c => <tr key={c.idCompra} className="border-b last:border-0"><td className="py-2 pr-2">{c.idCompra}</td><td className="py-2 pr-2">{formatDateTime(c.fecha)}</td><td className="py-2 pr-2">{c.estado}</td><td className="py-2 pr-2">{c.proveedorNombre}</td><td className="py-2 pr-2">{c.usuarioNombre}</td><td className="py-2 pr-2">{c.nroComprobante || '-'}</td><td className="py-2 font-medium">{formatCurrency(c.total)}</td></tr>)}</tbody></table></div>
          {!loading && (detalle?.content.length ?? 0) === 0 && <EmptyState title="Sin compras" description="No hay compras para los filtros seleccionados." />}
          {detalle && <PaginationBar page={detalle.page} totalPages={detalle.totalPages} totalElements={detalle.totalElements} onPage={(p) => { setPageDet(p); void load(p, pageProd) }} />}
        </Panel>

        <Panel title="Productos comprados" action={<ExportButtons disabled={loading} onExportExcel={() => reporteService.exportar('/api/reportes/compras/productos/export/excel', params(), 'reporte_compras_productos.xlsx')} onExportPdf={() => reporteService.exportar('/api/reportes/compras/productos/export/pdf', params(), 'reporte_compras_productos.pdf')} />}>
          <div className="overflow-x-auto"><table className="w-full text-sm"><thead><tr className="text-left text-[var(--firme-muted)] border-b"><th className="py-2 pr-2">Producto</th><th className="py-2 pr-2">SKU</th><th className="py-2 pr-2">Categoría</th><th className="py-2 pr-2">Unid.</th><th className="py-2 pr-2">Costo total</th><th className="py-2">Costo prom.</th></tr></thead>
            <tbody>{(productos?.content ?? []).map((p, i) => <tr key={`${p.varianteId}-${i}`} className="border-b last:border-0"><td className="py-2 pr-2">{p.productoNombre}</td><td className="py-2 pr-2">{p.sku}</td><td className="py-2 pr-2">{p.categoria}</td><td className="py-2 pr-2">{p.unidadesCompradas}</td><td className="py-2 pr-2">{formatCurrency(p.costoTotal)}</td><td className="py-2">{formatCurrency(p.costoPromedio)}</td></tr>)}</tbody></table></div>
          {!loading && (productos?.content.length ?? 0) === 0 && <EmptyState title="Sin productos" description="No hay productos comprados para los filtros seleccionados." />}
          {productos && <PaginationBar page={productos.page} totalPages={productos.totalPages} totalElements={productos.totalElements} onPage={(p) => { setPageProd(p); void load(pageDet, p) }} />}
        </Panel>
      </main>
    </>
  )
}
