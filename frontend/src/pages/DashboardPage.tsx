import { useEffect, useState } from 'react'
import { AlertTriangle, Boxes, Package, ShoppingBag, ShoppingCart, ArrowLeftRight, Activity, DollarSign, TrendingUp } from 'lucide-react'
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid, PieChart, Pie, Cell, LineChart, Line } from 'recharts'
import { Header } from '../components/layout/Header'
import { StatCard } from '../components/ui/StatCard'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { StatusBadge } from '../components/ui/StatusBadge'
import { PeriodFilter, type PeriodValue } from '../components/reportes/PeriodFilter'
import { reporteService } from '../services/reporteService'
import { formatCurrency, formatDateTime } from '../utils/format'
import type { DashboardKpis } from '../types/reportes'

const COLORS = ['#1F3A5F', '#C8A96A', '#4F7CAC', '#7BAE7F', '#D96C6C', '#8B8CFB']

export function DashboardPage() {
  const [period, setPeriod] = useState<PeriodValue>({ periodo: 'ESTE_MES', desde: '', hasta: '' })
  const [data, setData] = useState<DashboardKpis | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const load = async () => {
    try { setLoading(true); setError(null); setData(await reporteService.dashboard(period)) }
    catch (e) { setError(e instanceof Error ? e.message : 'No se pudo cargar el dashboard') }
    finally { setLoading(false) }
  }
  useEffect(() => { void load() }, [period]) // eslint-disable-line

  const hasVentas = (data?.ventasMes ?? 0) > 0 || (data?.ventasPorDia?.length ?? 0) > 0 || (data?.cantidadOperacionesMes ?? 0) > 0
  const hasCompras = (data?.comprasRecibidasMes ?? 0) > 0 || (data?.comprasPorPeriodo?.length ?? 0) > 0

  return (
    <>
      <Header title="Dashboard" subtitle="Resumen operativo y KPIs de Firme38" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">No se pudieron cargar datos: {error}</div>}
        <Panel title="Período" subtitle="Filtros aplicados a gráficos y tendencias (KPIs base: hoy/mes según definición)"><PeriodFilter value={period} onChange={setPeriod} /></Panel>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-5 gap-4">
          <StatCard title="Ventas de hoy" value={loading ? '...' : formatCurrency(data?.ventasHoy ?? 0)} detail="CONFIRMADAS" icon={DollarSign} />
          <StatCard title="Ventas del mes" value={loading ? '...' : formatCurrency(data?.ventasMes ?? 0)} detail="CONFIRMADAS" icon={TrendingUp} />
          <StatCard title="Operaciones (mes)" value={loading ? '...' : (data?.cantidadOperacionesMes ?? 0)} detail="Ventas confirmadas" icon={ShoppingBag} />
          <StatCard title="Ticket promedio" value={loading ? '...' : formatCurrency(data?.ticketPromedioMes ?? 0)} detail="Mes actual" icon={Activity} />
          <StatCard title="Compras recibidas" value={loading ? '...' : formatCurrency(data?.comprasRecibidasMes ?? 0)} detail="Mes actual (RECIBIDAS)" icon={ShoppingCart} />
        </div>
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-5 gap-4">
          <StatCard title="Productos activos" value={loading ? '...' : (data?.productosActivos ?? 0)} detail="Catálogo activo" icon={Package} />
          <StatCard title="Variantes" value={loading ? '...' : (data?.cantidadVariantes ?? 0)} detail="Variantes registradas" icon={Boxes} />
          <StatCard title="Stock total" value={loading ? '...' : (data?.stockTotal ?? 0)} detail="Unidades actuales" icon={Boxes} />
          <StatCard title="Stock bajo" value={loading ? '...' : (data?.variantesStockBajo ?? 0)} detail="<= stock mínimo" icon={AlertTriangle} tone={(data?.variantesStockBajo ?? 0) > 0 ? 'warning' : 'default'} />
          <StatCard title="Sin stock" value={loading ? '...' : (data?.variantesSinStock ?? 0)} detail="StockActual = 0" icon={AlertTriangle} tone={(data?.variantesSinStock ?? 0) > 0 ? 'danger' : 'default'} />
        </div>

        <div className="grid grid-cols-1 xl:grid-cols-2 gap-6">
          <Panel title="Ventas por día" subtitle="Ventas CONFIRMADAS en el período seleccionado">
            <div className="h-72">{!hasVentas && (data?.ventasPorDia?.length ?? 0) === 0 ? <EmptyState title="Sin datos" description="No hay ventas confirmadas en el período." /> : <ResponsiveContainer width="100%" height="100%"><LineChart data={data?.ventasPorDia ?? []}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="fecha" tick={{ fontSize: 11 }} /><YAxis tick={{ fontSize: 11 }} /><Tooltip formatter={(v: any) => formatCurrency(Number(v))} /><Line type="monotone" dataKey="total" stroke="#1F3A5F" strokeWidth={2} /></LineChart></ResponsiveContainer>}</div>
          </Panel>
          <Panel title="Ventas por medio de pago" subtitle="Período seleccionado">
            <div className="h-72">{(data?.ventasPorMedioPago?.length ?? 0) === 0 ? <EmptyState title="Sin datos" description="No hay datos de medios de pago." /> : <ResponsiveContainer width="100%" height="100%"><PieChart><Pie data={data?.ventasPorMedioPago ?? []} dataKey="total" nameKey="medioPago" outerRadius={95} label={(e: any) => e.medioPago}>{(data?.ventasPorMedioPago ?? []).map((_, i) => <Cell key={i} fill={COLORS[i % COLORS.length]} />)}</Pie><Tooltip formatter={(v: any) => formatCurrency(Number(v))} /></PieChart></ResponsiveContainer>}</div>
          </Panel>
        </div>

        <div className="grid grid-cols-1 xl:grid-cols-2 gap-6">
          <Panel title="Ventas por vendedor" subtitle="Período seleccionado">
            <div className="h-72">{(data?.ventasPorVendedor?.length ?? 0) === 0 ? <EmptyState title="Sin datos" description="No hay ventas por vendedor." /> : <ResponsiveContainer width="100%" height="100%"><BarChart data={data?.ventasPorVendedor ?? []}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="vendedor" tick={{ fontSize: 11 }} /><YAxis tick={{ fontSize: 11 }} /><Tooltip formatter={(v: any) => formatCurrency(Number(v))} /><Bar dataKey="total" fill="#C8A96A" /></BarChart></ResponsiveContainer>}</div>
          </Panel>
          <Panel title="Productos más vendidos" subtitle="Top 5 por unidades (CONFIRMADAS)">
            <div className="h-72">{(data?.productosMasVendidos?.length ?? 0) === 0 ? <EmptyState title="Sin datos" description="No hay productos vendidos." /> : <ResponsiveContainer width="100%" height="100%"><BarChart data={data?.productosMasVendidos ?? []}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="sku" tick={{ fontSize: 11 }} /><YAxis tick={{ fontSize: 11 }} /><Tooltip /><Bar dataKey="unidades" fill="#4F7CAC" /></BarChart></ResponsiveContainer>}</div>
          </Panel>
        </div>

        <div className="grid grid-cols-1 xl:grid-cols-2 gap-6">
          <Panel title="Stock por categoría" subtitle="Stock actual y variantes bajo mínimo">
            <div className="h-72">{(data?.stockPorCategoria?.length ?? 0) === 0 ? <EmptyState title="Sin datos" description="No hay datos de stock por categoría." /> : <ResponsiveContainer width="100%" height="100%"><BarChart data={data?.stockPorCategoria ?? []}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="categoria" tick={{ fontSize: 11 }} /><YAxis tick={{ fontSize: 11 }} /><Tooltip /><Bar dataKey="stockTotal" fill="#1F3A5F" /></BarChart></ResponsiveContainer>}</div>
          </Panel>
          <Panel title="Compras por período" subtitle="Compras RECIBIDAS">
            <div className="h-72">{!hasCompras && (data?.comprasPorPeriodo?.length ?? 0) === 0 ? <EmptyState title="Sin datos" description="No hay compras recibidas o no tiene permisos para verlas." /> : <ResponsiveContainer width="100%" height="100%"><BarChart data={data?.comprasPorPeriodo ?? []}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="fecha" tick={{ fontSize: 11 }} /><YAxis tick={{ fontSize: 11 }} /><Tooltip formatter={(v: any) => formatCurrency(Number(v))} /><Bar dataKey="total" fill="#7BAE7F" /></BarChart></ResponsiveContainer>}</div>
          </Panel>
        </div>

        <div className="grid grid-cols-1 xl:grid-cols-3 gap-6">
          <Panel title="Últimas ventas" subtitle="Incluye anuladas etiquetadas">
            {(data?.ventasRecientes?.length ?? 0) === 0 ? <EmptyState title="Sin ventas" description="No hay ventas recientes o no tiene permisos." icon={ShoppingBag} /> : (
              <div className="space-y-3">{data!.ventasRecientes.map(v => <div key={v.id} className="flex items-center justify-between gap-3 py-2 border-b border-[var(--firme-border)] last:border-0"><div className="min-w-0"><p className="text-sm font-medium truncate">Venta #{v.id} · {v.cliente}</p><p className="text-xs text-[var(--firme-muted)]">{formatDateTime(v.fecha)} · {v.vendedor}</p></div><div className="text-right shrink-0"><p className="text-sm font-semibold">{formatCurrency(v.total)}</p><StatusBadge value={v.estado} /></div></div>)}</div>
            )}
          </Panel>
          <Panel title="Últimos movimientos" subtitle="DEVOLUCION aparece como movimiento, no como venta">
            {(data?.movimientosRecientes?.length ?? 0) === 0 ? <EmptyState title="Sin movimientos" description="No hay movimientos recientes." icon={ArrowLeftRight} /> : (
              <div className="space-y-3">{data!.movimientosRecientes.map(m => <div key={m.id} className="flex items-center justify-between gap-3 py-2 border-b border-[var(--firme-border)] last:border-0"><div className="min-w-0"><p className="text-sm font-medium truncate">{m.producto}</p><p className="text-xs text-[var(--firme-muted)]">{m.sku} · {formatDateTime(m.fecha)}</p></div><div className="text-right shrink-0"><StatusBadge value={m.tipo} /><p className="text-xs text-[var(--firme-muted)]">Cant. {m.cantidad}</p></div></div>)}</div>
            )}
          </Panel>
          <Panel title="Alertas de stock" subtitle="StockActual <= StockMinimo (granularidad variante)">
            {(data?.alertasStock?.length ?? 0) === 0 ? <EmptyState title="Sin alertas" description="No hay variantes con stock bajo o sin stock." icon={AlertTriangle} /> : (
              <div className="space-y-3">{data!.alertasStock.map(a => <div key={a.varianteId} className="flex items-center justify-between gap-3 py-2 border-b border-[var(--firme-border)] last:border-0"><div className="min-w-0"><p className="text-sm font-medium truncate">{a.producto}</p><p className="text-xs text-[var(--firme-muted)]">{a.sku}</p></div><div className="text-right shrink-0"><p className={`text-sm font-semibold ${a.stockActual === 0 ? 'text-red-700' : 'text-amber-700'}`}>{a.stockActual} / {a.stockMinimo}</p><p className="text-xs text-[var(--firme-muted)]">{a.estado}</p></div></div>)}</div>
            )}
          </Panel>
        </div>
      </main>
    </>
  )
}
