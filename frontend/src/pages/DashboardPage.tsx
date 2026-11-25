import { useEffect, useMemo, useState } from 'react'
import { AlertTriangle, Boxes, Package, ShoppingBag, ShoppingCart, ArrowLeftRight, Activity } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { StatCard } from '../components/ui/StatCard'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'
import { StatusBadge } from '../components/ui/StatusBadge'
import { getDashboardData, type DashboardData } from '../services/dashboardService'
import { formatCurrency, formatDateTime } from '../utils/format'
import type { MovimientoStockResponse } from '../types'

function sortMovimientos(movimientos: MovimientoStockResponse[]) {
  return [...movimientos].sort((a, b) => {
    const da = new Date(a.fecha).getTime()
    const db = new Date(b.fecha).getTime()
    if (!Number.isNaN(da) && !Number.isNaN(db) && da !== db) return db - da
    return b.id - a.id
  })
}

export function DashboardPage() {
  const [data, setData] = useState<DashboardData | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    ;(async () => {
      try {
        setLoading(true)
        const result = await getDashboardData()
        if (active) {
          setData(result)
          setError(null)
        }
      } catch (e) {
        if (active) {
          setError(e instanceof Error ? e.message : 'No se pudo cargar el dashboard')
        }
      } finally {
        if (active) setLoading(false)
      }
    })()
    return () => {
      active = false
    }
  }, [])

  const metrics = useMemo(() => {
    const productos = data?.productos ?? []
    const variantes = data?.variantes ?? []
    const compras = data?.compras ?? []
    const ventas = data?.ventas ?? []
    const movimientos = sortMovimientos(data?.movimientos ?? [])

    const stockBajo = variantes.filter((v) => Number(v.stockActual) <= Number(v.stockMinimo))
    const comprasPendientes = compras.filter((c) => String(c.estado).toUpperCase() === 'PENDIENTE')
    const ultimosMovimientos = movimientos.slice(0, 6)
    const hoy = new Date()
    const ventasDelDia = ventas.filter((v) => {
      const f = new Date(v.fecha)
      return !Number.isNaN(f.getTime()) && f.getFullYear() === hoy.getFullYear() && f.getMonth() === hoy.getMonth() && f.getDate() === hoy.getDate() && String(v.estado).toUpperCase() === 'CONFIRMADA'
    }).length

    const actividadReciente = movimientos.slice(0, 5).map((m) => ({
      id: `mov-${m.id}`,
      titulo: `${m.tipo} · ${m.productoNombre}`,
      detalle: `Talle ${m.talle} · Cantidad ${m.cantidad}`,
      fecha: m.fecha,
      estado: m.tipo,
    }))

    return {
      totalProductos: productos.length,
      variantesRegistradas: variantes.length,
      stockBajo,
      comprasPendientes,
      ventasDelDia,
      ultimosMovimientos,
      actividadReciente,
    }
  }, [data])

  return (
    <>
      <Header title="Dashboard" subtitle="Resumen operativo de Firme38" />
      <main className="p-6 lg:p-8 space-y-6">
        {error && (
          <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">
            No se pudieron cargar algunos datos del backend: {error}. Verificá que el backend de pruebas esté activo en el puerto 8081 (SIAM_TEST).
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-5 gap-4">
          <StatCard
            title="Total de productos"
            value={loading ? '...' : metrics.totalProductos}
            detail="Productos registrados en catálogo"
            icon={Package}
          />
          <StatCard
            title="Variantes registradas"
            value={loading ? '...' : metrics.variantesRegistradas}
            detail="Combinaciones producto/talle/color"
            icon={Boxes}
          />
          <StatCard
            title="Alertas de stock bajo"
            value={loading ? '...' : metrics.stockBajo.length}
            detail="Variantes en o bajo stock mínimo"
            icon={AlertTriangle}
            tone={metrics.stockBajo.length > 0 ? 'warning' : 'default'}
          />
          <StatCard
            title="Ventas del día"
            value={loading ? '...' : metrics.ventasDelDia}
            detail="Ventas CONFIRMADAS con fecha de hoy (GET /api/ventas)"
            icon={ShoppingBag}
          />
          <StatCard
            title="Compras pendientes"
            value={loading ? '...' : metrics.comprasPendientes.length}
            detail="Compras en estado PENDIENTE"
            icon={ShoppingCart}
            tone={metrics.comprasPendientes.length > 0 ? 'warning' : 'default'}
          />
        </div>

        <div className="grid grid-cols-1 xl:grid-cols-3 gap-6">
          <Panel
            title="Últimos movimientos de stock"
            subtitle="Datos reales desde /api/movimientos-stock"
            action={<span className="text-xs text-[var(--firme-muted)]">Solo lectura</span>}
          >
            {loading ? (
              <div className="text-sm text-[var(--firme-muted)]">Cargando movimientos...</div>
            ) : metrics.ultimosMovimientos.length === 0 ? (
              <EmptyState
                title="Sin movimientos"
                description="No hay movimientos de stock para mostrar. Cuando el backend registre movimientos, aparecerán aquí."
                icon={ArrowLeftRight}
              />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                      <th className="py-2 pr-3 font-medium">Fecha</th>
                      <th className="py-2 pr-3 font-medium">Producto</th>
                      <th className="py-2 pr-3 font-medium">Tipo</th>
                      <th className="py-2 pr-3 font-medium">Cant.</th>
                      <th className="py-2 font-medium">Obs.</th>
                    </tr>
                  </thead>
                  <tbody>
                    {metrics.ultimosMovimientos.map((m) => (
                      <tr key={m.id} className="border-b border-[var(--firme-border)] last:border-0">
                        <td className="py-3 pr-3 whitespace-nowrap text-[var(--firme-muted)]">{formatDateTime(m.fecha)}</td>
                        <td className="py-3 pr-3">
                          <div className="font-medium text-[var(--firme-text)]">{m.productoNombre}</div>
                          <div className="text-xs text-[var(--firme-muted)]">Talle {m.talle} · Variante #{m.varianteProductoId}</div>
                        </td>
                        <td className="py-3 pr-3"><StatusBadge value={m.tipo} /></td>
                        <td className="py-3 pr-3 font-medium">{m.cantidad}</td>
                        <td className="py-3 text-[var(--firme-muted)] max-w-[220px] truncate" title={m.observacion ?? ''}>{m.observacion || '-'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Panel>

          <Panel title="Actividad reciente" subtitle="Últimos eventos detectados desde endpoints reales">
            {loading ? (
              <div className="text-sm text-[var(--firme-muted)]">Cargando actividad...</div>
            ) : metrics.actividadReciente.length === 0 ? (
              <EmptyState
                title="Sin actividad reciente"
                description="No se encontraron movimientos recientes para construir actividad."
                icon={Activity}
              />
            ) : (
              <div className="space-y-4">
                {metrics.actividadReciente.map((item) => (
                  <div key={item.id} className="flex gap-3">
                    <div className="mt-1 h-2.5 w-2.5 rounded-full bg-[var(--firme-primary)] shrink-0" />
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-2 flex-wrap">
                        <p className="text-sm font-medium text-[var(--firme-text)]">{item.titulo}</p>
                        <StatusBadge value={item.estado} />
                      </div>
                      <p className="text-xs text-[var(--firme-muted)] mt-0.5">{item.detalle}</p>
                      <p className="text-xs text-[var(--firme-muted)] mt-0.5">{formatDateTime(item.fecha)}</p>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </Panel>
        </div>

        <div className="grid grid-cols-1 xl:grid-cols-2 gap-6">
          <Panel title="Alertas de stock bajo" subtitle="Calculado desde variantes reales (stockActual <= stockMinimo)">
            {loading ? (
              <div className="text-sm text-[var(--firme-muted)]">Cargando variantes...</div>
            ) : metrics.stockBajo.length === 0 ? (
              <EmptyState
                title="Sin alertas de stock bajo"
                description="No hay variantes con stock actual en o por debajo del stock mínimo."
                icon={AlertTriangle}
              />
            ) : (
              <div className="space-y-3">
                {metrics.stockBajo.slice(0, 6).map((v) => (
                  <div key={v.id} className="flex items-center justify-between gap-4 py-2 border-b border-[var(--firme-border)] last:border-0">
                    <div className="min-w-0">
                      <p className="text-sm font-medium text-[var(--firme-text)] truncate">{v.productoNombre}</p>
                      <p className="text-xs text-[var(--firme-muted)]">SKU {v.sku} · {v.talleDescripcion} · {v.colorNombre}</p>
                    </div>
                    <div className="text-right shrink-0">
                      <p className="text-sm font-semibold text-amber-700">{v.stockActual} / {v.stockMinimo}</p>
                      <p className="text-xs text-[var(--firme-muted)]">actual / mínimo</p>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </Panel>

          <Panel title="Compras pendientes de recepción" subtitle="Datos reales desde /api/compras">
            {loading ? (
              <div className="text-sm text-[var(--firme-muted)]">Cargando compras...</div>
            ) : metrics.comprasPendientes.length === 0 ? (
              <EmptyState
                title="Sin compras pendientes"
                description="No hay compras en estado PENDIENTE. Las compras pendientes de recepción aparecerán aquí."
                icon={ShoppingCart}
              />
            ) : (
              <div className="space-y-3">
                {metrics.comprasPendientes.slice(0, 6).map((c) => (
                  <div key={c.id} className="flex items-center justify-between gap-4 py-2 border-b border-[var(--firme-border)] last:border-0">
                    <div className="min-w-0">
                      <p className="text-sm font-medium text-[var(--firme-text)]">Compra #{c.id}</p>
                      <p className="text-xs text-[var(--firme-muted)]">{c.nroComprobante || 'Sin comprobante'} · {formatDateTime(c.fecha)}</p>
                    </div>
                    <div className="text-right shrink-0">
                      <p className="text-sm font-semibold text-[var(--firme-text)]">{formatCurrency(c.total)}</p>
                      <StatusBadge value={c.estado} />
                    </div>
                  </div>
                ))}
              </div>
            )}
          </Panel>
        </div>
      </main>
    </>
  )
}