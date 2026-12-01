import { Link } from 'react-router-dom'
import { ShoppingBag, ShoppingCart, Package, Boxes, ArrowLeftRight, DollarSign } from 'lucide-react'
import { Header } from '../../components/layout/Header'
import { Panel } from '../../components/ui/Panel'
import { useAuth } from '../../context/AuthContext'

const cards = [
  { to: '/reportes/ventas', title: 'Ventas', desc: 'Resumen, detalle, productos vendidos y filtros por período.', icon: ShoppingBag, roles: ['Administrador', 'Vendedor', 'Consulta'] },
  { to: '/reportes/compras', title: 'Compras', desc: 'Compras recibidas, pendientes, anuladas y detalle por proveedor.', icon: ShoppingCart, roles: ['Administrador', 'EncargadoStock', 'Consulta'] },
  { to: '/reportes/productos', title: 'Productos más vendidos', desc: 'Ranking por unidades o importe con filtros.', icon: Package, roles: ['Administrador', 'Vendedor', 'EncargadoStock', 'Consulta'] },
  { to: '/reportes/stock', title: 'Stock y alertas', desc: 'Stock actual, bajo stock, sin stock, categorías y marcas.', icon: Boxes, roles: ['Administrador', 'Vendedor', 'EncargadoStock', 'Consulta'] },
  { to: '/reportes/movimientos', title: 'Movimientos', desc: 'Historial read-only de movimientos de stock.', icon: ArrowLeftRight, roles: ['Administrador', 'EncargadoStock', 'Consulta'] },
  { to: '/reportes/ganancias', title: 'Ganancias estimadas', desc: 'Margen estimado con último costo recibido. Solo Administrador.', icon: DollarSign, roles: ['Administrador'] },
]

export function ReportesHubPage() {
  const { hasRole } = useAuth()
  const visible = cards.filter(c => hasRole(...c.roles))
  return (
    <>
      <Header title="Reportes" subtitle="Centro de reportes y análisis de Firme38" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        <Panel title="Reportes disponibles" subtitle="Seleccione un reporte para ver KPIs, tablas, filtros y exportaciones">
          <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-4">
            {visible.map(c => {
              const Icon = c.icon
              return (
                <Link key={c.to} to={c.to} className="block rounded-xl border border-[var(--firme-border)] p-4 hover:bg-[var(--firme-surface-alt)]/40 transition-colors">
                  <div className="flex items-center gap-3 mb-2">
                    <div className="h-10 w-10 rounded-lg bg-[var(--firme-primary)]/10 text-[var(--firme-primary)] flex items-center justify-center"><Icon size={20} /></div>
                    <div className="font-medium text-[var(--firme-text)]">{c.title}</div>
                  </div>
                  <p className="text-sm text-[var(--firme-muted)]">{c.desc}</p>
                </Link>
              )
            })}
          </div>
        </Panel>
      </main>
    </>
  )
}
