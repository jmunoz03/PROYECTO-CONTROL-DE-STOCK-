import { useCallback, useEffect, useState } from 'react'
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { ArrowDownRight, ArrowUpRight, DollarSign, Percent, Receipt, ShoppingCart, TrendingUp } from 'lucide-react'
import { Header } from '../../components/layout/Header'
import { Panel } from '../../components/ui/Panel'
import { StatCard } from '../../components/ui/StatCard'
import { EmptyState } from '../../components/ui/EmptyState'
import { PeriodFilter, type PeriodValue } from '../../components/reportes/PeriodFilter'
import { ExportButtons } from '../../components/reportes/ExportButtons'
import { finanzasService } from '../../services/finanzasService'
import { formatCurrency } from '../../utils/format'
import type {
  ComprasReporte,
  FlujoCaja,
  GastosReporte,
  ReporteFinancieroTipo,
  ResumenFinanciero,
  VentasReporte,
} from '../../types/finanzas'
import { buttonPrimary, buttonSecondary, formatFecha, tableClass, tdClass, thClass } from './shared'

const TABS: { id: ReporteFinancieroTipo; label: string }[] = [
  { id: 'resumen', label: 'Resumen' },
  { id: 'flujo-caja', label: 'Flujo de caja' },
  { id: 'ventas', label: 'Ventas' },
  { id: 'gastos', label: 'Gastos' },
  { id: 'compras', label: 'Compras' },
]

function variacionTexto(valor: number | null | undefined): string {
  if (valor === null || valor === undefined) return 'Sin período anterior'
  return `${valor > 0 ? '+' : ''}${valor.toFixed(2)}% vs. período anterior`
}

export function ReportesFinancierosPage() {
  const [tab, setTab] = useState<ReporteFinancieroTipo>('resumen')
  const [period, setPeriod] = useState<PeriodValue>({ periodo: 'ESTE_MES', desde: '', hasta: '' })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [resumen, setResumen] = useState<ResumenFinanciero | null>(null)
  const [flujo, setFlujo] = useState<FlujoCaja | null>(null)
  const [ventas, setVentas] = useState<VentasReporte | null>(null)
  const [gastos, setGastos] = useState<GastosReporte | null>(null)
  const [compras, setCompras] = useState<ComprasReporte | null>(null)

  const params = useCallback(
    () => ({ periodo: period.periodo, desde: period.desde || undefined, hasta: period.hasta || undefined }),
    [period],
  )

  const cargar = useCallback(async () => {
    try {
      setLoading(true)
      setError(null)
      const p = params()
      if (tab === 'resumen') setResumen(await finanzasService.resumen(p))
      else if (tab === 'flujo-caja') setFlujo(await finanzasService.flujoCaja(p))
      else if (tab === 'ventas') setVentas(await finanzasService.ventas(p))
      else if (tab === 'gastos') setGastos(await finanzasService.gastos(p))
      else setCompras(await finanzasService.compras(p))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'No se pudo cargar el reporte financiero')
    } finally {
      setLoading(false)
    }
  }, [tab, params])

  useEffect(() => {
    void cargar()
  }, [cargar])

  const exportar = (formato: 'xlsx' | 'pdf') => {
    void finanzasService.exportarReporte(tab, params(), formato).catch((e: unknown) =>
      setError(e instanceof Error ? e.message : 'No se pudo exportar el reporte'),
    )
  }

  return (
    <>
      <Header title="Reportes financieros" subtitle="Base caja sobre movimientos confirmados" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">{error}</div>}

        <Panel title="Filtros" subtitle="Período de análisis (mismos filtros aplican a la exportación)">
          <div className="space-y-3">
            <PeriodFilter value={period} onChange={setPeriod} />
            <div className="flex flex-wrap gap-2">
              {TABS.map((t) => (
                <button
                  key={t.id}
                  type="button"
                  className={tab === t.id ? buttonPrimary : buttonSecondary}
                  onClick={() => setTab(t.id)}
                >
                  {t.label}
                </button>
              ))}
              <button type="button" className={buttonSecondary} onClick={() => void cargar()}>
                Actualizar
              </button>
            </div>
          </div>
        </Panel>

        <div className="flex justify-end">
          <ExportButtons disabled={loading} onExportExcel={() => exportar('xlsx')} onExportPdf={() => exportar('pdf')} />
        </div>

        {tab === 'resumen' && (
          <>
            <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
              <StatCard title="Resultado del período" value={loading ? '...' : formatCurrency(resumen?.resultado ?? 0)} detail={variacionTexto(resumen?.variacionPorcentual)} icon={TrendingUp} tone={(resumen?.resultado ?? 0) >= 0 ? 'success' : 'danger'} />
              <StatCard title="Total ingresos" value={loading ? '...' : formatCurrency(resumen?.totalIngresos ?? 0)} detail="Cobros y otros ingresos" icon={ArrowUpRight} tone="success" />
              <StatCard title="Total egresos" value={loading ? '...' : formatCurrency(resumen?.totalEgresos ?? 0)} detail="Gastos, compras y obligaciones" icon={ArrowDownRight} tone="danger" />
              <StatCard title="Ventas devengadas (KPI)" value={loading ? '...' : formatCurrency(resumen?.ingresosVentas ?? 0)} detail="No se suma al resultado de caja" icon={Receipt} />
            </div>

            <Panel title="Composición del resultado" subtitle="Movimientos confirmados en base caja">
              <div className="overflow-x-auto">
                <table className={tableClass}>
                  <thead>
                    <tr>
                      <th className={thClass}>Concepto</th>
                      <th className={thClass}>Importe</th>
                    </tr>
                  </thead>
                  <tbody>
                    {[
                      ['Cobros de ventas', resumen?.ingresosCobros],
                      ['Otros ingresos', resumen?.otrosIngresos],
                      ['Ajustes / reversiones', resumen?.ajustes],
                      ['Gastos', resumen?.egresosGastos],
                      ['Pagos de compras', resumen?.egresosCompras],
                      ['Pagos de obligaciones', resumen?.egresosObligaciones],
                      ['Otros egresos', resumen?.otrosEgresos],
                      ['Transferencias', resumen?.transferencias],
                    ].map(([label, valor]) => (
                      <tr key={String(label)}>
                        <td className={tdClass}>{label}</td>
                        <td className={tdClass}>{formatCurrency(valor as number | undefined)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Panel>

            <Panel title="Saldos por cuenta" subtitle="Saldo al cierre del período y variación contra el inicio">
              <div className="overflow-x-auto">
                <table className={tableClass}>
                  <thead>
                    <tr>
                      <th className={thClass}>Cuenta</th>
                      <th className={thClass}>Tipo</th>
                      <th className={thClass}>Saldo anterior</th>
                      <th className={thClass}>Saldo actual</th>
                      <th className={thClass}>Variación</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(resumen?.saldosCuenta ?? []).map((s) => (
                      <tr key={s.idCuentaFinanciera}>
                        <td className={tdClass}>{s.cuenta}</td>
                        <td className={tdClass}>{s.tipo}</td>
                        <td className={tdClass}>{formatCurrency(s.saldoAnterior)}</td>
                        <td className={tdClass}>{formatCurrency(s.saldo)}</td>
                        <td className={tdClass}>{formatCurrency(s.variacion)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {(resumen?.saldosCuenta.length ?? 0) === 0 && <EmptyState title="Sin cuentas" description="No hay cuentas financieras activas." />}
            </Panel>
          </>
        )}

        {tab === 'flujo-caja' && (
          <>
            <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
              <StatCard title="Ingresos" value={loading ? '...' : formatCurrency(flujo?.totalIngresos ?? 0)} detail="Del período" icon={ArrowUpRight} tone="success" />
              <StatCard title="Egresos" value={loading ? '...' : formatCurrency(flujo?.totalEgresos ?? 0)} detail="Del período" icon={ArrowDownRight} tone="danger" />
              <StatCard title="Saldo final acumulado" value={loading ? '...' : formatCurrency(flujo?.saldoFinal ?? 0)} detail="Incluye saldo inicial" icon={DollarSign} />
              <StatCard title="Traspasos" value={loading ? '...' : formatCurrency(flujo?.totalTraspasos ?? 0)} detail="No afectan el resultado" icon={Percent} />
            </div>

            <Panel title="Flujo diario" subtitle="Ingresos vs. egresos por día">
              <div className="h-72">
                {(flujo?.dias.length ?? 0) === 0 ? (
                  <EmptyState title="Sin movimientos" description="No hay movimientos en el período." />
                ) : (
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={flujo?.dias ?? []}>
                      <CartesianGrid strokeDasharray="3 3" />
                      <XAxis dataKey="fecha" tick={{ fontSize: 12 }} />
                      <YAxis tick={{ fontSize: 12 }} />
                      <Tooltip formatter={(v) => formatCurrency(Number(v))} />
                      <Legend />
                      <Bar dataKey="ingresos" name="Ingresos" fill="#10b981" />
                      <Bar dataKey="egresos" name="Egresos" fill="#ef4444" />
                    </BarChart>
                  </ResponsiveContainer>
                )}
              </div>
            </Panel>

            <Panel title="Detalle diario" subtitle="Gastos, cobros, pagos y saldo acumulado">
              <div className="overflow-x-auto">
                <table className={tableClass}>
                  <thead>
                    <tr>
                      <th className={thClass}>Fecha</th>
                      <th className={thClass}>Ingresos</th>
                      <th className={thClass}>Egresos</th>
                      <th className={thClass}>Cobros</th>
                      <th className={thClass}>Pagos</th>
                      <th className={thClass}>Gastos</th>
                      <th className={thClass}>Traspasos</th>
                      <th className={thClass}>Saldo acumulado</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(flujo?.dias ?? []).map((d) => (
                      <tr key={d.fecha}>
                        <td className={tdClass}>{formatFecha(d.fecha)}</td>
                        <td className={tdClass}>{formatCurrency(d.ingresos)}</td>
                        <td className={tdClass}>{formatCurrency(d.egresos)}</td>
                        <td className={tdClass}>{formatCurrency(d.cobros)}</td>
                        <td className={tdClass}>{formatCurrency(d.pagos)}</td>
                        <td className={tdClass}>{formatCurrency(d.gastos)}</td>
                        <td className={tdClass}>{formatCurrency(d.traspasos)}</td>
                        <td className={tdClass}>{formatCurrency(d.saldoAcumulado)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Panel>
          </>
        )}

        {tab === 'ventas' && (
          <>
            <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
              <StatCard title="Operaciones" value={loading ? '...' : (ventas?.operaciones ?? 0)} detail="Ventas confirmadas" icon={ShoppingCart} />
              <StatCard title="Importe total" value={loading ? '...' : formatCurrency(ventas?.importeTotal ?? 0)} detail={variacionTexto(ventas?.variacionPorcentual)} icon={DollarSign} />
              <StatCard title="Anuladas" value={loading ? '...' : (ventas?.anuladas ?? 0)} detail={formatCurrency(ventas?.importeAnulado ?? 0)} icon={Receipt} tone={(ventas?.anuladas ?? 0) > 0 ? 'warning' : 'default'} />
              <StatCard title="Ticket promedio" value={loading ? '...' : formatCurrency((ventas?.importeTotal ?? 0) / Math.max(ventas?.operaciones ?? 0, 1))} detail="Importe / operaciones" icon={TrendingUp} />
            </div>

            <Panel title="Ventas por día" subtitle="Evolución del período">
              <div className="overflow-x-auto">
                <table className={tableClass}>
                  <thead>
                    <tr>
                      <th className={thClass}>Fecha</th>
                      <th className={thClass}>Cantidad</th>
                      <th className={thClass}>Total</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(ventas?.evolucion ?? []).map((v) => (
                      <tr key={v.fecha}>
                        <td className={tdClass}>{formatFecha(v.fecha)}</td>
                        <td className={tdClass}>{v.cantidad}</td>
                        <td className={tdClass}>{formatCurrency(v.total)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Panel>

            <Panel title="Ventas por medio de pago">
              <div className="overflow-x-auto">
                <table className={tableClass}>
                  <thead>
                    <tr>
                      <th className={thClass}>Medio</th>
                      <th className={thClass}>Cantidad</th>
                      <th className={thClass}>Total</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(ventas?.mediosPago ?? []).map((m) => (
                      <tr key={m.medioPago}>
                        <td className={tdClass}>{m.medioPago}</td>
                        <td className={tdClass}>{m.cantidad}</td>
                        <td className={tdClass}>{formatCurrency(m.total)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Panel>
          </>
        )}

        {tab === 'gastos' && (
          <>
            <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-4">
              <StatCard title="Gastos confirmados" value={loading ? '...' : (gastos?.cantidad ?? 0)} detail="Del período" icon={Receipt} />
              <StatCard title="Importe total" value={loading ? '...' : formatCurrency(gastos?.total ?? 0)} detail={variacionTexto(gastos?.variacionPorcentual)} icon={DollarSign} tone="danger" />
              <StatCard title="Promedio" value={loading ? '...' : formatCurrency((gastos?.total ?? 0) / Math.max(gastos?.cantidad ?? 0, 1))} detail="Por gasto" icon={Percent} />
            </div>

            <Panel title="Gastos por categoría">
              <div className="overflow-x-auto">
                <table className={tableClass}>
                  <thead>
                    <tr>
                      <th className={thClass}>Categoría</th>
                      <th className={thClass}>Cantidad</th>
                      <th className={thClass}>Total</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(gastos?.categorias ?? []).map((c) => (
                      <tr key={c.categoria}>
                        <td className={tdClass}>{c.categoria}</td>
                        <td className={tdClass}>{c.cantidad}</td>
                        <td className={tdClass}>{formatCurrency(c.total)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {(gastos?.categorias.length ?? 0) === 0 && <EmptyState title="Sin gastos" description="No hay gastos en el período." />}
            </Panel>

            <Panel title="Gastos por día">
              <div className="overflow-x-auto">
                <table className={tableClass}>
                  <thead>
                    <tr>
                      <th className={thClass}>Fecha</th>
                      <th className={thClass}>Cantidad</th>
                      <th className={thClass}>Total</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(gastos?.evolucion ?? []).map((g) => (
                      <tr key={g.fecha}>
                        <td className={tdClass}>{formatFecha(g.fecha)}</td>
                        <td className={tdClass}>{g.cantidad}</td>
                        <td className={tdClass}>{formatCurrency(g.total)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Panel>

            <Panel title="Gastos por medio de pago">
              <div className="overflow-x-auto">
                <table className={tableClass}>
                  <thead>
                    <tr>
                      <th className={thClass}>Medio</th>
                      <th className={thClass}>Cantidad</th>
                      <th className={thClass}>Total</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(gastos?.mediosPago ?? []).map((m) => (
                      <tr key={m.medioPago}>
                        <td className={tdClass}>{m.medioPago}</td>
                        <td className={tdClass}>{m.cantidad}</td>
                        <td className={tdClass}>{formatCurrency(m.total)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Panel>
          </>
        )}

        {tab === 'compras' && (
          <>
            <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
              <StatCard title="Compras registradas" value={loading ? '...' : (compras?.comprasRegistradas ?? 0)} detail={`${compras?.comprasRecibidas ?? 0} recibidas`} icon={ShoppingCart} />
              <StatCard title="Importe total" value={loading ? '...' : formatCurrency(compras?.importeTotal ?? 0)} detail={`${compras?.comprasAnuladas ?? 0} anuladas`} icon={DollarSign} />
              <StatCard title="Total pagado" value={loading ? '...' : formatCurrency(compras?.totalPagado ?? 0)} detail="Pagos confirmados" icon={ArrowUpRight} tone="success" />
              <StatCard title="Saldo pendiente" value={loading ? '...' : formatCurrency(compras?.saldoPendiente ?? 0)} detail="Compras no anuladas" icon={ArrowDownRight} tone="warning" />
            </div>

            <Panel title="Compras por proveedor" subtitle="Importe, pagos y saldo del período">
              <div className="overflow-x-auto">
                <table className={tableClass}>
                  <thead>
                    <tr>
                      <th className={thClass}>Proveedor</th>
                      <th className={thClass}>Compras</th>
                      <th className={thClass}>Total compras</th>
                      <th className={thClass}>Total pagado</th>
                      <th className={thClass}>Saldo pendiente</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(compras?.porProveedor ?? []).map((c) => (
                      <tr key={c.idProveedor}>
                        <td className={tdClass}>{c.proveedor}</td>
                        <td className={tdClass}>{c.compras}</td>
                        <td className={tdClass}>{formatCurrency(c.totalCompras)}</td>
                        <td className={tdClass}>{formatCurrency(c.totalPagado)}</td>
                        <td className={tdClass}>{formatCurrency(c.saldoPendiente)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {(compras?.porProveedor.length ?? 0) === 0 && <EmptyState title="Sin compras" description="No hay compras en el período." />}
            </Panel>
          </>
        )}
      </main>
    </>
  )
}
