import { useCallback, useEffect, useState } from 'react'
import { AlertTriangle, BellRing, CheckCircle2, Info, RefreshCw, ShieldAlert } from 'lucide-react'
import { Header } from '../../components/layout/Header'
import { Panel } from '../../components/ui/Panel'
import { StatCard } from '../../components/ui/StatCard'
import { EmptyState } from '../../components/ui/EmptyState'
import { StatusBadge } from '../../components/ui/StatusBadge'
import { PaginationBar } from '../../components/reportes/PaginationBar'
import { useAuth } from '../../context/AuthContext'
import { finanzasService } from '../../services/finanzasService'
import { formatDateTime } from '../../utils/format'
import type { Alerta, AlertasResumen } from '../../types/finanzas'
import { buttonPrimary, buttonSecondary, inputClass, labelClass, tableClass, tdClass, thClass } from './shared'

type Notice = { type: 'success' | 'error'; text: string } | null

export function AlertasPage() {
  const { hasRole } = useAuth()
  const isAdmin = hasRole('Administrador')

  const [notice, setNotice] = useState<Notice>(null)
  const [loading, setLoading] = useState(true)
  const [resumen, setResumen] = useState<AlertasResumen | null>(null)
  const [alertas, setAlertas] = useState<Alerta[]>([])
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [total, setTotal] = useState(0)

  const [filtroEstado, setFiltroEstado] = useState('')
  const [filtroPrioridad, setFiltroPrioridad] = useState('')
  const [filtroTipo, setFiltroTipo] = useState('')
  const [generando, setGenerando] = useState(false)

  const cargar = useCallback(
    async (p = 0) => {
      try {
        setLoading(true)
        const res = await finanzasService.listarAlertas({
          estado: filtroEstado || undefined,
          prioridad: filtroPrioridad || undefined,
          tipo: filtroTipo || undefined,
          page: p,
          size: 20,
        })
        setResumen(res)
        setAlertas(res.pagina.items)
        setPage(res.pagina.page)
        setTotalPages(res.pagina.totalPages)
        setTotal(res.pagina.total)
      } catch (e) {
        setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudieron cargar las alertas' })
      } finally {
        setLoading(false)
      }
    },
    [filtroEstado, filtroPrioridad, filtroTipo],
  )

  useEffect(() => {
    void cargar(0)
  }, [cargar])

  async function generar() {
    try {
      setGenerando(true)
      const res = await finanzasService.generarAlertas()
      setNotice({ type: 'success', text: res.mensaje })
      await cargar(0)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudieron generar las alertas' })
    } finally {
      setGenerando(false)
    }
  }

  async function revisar(alerta: Alerta) {
    const observacion = window.prompt('Observación de la revisión:')
    if (!observacion) return
    try {
      const res = await finanzasService.revisarAlerta(alerta.id, observacion)
      setNotice({ type: 'success', text: res.mensaje })
      await cargar(page)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo revisar la alerta' })
    }
  }

  return (
    <>
      <Header title="Alertas financieras" subtitle="Inconsistencias y controles del sistema" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {notice && (
          <div
            className={`rounded-xl border px-4 py-3 text-sm ${
              notice.type === 'success'
                ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
                : 'border-red-200 bg-red-50 text-red-700'
            }`}
          >
            {notice.text}
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-5 gap-4">
          <StatCard title="Nuevas" value={resumen?.nuevas ?? 0} detail="Sin revisar" icon={BellRing} tone={(resumen?.nuevas ?? 0) > 0 ? 'warning' : 'default'} />
          <StatCard title="Críticas" value={resumen?.criticas ?? 0} detail="Requieren atención" icon={ShieldAlert} tone={(resumen?.criticas ?? 0) > 0 ? 'danger' : 'default'} />
          <StatCard title="Advertencias" value={resumen?.advertencias ?? 0} detail="Nivel medio" icon={AlertTriangle} tone={(resumen?.advertencias ?? 0) > 0 ? 'warning' : 'default'} />
          <StatCard title="Informativas" value={resumen?.informativas ?? 0} detail="Nivel bajo" icon={Info} />
          <StatCard title="Revisadas" value={resumen?.revisadas ?? 0} detail="Históricas" icon={CheckCircle2} tone="success" />
        </div>

        <Panel title="Filtros" subtitle="Estado, prioridad y tipo de alerta">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
            <label className="text-sm">
              <span className={labelClass}>Estado</span>
              <select className={inputClass} value={filtroEstado} onChange={(e) => setFiltroEstado(e.target.value)}>
                <option value="">Todos</option>
                <option value="NUEVA">NUEVA</option>
                <option value="REVISADA">REVISADA</option>
              </select>
            </label>
            <label className="text-sm">
              <span className={labelClass}>Prioridad</span>
              <select className={inputClass} value={filtroPrioridad} onChange={(e) => setFiltroPrioridad(e.target.value)}>
                <option value="">Todas</option>
                <option value="CRITICA">CRÍTICA</option>
                <option value="ADVERTENCIA">ADVERTENCIA</option>
                <option value="INFORMATIVA">INFORMATIVA</option>
              </select>
            </label>
            <label className="text-sm">
              <span className={labelClass}>Tipo</span>
              <input className={inputClass} placeholder="Ej: SALDO_NEGATIVO" value={filtroTipo} onChange={(e) => setFiltroTipo(e.target.value)} />
            </label>
            <div className="flex items-end gap-2">
              <button type="button" className={buttonSecondary} onClick={() => void cargar(0)}>
                <RefreshCw size={16} /> Actualizar
              </button>
              {isAdmin && (
                <button type="button" className={buttonPrimary} onClick={() => void generar()} disabled={generando}>
                  <BellRing size={16} /> {generando ? 'Generando...' : 'Generar alertas'}
                </button>
              )}
            </div>
          </div>
        </Panel>

        <Panel title="Alertas" subtitle="Los controles se ejecutan al presionar Generar alertas">
          <div className="overflow-x-auto">
            <table className={tableClass}>
              <thead>
                <tr>
                  <th className={thClass}>#</th>
                  <th className={thClass}>Fecha</th>
                  <th className={thClass}>Prioridad</th>
                  <th className={thClass}>Tipo</th>
                  <th className={thClass}>Título</th>
                  <th className={thClass}>Detalle</th>
                  <th className={thClass}>Estado</th>
                  <th className={thClass}>Acciones</th>
                </tr>
              </thead>
              <tbody>
                {alertas.map((a) => (
                  <tr key={a.id}>
                    <td className={tdClass}>{a.id}</td>
                    <td className={tdClass}>{formatDateTime(a.fechaCreacion)}</td>
                    <td className={tdClass}>
                      <StatusBadge value={a.prioridad} />
                    </td>
                    <td className={tdClass}>{a.tipo}</td>
                    <td className={tdClass}>
                      <div className="font-medium">{a.titulo}</div>
                      <div className="text-xs text-[var(--firme-muted)]">{a.entidad} #{a.idEntidad}</div>
                    </td>
                    <td className={tdClass}>{a.detalle ?? '-'}</td>
                    <td className={tdClass}>
                      <StatusBadge value={a.estado} />
                    </td>
                    <td className={tdClass}>
                      {isAdmin && a.estado === 'NUEVA' ? (
                        <button type="button" className={buttonSecondary} onClick={() => void revisar(a)}>
                          <CheckCircle2 size={14} /> Revisar
                        </button>
                      ) : (
                        <span className="text-xs text-[var(--firme-muted)]">{a.observacionRevision ?? '-'}</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {!loading && alertas.length === 0 && (
            <EmptyState title="Sin alertas" description="No hay alertas para los filtros seleccionados. Use Generar alertas para ejecutar los controles." />
          )}
          <PaginationBar page={page} totalPages={totalPages} totalElements={total} onPage={(p) => void cargar(p)} />
        </Panel>
      </main>
    </>
  )
}
