import type { LucideIcon } from 'lucide-react'
import { Construction } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { Panel } from '../components/ui/Panel'
import { EmptyState } from '../components/ui/EmptyState'

interface PlaceholderPageProps {
  title: string
  subtitle: string
  icon?: LucideIcon
  endpointHint?: string
}

export function PlaceholderPage({ title, subtitle, icon = Construction, endpointHint }: PlaceholderPageProps) {
  return (
    <>
      <Header title={title} subtitle={subtitle} />
      <main className="p-6 lg:p-8">
        <Panel title={title} subtitle="Pantalla preparada para la siguiente etapa">
          <EmptyState
            icon={icon}
            title="Módulo preparado"
            description={
              endpointHint
                ? `Esta sección está estructurada en el frontend. ${endpointHint}`
                : 'Esta sección está estructurada en el frontend. Se integrará con endpoints reales en una etapa posterior, sin inventar datos.'
            }
          />
        </Panel>
      </main>
    </>
  )
}