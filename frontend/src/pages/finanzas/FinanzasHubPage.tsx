import { Link } from 'react-router-dom'
import { BarChart3, BellRing, Building2, Landmark } from 'lucide-react'
import { Header } from '../../components/layout/Header'
import { Panel } from '../../components/ui/Panel'
import { useAuth } from '../../context/AuthContext'

const cards = [
  {
    to: '/finanzas/conciliacion',
    title: 'Conciliación bancaria',
    desc: 'Conciliaciones por cuenta y período, importación de extractos y control de diferencias.',
    icon: Landmark,
    roles: ['Administrador', 'Consulta'],
  },
  {
    to: '/finanzas/cuentas-por-pagar',
    title: 'Cuentas por pagar',
    desc: 'Obligaciones con proveedores, vencimientos, pagos y deuda consolidada.',
    icon: Building2,
    roles: ['Administrador', 'EncargadoStock', 'Consulta'],
  },
  {
    to: '/finanzas/reportes',
    title: 'Reportes financieros',
    desc: 'Resumen en base caja, flujo de caja, ventas, gastos y compras con exportación.',
    icon: BarChart3,
    roles: ['Administrador', 'Consulta'],
  },
  {
    to: '/finanzas/alertas',
    title: 'Alertas e inconsistencias',
    desc: 'Detección de diferencias de saldo, pagos duplicados y errores financieros.',
    icon: BellRing,
    roles: ['Administrador', 'Consulta'],
  },
]

export function FinanzasHubPage() {
  const { hasRole } = useAuth()
  const visible = cards.filter((c) => hasRole(...c.roles))
  return (
    <>
      <Header title="Finanzas" subtitle="Conciliación, reportes y control de obligaciones" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        <Panel title="Módulos financieros" subtitle="Seleccione un módulo para operar o consultar">
          <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-4">
            {visible.map((c) => {
              const Icon = c.icon
              return (
                <Link
                  key={c.to}
                  to={c.to}
                  className="block rounded-xl border border-[var(--firme-border)] p-4 hover:bg-[var(--firme-surface-alt)]/40 transition-colors"
                >
                  <div className="flex items-center gap-3 mb-2">
                    <div className="h-10 w-10 rounded-lg bg-[var(--firme-primary)]/10 text-[var(--firme-primary)] flex items-center justify-center">
                      <Icon size={20} />
                    </div>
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
