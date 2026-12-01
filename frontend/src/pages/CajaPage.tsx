import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  AlertTriangle,
  ArrowLeftRight,
  Clock,
  CreditCard,
  DollarSign,
  RefreshCw,
  ShoppingCart,
  Wallet,
} from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { StatCard } from '../components/ui/StatCard'
import { EmptyState } from '../components/ui/EmptyState'
import { PeriodFilter, type PeriodValue } from '../components/reportes/PeriodFilter'
import { ExportButtons } from '../components/reportes/ExportButtons'
import { cajaService } from '../services/cajaService'
import { formatCurrency } from '../utils/format'
import type { CajaDiagnostico } from '../types/caja'

const ADVERTENCIA_PERMANENTE =
  'CAJA EN MODO DIAGNÓSTICO — No representa dinero real disponible. No existen cobros ni arqueos registrados.'

function fechaCorta(value?: string): string {
  if (!value) return '-'
  const [anio, mes, dia] = value.split('-')
  return anio && mes && dia ? `${dia}/${mes}/${anio}` : value
}

export function CajaPage() {
  const [period, setPeriod] = useState<PeriodValue>({ periodo: 'ESTE_MES', desde: '', hasta: '' })
  const [data, setData] = useState<CajaDiagnostico | null>(null)
  const [loading, setLoading] = useState(true)
  const [exporting, setExporting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const params = useMemo(
    () => ({
      periodo: period.periodo,
      desde: period.desde || undefined,
      hasta: period.hasta || undefined,
    }),
    [period],
  )

  const load = useCallback(async () => {
    try {
      setLoading(true)
      setError(null)
      setData(await cajaService.diagnostico(params))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Error cargando el diagnóstico de caja')
    } finally {
      setLoading(false)
    }
  }, [params])

  useEffect(() => {
    void load()
  }, [load])

  async function exportar(tipo: 'excel' | 'pdf') {
    try {
      setExporting(true)
      setError(null)
      if (tipo === 'excel') {
        await cajaService.exportExcel(params)
      } else {
        await cajaService.exportPdf(params)
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Error generando la exportación')
    } finally {
      setExporting(false)
    }
  }

  const resumen = data?.resumen
  const efectivo = data?.efectivoTeorico
  const transferencia = data?.ventasPorMedio.find((m) => m.medioPago === 'TRANSFERENCIA')
  const debito = data?.ventasPorMedio.find((m) => m.medioPago === 'DEBITO')
  const credito = data?.ventasPorMedio.find((m) => m.medioPago === 'CREDITO')
  const debitoCreditoCantidad = (debito?.confirmadasCantidad ?? 0) + (credito?.confirmadasCantidad ?? 0)
  const debitoCreditoImporte =
    Number(debito?.confirmadasImporte ?? 0) + Number(credito?.confirmadasImporte ?? 0)

  const sinDatos = Boolean(
    data &&
      (resumen?.cantidadVentasConfirmadas ?? 0) === 0 &&
      (resumen?.cantidadVentasAnuladas ?? 0) === 0 &&
      (resumen?.comprasRecibidas ?? 0) === 0 &&
      (resumen?.comprasPendientes ?? 0) === 0 &&
      (resumen?.comprasAnuladas ?? 0) === 0,
  )

  return (
    <>
      <Header title="Caja" subtitle="Modo diagnóstico — datos teóricos y declarados" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6 min-w-0">
        <div
          role="alert"
          className="rounded-2xl border border-amber-300 bg-amber-50 px-4 py-4 sm:px-5 flex items-start gap-3"
        >
          <AlertTriangle className="shrink-0 text-amber-700 mt-0.5" size={22} />
          <div className="min-w-0 space-y-1">
            <p className="font-semibold text-amber-900 leading-snug">{ADVERTENCIA_PERMANENTE}</p>
            <p className="text-sm text-amber-800 leading-snug">
              Los importes de esta pantalla son referencias teóricas basadas en el medio de pago declarado.
              No usar para arqueos, pagos ni decisiones de efectivo real.
            </p>
          </div>
        </div>

        <Panel title="Filtros" subtitle="Períodos inclusivos en zona horaria Argentina (UTC-3)">
          <div className="space-y-3">
            <PeriodFilter value={period} onChange={setPeriod} />
            <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
              <p className="text-xs text-[var(--firme-muted)]">
                Período consultado: {data ? `${fechaCorta(data.desde)} al ${fechaCorta(data.hasta)}` : '-'}
                {loading ? ' · Actualizando...' : ''}
              </p>
              <button
                type="button"
                onClick={() => setPeriod({ periodo: 'ESTE_MES', desde: '', hasta: '' })}
                className="inline-flex items-center gap-2 px-3 py-2 rounded-lg border border-[var(--firme-border)] bg-white text-sm hover:bg-gray-50"
              >
                <RefreshCw size={15} /> Restablecer filtros
              </button>
            </div>
          </div>
        </Panel>

        {error && (
          <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
            <span>{error}</span>
            <button
              type="button"
              onClick={() => void load()}
              className="self-start sm:self-auto px-3 py-1.5 rounded-lg border border-red-300 bg-white text-red-700 text-sm"
            >
              Reintentar
            </button>
          </div>
        )}

        {loading && !data && (
          <div className="rounded-2xl border border-[var(--firme-border)] bg-white px-4 py-10 text-center text-sm text-[var(--firme-muted)]">
            Cargando diagnóstico de caja...
          </div>
        )}

        {data && (
          <>
            <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-4">
              <StatCard
                title="Ventas confirmadas"
                value={loading ? '...' : formatCurrency(resumen?.importeVentasConfirmadas ?? 0)}
                detail={`${resumen?.cantidadVentasConfirmadas ?? 0} ventas CONFIRMADAS en el período`}
                icon={Wallet}
              />
              <StatCard
                title="Efectivo teórico declarado"
                value={loading ? '...' : formatCurrency(efectivo?.importe ?? 0)}
                detail={`${efectivo?.cantidadVentasConfirmadas ?? 0} ventas confirmadas con medio declarado EFECTIVO`}
                icon={DollarSign}
                tone="warning"
              />
              <StatCard
                title="Transferencias declaradas"
                value={loading ? '...' : formatCurrency(transferencia?.confirmadasImporte ?? 0)}
                detail={`${transferencia?.confirmadasCantidad ?? 0} ventas confirmadas con medio declarado TRANSFERENCIA`}
                icon={ArrowLeftRight}
              />
              <StatCard
                title="Débito/crédito declarado"
                value={loading ? '...' : formatCurrency(debitoCreditoImporte)}
                detail={`${debitoCreditoCantidad} ventas confirmadas con medio declarado DEBITO o CREDITO`}
                icon={CreditCard}
              />
              <StatCard
                title="Compras recibidas"
                value={loading ? '...' : formatCurrency(resumen?.importeComprasRecibidas ?? 0)}
                detail={`${resumen?.comprasRecibidas ?? 0} compras RECIBIDAS · no implica que estén pagadas`}
                icon={ShoppingCart}
                tone="warning"
              />
              <StatCard
                title="Compras pendientes"
                value={loading ? '...' : formatCurrency(resumen?.importeComprasPendientes ?? 0)}
                detail={`${resumen?.comprasPendientes ?? 0} compras PENDIENTES · no es deuda automática`}
                icon={Clock}
                tone="warning"
              />
            </div>

            <Panel
              title="Movimientos resumidos por medio declarado"
              subtitle="Agrupado por medio de pago declarado en la venta. No son movimientos reales de caja."
              action={
                <ExportButtons
                  disabled={loading || exporting}
                  onExportExcel={() => void exportar('excel')}
                  onExportPdf={() => void exportar('pdf')}
                />
              }
            >
              {sinDatos ? (
                <EmptyState
                  title="Sin datos en el período"
                  description="No hay ventas ni compras registradas para los filtros seleccionados."
                />
              ) : (
                <div className="space-y-3">
                  {data.ventasPorMedio.map((m) => (
                    <div
                      key={m.medioPago}
                      className="rounded-xl border border-[var(--firme-border)] bg-[var(--firme-surface-alt)]/40 p-3 sm:p-4 min-w-0"
                    >
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <span className="inline-flex items-center px-2.5 py-1 rounded-full text-xs font-semibold border border-[var(--firme-border)] bg-white text-[var(--firme-text)]">
                          {m.medioPago}
                        </span>
                        <span className="text-xs text-[var(--firme-muted)]">Medio declarado en la venta</span>
                      </div>
                      <dl className="mt-3 grid grid-cols-2 lg:grid-cols-4 gap-2 sm:gap-3 text-sm min-w-0">
                        <div className="min-w-0">
                          <dt className="text-xs text-[var(--firme-muted)]">Confirmadas</dt>
                          <dd className="font-medium">{m.confirmadasCantidad}</dd>
                        </div>
                        <div className="min-w-0">
                          <dt className="text-xs text-[var(--firme-muted)]">Importe confirmado</dt>
                          <dd className="font-medium break-words">{formatCurrency(m.confirmadasImporte)}</dd>
                        </div>
                        <div className="min-w-0">
                          <dt className="text-xs text-[var(--firme-muted)]">Anuladas</dt>
                          <dd className="font-medium">{m.anuladasCantidad}</dd>
                        </div>
                        <div className="min-w-0">
                          <dt className="text-xs text-[var(--firme-muted)]">Importe anulado</dt>
                          <dd className="font-medium break-words">{formatCurrency(m.anuladasImporte)}</dd>
                        </div>
                      </dl>
                    </div>
                  ))}

                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-1">
                    <div className="rounded-xl border border-[var(--firme-border)] p-3 sm:p-4">
                      <p className="text-xs text-[var(--firme-muted)]">Ventas anuladas en el período</p>
                      <p className="mt-1 text-lg font-semibold">
                        {resumen?.cantidadVentasAnuladas ?? 0} · {formatCurrency(resumen?.importeVentasAnuladas ?? 0)}
                      </p>
                      <p className="mt-1 text-xs text-[var(--firme-muted)]">Excluidas del efectivo teórico declarado</p>
                    </div>
                    <div className="rounded-xl border border-[var(--firme-border)] p-3 sm:p-4">
                      <p className="text-xs text-[var(--firme-muted)]">Compras anuladas en el período</p>
                      <p className="mt-1 text-lg font-semibold">
                        {resumen?.comprasAnuladas ?? 0} · {formatCurrency(resumen?.importeComprasAnuladas ?? 0)}
                      </p>
                      <p className="mt-1 text-xs text-[var(--firme-muted)]">No afectan el efectivo teórico declarado</p>
                    </div>
                  </div>
                </div>
              )}
            </Panel>

            <div className="grid grid-cols-1 xl:grid-cols-2 gap-4 sm:gap-6">
              <Panel title="Histórico legado" subtitle="Datos históricos sin detalle de cobros">
                <p className="text-sm text-[var(--firme-text)] leading-relaxed">{data.advertenciaLegado}</p>
                <p className="mt-3 text-xs text-[var(--firme-muted)] leading-relaxed">{efectivo?.aclaracion}</p>
              </Panel>

              <Panel title="Advertencias financieras" subtitle="Limitaciones del modo diagnóstico">
                <ul className="space-y-2 text-sm text-[var(--firme-text)]">
                  {data.advertencias.map((a) => (
                    <li key={a} className="flex items-start gap-2">
                      <span className="mt-1.5 h-1.5 w-1.5 rounded-full bg-[var(--firme-warning)] shrink-0" />
                      <span className="leading-snug">{a}</span>
                    </li>
                  ))}
                </ul>
              </Panel>
            </div>
          </>
        )}
      </main>
    </>
  )
}
